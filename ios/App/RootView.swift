import Shared
import SwiftUI
import UIKit

/// 화면은 모두 Compose(Shared)가 그린다. 여기서는 카메라를 이어 주기만 한다.
struct RootView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        let hub = Hub()
        // 가상 아이폰에는 카메라가 없어 견본 사진으로 대신한다. 폰에서도 -demo 를 주면 견본으로 돈다
        if DemoCamera.wanted {
            let demo = DemoCamera(hub)
            hub.attach(device: demo)
            let screen = AppKt.mainViewController(hub: hub)
            demo.host = screen
            return screen
        }
        let camera = PhoneCamera(hub)
        hub.attach(device: camera)
        let screen = AppKt.mainViewController(hub: hub)
        camera.host = screen
        return screen
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

/// 화면이 지금 서 있는 방향. 메인에서만 부른다
func facing(_ host: UIViewController?) -> UIInterfaceOrientation {
    host?.viewIfLoaded?.window?.windowScene?.effectiveGeometry.interfaceOrientation ?? .portrait
}

func statusBarHidden(_ host: UIViewController?) -> Bool {
    host?.viewIfLoaded?.window?.windowScene?.statusBarManager?.isStatusBarHidden ?? false
}

extension UIInterfaceOrientation {
    /// 화면이 폰 몸체에서 돌아간 각도 (Tilt.kt 와 같은 약속)
    var bodyDegrees: Int32 {
        switch self {
        case .landscapeRight: return 90
        case .portraitUpsideDown: return 180
        case .landscapeLeft: return 270
        default: return 0
        }
    }
}

/// 두 카메라가 같이 쓰는 폰 기능
enum Phone {
    static func vibrate(_ kind: Int32) {
        switch kind {
        case 1: UIImpactFeedbackGenerator(style: .light).impactOccurred()
        case 2: UINotificationFeedbackGenerator().notificationOccurred(.success)
        default: UIImpactFeedbackGenerator(style: .medium).impactOccurred()
        }
    }

    static func openSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
    }

    static func openPhotos() {
        if let url = URL(string: "photos-redirect://") { UIApplication.shared.open(url) }
    }
}
