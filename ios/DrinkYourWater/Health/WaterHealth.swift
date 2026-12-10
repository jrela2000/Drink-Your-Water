import Foundation
import HealthKit

/// Writes confirmed water to Apple Health. A protocol so tests and screenshots can use a fake.
protocol WaterHealthWriting: AnyObject {
    var isAvailable: Bool { get }
    /// Shows Apple's Health permission sheet (once). True when the app may write water.
    func requestAccess() async -> Bool
    func saveWater(ml: Int, at date: Date, syncID: UUID) async
}

/// Write-only: the app never reads anything from Health, and nothing leaves the device.
final class WaterHealth: WaterHealthWriting, @unchecked Sendable {
    static let shared = WaterHealth()

    private let store = HKHealthStore()
    private let water = HKQuantityType(.dietaryWater)

    var isAvailable: Bool { HKHealthStore.isHealthDataAvailable() }

    func requestAccess() async -> Bool {
        guard isAvailable else { return false }
        do {
            try await store.requestAuthorization(toShare: [water], read: [])
        } catch {
            return false
        }
        return store.authorizationStatus(for: water) == .sharingAuthorized
    }

    func saveWater(ml: Int, at date: Date, syncID: UUID) async {
        guard isAvailable, ml > 0, store.authorizationStatus(for: water) == .sharingAuthorized else { return }
        let sample = HKQuantitySample(
            type: water,
            quantity: HKQuantity(unit: .literUnit(with: .milli), doubleValue: Double(ml)),
            start: date,
            end: date,
            // Same ID twice replaces rather than duplicates the Health entry.
            metadata: [HKMetadataKeySyncIdentifier: syncID.uuidString, HKMetadataKeySyncVersion: 1]
        )
        try? await store.save(sample)
    }
}
