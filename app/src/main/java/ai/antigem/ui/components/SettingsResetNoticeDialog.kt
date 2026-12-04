package ai.antigem.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import ai.antigem.theme.ClaudeTerracotta
import ai.antigem.i18n.L

/**
 * Shown once after the settings file was found damaged and rebuilt
 * ([ai.antigem.data.preferences.AuthPreferences.rebuildSettings]): what happened, what came back, what to check.
 */
@Composable
fun SettingsResetNoticeDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.components.settingsResetNotice.settingsWereReset) },
        text = { Text(L.components.settingsResetNotice.antigemsSettingsFileOnThisPhone) },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = ClaudeTerracotta)) {
                Text(L.common.ok, fontWeight = FontWeight.Bold)
            }
        }
    )
}
