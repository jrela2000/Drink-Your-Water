import Foundation
import Observation
import StoreKit

/// Paid tiers through Apple's StoreKit 2. Apple handles payment, receipts and restore; there is
/// no third-party SDK and no server, so the app still collects no data.
@MainActor
@Observable
final class PurchaseManager {
    private(set) var products: [String: Product] = [:]
    private(set) var ownership: Ownership = .none
    private(set) var isLoading = false
    var message: String?

    /// Off in screenshots and previews: no App Store calls, fallback prices.
    /// False in screenshot mode and tests: no App Store calls.
    @ObservationIgnored let isLive: Bool
    @ObservationIgnored private var updates: Task<Void, Never>?

    init(live: Bool = true, ownership: Ownership = .none) {
        self.isLive = live
        self.ownership = ownership
        guard live else { return }
        // Renewals, refunds, Ask to Buy approvals and purchases made on another device.
        updates = Task { [weak self] in
            for await result in Transaction.updates {
                if case .verified(let transaction) = result { await transaction.finish() }
                await self?.refreshOwnership()
            }
        }
    }

    var tier: Tier? { ownership.tier }

    func product(_ tier: Tier, _ period: PlanPeriod) -> Product? {
        products[PlanProduct.id(tier, period)]
    }

    func price(_ tier: Tier, _ period: PlanPeriod) -> String {
        product(tier, period)?.displayPrice ?? tier.fallbackPrice(period)
    }

    /// Loads prices and what the user owns.
    func refresh() async {
        guard isLive else { return }
        isLoading = true
        defer { isLoading = false }
        do {
            let loaded = try await Product.products(for: PlanProduct.allIDs)
            products = Dictionary(uniqueKeysWithValues: loaded.map { ($0.id, $0) })
            message = nil
        } catch {
            message = "Couldn't reach the App Store. Check your connection."
        }
        await refreshOwnership()
    }

    func refreshOwnership() async {
        guard isLive else { return }
        var ids: [String] = []
        for await result in Transaction.currentEntitlements {
            if case .verified(let transaction) = result, transaction.revocationDate == nil {
                ids.append(transaction.productID)
            }
        }
        ownership = Ownership(productIDs: ids)
    }

    /// Handles the result of SwiftUI's `purchase` action. Returns true when a tier unlocked.
    func handle(_ result: Product.PurchaseResult) async -> Bool {
        switch result {
        case .success(.verified(let transaction)):
            await transaction.finish()
            await refreshOwnership()
            message = nil
            return true
        case .success(.unverified):
            message = "The App Store couldn't verify that purchase. Nothing was unlocked."
        case .pending:
            message = "Waiting for approval. Your plan unlocks as soon as it's approved."
        case .userCancelled:
            break
        @unknown default:
            break
        }
        return false
    }

    func failed(_ error: Error) {
        message = "The purchase didn't go through. \(error.localizedDescription)"
    }

    /// "Restore Purchases": asks the App Store to re-send this Apple Account's purchases.
    func restore() async {
        guard isLive else { return }
        do {
            try await StoreKit.AppStore.sync()
        } catch {
            message = "Couldn't restore purchases. \(error.localizedDescription)"
            return
        }
        await refreshOwnership()
        message = ownership.tier == nil ? "No purchases found for this Apple Account." : nil
    }
}
