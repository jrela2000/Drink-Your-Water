package com.aistudio.drinkyourwater.hydra.billing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionTest {

    @Test fun `package ids map to a tier and period`() {
        assertEquals(SubscriptionTier.BUILDER to BillingPeriod.LIFETIME, Plan.parse("builder_lifetime"))
        assertEquals(SubscriptionTier.FULL_STACK to BillingPeriod.MONTHLY, Plan.parse("fullstack_monthly"))
        assertEquals(SubscriptionTier.STARTER to BillingPeriod.LIFETIME, Plan.parse("Starter_Lifetime"))
    }

    @Test fun `old yearly packages are no longer offered`() {
        assertNull(Plan.parse("builder_yearly"))
        assertNull(Plan.parse("starter_annual"))
    }

    @Test fun `lifetime prices`() {
        assertEquals("$29.99", SubscriptionTier.STARTER.fallbackPrice(BillingPeriod.LIFETIME))
        assertEquals("$59.99", SubscriptionTier.BUILDER.fallbackPrice(BillingPeriod.LIFETIME))
        assertEquals("$89.99", SubscriptionTier.FULL_STACK.fallbackPrice(BillingPeriod.LIFETIME))
        assertEquals("$5.99", SubscriptionTier.BUILDER.fallbackPrice(BillingPeriod.MONTHLY))
    }

    @Test fun `a monthly subscriber can still buy the same tier for life`() {
        val monthlyBuilder = BillingState(isAvailable = true, tier = SubscriptionTier.BUILDER)
        assertTrue(PlanChoice.isOwned(monthlyBuilder, SubscriptionTier.BUILDER, BillingPeriod.MONTHLY))
        assertFalse(PlanChoice.isOwned(monthlyBuilder, SubscriptionTier.BUILDER, BillingPeriod.LIFETIME))
        assertTrue(PlanChoice.shouldRemindToCancel(monthlyBuilder, BillingPeriod.LIFETIME))
        assertFalse(PlanChoice.shouldRemindToCancel(monthlyBuilder, BillingPeriod.MONTHLY))
    }

    @Test fun `a lifetime owner has nothing to buy or cancel for that tier`() {
        val lifetimeBuilder = BillingState(
            isAvailable = true, tier = SubscriptionTier.BUILDER, lifetimeTier = SubscriptionTier.BUILDER
        )
        assertTrue(PlanChoice.isOwned(lifetimeBuilder, SubscriptionTier.BUILDER, BillingPeriod.LIFETIME))
        assertFalse(PlanChoice.isOwned(lifetimeBuilder, SubscriptionTier.FULL_STACK, BillingPeriod.LIFETIME))
        assertFalse(PlanChoice.shouldRemindToCancel(lifetimeBuilder, BillingPeriod.LIFETIME))
        assertFalse(PlanChoice.shouldRemindToCancel(BillingState(isAvailable = true), BillingPeriod.LIFETIME))
    }

    @Test fun `unknown or incomplete package ids are ignored`() {
        assertNull(Plan.parse("\$rc_lifetime"))
        assertNull(Plan.parse("builder"))
        assertNull(Plan.parse("pro_monthly"))
    }

    @Test fun `highest active entitlement wins`() {
        assertEquals(SubscriptionTier.FULL_STACK, SubscriptionTier.highestOf(setOf("starter", "fullstack")))
        assertEquals(SubscriptionTier.BUILDER, SubscriptionTier.highestOf(setOf("builder", "starter")))
        assertNull(SubscriptionTier.highestOf(emptySet()))
        assertNull(SubscriptionTier.highestOf(setOf("something_else")))
    }

    @Test fun `no subscription means no custom habits`() {
        assertFalse(FrameworkAccess.canCreate(null, 0))
    }

    @Test fun `each tier allows custom habits up to its limit`() {
        assertTrue(FrameworkAccess.canCreate(SubscriptionTier.STARTER, 1))
        assertFalse(FrameworkAccess.canCreate(SubscriptionTier.STARTER, 2))
        assertTrue(FrameworkAccess.canCreate(SubscriptionTier.BUILDER, 3))
        assertFalse(FrameworkAccess.canCreate(SubscriptionTier.BUILDER, 4))
        assertTrue(FrameworkAccess.canCreate(SubscriptionTier.FULL_STACK, 5))
        assertFalse(FrameworkAccess.canCreate(SubscriptionTier.FULL_STACK, 6))
    }

    @Test fun `smallest tier that fits`() {
        assertEquals(SubscriptionTier.STARTER, FrameworkAccess.tierFor(1))
        assertEquals(SubscriptionTier.BUILDER, FrameworkAccess.tierFor(3))
        assertEquals(SubscriptionTier.FULL_STACK, FrameworkAccess.tierFor(6))
        assertNull(FrameworkAccess.tierFor(7))
    }

    @Test fun `grandfathered and water frameworks don't count toward a plan`() {
        fun fw(id: Long, water: Boolean = false, status: String = "active") =
            com.aistudio.drinkyourwater.hydra.data.model.Framework(id = id, name = "f$id", isWater = water, status = status)
        val frameworks = listOf(fw(1, water = true), fw(2), fw(3), fw(4), fw(5, status = "draft"))
        assertEquals(3, FrameworkAccess.counted(frameworks, grandfathered = emptySet()))
        assertEquals(1, FrameworkAccess.counted(frameworks, grandfathered = setOf(2L, 3L)))
        assertTrue(FrameworkAccess.canCreate(SubscriptionTier.STARTER, FrameworkAccess.counted(frameworks, setOf(2L, 3L))))
    }
}
