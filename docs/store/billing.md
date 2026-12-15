# Paid tiers (RevenueCat + Google Play Billing)

Water reminders are free. Custom habit frameworks (medications, movement, study, prayer, ...)
need a paid tier, bought either as a **monthly subscription** or a **one-time lifetime
purchase** (no yearly plan; it was replaced by lifetime on 2026-12-15). The code is in `app/.../hydra/billing` and `ui/screens/PaywallScreen.kt`.

## How it fits together

```
App  --(RevenueCat SDK)-->  RevenueCat  <--(receipts, webhooks)-->  Google Play Billing
```

- You create the products in Play Console (the store owns the money): a **subscription** for
  each monthly plan and a **one-time product** (non-consumable in RevenueCat) for each lifetime.
- RevenueCat connects to Play with a service account, checks purchases, and tells the app which
  **entitlements** are active. The app never validates receipts itself.
- The app asks "which entitlement is active?" and unlocks that tier. Tier limits:
  Starter 2, Builder 4, Full Stack 6 custom habits.

## Names the code expects

| Thing | Value |
|---|---|
| Entitlement ids | `starter`, `builder`, `fullstack` |
| Offering | the **current** offering |
| Package identifiers | `<tier>_monthly`, `<tier>_lifetime` (e.g. `builder_lifetime`) |
| Prices (monthly / lifetime) | Starter $2.99 / $29.99, Builder $5.99 / $59.99, Full Stack $8.99 / $89.99 |

Lifetime costs about ten months of monthly. Both products for a tier unlock the **same
entitlement**; RevenueCat keeps a lifetime entitlement active forever (no expiration date), which
is how the app tells a lifetime owner from a subscriber. Packages with any other period (for
example an old `_yearly`) are ignored by the app.

## Turning billing on

1. Play Console: set up the merchant account, then create three subscriptions
   (`starter`, `builder`, `fullstack`), each with a monthly base plan, and three one-time
   products (`starter_lifetime`, `builder_lifetime`, `fullstack_lifetime`).
2. RevenueCat: add the Android app (package `com.aistudio.drinkyourwater.hydra`), connect Play,
   import the products, create the three entitlements, attach products, and build the offering
   with the six packages above (lifetime packages use a custom identifier such as
   `builder_lifetime`, not RevenueCat's built-in `$rc_lifetime`, so the app knows the tier).
3. Copy the app's **public SDK key** (`goog_...`) into the GitHub secret
   `REVENUECAT_ANDROID_KEY`, or pass `-PrevenuecatAndroidKey=...` locally.
4. With a blank key the app behaves as before: the builder is locked and shows "coming soon".

Before shipping a build with billing on: update the Play **Data safety** form (RevenueCat
receives purchase history and an anonymous app user id), the privacy policy and terms, and add
a Play license tester to try a purchase.

A subscriber who buys lifetime keeps paying for the monthly plan until they cancel it; Google
Play doesn't cancel it automatically. The paywall tells them to cancel after buying.
