package local.userapps.ui

import android.app.Activity
import android.widget.TextView

class SettingsViews(val port: TextView, val folder: TextView)

fun Activity.settingsScreen(
    port: String,
    folder: String,
    onPort: () -> Unit,
    onFolder: () -> Unit,
    onResetSalt: () -> Unit,
    onResetKey: () -> Unit,
): SettingsViews {
    val portSummary = settingsRow("Server port", port, onPort)
    val folderSummary = settingsRow("Backup folder", folder, onFolder)
    val salt = settingsRow("Reset salt", "New day-cookie. Old links stop working.", onResetSalt)
    val key = settingsRow("Reset TLS", "New certificate. Clients must trust it again.", onResetKey)
    setContentView(screen(gapDp = 0) {
        addView(heading("Backup folder"))
        addView(rowOf(folderSummary))
        addView(heading("Server"))
        addView(rowOf(portSummary))
        addView(rowOf(salt))
        addView(rowOf(key))
    })
    return SettingsViews(portSummary, folderSummary)
}
