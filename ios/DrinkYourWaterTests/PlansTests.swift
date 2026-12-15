import XCTest
@testable import DrinkYourWater

final class PlansTests: XCTestCase {
    private let prefix = "com.aistudio.drinkyourwater.hydra."

    func testProductIDsRoundTrip() {
        XCTAssertEqual(PlanProduct.id(.builder, .lifetime), prefix + "builder.lifetime")
        XCTAssertEqual(PlanProduct.allIDs.count, 6)
        for id in PlanProduct.allIDs {
            let parsed = PlanProduct.parse(id)
            XCTAssertNotNil(parsed, id)
            XCTAssertEqual(PlanProduct.id(parsed!.tier, parsed!.period), id)
        }
    }

    func testUnknownProductsAreIgnored() {
        XCTAssertNil(PlanProduct.parse(prefix + "builder.yearly"))
        XCTAssertNil(PlanProduct.parse(prefix + "pro.monthly"))
        XCTAssertNil(PlanProduct.parse("com.example.builder.monthly"))
    }

    func testPrices() {
        XCTAssertEqual(Tier.starter.fallbackPrice(.lifetime), "$29.99")
        XCTAssertEqual(Tier.builder.fallbackPrice(.lifetime), "$59.99")
        XCTAssertEqual(Tier.fullstack.fallbackPrice(.lifetime), "$89.99")
        XCTAssertEqual(Tier.builder.fallbackPrice(.monthly), "$5.99")
    }

    func testOwnershipTakesTheHighestTier() {
        let o = Ownership(productIDs: [prefix + "starter.lifetime", prefix + "builder.monthly"])
        XCTAssertEqual(o.tier, .builder)
        XCTAssertEqual(o.lifetimeTier, .starter)
        XCTAssertEqual(o.subscriptionTier, .builder)
        XCTAssertNil(Ownership(productIDs: []).tier)
    }

    func testMonthlySubscriberCanStillBuyLifetime() {
        let o = Ownership(productIDs: [prefix + "builder.monthly"])
        XCTAssertTrue(o.owns(.builder, .monthly))
        XCTAssertFalse(o.owns(.builder, .lifetime))
        XCTAssertTrue(o.shouldRemindToCancel(buying: .lifetime))
        XCTAssertFalse(o.shouldRemindToCancel(buying: .monthly))
    }

    func testLifetimeOwnerHasNothingToCancel() {
        let o = Ownership(productIDs: [prefix + "builder.lifetime"])
        XCTAssertTrue(o.owns(.builder, .lifetime))
        XCTAssertFalse(o.shouldRemindToCancel(buying: .lifetime))
    }

    // MARK: - Framework limits

    private func framework(grandfathered: Bool = false, water: Bool = false) -> Framework {
        Framework(name: "x", isWater: water, isGrandfathered: grandfathered)
    }

    func testNoPlanMeansNoNewCustomHabits() {
        XCTAssertFalse(FrameworkAccess.canCreate(tier: nil, frameworks: []))
    }

    func testLimitsCountOnlyPaidFrameworks() {
        let two = [framework(), framework()]
        XCTAssertFalse(FrameworkAccess.canCreate(tier: .starter, frameworks: two))
        XCTAssertTrue(FrameworkAccess.canCreate(tier: .builder, frameworks: two))

        // Water and frameworks kept from 1.0 don't use up the plan.
        let mixed = [framework(water: true), framework(grandfathered: true), framework(grandfathered: true), framework()]
        XCTAssertEqual(FrameworkAccess.countedFrameworks(mixed), 1)
        XCTAssertTrue(FrameworkAccess.canCreate(tier: .starter, frameworks: mixed))
        XCTAssertEqual(FrameworkAccess.tierForOneMore(frameworks: mixed), .starter)
        XCTAssertEqual(FrameworkAccess.tierForOneMore(frameworks: two), .builder)
    }

    // MARK: - Upgrading from 1.0

    func testCustomHabitsMadeInVersion1_0AreGrandfathered() throws {
        let json = """
        [
          {"id": "6F1C7B53-6A0E-4A43-9A84-2F3B7C1D9E01", "name": "Water", "overlayTheme": "midnight-water", "customMessage": "", "isWater": true},
          {"id": "0B6A8E2C-1D4F-4E7A-9C3B-5A2D8F6E4C10", "name": "Vitamins", "overlayTheme": "midnight-water", "customMessage": "", "isWater": false}
        ]
        """
        let frameworks = try JSONDecoder().decode([Framework].self, from: Data(json.utf8))
        XCTAssertFalse(frameworks[0].isGrandfathered)
        XCTAssertTrue(frameworks[1].isGrandfathered)
        XCTAssertEqual(FrameworkAccess.countedFrameworks(frameworks), 0)
    }

    func testNewFrameworksAreNotGrandfatheredAfterSaving() throws {
        let made = Framework(name: "Stretch")
        let reloaded = try JSONDecoder().decode(Framework.self, from: JSONEncoder().encode(made))
        XCTAssertFalse(reloaded.isGrandfathered)
        XCTAssertEqual(reloaded, made)
    }
}
