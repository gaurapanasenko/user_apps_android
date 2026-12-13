package local.userapps.meta

object IconBmp {
    const val SIDE = 48
    const val BYTES = 14 + 40 + SIDE * SIDE * 4

    fun encode(argb: IntArray): ByteArray {
        check(argb.size == SIDE * SIDE)
        val out = ByteArray(BYTES)
        out[0] = 'B'.code.toByte()
        out[1] = 'M'.code.toByte()
        le32(out, 2, BYTES)
        le32(out, 10, 54)
        le32(out, 14, 40)
        le32(out, 18, SIDE)
        le32(out, 22, SIDE)
        le16(out, 26, 1)
        le16(out, 28, 32)
        var p = 54
        for (y in SIDE - 1 downTo 0) {
            for (x in 0 until SIDE) {
                val color = argb[y * SIDE + x]
                out[p++] = color.toByte()
                out[p++] = (color ushr 8).toByte()
                out[p++] = (color ushr 16).toByte()
                out[p++] = (color ushr 24).toByte()
            }
        }
        return out
    }

    fun selfCheck() {
        val pixels = IntArray(SIDE * SIDE)
        pixels[0] = 0x11223344
        val bmp = encode(pixels)
        check(bmp.size == BYTES)
        check(bmp[0] == 'B'.code.toByte() && bmp[1] == 'M'.code.toByte())
        val at = BYTES - SIDE * 4
        check(bmp[at] == 0x44.toByte() && bmp[at + 3] == 0x11.toByte())
        check(FixedFields.text("a".repeat(255) + "é").size == FixedFields.TEXT)
        check(FixedFields.read(FixedFields.text("a".repeat(255) + "é")) == "a".repeat(255))
        check(FixedFields.read(FixedFields.text("ok")) == "ok")
        check(FixedFields.version("1").size == FixedFields.VER)
        check(FixedFields.versionText(FixedFields.version("42")) == "42")
        MetaStore.selfCheck()
    }

    private fun le16(out: ByteArray, at: Int, value: Int) {
        out[at] = value.toByte()
        out[at + 1] = (value ushr 8).toByte()
    }

    private fun le32(out: ByteArray, at: Int, value: Int) {
        le16(out, at, value)
        le16(out, at + 2, value ushr 16)
    }
}
