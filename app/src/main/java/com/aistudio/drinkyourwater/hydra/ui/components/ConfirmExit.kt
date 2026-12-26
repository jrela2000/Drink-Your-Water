package com.aistudio.drinkyourwater.hydra.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Asks before Back closes the app, so an accidental press doesn't. Back while the question is
 * showing just closes the question. Turn it off ([enabled]) on every screen but Home, where
 * Back has somewhere to go.
 */
@Composable
fun ConfirmExit(enabled: Boolean, onExit: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = enabled) { asking = true }

    if (asking && enabled) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Exit Drink Your Water?") },
            text = { Text("Your reminders will still go off while the app is closed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        asking = false
                        onExit()
                    },
                    modifier = Modifier.testTag("confirm_exit_btn")
                ) { Text("Exit") }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }, modifier = Modifier.testTag("cancel_exit_btn")) {
                    Text("Stay")
                }
            }
        )
    }
}
