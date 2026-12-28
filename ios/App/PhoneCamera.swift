import AudioToolbox
import AVFoundation
import CoreMotion
import Shared
import UIKit

/// 진짜 카메라와 센서. 설정을 바꾸는 일은 모두 queue 에서, 화면에 알리는 일은 메인에서 한다.
final class PhoneCamera: NSObject, CameraDevice {
    weak var host: UIViewController?

    private let hub: Hub
    private let session = AVCaptureSession()
    private let queue = DispatchQueue(label: "photocoach.camera", qos: .userInitiated)
    private let frames = DispatchQueue(label: "photocoach.frames", qos: .userInitiated)
    private let photos = AVCapturePhotoOutput()
    private let video = AVCaptureVideoDataOutput()
    private let motion = CMMotionManager()
    private let darkroom = Darkroom()

    // queue 에서만
    private var input: AVCaptureDeviceInput?
    private var device: AVCaptureDevice? { input?.device }
    private var zoom: Float = 1
    private var ev: Float = 0
    private var kelvin: Int32 = 0
    private var manual = false
    private var angle: CGFloat = 90
    /// 찍는 중인 사진. 끝나면 미뤄 둔 일을 차례로 한다
    private var shooting: (id: Int64, shot: Shot)? {
        didSet {
            guard shooting == nil, !waiting.isEmpty else { return }
            let work = waiting
            waiting = []
            work.forEach { $0() }
        }
    }
    private var waiting: [() -> Void] = []
    /// 기본 렌즈 하나로 바꾸기 전의 넓은 배율. 되돌아올 때 쓴다
    private var before: Float?
    /// 저절로 다시 켜 본 때. 되풀이해서 고장 나면 그만둔다
    private var retries: [Date] = []

    // 메인에서만
    private var wanted = false
    private var turner: AVCaptureDevice.RotationCoordinator?
    private var turning: NSKeyValueObservation?
    private var reader: Timer?

