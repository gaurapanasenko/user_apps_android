package local.userapps.catalog

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import java.io.File

data class NamedApk(val name: String, val file: File)

object ApkFiles {
    fun find(pm: PackageManager, pkg: String, name: String): File? {
        if (pkg.isEmpty() || name.isEmpty() || '/' in pkg || '/' in name || '\\' in name) return null
        val info = try {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } catch (_: Exception) {
            return null
        }
        val app = info.applicationInfo ?: return null
        if (app.flags and ApplicationInfo.FLAG_SYSTEM != 0) return null
        return list(app).firstOrNull { it.name == name }?.file
    }

    fun list(app: ApplicationInfo): List<NamedApk> {
        val seenPath = HashSet<String>()
        val seenName = HashSet<String>()
        val out = ArrayList<NamedApk>()
        add(app.sourceDir, seenPath, seenName, out)
        app.splitSourceDirs?.forEach { add(it, seenPath, seenName, out) }
        return out
    }

    private fun add(path: String?, seenPath: HashSet<String>, seenName: HashSet<String>, out: ArrayList<NamedApk>) {
        if (path.isNullOrEmpty() || !seenPath.add(path)) return
        val file = File(path)
        if (!file.isFile) return
        var name = file.name
        if (name.isEmpty()) return
        var n = 2
        while (!seenName.add(name)) {
            val dot = file.name.lastIndexOf('.')
            name = if (dot > 0) {
                file.name.substring(0, dot) + "-$n" + file.name.substring(dot)
            } else {
                file.name + "-$n"
            }
            n++
        }
        out.add(NamedApk(name, file))
    }
}
