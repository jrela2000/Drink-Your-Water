import XCTest
@testable import DrinkYourWater

private final class FakeHealth: WaterHealthWriting {
    var isAvailable = true
    var grant = true
    var saved: [(ml: Int, date: Date, id: UUID)] = []

    func requestAccess() async -> Bool { grant }
    func saveWater(ml: Int, at date: Date, syncID: UUID) async { saved.append((ml, date, syncID)) }
}

@MainActor
final class WaterAmountTests: XCTestCase {
    private func makeStore(health: WaterHealthWriting? = nil, unit: VolumeUnit = .ounces) -> AppStore {
        var data = SeedData.initial()
        data.profile.onboardingComplete = true
        data.profile.volumeUnit = unit
        data.profile.glassSizeML = unit.defaultGlassML
        data.profile.dailyGoalML = unit.defaultGoalML
        return AppStore(file: nil, scheduler: nil, health: health, initialData: data)
    }

    private func water(_ store: AppStore) -> Reminder { store.reminders.first { store.data.isWater($0) }! }

    // MARK: - Upgrading from 1.0

    /// A data file written by version 1.0: no water settings in the profile, no amounts in logs.
    func testDataSavedByVersion1_0StillLoads() throws {
        let json = """
        {
          "schemaVersion": 1,
          "profile": {
            "onboardingComplete": true,
            "motivationalStyle": "affirmations",
            "overlayTheme": "ice-teal",
            "notificationSound": "tone2"
          },
          "reminders": [],
          "frameworks": [],
          "logs": [{
            "id": "6F1C7B53-6A0E-4A43-9A84-2F3B7C1D9E01",
            "reminderID": "0B6A8E2C-1D4F-4E7A-9C3B-5A2D8F6E4C10",
            "reminderText": "Morning Hydration (First Glass)",
            "scheduledFor": "2026-11-25T08:00:00Z",
            "completedAt": "2026-11-25T08:03:00Z",
            "snoozeCount": 0
          }]
        }
        """
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent(UUID().uuidString)
            .appendingPathComponent("data.json")
        try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
        try Data(json.utf8).write(to: url)

        let loaded = try XCTUnwrap(DataFile(url: url).load(), "1.0 data must not fail to load (that would reset the app)")
        XCTAssertTrue(loaded.profile.onboardingComplete)
        XCTAssertEqual(loaded.profile.motivationalStyle, .affirmations)
        XCTAssertEqual(loaded.profile.notificationSound, .tone2)
        XCTAssertEqual(loaded.profile.glassSizeML, loaded.profile.volumeUnit.defaultGlassML)
        XCTAssertEqual(loaded.profile.dailyGoalML, loaded.profile.volumeUnit.defaultGoalML)
        XCTAssertFalse(loaded.profile.saveToHealth)
        XCTAssertEqual(loaded.logs.count, 1)
        XCTAssertNil(loaded.logs[0].amountML)
    }

    func testProfileRoundTripsWithWaterSettings() throws {
        var data = SeedData.initial()
        data.profile.volumeUnit = .milliliters
        data.profile.glassSizeML = 330
        data.profile.dailyGoalML = 2500
        data.profile.saveToHealth = true
        let url = FileManager.default.temporaryDirectory
            .appendingPathComponent(UUID().uuidString)
            .appendingPathComponent("data.json")
        let file = DataFile(url: url)
        try file.save(data)
        XCTAssertEqual(file.load(), data)
    }

    // MARK: - Confirming

    func testWaterCheckInRecordsGlassSizeByDefault() {
        let store = makeStore()
        store.confirm(CheckIn(reminderID: water(store).id, firing: Date(timeIntervalSince1970: 1_000)))
        XCTAssertEqual(store.data.logs.last?.amountML, VolumeUnit.ml(fromOunces: 8))
    }

    func testWaterCheckInRecordsPickedAmount() {
        let store = makeStore()
        store.confirm(CheckIn(reminderID: water(store).id, firing: Date(timeIntervalSince1970: 1_000)), amountML: 473)
        XCTAssertEqual(store.data.logs.last?.amountML, 473)
    }