    init(_ hub: Hub) {
        self.hub = hub
        super.init()
        let center = NotificationCenter.default
        center.addObserver(self, selector: #selector(wentAway), name: UIApplication.didEnterBackgroundNotification, object: nil)
        center.addObserver(self, selector: #selector(cameBack), name: UIApplication.willEnterForegroundNotification, object: nil)
        center.addObserver(self, selector: #selector(broke), name: AVCaptureSession.runtimeErrorNotification, object: session)
        center.addObserver(self, selector: #selector(interrupted), name: AVCaptureSession.wasInterruptedNotification, object: session)
        center.addObserver(self, selector: #selector(resumed), name: AVCaptureSession.interruptionEndedNotification, object: session)
        center.addObserver(self, selector: #selector(moved), name: AVCaptureDevice.subjectAreaDidChangeNotification, object: nil)
    }

    // MARK: 켜고 끄기

    func start() {
        wanted = true
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            hub.permission(granted: true)
            wake()
            darkroom.rescue(hub)
        case .notDetermined:
            AVCaptureDevice.requestAccess(for: .video) { ok in
                DispatchQueue.main.async {
                    self.hub.permission(granted: ok)
                    if ok, self.wanted { self.wake() }
                }
            }
        default:
            hub.permission(granted: false)
        }
    }

    func stop() {
        wanted = false
        rest()
        queue.async { if self.session.isRunning { self.session.stopRunning() } }
    }

    private func wake() {
        UIApplication.shared.isIdleTimerDisabled = true
        sense()
        queue.async {
            if self.input == nil, !self.build() {
                DispatchQueue.main.async { self.hub.broken() }
                return
            }
            if !self.session.isRunning { self.session.startRunning() }
            // 다른 앱이 쓰고 있으면 켜지지 않는다. 까닭은 interrupted 가 알리고, 풀리면 resumed 가 다시 켠다
            if self.session.isRunning { self.announce() }
            else if !self.session.isInterrupted { DispatchQueue.main.async { self.hub.broken() } }
        }
    }

    private func rest() {
        UIApplication.shared.isIdleTimerDisabled = false
        motion.stopDeviceMotionUpdates()
        reader?.invalidate()
        reader = nil
    }

    @objc private func wentAway() {
        hub.hidden()
        rest()
    }

    /// 설정 앱에서 카메라를 허용하고 돌아왔을 수도 있다
    @objc private func cameBack() {
        hub.shown()
        if wanted { start() }
        darkroom.rescue(hub)
    }

    @objc private func broke() {
        DispatchQueue.main.async {
            guard self.wanted else { return }
            let now = Date()
            self.retries = self.retries.filter { now.timeIntervalSince($0) < 15 } + [now]
            if self.retries.count > 3 { self.hub.broken() } else { self.wake() }
        }
    }

    /// 다른 앱이나 iOS 가 카메라를 가져갔다
    @objc private func interrupted(_ note: Notification) {
        let code = note.userInfo?[AVCaptureSessionInterruptionReasonKey] as? Int
        let why: String
        switch code.flatMap(AVCaptureSession.InterruptionReason.init(rawValue:)) {
        case .videoDeviceNotAvailableInBackground: return
        case .videoDeviceInUseByAnotherClient: why = "다른 앱이 카메라를 쓰고 있어요. 그 앱을 닫고 다시 시도해 주세요"
        case .videoDeviceNotAvailableWithMultipleForegroundApps: why = "화면을 나눠 쓰는 동안에는 카메라를 쓸 수 없어요"
        case .videoDeviceNotAvailableDueToSystemPressure: why = "아이폰이 뜨거워서 카메라가 잠시 멈췄어요"
        default: why = "카메라가 잠시 멈췄어요"
        }
        DispatchQueue.main.async { if self.wanted { self.hub.stopped(why: why) } }
    }

    @objc private func resumed() { DispatchQueue.main.async { if self.wanted { self.wake() } } }

    /// 찍는 중이면 그 사진이 나온 뒤에 한다. 도중에 렌즈를 바꾸면 사진이 나오지 않는다. queue 에서 부른다
    private func afterShot(_ work: @escaping () -> Void) {
        if shooting == nil { work() } else { waiting.append(work) }
    }

    // MARK: 카메라 고르기

    private static func main() -> AVCaptureDevice? {
        for type in [AVCaptureDevice.DeviceType.builtInTripleCamera, .builtInDualWideCamera, .builtInDualCamera] {
            if let d = AVCaptureDevice.default(type, for: .video, position: .back) { return d }
        }
        return single()
    }

    private static func single() -> AVCaptureDevice? { AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back) }

    private func build() -> Bool {
        guard let camera = Self.main() else { return false }
        session.beginConfiguration()
        session.sessionPreset = .photo
        session.automaticallyConfiguresCaptureDeviceForWideColor = false
        video.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
        video.alwaysDiscardsLateVideoFrames = true
        video.setSampleBufferDelegate(self, queue: frames)
        if session.canAddOutput(video) { session.addOutput(video) }
        if session.canAddOutput(photos) { session.addOutput(photos) }
        let ok = plug(camera)
        session.commitConfiguration()
        if ok { tune() }
        return ok
    }

    /// 카메라를 끼운다. 설정 묶음(beginConfiguration) 안에서 부른다
    private func plug(_ camera: AVCaptureDevice) -> Bool {
        guard let next = try? AVCaptureDeviceInput(device: camera) else { return false }
        let old = input
        if let old { session.removeInput(old) }
        guard session.canAddInput(next) else {
            if let old { session.addInput(old) }
            return false
        }
        session.addInput(next)
        input = next
        turn(angle)
        return true
    }

    /// 프레임을 화면에 맞게 세운다
    private func turn(_ to: CGFloat) {
        angle = to
        if let line = video.connection(with: .video), line.isVideoRotationAngleSupported(to) { line.videoRotationAngle = to }
    }

    /// 여러 렌즈를 묶은 카메라는 ISO, 셔터, 색온도를 손으로 못 맞춘다. 그때만 기본 렌즈 하나로 바꾼다
    private func swap(toSingle: Bool) {
        guard let now = device, let next = toSingle ? Self.single() : Self.main(), next.uniqueID != now.uniqueID else { return }
        let was = zoom
        session.beginConfiguration()
        let ok = plug(next)
        session.commitConfiguration()
        guard ok else { return }
        // 기본 렌즈로는 0.5배를 볼 수 없어 1배가 된다. 돌아올 때 보던 배율로 되돌린다
        let back = toSingle ? nil : before
        before = toSingle && was < Float(next.minAvailableVideoZoomFactor * next.displayVideoZoomFactorMultiplier) - 0.01 ? was : nil
        if let back { zoom = back }
        tune()
        announce()
        if let back { DispatchQueue.main.async { self.hub.zoomed(ratio: back) } }
    }

    private func tune() {
        change { d in
            if d.activeFormat.supportedColorSpaces.contains(.sRGB) { d.activeColorSpace = .sRGB }
            d.isSubjectAreaChangeMonitoringEnabled = true
            self.center(d)
            d.setExposureTargetBias(self.bias(d), completionHandler: nil)
            d.videoZoomFactor = self.factor(d)
        }
    }

    /// 화면에 카메라가 켜졌다고 알리고, 회전과 값 읽기를 이 카메라에 맞춘다
    private func announce() {
        guard let d = device else { return }
        let show = Float(d.displayVideoZoomFactorMultiplier)
        let lowest = Float(d.minAvailableVideoZoomFactor) * show
        let highest = max(lowest, min(Float(d.maxAvailableVideoZoomFactor) * show, 10))
        let switches = d.virtualDeviceSwitchOverVideoZoomFactors.map { KotlinFloat(float: $0.floatValue * show) }
        let format = (Self.single() ?? d).activeFormat
        let iso = (Int32(format.minISO.rounded(.up)), Int32(format.maxISO))
        let shutter = (Self.nanos(format.minExposureDuration), Self.nanos(format.maxExposureDuration))
        zoom = min(max(zoom, lowest), highest)
        DispatchQueue.main.async {
            guard self.wanted else { return }
            self.follow(d)
            self.hub.opened(minZoom: lowest, maxZoom: highest, switches: switches, isoMin: iso.0, isoMax: iso.1, shutterMin: shutter.0, shutterMax: shutter.1)
        }
    }

    // MARK: 값 바꾸기

    private func change(_ work: (AVCaptureDevice) -> Void) {
        guard let d = device, (try? d.lockForConfiguration()) != nil else { return }
        work(d)
        d.unlockForConfiguration()
    }

    private func factor(_ d: AVCaptureDevice) -> CGFloat {
        let f = CGFloat(zoom) / d.displayVideoZoomFactorMultiplier
        return min(max(f, d.minAvailableVideoZoomFactor), d.maxAvailableVideoZoomFactor)
    }

    private func bias(_ d: AVCaptureDevice) -> Float { min(max(ev, d.minExposureTargetBias), d.maxExposureTargetBias) }

    private func center(_ d: AVCaptureDevice) {
        let middle = CGPoint(x: 0.5, y: 0.5)
        if d.isFocusPointOfInterestSupported { d.focusPointOfInterest = middle }
        if d.isFocusModeSupported(.continuousAutoFocus) { d.focusMode = .continuousAutoFocus }
        if manual { return }
        if d.isExposurePointOfInterestSupported { d.exposurePointOfInterest = middle }
        if d.isExposureModeSupported(.continuousAutoExposure) { d.exposureMode = .continuousAutoExposure }
    }

    func setZoom(ratio: Float, smooth: Bool) {
        queue.async {
            self.zoom = ratio
            self.before = nil
            self.change { d in
                if smooth { d.ramp(toVideoZoomFactor: self.factor(d), withRate: 6) } else { d.videoZoomFactor = self.factor(d) }
            }
        }
    }

    func setExposure(ev: Float) {
        queue.async {
            self.ev = ev
            self.change { d in d.setExposureTargetBias(self.bias(d), completionHandler: nil) }
        }
    }

    func focusAt(x: Float, y: Float) {
        let angle = turner?.videoRotationAngleForHorizonLevelPreview ?? 90
        let px = CGFloat(x), py = CGFloat(y)
        let spot: CGPoint
        switch Int(angle.rounded()) {
        case 0: spot = CGPoint(x: px, y: py)
        case 180: spot = CGPoint(x: 1 - px, y: 1 - py)
        case 270: spot = CGPoint(x: 1 - py, y: px)
        default: spot = CGPoint(x: py, y: 1 - px)
        }
        queue.async {
            self.change { d in
                if d.isFocusPointOfInterestSupported, d.isFocusModeSupported(.autoFocus) {
                    d.focusPointOfInterest = spot
                    d.focusMode = .autoFocus
                }
                if !self.manual, d.isExposurePointOfInterestSupported, d.isExposureModeSupported(.continuousAutoExposure) {
                    d.exposurePointOfInterest = spot
                    d.exposureMode = .continuousAutoExposure
                }
            }
        }
    }

    /// 화면 속 장면이 크게 바뀌면 누른 자리를 버리고 가운데로
    @objc private func moved() { queue.async { self.change { self.center($0) } } }

    func setManual(iso: Int32, exposureNs: Int64) {
        queue.async { self.afterShot {
            self.manual = true
            self.swap(toSingle: true)
            self.change { d in
                guard d.isExposureModeSupported(.custom) else { return }
                let f = d.activeFormat
                let gain = iso == 0 ? AVCaptureDevice.currentISO : min(max(Float(iso), f.minISO), f.maxISO)
                let want = CMTime(value: exposureNs, timescale: 1_000_000_000)
                let time = exposureNs == 0 ? AVCaptureDevice.currentExposureDuration : CMTimeMinimum(CMTimeMaximum(want, f.minExposureDuration), f.maxExposureDuration)
                d.setExposureModeCustom(duration: time, iso: gain, completionHandler: nil)
            }
        } }
    }

    func clearManual() {
        queue.async { self.afterShot {
            self.manual = false
            self.change { self.center($0) }
            if self.kelvin == 0 { self.swap(toSingle: false) }
        } }
    }

    func setKelvin(kelvin: Int32) {
        queue.async { self.afterShot {
            self.kelvin = kelvin
            if kelvin == 0 {
                self.change { d in if d.isWhiteBalanceModeSupported(.continuousAutoWhiteBalance) { d.whiteBalanceMode = .continuousAutoWhiteBalance } }
                if !self.manual { self.swap(toSingle: false) }
                return
            }
            self.swap(toSingle: true)
            self.change { d in
                guard d.isLockingWhiteBalanceWithCustomDeviceGainsSupported else { return }
                var g = d.deviceWhiteBalanceGains(for: AVCaptureDevice.WhiteBalanceTemperatureAndTintValues(temperature: Float(kelvin), tint: 0))
                let top = d.maxWhiteBalanceGain
                g.redGain = min(max(g.redGain, 1), top)
                g.greenGain = min(max(g.greenGain, 1), top)
                g.blueGain = min(max(g.blueGain, 1), top)
                d.setWhiteBalanceModeLocked(with: g, completionHandler: nil)
            }
        } }
    }

    // MARK: 방향, 자세, 지금 값

    private func follow(_ d: AVCaptureDevice) {
        let next = AVCaptureDevice.RotationCoordinator(device: d, previewLayer: host?.viewIfLoaded?.layer)
        turner = next
        turning = next.observe(\.videoRotationAngleForHorizonLevelPreview, options: [.initial, .new]) { [weak self] now, _ in
            let angle = now.videoRotationAngleForHorizonLevelPreview
            self?.queue.async { self?.turn(angle) }
        }
        reader?.invalidate()
        reader = Timer.scheduledTimer(withTimeInterval: 0.25, repeats: true) { [weak self] _ in
            self?.hub.reading(iso: d.iso, exposureNs: Self.nanos(d.exposureDuration), aperture: d.lensAperture)
        }
    }

    private func sense() {
        guard motion.isDeviceMotionAvailable, !motion.isDeviceMotionActive else { return }
        motion.deviceMotionUpdateInterval = 1.0 / 50
        motion.startDeviceMotionUpdates(to: .main) { [weak self] now, _ in
            guard let self, let now else { return }
            let g = now.gravity, r = now.rotationRate
            self.hub.statusBar(hidden: statusBarHidden(self.host))
            self.hub.moved(x: -g.x, y: -g.y, z: -g.z, spin: (r.x * r.x + r.y * r.y + r.z * r.z).squareRoot(), screenDeg: facing(self.host).bodyDegrees)
        }
    }

    private static func nanos(_ t: CMTime) -> Int64 { t.isNumeric ? Int64(t.seconds * 1_000_000_000) : 0 }

    // MARK: 찍기

    func take(shot: Shot) {
        // 저장을 막아 둔 채로는 찍지 않는다. 찍어도 넣을 곳이 없다
        guard Darkroom.allowed else {
            DispatchQueue.main.async { self.hub.photoFailed(message: Darkroom.denied, settings: true) }
            return
        }
        let angle = turner?.videoRotationAngleForHorizonLevelCapture
        queue.async {
            guard self.session.isRunning, let line = self.photos.connection(with: .video), line.isActive, line.isEnabled else {
                self.failed("카메라를 준비하고 있어요. 다시 눌러 주세요")
                return
            }
            if let angle, line.isVideoRotationAngleSupported(angle) { line.videoRotationAngle = angle }
            let s = self.photos.availablePhotoCodecTypes.contains(.hevc)
                ? AVCapturePhotoSettings(format: [AVVideoCodecKey: AVVideoCodecType.hevc]) : AVCapturePhotoSettings()
            let mode: AVCaptureDevice.FlashMode = shot.flash == "on" ? .on : shot.flash == "auto" ? .auto : .off
            if self.photos.supportedFlashModes.contains(mode) { s.flashMode = mode }
            if shot.quiet, self.photos.isShutterSoundSuppressionSupported { s.isShutterSoundSuppressionEnabled = true }
            self.shooting = (s.uniqueID, shot)
            self.photos.capturePhoto(with: s, delegate: self)
            // 카메라가 끝내 답하지 않으면 셔터가 잠긴 채로 남지 않게 한다
            let id = s.uniqueID
            self.queue.asyncAfter(deadline: .now() + 20) {
                guard self.shooting?.id == id else { return }
                self.shooting = nil
                self.failed("사진을 찍지 못했어요. 다시 눌러 주세요")
            }
        }
    }

    private func failed(_ message: String) { DispatchQueue.main.async { self.hub.photoFailed(message: message, settings: false) } }

    func vibrate(kind: Int32) { Phone.vibrate(kind) }
    func tick() { AudioServicesPlaySystemSound(1104) }
    func openSettings() { Phone.openSettings() }
    func openPhotos() { Phone.openPhotos() }
}

extension PhoneCamera: AVCaptureVideoDataOutputSampleBufferDelegate {
    func captureOutput(_ output: AVCaptureOutput, didOutput buffer: CMSampleBuffer, from connection: AVCaptureConnection) {
        guard let picture = CMSampleBufferGetImageBuffer(buffer) else { return }
        CVPixelBufferLockBaseAddress(picture, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(picture, .readOnly) }
        guard let base = CVPixelBufferGetBaseAddress(picture) else { return }
        hub.frame(base: base, width: Int32(CVPixelBufferGetWidth(picture)), height: Int32(CVPixelBufferGetHeight(picture)), rowBytes: Int32(CVPixelBufferGetBytesPerRow(picture)))
    }
}

extension PhoneCamera: AVCapturePhotoCaptureDelegate {
    func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
        let data = error == nil ? photo.fileDataRepresentation() : nil
        let id = photo.resolvedSettings.uniqueID
        queue.async {
            guard let now = self.shooting, now.id == id else { return }
            self.shooting = nil
            guard let data else {
                self.failed("사진을 찍지 못했어요. 다시 눌러 주세요")
                return
            }
            self.darkroom.save(data, now.shot, self.hub)
        }
    }

    /// 사진이 안 나온 채로 끝난 때 (전화가 오거나 화면을 접은 순간 등)
    func photoOutput(_ output: AVCapturePhotoOutput, didFinishCaptureFor settings: AVCaptureResolvedPhotoSettings, error: Error?) {
        queue.async {
            guard let now = self.shooting, now.id == settings.uniqueID else { return }
            self.shooting = nil
            self.failed("사진을 찍지 못했어요. 다시 눌러 주세요")
        }
    }
}
