package local.userapps.catalog

import local.userapps.core.BACKUP_PORT

fun backupScript(ip: String, otherIps: List<String>, cookie: String, loginPin: String, port: Int = BACKUP_PORT): String = buildString {
    append("# https://").append(ip).append(':').append(port).append("/?pin=").append(loginPin).append('\n')
    append("export IP=").append(shellQuote(ip)).append('\n')
    for (other in otherIps) {
        append("# export IP=").append(shellQuote(other)).append('\n')
    }
    append("export COOKIE=").append(shellQuote(cookie)).append('\n')
    append('\n')
    append("curl -k \\\n")
    append("  -H \"Cookie: auth=\$COOKIE\" \\\n")
    append("  -o user-apps.csv \\\n")
    append("  \"https://\$IP:$port${AppsCsv.PATH}\"\n")
    append('\n')
    append("wget --mirror --no-parent --no-check-certificate \\\n")
    append("  --header \"Cookie: auth=\$COOKIE\" \\\n")
    append("  \"https://\$IP:$port/apks/\"\n")
    append('\n')
    append("rclone copy :http: apks \\\n")
    append("  --http-url \"https://\$IP:$port/apks/\" \\\n")
    append("  --no-check-certificate \\\n")
    append("  --http-headers \"Cookie,auth=\$COOKIE\" \\\n")
    append("  --multi-thread-streams 0\n")
    append('\n')
    append("find . -name '*.sha256' -not -execdir sha256sum --status -c {} \\; -print\n")
}

private fun shellQuote(value: String) = "'" + value.replace("'", "'\\''") + "'"
