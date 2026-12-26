package com.aistudio.drinkyourwater.hydra.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.aistudio.drinkyourwater.hydra.settings.HomeTourPreference
import com.aistudio.drinkyourwater.hydra.ui.components.ConfirmExit
import com.aistudio.drinkyourwater.hydra.ui.components.HomeTour
import com.aistudio.drinkyourwater.hydra.ui.theme.DrinkYourWaterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The two changes Android testers asked for: the first-run tour and the exit question. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h720dp-port-xxhdpi")
class TesterFeedbackTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    @Test fun `back asks before exiting`() {
        var exits = 0
        composeRule.setContent { DrinkYourWaterTheme { ConfirmExit(enabled = true) { exits++ } } }

        pressBack()
        composeRule.onNodeWithText("Exit Drink Your Water?").assertIsDisplayed()
        assertEquals(0, exits)

        composeRule.onNodeWithTag("cancel_exit_btn").performClick()
        composeRule.onNodeWithText("Exit Drink Your Water?").assertDoesNotExist()
        assertEquals(0, exits)

        pressBack()
        composeRule.onNodeWithTag("confirm_exit_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, exits)
    }

    @Test fun `the exit question stays off away from home`() {
        var exits = 0
        composeRule.setContent { DrinkYourWaterTheme { ConfirmExit(enabled = false) { exits++ } } }
        pressBack()
        composeRule.onNodeWithText("Exit Drink Your Water?").assertDoesNotExist()
        assertEquals(0, exits)
    }

    @Test fun `tour runs to the end`() {
        var finished by mutableStateOf(false)
        composeRule.setContent { DrinkYourWaterTheme { if (!finished) HomeTour { finished = true } } }

        composeRule.onNodeWithText("Try a check-in").assertIsDisplayed()
        repeat(3) { composeRule.onNodeWithTag("home_tour_next").performClick() }
        composeRule.onNodeWithText("Going away?").assertIsDisplayed()
        composeRule.onNodeWithTag("home_tour_skip").assertDoesNotExist()
        assertFalse(finished)

        composeRule.onNodeWithTag("home_tour_next").performClick()
        composeRule.waitForIdle()
        assertTrue(finished)
    }

    @Test fun `tour can be skipped from the first card`() {
        var finished by mutableStateOf(false)
        composeRule.setContent { DrinkYourWaterTheme { if (!finished) HomeTour { finished = true } } }
        composeRule.onNodeWithTag("home_tour_skip").performClick()
        composeRule.waitForIdle()
        assertTrue(finished)
    }

    @Test fun `tour is remembered as seen`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(HomeTourPreference.isSeen(context))
        HomeTourPreference.setSeen(context, true)
        assertTrue(HomeTourPreference.isSeen(context))
        HomeTourPreference.setSeen(context, false)
        assertFalse(HomeTourPreference.isSeen(context))
    }
}
