package local.userapps.catalog

import local.userapps.meta.MetaStore

data class BackupApp(
    val name: String,
    val pkg: String,
    val source: String,
    val version: String = "",
    val versionCode: String = "",
)

enum class ListedApp { Absent, Current, Newer }

data class ShownApp(val app: BackupApp, val mark: ListedApp, val icon: ByteArray?)

data class StoreLink(val uri: String, val store: String)

object BackupCsv {
    fun parse(text: String): List<BackupApp> {
        val lines = text.removePrefix("\uFEFF").split(Regex("\r\n|\n|\r")).filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        val header = cells(lines[0])
        val name = header.indexOf("name")
        val pkg = header.indexOf("package")
        val source = header.indexOf("source")
        if (pkg < 0) return emptyList()
        return lines.drop(1).mapNotNull { line ->
            val row = cells(line)
            val id = row.getOrNull(pkg).orEmpty()
            if (id.isEmpty()) null else BackupApp(
                row.getOrNull(name).orEmpty(),
                id,
                row.getOrNull(source).orEmpty(),
                row.getOrNull(header.indexOf("version")).orEmpty(),
                row.getOrNull(header.indexOf("version code")).orEmpty(),
            )
        }
    }

    // shortcut: one store page per tap. Play and Aurora do not install a batch without device owner.
    fun store(app: BackupApp, auroraOnly: Boolean = false): StoreLink? = when {
        auroraOnly && app.source == "Google Play" -> StoreLink("market://details?id=${app.pkg}", "com.aurora.store")
        app.source == "F-Droid" -> StoreLink("https://f-droid.org/packages/${app.pkg}", "org.fdroid.fdroid")
        app.source == "F-Droid Basic" -> StoreLink("https://f-droid.org/packages/${app.pkg}", "org.fdroid.basic")
        app.source == "Google Play" -> StoreLink("market://details?id=${app.pkg}", "com.android.vending")
        app.source == "Aurora Store" -> StoreLink("market://details?id=${app.pkg}", "com.aurora.store")
        else -> null
    }

    fun storeLabel(app: BackupApp, auroraOnly: Boolean = false): String = when {
        app.source == "F-Droid" || app.source == "F-Droid Basic" -> "F-Droid"
        auroraOnly && app.source == "Google Play" -> "Aurora"
        app.source == "Google Play" -> "Play"
        app.source == "Aurora Store" -> "Aurora"
        else -> "Open"
    }

    fun shown(apps: List<BackupApp>, names: MetaStore): List<ShownApp> = apps.map { app ->
        val meta = names.meta(app.pkg)
        ShownApp(app, listed(meta?.versionCode, app), meta?.icon)
    }

    fun listed(installedCode: String?, app: BackupApp): ListedApp {
        if (installedCode == null) return ListedApp.Absent
        val want = app.versionCode.toLongOrNull() ?: return ListedApp.Current
        val have = installedCode.toLongOrNull() ?: return ListedApp.Current
        return if (want > have) ListedApp.Newer else ListedApp.Current
    }

    fun selfCheck() {
        val rows = parse("\uFEFFname,package,version,version code,source,page,apk\r\n\"A, B\",pkg,1.0,2,F-Droid,http://x,\r\n")
        check(rows == listOf(BackupApp("A, B", "pkg", "F-Droid", "1.0", "2")))
        check(store(rows[0]) == StoreLink("https://f-droid.org/packages/pkg", "org.fdroid.fdroid"))
        check(store(BackupApp("n", "p", "F-Droid Basic"))!!.store == "org.fdroid.basic")
        check(store(BackupApp("n", "p", "Google Play"))!!.store == "com.android.vending")
        check(store(BackupApp("n", "p", "Aurora Store"))!!.store == "com.aurora.store")
        check(store(BackupApp("n", "p", "unknown")) == null)
        check(storeLabel(BackupApp("n", "p", "Google Play")) == "Play")
        check(storeLabel(BackupApp("n", "p", "Google Play"), auroraOnly = true) == "Aurora")
        check(store(BackupApp("n", "p", "Google Play"), auroraOnly = true)!!.store == "com.aurora.store")
        check(storeLabel(BackupApp("n", "p", "Aurora Store")) == "Aurora")
        check(storeLabel(BackupApp("n", "p", "F-Droid Basic")) == "F-Droid")
        check(listed(null, rows[0]) == ListedApp.Absent)
        check(listed("1", rows[0]) == ListedApp.Newer)
        check(listed("2", rows[0]) == ListedApp.Current)
        check(parse("nope\n").isEmpty())
    }

    private fun cells(line: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                quoted && ch == '"' && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"')
                    i++
                }
                quoted && ch == '"' -> quoted = false
                quoted -> cur.append(ch)
                ch == '"' -> quoted = true
                ch == ',' -> {
                    out.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }
}
