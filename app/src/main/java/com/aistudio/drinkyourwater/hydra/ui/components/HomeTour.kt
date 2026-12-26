package com.aistudio.drinkyourwater.hydra.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.aistudio.drinkyourwater.hydra.ui.theme.FreshBlue

private data class TourStep(val icon: ImageVector, val title: String, val body: String)

private val tourSteps = listOf(
    TourStep(
        Icons.Default.LockClock,
        "Try a check-in",
        "Tap \"Test Lock Screen\" on any reminder to see what happens when it goes off. " +
            "Confirm it, or snooze for 10 minutes."
    ),
    TourStep(
        Icons.Default.Edit,
        "Set your own times",
        "Tap the pencil to change a reminder, use its switch to turn it off, or tap + to add a new one."
    ),
    TourStep(
        Icons.Default.EmojiEvents,
        "Watch your streak",
        "The Progress tab shows your streaks, a 7-day chart and every check-in you've confirmed."
    ),
    TourStep(
        Icons.Default.Settings,
        "Going away?",
        "Vacation Mode in Settings pauses reminders for 3 days. You can change the chime, " +
            "colors and messages there too."
    )
)

/**
 * First-run tour of the Home screen, shown once after onboarding. Skip, Back and tapping
 * outside all end it; [onFinish] should record that it's been seen.
 */
@Composable
fun HomeTour(onFinish: () -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = tourSteps[index]
    val isLast = index == tourSteps.lastIndex

    Dialog(onDismissRequest = onFinish) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().testTag("home_tour")
        ) {
            Column(
                // Scrolls so large font sizes can always reach the buttons.
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(FreshBlue.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(step.icon, contentDescription = null, tint = FreshBlue, modifier = Modifier.size(32.dp))
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = step.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = step.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    text = "${index + 1} of ${tourSteps.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isLast) {
                        TextButton(onClick = onFinish, modifier = Modifier.testTag("home_tour_skip")) {
                            Text("Skip")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    RippleButton(
                        onClick = { if (isLast) onFinish() else index++ },
                        testTag = "home_tour_next"
                    ) {
                        Text(if (isLast) "Got It" else "Next", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
