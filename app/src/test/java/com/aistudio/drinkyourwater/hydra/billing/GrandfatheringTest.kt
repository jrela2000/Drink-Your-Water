package com.aistudio.drinkyourwater.hydra.billing

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.aistudio.drinkyourwater.hydra.data.model.Framework
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GrandfatheringTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun `custom habits on the phone when plans arrive are recorded once`() {
        val before = listOf(Framework(id = 1, name = "Water", isWater = true), Framework(id = 2, name = "Vitamins"))
        assertEquals(setOf(2L), Grandfathering.recordOnce(context, before))
        // Habits made later are not added.
        assertEquals(setOf(2L), Grandfathering.recordOnce(context, before + Framework(id = 3, name = "Stretch")))
        assertEquals(setOf(2L), Grandfathering.ids(context))
    }

    @Test fun `delete all data ends grandfathering`() {
        Grandfathering.recordOnce(context, listOf(Framework(id = 2, name = "Vitamins")))
        Grandfathering.clear(context)
        assertEquals(emptySet<Long>(), Grandfathering.ids(context))
        assertEquals(emptySet<Long>(), Grandfathering.recordOnce(context, listOf(Framework(id = 2, name = "Vitamins"))))
    }
}
