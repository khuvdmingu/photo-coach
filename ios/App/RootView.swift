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
            return InnerScreen.wrap(screen)
        }
        let camera = PhoneCamera(hub)
        hub.attach(device: camera)
        let screen = AppKt.mainViewController(hub: hub)
        camera.host = screen
        return screen
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}

/// 가상 듀오는 접힌 채로만 떠서 안쪽 화면을 볼 수 없다. 정한 크기로 그린 뒤 줄여서 보여 준다 (견본 카메라일 때만).
///   -canvas 669x951 -insets 54x0x34x0   화면 크기, 비워 둘 여백(위 왼 아래 오른)
final class InnerScreen: UIViewController {
    private let inner: UIViewController
    private let size: CGSize

    static func wrap(_ screen: UIViewController) -> UIViewController {
        func numbers(_ key: String) -> [CGFloat] {
            (UserDefaults.standard.string(forKey: key) ?? "").split(separator: "x").compactMap { Double($0) }.map { CGFloat($0) }
        }
        let size = numbers("canvas"), gap = numbers("insets")
        guard size.count == 2 else { return screen }
        if gap.count == 4 { screen.additionalSafeAreaInsets = UIEdgeInsets(top: gap[0], left: gap[1], bottom: gap[2], right: gap[3]) }
        return InnerScreen(screen, CGSize(width: size[0], height: size[1]))
    }

    private init(_ inner: UIViewController, _ size: CGSize) {
        self.inner = inner
        self.size = size
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError("쓰지 않는다") }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .darkGray
        addChild(inner)
        view.addSubview(inner.view)
        inner.didMove(toParent: self)
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        // 진짜 화면의 여백 안쪽에 놓아야 위에서 정한 여백만 남는다
        let area = view.bounds.inset(by: view.safeAreaInsets)
        let k = min(area.width / size.width, area.height / size.height)
        inner.view.transform = .identity
        inner.view.bounds = CGRect(origin: .zero, size: size)
        inner.view.center = CGPoint(x: area.midX, y: area.midY)
        inner.view.transform = CGAffineTransform(scaleX: k, y: k)
    }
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
