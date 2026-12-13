package local.userapps.catalog

import java.io.File
import java.security.MessageDigest

object ApkHash {
    // shortcut: line length depends only on the file name. A size-only client will not refetch a checksum after the apk bytes change; Last-Modified still follows the apk.
    fun length(name: String): Long = (64 + 2 + name.toByteArray(Charsets.UTF_8).size + 1).toLong()

    fun line(name: String, hex: String): ByteArray = "$hex  $name\n".toByteArray(Charsets.UTF_8)

    fun hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
