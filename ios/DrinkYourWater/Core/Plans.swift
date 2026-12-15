import Foundation

/// The paid tiers. Water reminders are always free; tiers unlock custom habit frameworks.
/// Same tiers, limits and prices as the Android app.
enum Tier: String, CaseIterable, Identifiable, Codable {
    case starter
    case builder
    case fullstack

    var id: String { rawValue }

    var displayName: String {
        switch self {
        case .starter: return "Starter"
        case .builder: return "Builder"
        case .fullstack: return "Full Stack"
        }
    }

    /// Custom habit frameworks (beyond water) the tier allows, not counting grandfathered ones.
    var frameworkLimit: Int {
        switch self {
        case .starter: return 2
        case .builder: return 4
        case .fullstack: return 6
        }
    }

    var tagline: String {
        switch self {
        case .starter: return "Your first custom habit, plus one more"
        case .builder: return "Room to grow your full accountability system"
        case .fullstack: return "Your complete life accountability system"
        }
    }

    /// Shown until the App Store returns localized prices.
    func fallbackPrice(_ period: PlanPeriod) -> String {
        switch (self, period) {
        case (.starter, .monthly): return "$2.99"
        case (.builder, .monthly): return "$5.99"
        case (.fullstack, .monthly): return "$8.99"
        case (.starter, .lifetime): return "$29.99"
        case (.builder, .lifetime): return "$59.99"
        case (.fullstack, .lifetime): return "$89.99"
        }
    }

    /// The highest tier in `tiers`, or nil.
    static func highest<S: Sequence>(_ tiers: S) -> Tier? where S.Element == Tier {
        tiers.max { $0.frameworkLimit < $1.frameworkLimit }
    }
}

/// Monthly is an auto-renewable subscription; lifetime is a one-time, non-consumable purchase.
enum PlanPeriod: String, CaseIterable, Identifiable {
    case monthly
    case lifetime

    var id: String { rawValue }
    var title: String { self == .monthly ? "Monthly" : "Lifetime" }
}

/// App Store Connect product identifiers, e.g. "com.aistudio.drinkyourwater.hydra.builder.lifetime".
enum PlanProduct {
    static let prefix = "com.aistudio.drinkyourwater.hydra."

    static func id(_ tier: Tier, _ period: PlanPeriod) -> String {
        "\(prefix)\(tier.rawValue).\(period.rawValue)"
    }

    static var allIDs: [String] {
        Tier.allCases.flatMap { tier in PlanPeriod.allCases.map { id(tier, $0) } }
    }

    static func parse(_ productID: String) -> (tier: Tier, period: PlanPeriod)? {
        guard productID.hasPrefix(prefix) else { return nil }
        let parts = productID.dropFirst(prefix.count).split(separator: ".")
        guard parts.count == 2,
              let tier = Tier(rawValue: String(parts[0])),
              let period = PlanPeriod(rawValue: String(parts[1]))
        else { return nil }
        return (tier, period)
    }
}

/// What the user has unlocked, from the App Store's current entitlements.
struct Ownership: Equatable {
    /// Highest tier from an active subscription or a lifetime purchase.
    var tier: Tier?
    /// Highest tier bought for life.
    var lifetimeTier: Tier?
    /// Highest tier from an active monthly subscription.
    var subscriptionTier: Tier?

    static let none = Ownership()

    init(tier: Tier? = nil, lifetimeTier: Tier? = nil, subscriptionTier: Tier? = nil) {
        self.tier = tier
        self.lifetimeTier = lifetimeTier
        self.subscriptionTier = subscriptionTier
    }

    /// Builds ownership from the product IDs of the user's current (verified, unrevoked) entitlements.
    init<S: Sequence>(productIDs: S) where S.Element == String {
        let owned = productIDs.compactMap(PlanProduct.parse)
        lifetimeTier = Tier.highest(owned.filter { $0.period == .lifetime }.map(\.tier))
        subscriptionTier = Tier.highest(owned.filter { $0.period == .monthly }.map(\.tier))
        tier = Tier.highest([lifetimeTier, subscriptionTier].compactMap { $0 })
    }

    /// True when the user already has exactly this, so there's nothing to buy.
    func owns(_ tier: Tier, _ period: PlanPeriod) -> Bool {
        period == .lifetime ? lifetimeTier == tier : subscriptionTier == tier
    }

    /// Buying lifetime doesn't cancel a monthly subscription, so subscribers are reminded to.
    func shouldRemindToCancel(buying period: PlanPeriod) -> Bool {
        period == .lifetime && subscriptionTier != nil
    }
}

/// How many custom habit frameworks the user may have.
enum FrameworkAccess {
    /// Custom frameworks made in 1.0, when custom habits were free, stay free and don't count.
    static func countedFrameworks(_ frameworks: [Framework]) -> Int {
        frameworks.filter { !$0.isWater && !$0.isGrandfathered }.count
    }

    static func canCreate(tier: Tier?, frameworks: [Framework]) -> Bool {
        guard let tier else { return false }
        return countedFrameworks(frameworks) < tier.frameworkLimit
    }

    /// The smallest tier with room for one more framework.
    static func tierForOneMore(frameworks: [Framework]) -> Tier? {
        let wanted = countedFrameworks(frameworks) + 1
        return Tier.allCases.first { $0.frameworkLimit >= wanted }
    }
}