    func testHabitCheckInRecordsNoAmount() {
        let store = makeStore()
        store.createFramework(name: "Vitamins", theme: .coolMint, customMessage: "",
                              items: [(ClockTime(hour: 9, minute: 0), "Morning vitamins")])
        let vitamins = store.reminders.first { $0.text == "Morning vitamins" }!
        XCTAssertFalse(store.data.isWater(vitamins))
        store.confirm(CheckIn(reminderID: vitamins.id, firing: Date(timeIntervalSince1970: 1_000)), amountML: 250)
        XCTAssertNil(store.data.logs.last?.amountML)
    }

    func testWaterRemindersShowADropAndHabitRemindersABell() {
        let store = makeStore()
        store.createFramework(name: "Meds", theme: .deepOcean, customMessage: "",
                              items: [(ClockTime(hour: 8, minute: 0), "Morning meds")])
        let meds = store.reminders.first { $0.text == "Morning meds" }!
        XCTAssertEqual(store.data.iconName(for: water(store)), "drop.fill")
        XCTAssertEqual(store.data.iconName(for: meds), "bell.fill")
    }

    func testSameFiringIsOnlyLoggedOnce() {
        let store = makeStore()
        let checkIn = CheckIn(reminderID: water(store).id, firing: Date(timeIntervalSince1970: 1_000))
        store.confirm(checkIn)
        store.confirm(checkIn) // e.g. a stale notification button tapped on the watch
        XCTAssertEqual(store.data.logs.count, 1)
    }

    func testTodaysWaterTotal() {
        let store = makeStore(unit: .milliliters)
        let calendar = Calendar.current
        let now = Date()
        let yesterday = calendar.date(byAdding: .day, value: -1, to: now)!
        let id = water(store).id
        store.confirm(CheckIn(reminderID: id, firing: now.addingTimeInterval(-60)), amountML: 250, now: now)
        store.confirm(CheckIn(reminderID: id, firing: now.addingTimeInterval(-30)), amountML: 500, now: now)
        store.confirm(CheckIn(reminderID: id, firing: yesterday), amountML: 330, now: yesterday)
        XCTAssertEqual(HabitStats.waterML(onDayOf: now, logs: store.data.logs, calendar: calendar), 750)
    }

    // MARK: - Apple Health

    func testHealthGetsWaterOnlyWhenTurnedOn() async {
        let health = FakeHealth()
        let store = makeStore(health: health)
        let id = water(store).id

        store.confirm(CheckIn(reminderID: id, firing: Date(timeIntervalSince1970: 1_000)))
        await Task.yield()
        XCTAssertTrue(health.saved.isEmpty)

        let on = await store.setSaveToHealth(true)
        XCTAssertTrue(on)
        store.confirm(CheckIn(reminderID: id, firing: Date(timeIntervalSince1970: 2_000)), amountML: 355)
        for _ in 0..<5 { await Task.yield() }
        XCTAssertEqual(health.saved.map(\.ml), [355])
        XCTAssertEqual(health.saved.first?.id, store.data.logs.last?.id)
    }

    func testHealthStaysOffWhenPermissionIsDenied() async {
        let health = FakeHealth()
        health.grant = false
        let store = makeStore(health: health)
        let on = await store.setSaveToHealth(true)
        XCTAssertFalse(on)
        XCTAssertFalse(store.profile.saveToHealth)
    }

    // MARK: - Units

    func testFormatting() {
        XCTAssertEqual(VolumeUnit.ounces.format(VolumeUnit.ml(fromOunces: 8)), "8 oz")
        XCTAssertEqual(VolumeUnit.ounces.format(VolumeUnit.ml(fromOunces: 8) * 6), "48 oz")
        XCTAssertEqual(VolumeUnit.milliliters.format(250), "250 ml")
        XCTAssertEqual(VolumeUnit.milliliters.format(2000), "2 L")
        XCTAssertEqual(VolumeUnit.milliliters.format(1500), "1.5 L")
    }

    func testSwitchingUnitsSnapsToTidyValues() {
        let store = makeStore(unit: .ounces)
        store.setVolumeUnit(.milliliters)
        XCTAssertEqual(store.profile.glassSizeML, 250)
        XCTAssertEqual(store.profile.dailyGoalML, 2000)
        store.setVolumeUnit(.ounces)
        XCTAssertEqual(store.profile.volumeUnit.format(store.profile.glassSizeML), "8 oz")
        XCTAssertEqual(store.profile.volumeUnit.format(store.profile.dailyGoalML), "64 oz")
    }
}
