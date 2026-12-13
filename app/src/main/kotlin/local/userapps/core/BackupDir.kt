package local.userapps.core

import android.content.Context
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object BackupDir {
    fun list(context: Context): List<String> =
        Prefs.names(context).filter { it.endsWith(".csv", ignoreCase = true) }.sortedDescending()

    fun read(context: Context, name: String): String = Prefs.read(context, name).decodeToString()

    fun save(context: Context, csv: String): String {
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val name = "user-apps-$stamp.csv"
        Prefs.write(context, name, csv.toByteArray())
        return name
    }
}
