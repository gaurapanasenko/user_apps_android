package local.userapps.server

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate

object DayAuth {
    const val NAME = "auth"

    private val lock = Any()
    private var pin = newPin()

    fun pin(): String = pin

    fun today(): String = LocalDate.now().toString()

    // shortcut: cookie matches the phone's calendar date, so it dies at local midnight, not 24h after login.
    fun cookie(salt: String, day: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$salt\n$day".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun accepts(header: String?, expected: String): Boolean {
        val got = value(header) ?: return false
        if (got.length != expected.length) return false
        return MessageDigest.isEqual(got.toByteArray(Charsets.UTF_8), expected.toByteArray(Charsets.UTF_8))
    }

    fun consumePin(offered: String): Boolean = synchronized(lock) {
        val current = pin
        pin = newPin()
        offered.length == current.length && MessageDigest.isEqual(
            offered.toByteArray(Charsets.UTF_8),
            current.toByteArray(Charsets.UTF_8),
        )
    }

    fun selfCheck() {
        val salt = "abc"
        val today = cookie(salt, "2026-12-12")
        val tomorrow = cookie(salt, "2026-12-13")
        check(today.length == 64 && today != tomorrow)
        check(cookie(salt, "2026-12-12") == today)
        check(accepts("auth=$today", today))
        check(accepts("other=1; auth=$today", today))
        check(!accepts("auth=$tomorrow", today))
        check(!accepts("auth=${today}x", today))
        check(!accepts("xauth=$today", today))
        check(!accepts(null, today))
        val shown = pin()
        check(consumePin(shown))
        check(!consumePin(shown))
        check(pin() != shown)
    }

    private fun value(header: String?): String? {
        if (header == null) return null
        for (part in header.split(';')) {
            val item = part.trim()
            val eq = item.indexOf('=')
            if (eq <= 0) continue
            if (item.substring(0, eq) == NAME) return item.substring(eq + 1)
        }
        return null
    }

    private fun newPin(): String {
        val bytes = ByteArray(4)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
