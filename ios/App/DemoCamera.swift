import Shared
import UIKit

/// 카메라가 없는 가상 아이폰에서 쓰는 견본. 견본 사진을 카메라 프레임처럼 흘려 보내고, 찍으면 같은 길로 저장한다.
///   -demo wb_cake.webp   보여 줄 그림 (ios/build/shared/assets/drawable)
///   -tilt 4              폰을 기울인 각도 (기본 0)
///   -landscape YES       가로로 눕힌 화면
final class DemoCamera: NSObject, CameraDevice {
    weak var host: UIViewController?

    private let hub: Hub
    private let queue = DispatchQueue(label: "photocoach.demo")
    private let darkroom = Darkroom()
    private let picture: UIImage?
    private let tilt = UserDefaults.standard.double(forKey: "tilt") * .pi / 180
    private var turn = UserDefaults.standard.bool(forKey: "landscape")
    private var timer: Timer?
    private var zoom: CGFloat = 1
    private var ev: CGFloat = 0
    /// 지금 보이는 한 장. queue 에서만
    private var sheet: CGContext?
    private var drawn = ""

    static var wanted: Bool {
        #if targetEnvironment(simulator)
        return true
        #else
        return UserDefaults.standard.string(forKey: "demo") != nil
        #endif
    }

    init(_ hub: Hub) {
        self.hub = hub
        let name = UserDefaults.standard.string(forKey: "demo") ?? "window_light.jpg"
        picture = Bundle.main.resourceURL.flatMap { UIImage(contentsOfFile: $0.appendingPathComponent("drawable/" + name).path) }
        super.init()
    }

    func start() {
        hub.permission(granted: true)
        guard picture != nil else {
            hub.broken()
            return
        }
        hub.opened(minZoom: 0.5, maxZoom: 10, switches: [KotlinFloat(float: 1)], isoMin: 34, isoMax: 3200, shutterMin: 15_000, shutterMax: 1_000_000_000)
        hub.reading(iso: 125, exposureNs: 8_333_333, aperture: 1.6)
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 0.1, repeats: true) { [weak self] _ in self?.show() }
    }

    func stop() {
        timer?.invalidate()
        timer = nil
    }

    private func show() {
        if turn, let scene = host?.viewIfLoaded?.window?.windowScene {
            turn = false
            scene.requestGeometryUpdate(.iOS(interfaceOrientations: .landscapeRight)) { print("눕히지 못했어요: \($0)") }
        }
        let side = facing(host)
        hub.statusBar(hidden: statusBarHidden(host))
        report()
        // 화면이 돌면 중력도 같이 돈 것처럼: 화면 기준으로는 늘 tilt 만큼만 기운다
        let sx = sin(tilt), sy = cos(tilt)
        let up: (Double, Double)
        switch side {
        case .landscapeRight: up = (sy, -sx)
        case .portraitUpsideDown: up = (-sx, -sy)
        case .landscapeLeft: up = (-sy, sx)
        default: up = (sx, sy)
        }
        hub.moved(x: up.0, y: up.1, z: 0.05, spin: 0.02, screenDeg: side.bodyDegrees)
        let wide = side.isLandscape, zoom = self.zoom, ev = self.ev
        queue.async {
            self.draw(wide, zoom, ev)
            if let s = self.sheet, let base = s.data {
                self.hub.frame(base: base, width: Int32(s.width), height: Int32(s.height), rowBytes: Int32(s.bytesPerRow))
            }
        }
    }

    /// 화면 크기가 바뀔 때마다 기록에 남긴다 (screens.sh 가 읽는다)
    private var seen = ""
    private func report() {
        guard let v = host?.viewIfLoaded, let w = v.window else { return }
        let i = v.safeAreaInsets
        let now = "크기 \(Int(v.bounds.width))x\(Int(v.bounds.height)) 여백 위 \(i.top) 왼 \(i.left) 아래 \(i.bottom) 오른 \(i.right) 시각 줄 \(w.windowScene?.statusBarManager?.statusBarFrame ?? .zero) 숨김 \(statusBarHidden(host))"
        if now != seen { FileHandle.standardError.write(Data("@@SCREEN \(now)\n".utf8)) }
        seen = now
    }

    private func draw(_ wide: Bool, _ zoom: CGFloat, _ ev: CGFloat) {
        let key = "\(wide) \(zoom) \(ev)"
        guard key != drawn, let image = picture?.cgImage, let space = CGColorSpace(name: CGColorSpace.sRGB) else { return }
        drawn = key
        let w: CGFloat = wide ? 1440 : 1080, h: CGFloat = wide ? 1080 : 1440
        guard let c = CGContext(data: nil, width: Int(w), height: Int(h), bitsPerComponent: 8, bytesPerRow: 0, space: space,
                                bitmapInfo: CGImageAlphaInfo.noneSkipFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue) else { return }
        let iw = CGFloat(image.width), ih = CGFloat(image.height)
        let s = max(w / iw, h / ih) * max(1, zoom)
        c.interpolationQuality = .high
        c.draw(image, in: CGRect(x: (w - iw * s) / 2, y: (h - ih * s) / 2, width: iw * s, height: ih * s))
        if ev != 0 {
            c.setFillColor(gray: ev > 0 ? 1 : 0, alpha: min(0.6, abs(ev) * 0.2))
            c.fill(CGRect(x: 0, y: 0, width: w, height: h))
        }
        sheet = c
    }

    func take(shot: Shot) {
        queue.async {
            guard let image = self.sheet?.makeImage(), let data = UIImage(cgImage: image).jpegData(compressionQuality: 0.95) else {
                DispatchQueue.main.async { self.hub.photoFailed(message: "견본 그림이 없어요", settings: false) }
                return
            }
            self.darkroom.save(data, shot, self.hub)
        }
    }

    func setZoom(ratio: Float, smooth: Bool) { zoom = CGFloat(ratio) }
    func setExposure(ev: Float) { self.ev = CGFloat(ev) }
    func focusAt(x: Float, y: Float) {}
    func setManual(iso: Int32, exposureNs: Int64) {}
    func clearManual() {}
    func setKelvin(kelvin: Int32) {}
    func vibrate(kind: Int32) { Phone.vibrate(kind) }
    func tick() {}
    func openSettings() { Phone.openSettings() }
    func openPhotos() { Phone.openPhotos() }
}
