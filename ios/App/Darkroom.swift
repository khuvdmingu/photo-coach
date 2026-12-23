import ImageIO
import Photos
import Shared
import UIKit
import UniformTypeIdentifiers

/// 찍은 사진을 자르고, 색을 입히고(색은 Shared 의 셰이더), 날짜를 찍어 사진 앱에 넣는다.
/// 바꿀 것이 없으면 카메라가 준 원본을 그대로 넣는다.
final class Darkroom {
    private let queue = DispatchQueue(label: "photocoach.darkroom", qos: .userInitiated)

    func save(_ data: Data, _ shot: Shot, _ hub: Hub) {
        // 찍자마자 다른 앱으로 가도 저장은 끝낸다
        let pass = Pass()
        let finish = { DispatchQueue.main.async { pass.end() } }
        DispatchQueue.main.async { pass.begin() }

        PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
            guard status == .authorized || status == .limited else {
                DispatchQueue.main.async { hub.photoFailed(message: "사진을 저장하려면 앱 설정에서 사진 추가를 허용해 주세요", settings: true) }
                finish()
                return
            }
            self.queue.async {
                autoreleasepool { self.develop(data, shot, hub, finish) }
            }
        }
    }

    private func develop(_ data: Data, _ shot: Shot, _ hub: Hub, _ finish: @escaping () -> Void) {
        let done = Self.make(data, shot)
        PHPhotoLibrary.shared().performChanges({
            // 원본을 먼저 넣어야 완성본이 사진 앱에서 가장 뒤에(최근에) 보인다
            if done.photo == nil || shot.keepOriginal { Self.add(data) }
            if let photo = done.photo { Self.add(photo) }
        }, completionHandler: { ok, _ in
            DispatchQueue.main.async {
                if !ok { hub.photoFailed(message: "저장하지 못했어요. 남은 저장 공간을 확인해 주세요", settings: false) }
                else if done.broken { hub.photoFailed(message: "색을 입히지 못했어요. 원래 사진은 저장했어요", settings: false) }
                else { hub.photoSaved(preview: done.preview) }
                finish()
            }
        })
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
        let aspect = CGFloat(shot.aspect)
        let same = abs(CGFloat(w) / CGFloat(h) - aspect) < 0.02
        if same, !shot.painted, shot.cinema == 0, !shot.stamp {
            return Print(preview: upright(source, 960).flatMap { jpeg($0, 0.8, nil) })
        }

        // 바로 세워서 읽고, 미리보기에서 보던 비율로 가운데를 자른다
        guard let full = upright(source, max(w, h)) else { return Print(broken: true) }
        let fw = CGFloat(full.width), fh = CGFloat(full.height)
        let cw = same ? full.width : Int(min(fw, fh * aspect)), ch = same ? full.height : Int(min(fh, fw / aspect))
        guard let space = CGColorSpace(name: CGColorSpace.sRGB),
              let paper = CGContext(data: nil, width: cw, height: ch, bitsPerComponent: 8, bytesPerRow: 0, space: space,
                                    bitmapInfo: CGImageAlphaInfo.noneSkipFirst.rawValue | CGBitmapInfo.byteOrder32Little.rawValue),
              let base = paper.data
        else { return Print(broken: true) }
        paper.draw(full, in: CGRect(x: (CGFloat(cw) - fw) / 2, y: (CGFloat(ch) - fh) / 2, width: fw, height: fh))

        if shot.painted, !shot.paint(base: base, width: Int32(cw), height: Int32(ch), rowBytes: Int32(paper.bytesPerRow)) {
            return Print(broken: true)
        }
        var kept = CGRect(x: 0, y: 0, width: cw, height: ch)
        if shot.cinema > 0, CGFloat(cw) / CGFloat(ch) < CGFloat(shot.cinema) {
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
