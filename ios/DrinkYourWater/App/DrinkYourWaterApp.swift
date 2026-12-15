import SwiftUI
import UIKit
import UserNotifications

@main
struct DrinkYourWaterApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        let store = appDelegate.store
        let purchases = appDelegate.purchases
        WindowGroup {
            Group {
                if let period = appDelegate.screenshot?.paywallPeriod {
                    PaywallView(initialPeriod: period)
                } else {
                    RootView()
                }
            }
                .environment(store)
                .environment(purchases)
                .environment(\.screenshotTab, appDelegate.screenshot?.tab)
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                Task { await store.syncNotifications() }
                Task { await purchases.refreshOwnership() }
            }
        }
        .backgroundTask(.appRefresh(AppStore.refreshTaskID)) {
            await store.syncNotifications()
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate {
    let screenshot = ScreenshotMode.fromLaunchArguments()
    lazy var store: AppStore = screenshot?.makeStore() ?? AppStore()
    /// No App Store calls in screenshot mode.
    @MainActor lazy var purchases = PurchaseManager(live: screenshot == nil)

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        if screenshot == nil {
            UNUserNotificationCenter.current().delegate = self
            NotificationScheduler.shared.registerCategories(for: store.data.profile)
        }
        _ = store
        return true
    }

    nonisolated private static func parse(_ userInfo: [AnyHashable: Any]) -> (UUID, Date)? {
        guard let idString = userInfo[NotificationScheduler.reminderIDKey] as? String,
              let id = UUID(uuidString: idString),
              let firing = userInfo[NotificationScheduler.firingKey] as? Double
        else { return nil }
        return (id, Date(timeIntervalSince1970: firing))
    }

    /// A reminder arriving while the app is open goes straight to the check-in screen.
    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        guard let (id, firing) = Self.parse(notification.request.content.userInfo) else {
            completionHandler([.banner, .sound])
            return
        }
        Task { @MainActor in
            self.store.beginCheckIn(reminderID: id, firing: firing)
            completionHandler([.sound])
        }
    }

    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let action = response.actionIdentifier
        guard let (id, firing) = Self.parse(response.notification.request.content.userInfo) else {
            completionHandler()
            return
        }
        Task { @MainActor in
            let checkIn = CheckIn(reminderID: id, firing: firing)
            if action == NotificationScheduler.snoozeAction {
                await self.store.snooze(checkIn)
            } else if action == NotificationScheduler.confirmAction {
                // From the banner or the Apple Watch: logs the glass size for water reminders.
                self.store.confirm(checkIn)
                if self.store.activeCheckIn?.reminderID == id { self.store.activeCheckIn = nil }
            } else if action == UNNotificationDefaultActionIdentifier {
                self.store.beginCheckIn(reminderID: id, firing: firing)
            }
            completionHandler()
        }
    }
}
