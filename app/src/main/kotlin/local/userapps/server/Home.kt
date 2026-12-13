package local.userapps.server

import android.content.Context
import local.userapps.catalog.backupScript
import local.userapps.core.Prefs

data class HomeText(val status: String, val script: String, val running: Boolean, val pin: String)

fun homeText(context: Context): HomeText {
    val session = Identity.peek()
    val status = when {
        ServerState.error.isNotEmpty() && !ServerState.running -> "error: ${ServerState.error}"
        ServerState.running -> "running"
        session == null -> "creating certificate"
        else -> "stopped"
    }
    val script = if (session == null) {
        ""
    } else {
        val ips = lanAddresses()
        backupScript(
            ips.first(),
            ips.drop(1),
            DayAuth.cookie(session.salt, DayAuth.today()),
            DayAuth.pin(),
            Prefs.port(context),
        )
    }
    return HomeText(status, script, ServerState.running, DayAuth.pin())
}
