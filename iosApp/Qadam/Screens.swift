import Shared
import UIKit

/// Holds the shared screens and colours the status bar above them.
final class Screens: UIViewController {
    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = UIColor(named: "LaunchColor")
        let screens = PhoneApp.shared.screens(onStatusBar: { [weak self] in self?.setNeedsStatusBarAppearanceUpdate() })
        addChild(screens)
        screens.view.frame = view.bounds
        screens.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(screens.view)
        screens.didMove(toParent: self)
    }

    override var preferredStatusBarStyle: UIStatusBarStyle {
        PhoneApp.shared.lightStatusBar ? .lightContent : .darkContent
    }
}
