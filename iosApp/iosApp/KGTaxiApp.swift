import Shared
import SwiftUI

/// The iPhone's own part of KG Taxi and KG Driver: it only starts the shared Kotlin code and passes system events to it.
/// Which app it is, the shared code sees by the bundle id.
@main
struct KGTaxiApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate

    var body: some Scene {
        WindowGroup {
            SharedScreen()
                .ignoresSafeArea()
                .onOpenURL { _ = IosApp.shared.opened(link: $0) }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        IosApp.shared.start()
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        IosApp.shared.phoneIs(token: deviceToken)
    }
}

private struct SharedScreen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { IosApp.shared.window() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
