package com.aistudio.drinkyourwater.hydra.billing

/**
 * The paid tiers. [id] doubles as the RevenueCat entitlement identifier and as the tier part of
 * its package identifiers (e.g. "builder_monthly", "builder_lifetime"). Each tier is sold as a
 * monthly subscription or a one-time lifetime purchase; both unlock the same entitlement.
 */
enum class SubscriptionTier(
    val id: String,
    val displayName: String,
    /** Custom habit frameworks (beyond water) the tier can have active at once. */
    val frameworkLimit: Int,
    val tagline: String,
    val monthlyFallback: String,
    val lifetimeFallback: String
) {
    STARTER("starter", "Starter", 2, "Your first custom habit, plus one more", "$2.99", "$29.99"),
    BUILDER("builder", "Builder", 4, "Room to grow your full accountability system", "$5.99", "$59.99"),
    FULL_STACK("fullstack", "Full Stack", 6, "Your complete life accountability system", "$8.99", "$89.99");

    fun fallbackPrice(period: BillingPeriod): String =
        if (period == BillingPeriod.LIFETIME) lifetimeFallback else monthlyFallback

    companion object {
        fun fromId(id: String): SubscriptionTier? = entries.firstOrNull { it.id == id }

        /** The highest tier among the active entitlement ids, or null when none is active. */
        fun highestOf(activeEntitlementIds: Set<String>): SubscriptionTier? =
            entries.filter { it.id in activeEntitlementIds }.maxByOrNull { it.frameworkLimit }
    }
}

/** MONTHLY is an auto-renewing subscription; LIFETIME is a one-time, non-consumable purchase. */
enum class BillingPeriod { MONTHLY, LIFETIME }

/** One purchasable option: a tier at a billing period, priced by the store. */
data class Plan(
    val tier: SubscriptionTier,
    val period: BillingPeriod,
    /** Localized price from the store, e.g. "$47.99". Falls back to the tier's list price. */
    val price: String,
    /** RevenueCat package identifier used to start the purchase. */
    val packageId: String
) {
    companion object {
        /**
         * Maps a RevenueCat package identifier such as "builder_lifetime" or "fullstack_monthly"
         * to its tier and period, or null when it isn't one of ours. Old yearly packages are
         * ignored, so a yearly plan left in the offering never shows on the paywall.
         */
        fun parse(packageId: String): Pair<SubscriptionTier, BillingPeriod>? {
            val id = packageId.lowercase()
            val tier = SubscriptionTier.entries.firstOrNull { it.id in id } ?: return null
            val period = when {
                "lifetime" in id -> BillingPeriod.LIFETIME
                "monthly" in id -> BillingPeriod.MONTHLY
                else -> return null
            }
            return tier to period
        }
    }
}

/** What the rest of the app knows about the user's subscription. */
data class BillingState(
    /** False when no store key is configured: the app then keeps custom habits "coming soon". */
    val isAvailable: Boolean = false,
    val isLoading: Boolean = false,
    /** Highest active tier, from a subscription or a lifetime purchase. */
    val tier: SubscriptionTier? = null,
    /** Highest tier unlocked by a lifetime purchase (never expires), if any. */
    val lifetimeTier: SubscriptionTier? = null,
    val plans: List<Plan> = emptyList(),
    val message: String? = null
)

sealed interface PurchaseResult {
    data class Success(val tier: SubscriptionTier?) : PurchaseResult
    data object Cancelled : PurchaseResult
    data class Failed(val reason: String) : PurchaseResult
}

/** What the paywall's buy button should do for a tier at a period. */
object PlanChoice {
    /** True when the user already has exactly this, so there's nothing to buy. */
    fun isOwned(state: BillingState, tier: SubscriptionTier, period: BillingPeriod): Boolean =
        when (period) {
            BillingPeriod.LIFETIME -> state.lifetimeTier == tier
            BillingPeriod.MONTHLY -> state.tier == tier
        }

    /**
     * Buying lifetime doesn't cancel a monthly subscription (Google Play can't do that for us),
     * so the paywall reminds subscribers to cancel it themselves.
     */
    fun shouldRemindToCancel(state: BillingState, period: BillingPeriod): Boolean =
        period == BillingPeriod.LIFETIME && state.tier != null && state.lifetimeTier != state.tier
}

/** Rules for how many custom habit frameworks a subscription allows. */
object FrameworkAccess {
    /** Active custom frameworks that count toward a plan: not water, not grandfathered. */
    fun counted(frameworks: List<com.aistudio.drinkyourwater.hydra.data.model.Framework>, grandfathered: Set<Long>): Int =
        frameworks.count { !it.isWater && it.status == "active" && it.id !in grandfathered }

    fun canCreate(tier: SubscriptionTier?, activeCustomFrameworks: Int): Boolean =
        tier != null && activeCustomFrameworks < tier.frameworkLimit

    /** The smallest tier that would let the user have [wanted] custom frameworks. */
    fun tierFor(wanted: Int): SubscriptionTier? =
        SubscriptionTier.entries.firstOrNull { it.frameworkLimit >= wanted }
}

/** Terms and privacy pages linked from the paywall (also listed in the store). */
object LegalLinks {
    const val TERMS = "https://jarrodqsimpson.com/drink-your-water/terms"
    const val PRIVACY = "https://jarrodqsimpson.com/drink-your-water/privacy"
}
