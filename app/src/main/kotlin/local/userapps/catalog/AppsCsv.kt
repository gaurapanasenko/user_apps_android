package local.userapps.catalog

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import local.userapps.core.BackupDir
import local.userapps.meta.IconBmp
import local.userapps.meta.MetaStore
import java.util.Locale

data class AppRow(val app: ApplicationInfo, val fields: List<String>)

object AppsCsv {
    const val PATH = "/user-apps.csv"

    val headers = listOf(
        "name",
        "package",
        "version",
        "version code",
        "source",
        "page",
        "apk",
    )

    fun saveBackup(context: Context): String {
        val names = MetaStore.open(context)
        names.read()
        return BackupDir.save(context, from(context.packageManager, names))
    }

    fun from(pm: PackageManager, names: MetaStore? = null): String {
        val rows = rows(pm, names).map { it.fields }
        return format(rows.sortedWith(compareBy({ it[0].lowercase(Locale.ROOT) }, { it[1].lowercase(Locale.ROOT) })))
    }

    fun rows(pm: PackageManager, names: MetaStore? = null): List<AppRow> {
        val users = ArrayList<UserApp>()
        for (info in pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))) {
            val app = info.applicationInfo ?: continue
            if (app.flags and ApplicationInfo.FLAG_SYSTEM != 0) continue
            val pkg = info.packageName ?: continue
            users.add(UserApp(app, pkg, info.versionName.orEmpty(), info.longVersionCode.toString()))
        }
        return users.map { user ->
            val found = try {
                loadName(pm, user, names)
            } catch (_: Exception) {
                null
            }
            val (source, page, apk) = StoreLinks.links(user.pkg, user.versionCode, found?.installer.orEmpty())
            AppRow(
                user.app,
                listOf(found?.label.orEmpty(), user.pkg, user.versionName, user.versionCode, source, page, apk),
            )
        }
    }

    fun selfCheck() {
        StoreLinks.selfCheck()
        val csv = format(listOf(listOf("A, B", "pkg", "1.0", "2", "F-Droid", "http://x", "")))
        check(csv.startsWith("\uFEFFname,package,version,version code,source,page,apk\r\n"))
        check(csv.contains("\"A, B\",pkg,1.0,2,F-Droid,http://x,\r\n"))
        ApkPages.selfCheck()
        check(ApkHash.length("base.apk") == 64 + 2 + "base.apk".length + 1L)
        check(ApkHash.line("base.apk", "ab".repeat(32)).size.toLong() == ApkHash.length("base.apk"))
        IconBmp.selfCheck()
    }

    private fun format(rows: List<List<String>>): String = buildString {
        append('\uFEFF')
        append(line(headers))
        for (row in rows) append(line(row))
    }

    private fun loadName(pm: PackageManager, user: UserApp, names: MetaStore?): LoadedName {
        val meta = names?.meta(user.pkg)
        val label = if (meta != null && meta.versionCode == user.versionCode) meta.label else ""
        return LoadedName(user, label, installerOf(pm, user.pkg))
    }

    private fun installerOf(pm: PackageManager, pkg: String): String = try {
        pm.getInstallSourceInfo(pkg).installingPackageName.orEmpty()
    } catch (_: Exception) {
        ""
    }

    private fun line(cells: List<String>) = cells.joinToString(",") { cell(it) } + "\r\n"

    private fun cell(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        val quote = escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (quote) "\"$escaped\"" else escaped
    }
}

private data class UserApp(
    val app: ApplicationInfo,
    val pkg: String,
    val versionName: String,
    val versionCode: String,
)

private data class LoadedName(
    val user: UserApp,
    val label: String,
    val installer: String,
)
