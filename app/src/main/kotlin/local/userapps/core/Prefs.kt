package local.userapps.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

const val BACKUP_PORT = 8443

object Prefs {
    private fun prefs(context: Context) = context.getSharedPreferences("server", Context.MODE_PRIVATE)

    fun port(context: Context): Int {
        val saved = prefs(context).getInt("port", BACKUP_PORT)
        return if (saved in 1..65535) saved else BACKUP_PORT
    }

    fun setPort(context: Context, port: Int) {
        prefs(context).edit().putInt("port", port).commit()
    }

    fun tree(context: Context): Uri? {
        val raw = prefs(context).getString("tree", "").orEmpty()
        if (raw.isEmpty()) return null
        return Uri.parse(raw)
    }

    fun setTree(context: Context, uri: Uri) {
        prefs(context).edit().putString("tree", uri.toString()).putBoolean("custom", true).commit()
    }

    fun custom(context: Context): Boolean = prefs(context).getBoolean("custom", false) && tree(context) != null

    fun useDefault(context: Context) {
        val uri = tree(context)
        prefs(context).edit().remove("tree").putBoolean("custom", false).commit()
        if (uri == null) return
        try {
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (_: Exception) {
        }
    }

    /** Where backups go: the picked tree id, or Android/media. */
    fun place(context: Context): String {
        val uri = tree(context)
        if (custom(context) && uri != null) {
            return try {
                DocumentsContract.getTreeDocumentId(uri)
            } catch (_: Exception) {
                uri.toString()
            }
        }
        return media(context).path
    }

    fun names(context: Context): List<String> {
        val uri = tree(context)
        if (!custom(context) || uri == null) {
            return media(context).listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
        }
        val root = DocumentsContract.getTreeDocumentId(uri)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, root)
        val out = ArrayList<String>()
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE),
            null,
            null,
            null,
        )?.use { cursor ->
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            while (cursor.moveToNext()) {
                if (cursor.getString(mimeCol) == DocumentsContract.Document.MIME_TYPE_DIR) continue
                val name = cursor.getString(nameCol) ?: continue
                out.add(name)
            }
        }
        return out
    }

    /** Bytes of one file in the backup folder. Missing file is empty. */
    fun read(context: Context, name: String): ByteArray {
        val uri = tree(context)
        if (!custom(context) || uri == null) {
            val file = File(media(context), name)
            return if (file.isFile) file.readBytes() else ByteArray(0)
        }
        val doc = document(context, uri, name) ?: return ByteArray(0)
        return context.contentResolver.openInputStream(doc)?.use { it.readBytes() } ?: ByteArray(0)
    }

    fun write(context: Context, name: String, bytes: ByteArray) {
        val uri = tree(context)
        if (!custom(context) || uri == null) {
            File(media(context), name).writeBytes(bytes)
            return
        }
        val doc = document(context, uri, name) ?: create(context, uri, name)
        context.contentResolver.openOutputStream(doc, "wt")?.use { it.write(bytes) }
            ?: error("cannot write $name")
    }

    @Suppress("DEPRECATION")
    private fun media(context: Context): File {
        val dir = context.externalMediaDirs.firstOrNull() ?: error("no shared storage")
        if (!dir.isDirectory && !dir.mkdirs()) error("cannot create ${dir.path}")
        return dir
    }

    private fun document(context: Context, tree: Uri, name: String): Uri? {
        val root = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
        var found: Uri? = null
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_DOCUMENT_ID),
            null,
            null,
            null,
        )?.use { cursor ->
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            while (cursor.moveToNext()) {
                if (cursor.getString(nameCol) != name) continue
                found = DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(idCol))
                break
            }
        }
        return found
    }

    private fun create(context: Context, tree: Uri, name: String): Uri {
        val root = DocumentsContract.getTreeDocumentId(tree)
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, root)
        return DocumentsContract.createDocument(context.contentResolver, parent, "application/octet-stream", name)
            ?: error("cannot create $name")
    }
}
