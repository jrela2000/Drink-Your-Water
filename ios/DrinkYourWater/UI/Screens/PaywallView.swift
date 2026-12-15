import StoreKit
import SwiftUI

/// Plans for custom habit frameworks: each tier monthly or for life. Prices come from the
/// App Store; the tier's list price shows until they load.
struct PaywallView: View {
    /// Called after a purchase or restore leaves room for a new framework.
    var onUnlocked: (() -> Void)? = nil

    init(initialPeriod: PlanPeriod = .lifetime, onUnlocked: (() -> Void)? = nil) {
        _period = State(initialValue: initialPeriod)
        self.onUnlocked = onUnlocked
    }

    @Environment(AppStore.self) private var store
    @Environment(PurchaseManager.self) private var purchases
    @Environment(\.purchase) private var purchase
    @Environment(\.dismiss) private var dismiss
    @Environment(\.openURL) private var openURL

    @State private var period: PlanPeriod
    @State private var selected: Tier = .builder
    @State private var busy = false
    @State private var showManage = false

    static let termsURL = URL(string: "https://jarrodqsimpson.com/drink-your-water/terms")!
    static let privacyURL = URL(string: "https://jarrodqsimpson.com/drink-your-water/privacy")!

    var body: some View {
        let ownership = purchases.ownership
        let owned = ownership.owns(selected, period)
        let product = purchases.product(selected, period)
        // Screenshot mode has no StoreKit; show the button as it looks with plans loaded.
        let ready = product != nil || !purchases.isLive
        let grandfathered = store.data.frameworks.filter(\.isGrandfathered).count

        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    VStack(spacing: 8) {
                        IconBadge(systemName: "square.stack.3d.up.fill", tint: Palette.freshBlue, size: 64)
                        Text("Build check-ins for medications, movement, study, prayer and more. Water reminders stay free, always.")
                            .font(.subheadline)
                            .multilineTextAlignment(.center)
                            .foregroundStyle(Palette.onSurfaceVariant)
                        if grandfathered > 0 {
                            Text("Your \(grandfathered) custom \(grandfathered == 1 ? "habit" : "habits") from before stay free and don't count toward a plan.")
                                .font(.footnote.weight(.semibold))
                                .multilineTextAlignment(.center)
                                .foregroundStyle(Palette.confirmGreen)
                        }
                    }

                    Picker("Billing", selection: $period) {
                        ForEach(PlanPeriod.allCases) { Text($0.title).tag($0) }
                    }
                    .pickerStyle(.segmented)

                    ForEach(Tier.allCases) { tier in
                        Button { selected = tier } label: {
                            tierCard(tier, isSelected: tier == selected, isOwned: ownership.owns(tier, period))
                        }
                        .buttonStyle(.plain)
                    }

                    if let message = purchases.message {
                        Text(message)
                            .font(.footnote)
                            .foregroundStyle(Palette.dangerRed)
                            .multilineTextAlignment(.center)
                    }

                    Button {
                        guard let product else { return }
                        buy(product)
                    } label: {
                        if busy {
                            ProgressView().tint(.white)
                        } else {
                            Text(buttonTitle(owned: owned, loaded: ready))
                        }
                    }
                    .buttonStyle(PrimaryButtonStyle())
                    .disabled(busy || owned || !ready)
                    .opacity(busy || owned || !ready ? 0.6 : 1)

                    HStack(spacing: 20) {
                        Button("Restore Purchases") {
                            busy = true
                            Task {
                                await purchases.restore()
                                busy = false
                                finishIfUnlocked()
                            }
                        }
                        if ownership.subscriptionTier != nil {
                            Button("Manage Subscription") { showManage = true }
                        }
                    }
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(Palette.freshBlue)
                    .disabled(busy)

                    finePrint(ownership)
                }
                .padding(20)
            }
            .background(Palette.background.ignoresSafeArea())
            .navigationTitle("More Reminder Types")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Close") { dismiss() }
                }
            }
            .manageSubscriptionsSheet(isPresented: $showManage)
            .task {
                if let next = FrameworkAccess.tierForOneMore(frameworks: store.data.frameworks) { selected = next }
                await purchases.refresh()
            }
        }
    }

    private func buttonTitle(owned: Bool, loaded: Bool) -> String {
        if owned { return "Your Current Plan" }
        if !loaded { return purchases.isLoading ? "Loading Plans…" : "Plans Unavailable" }
        return period == .lifetime ? "Unlock \(selected.displayName) for Life" : "Subscribe to \(selected.displayName)"
    }

    private func buy(_ product: Product) {
        busy = true
        Task {
            do {
                let result = try await purchase(product)
                if await purchases.handle(result) { finishIfUnlocked() }
            } catch {
                purchases.failed(error)
            }
            busy = false
        }
    }

    private func finishIfUnlocked() {
        guard FrameworkAccess.canCreate(tier: purchases.tier, frameworks: store.data.frameworks) else { return }
        dismiss()
        onUnlocked?()
    }

    private func tierCard(_ tier: Tier, isSelected: Bool, isOwned: Bool) -> some View {
        HStack(alignment: .center, spacing: 12) {
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(tier.displayName).font(.headline).foregroundStyle(Palette.onSurface)
                    if tier == .builder {
                        Text("Popular").font(.caption2.bold()).foregroundStyle(Palette.iceTeal)
                    }
                    if isOwned {
                        Image(systemName: "checkmark.circle.fill")
                            .foregroundStyle(Palette.confirmGreen)
                            .accessibilityLabel("Current plan")
                    }
                }
                Text("Up to \(tier.frameworkLimit) custom habits")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(Palette.onSurfaceVariant)
                Text(tier.tagline)
                    .font(.caption)
                    .foregroundStyle(Palette.onSurfaceVariant)
            }
            Spacer()
            VStack(alignment: .trailing, spacing: 0) {
                Text(purchases.price(tier, period)).font(.title3.bold()).foregroundStyle(Palette.onSurface)
                Text(period == .lifetime ? "once" : "per month")
                    .font(.caption)
                    .foregroundStyle(Palette.onSurfaceVariant)
            }
        }
        .padding(16)
        .frame(maxWidth: .infinity)
        .background(isSelected ? Palette.freshBlue.opacity(0.16) : Palette.surface, in: RoundedRectangle(cornerRadius: 18))
        .overlay(RoundedRectangle(cornerRadius: 18).stroke(isSelected ? Palette.freshBlue : .clear, lineWidth: 2))
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }

    private func lifetimeNote(remindToCancel: Bool) -> String {
        var note = "Lifetime is a one-time payment: no subscription and nothing to renew. It stays unlocked on your Apple Account, and Restore Purchases brings it back on a new iPhone."
        if remindToCancel {
            note += " If you have a monthly plan, cancel it under Manage Subscription after you buy, so it doesn't renew."
        }
        return note
    }

    private func finePrint(_ ownership: Ownership) -> some View {
        VStack(spacing: 8) {
            Group {
                if period == .lifetime {
                    Text(verbatim: lifetimeNote(remindToCancel: ownership.shouldRemindToCancel(buying: .lifetime)))
                } else {
                    Text("Monthly plans are auto-renewing subscriptions of one month. Payment is charged to your Apple Account at confirmation. The subscription renews automatically unless you cancel at least 24 hours before the end of the current period, and your account is charged for renewal within 24 hours before it ends. Manage or cancel it in your Apple Account settings.")
                }
            }
            .font(.caption2)
            .multilineTextAlignment(.center)
            .foregroundStyle(Palette.onSurfaceVariant)

            HStack(spacing: 16) {
                Button("Terms of Use") { openURL(Self.termsURL) }
                Button("Privacy Policy") { openURL(Self.privacyURL) }
            }
            .font(.caption.weight(.semibold))
            .foregroundStyle(Palette.freshBlue)
        }
        .padding(.top, 4)
    }
}
