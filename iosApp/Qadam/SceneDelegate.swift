import Shared
import UIKit

final class SceneDelegate: UIResponder, UIWindowSceneDelegate {
    var window: UIWindow?

    func scene(_ scene: UIScene, willConnectTo session: UISceneSession, options: UIScene.ConnectionOptions) {
        guard let scene = scene as? UIWindowScene else { return }
        let window = UIWindow(windowScene: scene)
        window.rootViewController = Screens()
        window.makeKeyAndVisible()
        self.window = window
        if let item = options.shortcutItem { PhoneApp.shared.open(action: item.type) }
    }

    func sceneWillEnterForeground(_ scene: UIScene) {
        PhoneApp.shared.onVisible()
    }

    func sceneDidEnterBackground(_ scene: UIScene) {
        PhoneApp.shared.onHidden()
    }

    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        PhoneApp.shared.open(action: shortcutItem.type)
        completionHandler(true)
    }
}
