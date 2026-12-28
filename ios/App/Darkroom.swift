import ImageIO
import Photos
import Shared
import UIKit
import UniformTypeIdentifiers

/// 찍은 사진을 자르고, 색을 입히고(색은 Shared 의 셰이더), 날짜를 찍어 사진 앱에 넣는다.
/// 바꿀 것이 없으면 카메라가 준 원본을 그대로 넣는다.
final class Darkroom {
    private let queue = DispatchQueue(label: "photocoach.darkroom", qos: .userInitiated)

    static let denied = "사진을 저장하려면 앱 설정에서 사진 추가를 허용해 주세요"

    /// 사진 앱에 넣을 수 있나. 아직 묻지 않았으면 찍은 다음에 묻는다
    static var allowed: Bool {
        switch PHPhotoLibrary.authorizationStatus(for: .addOnly) {
        case .denied, .restricted: return false
        default: return true
        }
    }

    // MARK: 저장이 끝날 때까지 앱 안에 두기

    /// 아직 사진 앱에 못 넣은 원본. 앱이 꺼지거나 저장에 실패해도 여기 남아 다음에 켤 때 넣는다
    private static let shelf: URL? = {
        guard var dir = try? FileManager.default.url(for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true).appendingPathComponent("unsaved", isDirectory: true),
              (try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)) != nil
        else { return nil }
        var values = URLResourceValues()
        values.isExcludedFromBackup = true
        try? dir.setResourceValues(values)
        return dir
    }()
    /// 지금 저장하고 있는 것. queue 에서만
    private var going: Set<String> = []

    private func keep(_ data: Data) -> URL? {
        guard let file = Self.shelf?.appendingPathComponent(UUID().uuidString), (try? data.write(to: file, options: .atomic)) != nil else { return nil }
        going.insert(file.lastPathComponent)
        return file
    }

    private func settle(_ file: URL?, _ ok: Bool) {
        guard let file else { return }
        queue.async {
            if ok { try? FileManager.default.removeItem(at: file) }
            self.going.remove(file.lastPathComponent)
        }
    }

    /// 지난번에 못 넣은 사진을 넣는다. 색은 입히지 않은 원본이다
    func rescue(_ hub: Hub) {
        let status = PHPhotoLibrary.authorizationStatus(for: .addOnly)
        guard status == .authorized || status == .limited else { return }
        queue.async {
            guard let dir = Self.shelf, let names = try? FileManager.default.contentsOfDirectory(atPath: dir.path) else { return }
            for name in names.filter({ !self.going.contains($0) }) {
                let file = dir.appendingPathComponent(name)
                guard let data = try? Data(contentsOf: file) else { continue }
                self.going.insert(name)
                PHPhotoLibrary.shared().performChanges({ Self.add(data) }, completionHandler: { ok, _ in
                    self.settle(file, ok)
                    if ok { DispatchQueue.main.async { hub.rescued(count: 1) } }
                })
            }
        }
    }

    // MARK: 저장

    func save(_ data: Data, _ shot: Shot, _ hub: Hub) {
        // 찍자마자 다른 앱으로 가도 저장은 끝낸다
        let pass = Pass()
        let finish = { DispatchQueue.main.async { pass.end() } }
        DispatchQueue.main.async { pass.begin() }

        queue.async {
            let kept = self.keep(data)
            PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
                guard status == .authorized || status == .limited else {
                    self.settle(kept, false)
                    let word = kept == nil ? Self.denied : Self.denied + ". 찍은 사진은 앱에 두었다가 그때 넣을게요"
                    DispatchQueue.main.async { hub.photoFailed(message: word, settings: true) }
                    finish()
                    return
                }
                self.queue.async {
                    autoreleasepool { self.develop(data, kept, shot, hub, finish) }
                }
            }
        }
    }

    private func develop(_ data: Data, _ kept: URL?, _ shot: Shot, _ hub: Hub, _ finish: @escaping () -> Void) {
        let done = Self.make(data, shot)
        PHPhotoLibrary.shared().performChanges({
            // 원본을 먼저 넣어야 완성본이 사진 앱에서 가장 뒤에(최근에) 보인다
            if done.photo == nil || shot.keepOriginal { Self.add(data) }
            if let photo = done.photo { Self.add(photo) }
        }, completionHandler: { ok, error in
            self.settle(kept, ok)
            DispatchQueue.main.async {
                if !ok { hub.photoFailed(message: Self.why(error, kept != nil), settings: false) }
                else if done.broken { hub.photoFailed(message: "색을 입히지 못했어요. 원래 사진은 저장했어요", settings: false) }
                else { hub.photoSaved(preview: done.preview) }
                finish()
            }
        })
    }

    private static func why(_ error: Error?, _ kept: Bool) -> String {
        let full = (error as? PHPhotosError)?.code == .notEnoughSpace
        let what = full ? "저장 공간이 모자라 사진 앱에 넣지 못했어요" : "사진 앱에 넣지 못했어요"
        return kept ? what + ". 앱에 두었다가 다음에 켤 때 다시 넣을게요" : what
    }

    private static func add(_ data: Data) {
        let options = PHAssetResourceCreationOptions()
        let stamp = DateFormatter()
        stamp.locale = Locale(identifier: "en_US_POSIX")
        stamp.dateFormat = "yyyyMMdd_HHmmss"
        let kind = CGImageSourceCreateWithData(data as CFData, nil).flatMap(CGImageSourceGetType) as String?
        options.originalFilename = "PhotoCoach_" + stamp.string(from: Date()) + (kind == UTType.jpeg.identifier ? ".jpg" : ".heic")
        options.uniformTypeIdentifier = kind
        PHAssetCreationRequest.forAsset().addResource(with: .photo, data: data, options: options)
    }

    /// 뒤로 가도 잠깐 더 돌 수 있는 허락. 메인에서만 만진다
    private final class Pass {
        private var id = UIBackgroundTaskIdentifier.invalid
        private var over = false

        func begin() {
            if !over { id = UIApplication.shared.beginBackgroundTask { self.end() } }
        }

        func end() {
            over = true
            if id != .invalid { UIApplication.shared.endBackgroundTask(id) }
            id = .invalid
        }
    }

    private struct Print {
        /// 새로 만든 사진. 원본 그대로면 nil
        var photo: Data?
        /// 돌아보기 카드에 보일 작은 그림
        var preview: Data?
        var broken = false
    }

    private static func make(_ data: Data, _ shot: Shot) -> Print {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let info = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
              let pw = info[kCGImagePropertyPixelWidth] as? Int, let ph = info[kCGImagePropertyPixelHeight] as? Int
        else { return Print(broken: true) }
        let turned = (info[kCGImagePropertyOrientation] as? Int ?? 1) >= 5
        let w = turned ? ph : pw, h = turned ? pw : ph
        // 폰을 비스듬히 들면 화면이 본 방향과 카메라가 세운 방향이 다를 수 있다. 사진의 방향을 따른다
        var aspect = CGFloat(shot.aspect)
        if abs(aspect - 1) > 0.02, (w > h) != (aspect > 1) { aspect = 1 / aspect }
        let same = abs(CGFloat(w) / CGFloat(h) - aspect) < 0.02
        if same, !shot.painted, shot.cinema == 0, !shot.stamp {
            return Print(preview: upright(source, 960).flatMap { jpeg($0, 0.8, nil) })
        }

        // 바로 세워서 읽고, 미리보기에서 보던 비율로 가운데를 자른다
        guard let full = upright(source, max(w, h)) else { return Print(broken: true) }
        let fw = CGFloat(full.width), fh = CGFloat(full.height)
        let cw = same ? full.width : Int(min(fw, fh * aspect).rounded()), ch = same ? full.height : Int(min(fh, fw / aspect).rounded())
        guard let space = CGColorSpace(name: CGColorSpace.sRGB),
              let paper = CGContext(data: nil, width: cw, height: ch, bitsPerComponent: 8, bytesPerRow: 0, space: space,
                                    bitmapInfo: CGImageAlphaInfo.noneSkipFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue),
              let base = paper.data
        else { return Print(broken: true) }
        // 반 픽셀 어긋나면 사진 전체가 조금 흐려진다. 시작점은 정수로 맞춘다
        paper.draw(full, in: CGRect(x: ((CGFloat(cw) - fw) / 2).rounded(.down), y: ((CGFloat(ch) - fh) / 2).rounded(.down), width: fw, height: fh))

        if shot.painted, !shot.paint(base: base, width: Int32(cw), height: Int32(ch), rowBytes: Int32(paper.bytesPerRow)) {
            return Print(broken: true)
        }
        var kept = CGRect(x: 0, y: 0, width: cw, height: ch)
        if shot.cinema > 0, cw > ch, CGFloat(cw) / CGFloat(ch) < CGFloat(shot.cinema) {
            let tall = (CGFloat(cw) / CGFloat(shot.cinema)).rounded()
            kept = CGRect(x: 0, y: ((CGFloat(ch) - tall) / 2).rounded(), width: CGFloat(cw), height: tall)
        }
        if shot.stamp { stamp(paper, kept, taken(info), shot.stampColor) }
        guard let sheet = paper.makeImage(), let cut = sheet.cropping(to: kept), let photo = jpeg(cut, 0.95, info) else { return Print(broken: true) }
        return Print(photo: photo, preview: small(cut).flatMap { jpeg($0, 0.8, nil) })
    }

    private static func upright(_ source: CGImageSource, _ side: Int) -> CGImage? {
        CGImageSourceCreateThumbnailAtIndex(source, 0, [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: side,
            kCGImageSourceShouldCacheImmediately: true,
        ] as CFDictionary)
    }

    private static func small(_ image: CGImage) -> CGImage? {
        let s = min(1, 960 / CGFloat(max(image.width, image.height)))
        let w = Int(CGFloat(image.width) * s), h = Int(CGFloat(image.height) * s)
        guard let space = CGColorSpace(name: CGColorSpace.sRGB),
              let c = CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: 0, space: space, bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue)
        else { return nil }
        c.interpolationQuality = .high
        c.draw(image, in: CGRect(x: 0, y: 0, width: w, height: h))
        return c.makeImage()
    }

    /// [info] 는 원본의 촬영 정보. 사진을 이미 바로 세웠으니 회전 표시는 지운다
    private static func jpeg(_ image: CGImage, _ quality: CGFloat, _ info: [CFString: Any]?) -> Data? {
        var tags: [CFString: Any] = [:]
        for key in [kCGImagePropertyExifDictionary, kCGImagePropertyGPSDictionary, kCGImagePropertyTIFFDictionary] { tags[key] = info?[key] }
        if var exif = tags[kCGImagePropertyExifDictionary] as? [CFString: Any] {
            exif[kCGImagePropertyExifPixelXDimension] = image.width
            exif[kCGImagePropertyExifPixelYDimension] = image.height
            tags[kCGImagePropertyExifDictionary] = exif
        }
        if var tiff = tags[kCGImagePropertyTIFFDictionary] as? [CFString: Any] {
            tiff[kCGImagePropertyTIFFOrientation] = 1
            tags[kCGImagePropertyTIFFDictionary] = tiff
        }
        tags[kCGImagePropertyOrientation] = 1
        tags[kCGImageDestinationLossyCompressionQuality] = quality
        let out = NSMutableData()
        guard let file = CGImageDestinationCreateWithData(out as CFMutableData, UTType.jpeg.identifier as CFString, 1, nil) else { return nil }
        CGImageDestinationAddImage(file, image, tags as CFDictionary)
        return CGImageDestinationFinalize(file) ? out as Data : nil
    }

    /// EXIF 의 2026:12:21 18:30:05 를 2026. 12. 21. 18:30 으로. 읽을 수 없으면 지금 시각
    private static func taken(_ info: [CFString: Any]) -> String {
        let read = DateFormatter(), write = DateFormatter()
        for f in [read, write] { f.locale = Locale(identifier: "en_US_POSIX") }
        read.dateFormat = "yyyy:MM:dd HH:mm:ss"
        write.dateFormat = "yyyy. MM. dd. HH:mm"
        let text = (info[kCGImagePropertyExifDictionary] as? [CFString: Any])?[kCGImagePropertyExifDateTimeOriginal] as? String
        return write.string(from: text.flatMap(read.date(from:)) ?? Date())
    }

    /// 필름 날짜처럼 오른쪽 아래에 주황 글자
    private static func stamp(_ paper: CGContext, _ kept: CGRect, _ text: String, _ color: Int32) {
        let short = min(kept.width, kept.height)
        let c = UInt32(bitPattern: color)
        let ink = UIColor(red: CGFloat(c >> 16 & 0xFF) / 255, green: CGFloat(c >> 8 & 0xFF) / 255, blue: CGFloat(c & 0xFF) / 255, alpha: 1)
        let font = UIFont.monospacedSystemFont(ofSize: short * 0.032, weight: .bold)
        let shade = NSShadow()
        shade.shadowBlurRadius = short * 0.004
        shade.shadowOffset = .zero
        shade.shadowColor = UIColor(white: 0, alpha: 0.6)
        let line = NSAttributedString(string: text, attributes: [.font: font, .foregroundColor: ink, .shadow: shade])
        paper.saveGState()
        paper.translateBy(x: 0, y: CGFloat(paper.height))
        paper.scaleBy(x: 1, y: -1)
        UIGraphicsPushContext(paper)
        line.draw(at: CGPoint(x: kept.maxX - short * 0.045 - line.size().width, y: kept.maxY - short * 0.045 - font.ascender))
        UIGraphicsPopContext()
        paper.restoreGState()
    }
}
