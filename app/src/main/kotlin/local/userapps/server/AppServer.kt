package local.userapps.server

import local.userapps.catalog.ApkFiles
import local.userapps.catalog.ApkHash
import local.userapps.catalog.ApkPages
import local.userapps.catalog.AppsCsv
import local.userapps.meta.MetaStore
import android.content.pm.PackageManager
import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLDecoder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import javax.net.ssl.SSLServerSocketFactory

class AppServer(
    port: Int,
    private val salt: String,
    private val packages: PackageManager,
    private val names: MetaStore,
    factory: SSLServerSocketFactory,
    private val awake: () -> Unit,
) : NanoHTTPD(port) {
    init {
        makeSecure(factory, null)
    }

    override fun serve(session: IHTTPSession): Response {
        if (session.method != Method.GET && session.method != Method.HEAD) {
            return text(Response.Status.NOT_FOUND, "not found\n")
        }
        val offered = session.parameters["pin"]?.firstOrNull()
        if (session.method == Method.GET && session.uri == "/" && offered != null) return login(offered)
        if (!DayAuth.accepts(session.headers["cookie"], DayAuth.cookie(salt, DayAuth.today()))) {
            return text(Response.Status.UNAUTHORIZED, "unauthorized\n")
        }
        awake()
        val uri = session.uri
        return when {
            uri == "/" || uri == "/apks" -> redirect("/apks/")
            uri == AppsCsv.PATH -> csv()
            uri == "/apks/" || uri == "/apks/index.html" -> html(ApkPages.index(packages, names))
            uri == "/apks/icons" -> redirect("/apks/icons/")
            uri == "/apks/icons/" -> html(ApkPages.icons(packages, names))
            uri.startsWith("/apks/icons/") && uri.endsWith(".bmp") -> icon(uri)
            uri.startsWith("/apks/") -> apk(uri, session.method == Method.HEAD, session.headers["if-modified-since"])
            else -> text(Response.Status.NOT_FOUND, "not found\n")
        }
    }

    private fun login(offered: String): Response {
        if (!DayAuth.consumePin(offered)) return text(Response.Status.UNAUTHORIZED, "unauthorized\n")
        awake()
        val body = "<!DOCTYPE html><title>Signed in</title>" +
            "<p>Signed in for today.</p>" +
            "<p><a href=\"/apks/\">APKs</a></p>" +
            "<p><a href=\"${AppsCsv.PATH}\">CSV</a></p>"
        return html(body).also {
            val cookie = DayAuth.cookie(salt, DayAuth.today())
            it.addHeader("Set-Cookie", "${DayAuth.NAME}=$cookie; Path=/; HttpOnly; Secure; SameSite=Strict")
            it.addHeader("Cache-Control", "no-store")
        }
    }

    private fun csv(): Response {
        val body = try {
            AppsCsv.from(packages, names)
        } catch (e: Exception) {
            return text(Response.Status.INTERNAL_ERROR, (e.message ?: "error") + "\n")
        }
        return newFixedLengthResponse(Response.Status.OK, "text/csv; charset=utf-8", body).also {
            it.addHeader("Content-Disposition", "attachment; filename=\"user-apps.csv\"")
        }
    }

    private fun icon(uri: String): Response {
        val raw = uri.removePrefix("/apks/icons/").removeSuffix(".bmp")
        if (raw.isEmpty() || '/' in raw || '\\' in raw) return text(Response.Status.NOT_FOUND, "not found\n")
        val pkg = try {
            URLDecoder.decode(raw, "UTF-8")
        } catch (_: Exception) {
            return text(Response.Status.NOT_FOUND, "not found\n")
        }
        if (pkg.isEmpty() || '/' in pkg) return text(Response.Status.NOT_FOUND, "not found\n")
        val body = names.meta(pkg)?.icon ?: return text(Response.Status.NOT_FOUND, "not found\n")
        return newFixedLengthResponse(Response.Status.OK, "image/bmp", ByteArrayInputStream(body), body.size.toLong()).also {
            it.closeConnection(true)
        }
    }

    private fun apk(uri: String, head: Boolean, modifiedSince: String?): Response {
        val rest = uri.removePrefix("/apks/")
        if (rest.endsWith("/")) {
            val pkg = rest.removeSuffix("/")
            val page = try {
                ApkPages.dir(packages, pkg)
            } catch (e: Exception) {
                return text(Response.Status.INTERNAL_ERROR, (e.message ?: "error") + "\n")
            } ?: return text(Response.Status.NOT_FOUND, "not found\n")
            val modified = httpDate(page.modified)
            if (notModifiedSince(page.modified, modifiedSince)) {
                return newFixedLengthResponse(Response.Status.NOT_MODIFIED, HTML_TYPE, "").also {
                    it.addHeader("Last-Modified", modified)
                }
            }
            return html(page.html).also { it.addHeader("Last-Modified", modified) }
        }
        val slash = rest.indexOf('/')
        if (slash <= 0 || slash != rest.lastIndexOf('/')) return text(Response.Status.NOT_FOUND, "not found\n")
        val leaf = rest.substring(slash + 1)
        val hash = leaf.endsWith(".sha256")
        val apkName = if (hash) leaf.removeSuffix(".sha256") else leaf
        val file = try {
            ApkFiles.find(packages, rest.substring(0, slash), apkName)
        } catch (e: Exception) {
            return text(Response.Status.INTERNAL_ERROR, (e.message ?: "error") + "\n")
        } ?: return text(Response.Status.NOT_FOUND, "not found\n")
        val modified = httpDate(file.lastModified())
        val type = if (hash) HASH_TYPE else APK_TYPE
        if (notModifiedSince(file.lastModified(), modifiedSince)) {
            return newFixedLengthResponse(Response.Status.NOT_MODIFIED, type, "").also {
                it.addHeader("Last-Modified", modified)
            }
        }
        if (head) {
            return newFixedLengthResponse(
                Response.Status.OK,
                type,
                ByteArrayInputStream(ByteArray(0)),
                if (hash) ApkHash.length(apkName) else file.length(),
            ).also { it.addHeader("Last-Modified", modified) }
        }
        if (hash) {
            val body = try {
                ApkHash.line(apkName, ApkHash.hex(file))
            } catch (_: Exception) {
                return text(Response.Status.NOT_FOUND, "not found\n")
            }
            return newFixedLengthResponse(
                Response.Status.OK,
                HASH_TYPE,
                ByteArrayInputStream(body),
                body.size.toLong(),
            ).also { it.addHeader("Last-Modified", modified) }
        }
        val stream = try {
            file.inputStream()
        } catch (_: Exception) {
            return text(Response.Status.NOT_FOUND, "not found\n")
        }
        return newFixedLengthResponse(
            Response.Status.OK,
            APK_TYPE,
            stream,
            file.length(),
        ).also { it.addHeader("Last-Modified", modified) }
    }

    private fun html(body: String): Response =
        newFixedLengthResponse(Response.Status.OK, HTML_TYPE, body).also {
            // NanoHTTPD still writes the body for HEAD. The next request then reads "<!DOCTYPE html>..." as the status line.
            it.closeConnection(true)
        }

    private fun redirect(location: String): Response =
        newFixedLengthResponse(Response.Status.REDIRECT, "text/plain; charset=utf-8", "").also {
            it.addHeader("Location", location)
        }

    private fun text(status: Response.Status, body: String): Response =
        newFixedLengthResponse(status, "text/plain; charset=utf-8", body)

    private companion object {
        const val APK_TYPE = "application/vnd.android.package-archive"
        const val HASH_TYPE = "text/plain; charset=utf-8"
        const val HTML_TYPE = "text/html; charset=utf-8"
    }
}

private val httpDateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).withZone(ZoneOffset.UTC)

fun httpDate(millis: Long): String = httpDateFormat.format(Instant.ofEpochMilli(millis))

// shortcut: HTTP dates are whole seconds, so a change inside the same second stays "not modified".
fun notModifiedSince(modifiedMillis: Long, header: String?): Boolean {
    if (header.isNullOrBlank()) return false
    val since = try {
        Instant.from(httpDateFormat.parse(header.trim())).epochSecond
    } catch (_: DateTimeParseException) {
        return false
    }
    return modifiedMillis / 1000 <= since
}

fun httpDateSelfCheck() {
    check(httpDate(0) == "Thu, 01 Jan 1970 00:00:00 GMT")
    check(notModifiedSince(1_500, httpDate(1_000)))
    check(!notModifiedSince(2_000, httpDate(1_000)))
    check(!notModifiedSince(0, null))
    check(!notModifiedSince(0, "nope"))
}
