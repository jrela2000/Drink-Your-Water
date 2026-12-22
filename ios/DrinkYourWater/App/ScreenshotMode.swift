import SwiftUI

enum AppTab: String, Hashable {
    case home, progress, settings
}

private struct ScreenshotTabKey: EnvironmentKey {
    static let defaultValue: AppTab? = nil
}

private struct ScreenshotClockKey: EnvironmentKey {
    static let defaultValue: Date? = nil
}

extension EnvironmentValues {
    /// Set only in screenshot mode, to open a specific tab.
    var screenshotTab: AppTab? {
        get { self[ScreenshotTabKey.self] }
        set { self[ScreenshotTabKey.self] = newValue }
    }

    /// Set only in screenshot mode: the time the check-in clock shows, so it matches the
    /// reminder on screen instead of the CI machine's clock.
    var screenshotClock: Date? {
        get { self[ScreenshotClockKey.self] }
        set { self[ScreenshotClockKey.self] = newValue }
    }
}

/// Debug-only launch mode used by CI to capture simulator screenshots with sample data:
/// `-screenshot onboarding|home|progress|settings|checkin|meds`. `meds` adds a medication
/// plan and opens its check-in, for the App Store's medication screenshot. Data stays in memory and no
/// notifications are scheduled. Compiled out of Release builds.
struct ScreenshotMode {
    let screen: String

    var tab: AppTab? { AppTab(rawValue: screen) ?? (["checkin", "meds"].contains(screen) ? .home : nil) }

    /// Both check-in screenshots show an 8:00 AM reminder, so the clock says 8:00 AM.
    var clock: Date? {
        guard ["checkin", "meds"].contains(screen) else { return nil }
        return Calendar.current.date(bySettingHour: 8, minute: 0, second: 0, of: Date())
    }

    static func fromLaunchArguments() -> ScreenshotMode? {
        #if DEBUG
        let args = ProcessInfo.processInfo.arguments
        guard let i = args.firstIndex(of: "-screenshot"), i + 1 < args.count else { return nil }
        return ScreenshotMode(screen: args[i + 1])
        #else
        return nil
        #endif
    }

    @MainActor
    func makeStore() -> AppStore {
        var data = SeedData.initial()
        if screen != "onboarding" {
            data.profile.onboardingComplete = true
            data.logs = Self.sampleLogs(for: data.reminders)
        }
        var medsReminderID: UUID?
        if screen == "meds" {
            let meds = Framework(
                name: "Medication & Supplement Schedule",
                overlayTheme: .deepOcean,
                customMessage: "Confirm once you've taken them."
            )
            let morning = Reminder(text: "Morning meds + vitamin D", time: ClockTime(hour: 8, minute: 0), frameworkID: meds.id)
            let evening = Reminder(text: "Evening vitamins", time: ClockTime(hour: 20, minute: 0), frameworkID: meds.id)
            data.frameworks.append(meds)
            data.reminders += [morning, evening]
            medsReminderID = morning.id
        }
        let store = AppStore(file: nil, scheduler: nil, health: nil, initialData: data)
        if screen == "checkin", let first = store.reminders.first {
            store.beginCheckIn(reminderID: first.id)
        }
        if let medsReminderID {
            store.beginCheckIn(reminderID: medsReminderID)
        }
        return store
    }

    /// Nine days of check-ins, a few missed, ending with two today.
    private static func sampleLogs(for reminders: [Reminder]) -> [CompletionLog] {
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: Date())
        let perDay = [5, 6, 4, 6, 6, 5, 6, 6, 2]
        var logs: [CompletionLog] = []
        for (index, count) in perDay.enumerated() {
            let daysBack = perDay.count - 1 - index
            guard let day = calendar.date(byAdding: .day, value: -daysBack, to: today) else { continue }
            for reminder in reminders.prefix(count) {
                guard let at = calendar.date(
                    bySettingHour: reminder.time.hour, minute: reminder.time.minute + 4, second: 0, of: day
                ) else { continue }
                logs.append(CompletionLog(
                    reminderID: reminder.id, reminderText: reminder.text,
                    scheduledFor: at, completedAt: at, snoozeCount: index % 3 == 0 ? 1 : 0,
                    amountML: VolumeUnit.localeDefault.defaultGlassML
                ))
            }
        }
        return logs
    }
}
