package local.userapps.ui

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import local.userapps.core.Prefs
import local.userapps.server.Identity
import local.userapps.server.RESTART
import local.userapps.server.ServerService
import local.userapps.server.ServerState

class SettingsActivity : Activity() {
    private lateinit var folder: TextView
    private lateinit var port: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val views = settingsScreen(
            port = Prefs.port(this).toString(),
            folder = folderLabel(),
            onPort = { askPort() },
            onFolder = { askFolder() },
            onResetSalt = { confirm("Reset salt", "Old links stop working.") { resetSalt() } },
            onResetKey = { confirm("Reset TLS", "The server certificate is deleted. Clients must trust the new one.") { resetKey() } },
        )
        folder = views.folder
        port = views.port
    }

    private fun askPort() {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(Prefs.port(this@SettingsActivity).toString())
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle("Server port")
            .setView(input)
            .setPositiveButton("Save") { _, _ -> savePort(input.text.toString()) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun savePort(raw: String) {
        val port = raw.toIntOrNull()
        if (port == null || port !in 1..65535) {
            toast("port must be 1..65535")
            return
        }
        Prefs.setPort(this, port)
        this.port.text = port.toString()
        restart()
        toast("port $port")
    }

    private fun askFolder() {
        AlertDialog.Builder(this)
            .setTitle("Backup folder")
            .setItems(arrayOf("Default", "Custom")) { _, which ->
                if (which == 0) useDefault() else pickFolder()
            }
            .show()
    }

    private fun pickFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
        )
        startActivityForResult(intent, 1)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (requestCode != 1 || resultCode != RESULT_OK || uri == null) return
        contentResolver.takePersistableUriPermission(
            uri,
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
        Prefs.setTree(this, uri)
        showFolder()
        restart()
    }

    private fun useDefault() {
        Prefs.useDefault(this)
        showFolder()
        restart()
    }

    private fun showFolder() {
        folder.text = folderLabel()
    }

    private fun folderLabel(): String {
        val path = try {
            Prefs.place(this)
        } catch (e: Exception) {
            e.message ?: "unavailable"
        }
        return if (Prefs.custom(this)) "Custom: $path" else "Default: $path"
    }

    private fun resetSalt() {
        Identity.resetSalt(this)
        restart()
        toast("salt reset")
    }

    private fun resetKey() {
        Identity.resetKey(this)
        restart()
        toast("certificate reset")
    }

    private fun confirm(title: String, message: String, then: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Reset") { _, _ -> then() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun restart() {
        if (!ServerState.running) return
        startService(Intent(this, ServerService::class.java).setAction(RESTART))
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
