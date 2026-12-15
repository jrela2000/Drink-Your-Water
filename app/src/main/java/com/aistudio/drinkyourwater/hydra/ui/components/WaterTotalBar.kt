package com.aistudio.drinkyourwater.hydra.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aistudio.drinkyourwater.hydra.ui.theme.ConfirmGreen
import com.aistudio.drinkyourwater.hydra.ui.theme.FreshBlue
import com.aistudio.drinkyourwater.hydra.water.VolumeUnit

/** "24 oz of 64 oz today" with a bar toward the daily goal. Matches the iOS WaterTotalBar. */
@Composable
fun WaterTotalBar(totalMl: Int, goalMl: Int, unit: VolumeUnit, modifier: Modifier = Modifier) {
    val reached = goalMl > 0 && totalMl >= goalMl
    val fraction = if (goalMl > 0) (totalMl.toFloat() / goalMl).coerceIn(0f, 1f) else 0f
    val summary = "${unit.format(totalMl)} of ${unit.format(goalMl)}"
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("water_total")
            .clearAndSetSemantics {
                contentDescription = "$summary water today" + if (reached) ", goal reached" else ""
            },
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
                Icon(Icons.Default.WaterDrop, contentDescription = null, tint = FreshBlue, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(summary, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.width(6.dp))
                Text("today", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                if (reached) {
                    Text("Goal reached ✓", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = ConfirmGreen)
                }
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { fraction },
                color = if (reached) ConfirmGreen else FreshBlue,
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
            )
        }
    }
}
