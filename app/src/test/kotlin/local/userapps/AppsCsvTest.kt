package local.userapps

import local.userapps.catalog.AppsCsv
import local.userapps.catalog.BackupCsv
import local.userapps.catalog.backupScript
import local.userapps.core.BACKUP_PORT
import local.userapps.server.DayAuth
import local.userapps.server.httpDateSelfCheck
import org.junit.Test

class AppsCsvTest {
    @Test fun selfCheck() {
        AppsCsv.selfCheck()
        DayAuth.selfCheck()
        httpDateSelfCheck()
        BackupCsv.selfCheck()
    }

    @Test fun backupScriptUsesExports() {
        val text = backupScript("10.0.0.5", listOf("192.168.1.2"), "co'ok", "ab12cd34")
        check(text.contains("# https://10.0.0.5:$BACKUP_PORT/?pin=ab12cd34\n"))
        check(text.contains("export IP='10.0.0.5'\n"))
        check(text.contains("# export IP='192.168.1.2'\n"))
        check(text.contains("export COOKIE='co'\\''ok'\n"))
        check(!text.contains("PIN"))
        check(!text.contains("pinnedpubkey"))
        check(text.contains("curl -k \\\n"))
        check(text.contains("Cookie: auth=\$COOKIE"))
        check(text.contains("wget --mirror --no-parent --no-check-certificate"))
        check(text.contains("\"https://\$IP:$BACKUP_PORT/apks/\""))
        check(text.contains("rclone copy :http: apks"))
        check(!text.contains("--size-only"))
        check(text.contains("--http-headers \"Cookie,auth=\$COOKIE\""))
        check(text.contains("--multi-thread-streams 0"))
        check(text.contains("find . -name '*.sha256' -not -execdir sha256sum --status -c {} \\; -print"))
    }
}
