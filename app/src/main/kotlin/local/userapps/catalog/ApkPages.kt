package local.userapps.catalog

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import local.userapps.meta.MetaStore
import java.net.URLEncoder
import java.util.Locale

data class ApkDir(val html: String, val modified: Long)

object ApkPages {
    fun index(pm: PackageManager, names: MetaStore? = null): String = buildString {
        append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>apks</title></head><body>\n")
        append("<a href=\"index.html\">index.html</a>\n")
        append("<a href=\"icons/\">icons/</a>\n")
        append("<table>\n<tr><th>icon</th>")
        for (header in AppsCsv.headers) {
            append("<th>")
            append(html(header))
            append("</th>")
        }
        append("<th>file</th><th>bytes</th><th>size</th></tr>\n")
        val apps = AppsCsv.rows(pm, names).sortedWith(
            compareBy({ it.fields[0].lowercase(Locale.ROOT) }, { it.fields[1].lowercase(Locale.ROOT) }),
        )
        var total = 0L
        for (app in apps) {
            val files = ApkFiles.list(app.app)
            if (files.isEmpty()) continue
            val pkg = app.fields[1]
            for (apk in files) {
                val size = apk.file.length()
                total += size
                append("<tr><td>")
                val meta = names?.meta(pkg)
                if (meta != null && meta.versionCode == app.fields[3]) append(iconHtml(pkg))
                append("</td>")
                for (index in app.fields.indices) {
                    val value = app.fields[index]
                    val href = when (index) {
                        1 -> urlPart(pkg) + "/"
                        5, 6 -> value
                        else -> ""
                    }
                    append(td(value, href))
                }
                val fileHref = urlPart(pkg) + "/" + urlPart(apk.name)
                append(td("$pkg/${apk.name}", fileHref))
                append("<td>")
                append(size)
                append("</td><td>")
                append(humanBytes(size))
                append("</td></tr>\n")
            }
        }
        append("<tr><td colspan=\"")
        append(AppsCsv.headers.size + 2)
        append("\">total</td><td>")
        append(total)
        append("</td><td>")
        append(humanBytes(total))
        append("</td></tr>\n</table>\n</body></html>\n")
    }

    fun icons(pm: PackageManager, names: MetaStore? = null): String {
        val pkgs = ArrayList<String>()
        for (app in AppsCsv.rows(pm, names)) {
            val pkg = app.fields[1]
            val meta = names?.meta(pkg) ?: continue
            if (meta.versionCode == app.fields[3]) pkgs.add(pkg)
        }
        pkgs.sort()
        return iconsHtml(pkgs)
    }

    fun dir(pm: PackageManager, pkg: String): ApkDir? {
        if (pkg.isEmpty() || pkg.contains('/')) return null
        val info = try {
            pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        } catch (_: Exception) {
            return null
        }
        val app = info.applicationInfo ?: return null
        if (app.flags and ApplicationInfo.FLAG_SYSTEM != 0) return null
        val files = ApkFiles.list(app)
        if (files.isEmpty()) return null
        val modified = files.maxOf { it.file.parentFile?.lastModified() ?: 0L }
        if (modified <= 0L) return null
        return ApkDir(dirHtml(files.map { it.name }), modified)
    }

    fun selfCheck() {
        check(humanBytes(0) == "0 B")
        check(humanBytes(1023) == "1023 B")
        check(humanBytes(1024) == "1.0 KB")
        check(humanBytes(1536) == "1.5 KB")
        check(humanBytes(1048575) == "1.0 MB")
        check(humanBytes(1024L * 1024) == "1.0 MB")
        val dir = dirHtml(listOf("base.apk", "a b.apk"))
        check(dir.contains("<a href=\"base.apk\">base.apk</a>"))
        check(dir.contains("<a href=\"a%20b.apk\">a b.apk</a>"))
        check(dir.contains("<a href=\"base.apk.sha256\">base.apk.sha256</a>"))
        check(iconHtml("a.b") == "<img src=\"icons/a.b.bmp\" width=\"48\" height=\"48\" alt=\"\">")
        val icons = iconsHtml(listOf("a.b", "c d"))
        check(icons.contains("<a href=\"a.b.bmp\">a.b.bmp</a>"))
        check(icons.contains("<a href=\"c%20d.bmp\">c d.bmp</a>"))
    }

    private fun humanBytes(bytes: Long): String {
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        var value = bytes.coerceAtLeast(0).toDouble()
        var index = 0
        while (value >= 1024 && index < units.lastIndex) {
            value /= 1024
            index++
        }
        if (index == 0) return "${bytes.coerceAtLeast(0)} B"
        val text = String.format(Locale.US, "%.1f", value)
        if (text == "1024.0" && index < units.lastIndex) return "1.0 ${units[index + 1]}"
        return "$text ${units[index]}"
    }

    private fun dirHtml(names: List<String>): String = buildString {
        append("<!DOCTYPE html><title>apks</title>\n")
        for (name in names) {
            append("<a href=\"")
            append(html(urlPart(name)))
            append("\">")
            append(html(name))
            append("</a>\n<a href=\"")
            append(html(urlPart("$name.sha256")))
            append("\">")
            append(html("$name.sha256"))
            append("</a>\n")
        }
    }

    private fun iconsHtml(pkgs: List<String>): String = buildString {
        append("<!DOCTYPE html><title>icons</title>\n")
        for (pkg in pkgs) {
            val name = "${urlPart(pkg)}.bmp"
            append("<a href=\"")
            append(html(name))
            append("\">")
            append(html("$pkg.bmp"))
            append("</a>\n")
        }
    }

    private fun iconHtml(pkg: String) = "<img src=\"icons/${html(urlPart(pkg))}.bmp\" width=\"48\" height=\"48\" alt=\"\">"

    private fun urlPart(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun td(text: String, href: String): String {
        val body = if (href.isEmpty()) html(text) else "<a href=\"${html(href)}\">${html(text)}</a>"
        return "<td>$body</td>"
    }

    private fun html(value: String) = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
