import Shared
import UIKit
import WidgetKit

/// Everything that can be shared with Android is in Kotlin. Here is only what the system wants to hear from the app itself.
@main
final class AppDelegate: UIResponder, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?
    ) -> Bool {
        PhoneApp.shared.start(reloadWidget: { WidgetCenter.shared.reloadAllTimelines() })
        return true
    }
}
