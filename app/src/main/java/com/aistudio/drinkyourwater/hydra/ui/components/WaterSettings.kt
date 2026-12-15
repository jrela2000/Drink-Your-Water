package com.aistudio.drinkyourwater.hydra.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.aistudio.drinkyourwater.hydra.data.model.UserProfile
import com.aistudio.drinkyourwater.hydra.health.WaterHealthConnect
import com.aistudio.drinkyourwater.hydra.water.VolumeUnit
import com.aistudio.drinkyourwater.hydra.water.glassMl
import com.aistudio.drinkyourwater.hydra.water.goalMl
import com.aistudio.drinkyourwater.hydra.water.unit

/**
 * Settings › Water: units, glass size, daily goal and Health Connect. Same options as the
 * iOS app's Water section.
 */
@Composable
fun WaterSettingsSection(
    profile: UserProfile,
    healthConnectAvailable: Boolean,
    onUnit: (VolumeUnit) -> Unit,
    onGlassSize: (Int) -> Unit,
    onDailyGoal: (Int) -> Unit,
    /** Called with the user's choice; reports back whether saving ended up on. */
    onSaveToHealth: (Boolean, (Boolean) -> Unit) -> Unit
) {
    val unit = profile.unit
    var picking by remember { mutableStateOf<String?>(null) }
    var healthDenied by remember { mutableStateOf(false) }

    val healthPermission = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        val ok = granted.contains(WaterHealthConnect.WRITE_HYDRATION)
        onSaveToHealth(ok) { on -> if (!on) healthDenied = true }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Water",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = 8.dp)
        )
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            ValueRow("Units", unit.title, "water_units") { picking = "unit" }
            HorizontalDivider()
            ValueRow("Glass Size", unit.format(profile.glassMl), "water_glass") { picking = "glass" }
            HorizontalDivider()
            ValueRow("Daily Goal", unit.format(profile.goalMl), "water_goal") { picking = "goal" }
            if (healthConnectAvailable) {
                HorizontalDivider()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("Save to Health Connect", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Switch(
                        checked = profile.saveToHealth,
                        onCheckedChange = { on ->
                            if (on) healthPermission.launch(WaterHealthConnect.PERMISSIONS)
                            else onSaveToHealth(false) {}
                        },
                        modifier = Modifier.testTag("water_health_connect")
                    )
                }
            }
        }
        Text(
            text = "Each water check-in records your glass size, or the amount you pick on the check-in screen. " +
                if (healthConnectAvailable) "With Health Connect on, each amount is also saved there as Hydration." else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    when (picking) {
        "unit" -> ChoiceDialog("Units", VolumeUnit.entries, unit, { it.title }, { onUnit(it); picking = null }) { picking = null }
        "glass" -> ChoiceDialog("Glass Size", withCurrent(unit.glassChoicesMl, profile.glassMl), profile.glassMl, unit::format,
            { onGlassSize(it); picking = null }) { picking = null }
        "goal" -> ChoiceDialog("Daily Goal", withCurrent(unit.goalChoicesMl, profile.goalMl), profile.goalMl, unit::format,
            { onDailyGoal(it); picking = null }) { picking = null }
    }

    if (healthDenied) {
        AlertDialog(
            onDismissRequest = { healthDenied = false },
            title = { Text("Health Connect is off") },
            text = { Text("To save water there, allow Drink Your Water to write Hydration in the Health Connect app's App permissions.") },
            confirmButton = { TextButton(onClick = { healthDenied = false }) { Text("OK") } }
        )
    }
}

/** The standard choices, plus the current value if it isn't one of them. */
private fun withCurrent(list: List<Int>, current: Int): List<Int> =
    if (current in list) list else (list + current).sorted()

@Composable
private fun ValueRow(title: String, value: String, tag: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(tag)
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                options.forEach { option ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = option == selected, role = Role.RadioButton) { onPick(option) }
                            .padding(vertical = 6.dp)
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(label(option))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
