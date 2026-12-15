import SwiftUI
import UIKit

struct SettingsView: View {
    @Environment(AppStore.self) private var store
    @Environment(PurchaseManager.self) private var purchases
    @State private var showPaywall = false
    @State private var showSounds = false
    @State private var confirmWipe = false
    @State private var healthDenied = false

    var body: some View {
        let profile = store.profile
        let onVacation = profile.isOnVacation(at: Date())

        NavigationStack {
            List {
                Section {
                    Button { showPaywall = true } label: {
                        HStack(spacing: 12) {
                            IconBadge(systemName: "checkmark.seal.fill", tint: Palette.confirmGreen)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(planTitle).font(.headline).foregroundStyle(Palette.onSurface)
                                Text(planDetail)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            Image(systemName: "chevron.right").font(.caption.bold()).foregroundStyle(.tertiary)
                        }
                        .padding(.vertical, 4)
                    }
                    .buttonStyle(.plain)
                    Button("Restore Purchases") { Task { await purchases.restore() } }
                } footer: {
                    if let message = purchases.message { Text(message) }
                }

                Section("Check-in Screen") {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Color Theme")
                        HStack(spacing: 8) {
                            ForEach(OverlayTheme.allCases) { theme in
                                Button { store.setOverlayTheme(theme) } label: {
                                    VStack(spacing: 6) {
                                        RoundedRectangle(cornerRadius: 10)
                                            .fill(theme.gradient)
                                            .frame(height: 44)
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 10)
                                                    .stroke(Palette.freshBlue, lineWidth: profile.overlayTheme == theme ? 3 : 0)
                                            )
                                        Text(theme.title.components(separatedBy: " ").first ?? theme.title)
                                            .font(.caption2)
                                            .foregroundStyle(profile.overlayTheme == theme ? Palette.freshBlue : .secondary)
                                    }
                                }
                                .buttonStyle(.plain)
                                .frame(maxWidth: .infinity)
                            }
                        }
                    }
                    .padding(.vertical, 4)

                    Picker("Motivational Copy", selection: Binding(
                        get: { profile.motivationalStyle },
                        set: { store.setMotivationalStyle($0) }
                    )) {
                        ForEach(MotivationalStyle.allCases) { Text($0.shortTitle).tag($0) }
                    }

                    Button { showSounds = true } label: {
                        LabeledContent("Notification Chime", value: profile.notificationSound.title)
                    }
                    .foregroundStyle(.primary)
                }

                Section {
                    Picker("Units", selection: Binding(
                        get: { profile.volumeUnit },
                        set: { store.setVolumeUnit($0) }
                    )) {
                        ForEach(VolumeUnit.allCases) { Text($0.title).tag($0) }
                    }

                    Picker("Glass Size", selection: Binding(
                        get: { profile.glassSizeML },
                        set: { store.setGlassSize($0) }
                    )) {
                        ForEach(choices(profile.volumeUnit.glassChoicesML, including: profile.glassSizeML), id: \.self) {
                            Text(profile.volumeUnit.format($0)).tag($0)
                        }
                    }

                    Picker("Daily Goal", selection: Binding(
                        get: { profile.dailyGoalML },
                        set: { store.setDailyGoal($0) }
                    )) {
                        ForEach(choices(profile.volumeUnit.goalChoicesML, including: profile.dailyGoalML), id: \.self) {
                            Text(profile.volumeUnit.format($0)).tag($0)
                        }
                    }

                    if store.isHealthAvailable {
                        Toggle(isOn: Binding(
                            get: { profile.saveToHealth },
                            set: { on in
                                Task {
                                    let ok = await store.setSaveToHealth(on)
                                    if on && !ok { healthDenied = true }
                                }
                            }
                        )) {
                            Label("Save to Apple Health", systemImage: "heart.fill")
                        }
                        .tint(Palette.freshBlue)
                    }
                } header: {
                    Text("Water")
                } footer: {
                    Text("Each water check-in records your glass size, or the amount you pick on the check-in screen. With Apple Health on, each amount is also saved to the Health app on this iPhone.")
                }

                Section {
                    Toggle(isOn: Binding(
                        get: { onVacation },
                        set: { store.setVacation(days: $0 ? 3 : nil) }
                    )) {
                        VStack(alignment: .leading, spacing: 2) {
                            Text("Vacation Mode")
                            Text(onVacation ? "Reminders paused" : "Pause all reminders for 3 days")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    .tint(Palette.freshBlue)

                    Button {
                        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
                    } label: {
                        LabeledContent("Notifications", value: notificationStatusText)
                    }
                    .foregroundStyle(.primary)
                } header: {
                    Text("Reminders")
                } footer: {
                    Text("Reminders are delivered as Time Sensitive notifications so they can break through Focus modes. Tap one for the full-screen check-in, or use its Drank or Done button to confirm right from the notification, including on Apple Watch.")
                }

                Section {
                    Button("Delete All Data", role: .destructive) { confirmWipe = true }
                } header: {
                    Text("Your Data")
                } footer: {
                    Text("Everything is stored only on this iPhone. Nothing is sent to a server. Deleting erases your habits, history and streaks and restarts onboarding. Water already saved to Apple Health stays there; remove it in the Health app.")
                }

                Section {
                    LabeledContent("Version", value: Bundle.main.appVersion)
                }
            }
            .scrollContentBackground(.hidden)
            .background(Palette.background)
            .navigationTitle("Settings")
            .sheet(isPresented: $showSounds) {
                SoundPickerSheet(selected: profile.notificationSound) { store.setNotificationSound($0) }
            }
            .sheet(isPresented: $showPaywall) { PaywallView() }
            .alert("Apple Health is off", isPresented: $healthDenied) {
                Button("OK", role: .cancel) {}
            } message: {
                Text("To save water to Health, open the Health app, tap your profile, then Apps › Drink Your Water, and turn on Water.")
            }
            .confirmationDialog(
                "Delete all data?",
                isPresented: $confirmWipe,
                titleVisibility: .visible
            ) {
                Button("Delete Everything", role: .destructive) { store.wipeAllData() }
            } message: {
                Text("This permanently erases all custom habit frameworks, check-in history and streaks.")
            }
        }
    }

    private var planTitle: String {
        guard let tier = purchases.tier else { return "Free Plan" }
        return purchases.ownership.lifetimeTier == tier ? "\(tier.displayName) for Life" : "\(tier.displayName) Plan"
    }

    private var planDetail: String {
        let counted = FrameworkAccess.countedFrameworks(store.data.frameworks)
        let grandfathered = store.data.frameworks.filter(\.isGrandfathered).count
        let kept = grandfathered > 0 ? " Your \(grandfathered) earlier custom \(grandfathered == 1 ? "habit stays" : "habits stay") free." : ""
        guard let tier = purchases.tier else {
            return "Water reminders are free, always. Tap to see plans for custom habits." + kept
        }
        return "\(counted) of \(tier.frameworkLimit) custom habits used. Tap to change plan." + kept
    }

    /// The picker's list, plus the current value if it isn't one of the standard choices.
    private func choices(_ list: [Int], including current: Int) -> [Int] {
        list.contains(current) ? list : (list + [current]).sorted()
    }

    private var notificationStatusText: String {
        switch store.notificationStatus {
        case .authorized, .provisional, .ephemeral: return "On"
        case .denied: return "Off"
        default: return "Not set up"
        }
    }
}

extension Bundle {
    var appVersion: String {
        let version = infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0"
        let build = infoDictionary?["CFBundleVersion"] as? String ?? "1"
        return "\(version) (\(build))"
    }
}
