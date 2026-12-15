# Android 1.1: water amounts, Health Connect and watch check-ins

Android catch-up with iOS 1.1. Same choices, defaults and rules as the iPhone app.

## What changes for users

- **How much water:** water check-ins ask "How much did you drink?" (4/8/12/16 oz or
  150/250/330/500 ml, plus the glass size). Habit check-ins don't. The confirm button shows the
  amount.
- **Daily goal:** Home shows today's total against a daily goal. Settings › Water sets units
  (default from the phone's region: US oz, elsewhere ml), glass size and goal. Progress history
  shows each amount.
- **Notification buttons:** reminders get **Drank 8 oz ✓** (water) or **Done ✓** (habits) and
  **Snooze 10 min** (until the two snoozes are used). With Strict Mode on, there's no confirm
  button; the full check-in screen stays the only way to confirm. A stale button can't confirm a
  later firing.
- **Wear OS:** phone notifications are bridged to a paired watch with their buttons, so people
  can check in from the wrist. No separate watch app.
- **Health Connect (opt-in):** Save to Health Connect writes each water amount as a Hydration
  record (write-only, `android.permission.health.WRITE_HYDRATION`). Each entry has a
  client record id per check-in, so it's never duplicated.

## Code

| Where | What |
|---|---|
| `water/VolumeUnit.kt` | Units, choices, formatting, profile defaults |
| `water/CheckIns.kt` | Confirming a check-in (screen and notification button share it) |
| `health/WaterHealthConnect.kt` | Health Connect writer |
| `reminders/NotificationActionReceiver.kt` | Drank/Done and Snooze buttons |
| `ui/components/WaterTotalBar.kt`, `WaterSettings.kt` | Home total, Settings › Water |
| `data/db/AppDatabase.kt` | Database version 3: `MIGRATION_2_3` adds nullable columns only |

The migration is additive (`completion_logs.amountMl`, `user_profiles.volumeUnit`,
`glassSizeMl`, `dailyGoalMl`, `saveToHealth`). `WaterAmountTest` migrates a real version-2
database. Commit the generated `app/schemas/.../3.json` from the first CI or local build.

## Before releasing to Play

1. **Play Console › App content › Health apps:** declare the Health Connect permission
   (Write Hydration), the feature it's for, and the privacy policy URL. Play rejects builds
   that request health permissions without this declaration.
2. **Data safety:** Hydration written to Health Connect stays on the device, so it isn't
   "collected" by the developer. Answer the health question accordingly and keep the existing
   RevenueCat answers.
3. Publish the updated privacy policy (it has a Health Connect section) before the release.
4. Test on a phone with Health Connect (built in on Android 14+, an app on Android 9–13).
   Health Connect needs Android 8+; on older phones the switch is hidden.
