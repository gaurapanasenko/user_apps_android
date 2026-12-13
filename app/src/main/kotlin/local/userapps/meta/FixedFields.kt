package local.userapps.meta

object FixedFields {
    const val TEXT = 256
    const val VER = 8

    fun text(value: String): ByteArray {
        val raw = value.encodeToByteArray()
        val out = ByteArray(TEXT)
        val copied = minOf(raw.size, TEXT)
        raw.copyInto(out, endIndex = copied)
        var end = copied
        while (end > 0 && !utf8Complete(out, end)) end--
        for (i in end until copied) out[i] = 0
        return out
    }

    fun read(bytes: ByteArray): String {
        val zero = bytes.indexOf(0)
        val end = if (zero < 0) bytes.size else zero
        return bytes.copyOf(end).decodeToString()
    }

    fun version(code: String): ByteArray {
        val n = code.toLongOrNull() ?: 0L
        return ByteArray(VER) { i -> (n ushr (8 * (7 - i))).toByte() }
    }

    fun versionText(bytes: ByteArray): String {
        var n = 0L
        for (b in bytes) n = (n shl 8) or (b.toLong() and 0xFF)
        return n.toString()
    }

    private fun utf8Complete(buf: ByteArray, end: Int): Boolean {
        var i = end - 1
        while (i >= 0 && (buf[i].toInt() and 0xC0) == 0x80) i--
        if (i < 0) return false
        val lead = buf[i].toInt() and 0xFF
        val need = when {
            lead and 0x80 == 0 -> 1
            lead and 0xE0 == 0xC0 -> 2
            lead and 0xF0 == 0xE0 -> 3
            lead and 0xF8 == 0xF0 -> 4
            else -> return false
        }
        return end - i == need
    }
}
