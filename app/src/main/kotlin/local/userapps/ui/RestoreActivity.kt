package local.userapps.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.CheckBox
import android.widget.Toast
import local.userapps.catalog.BackupApp
import local.userapps.catalog.BackupCsv
import local.userapps.core.BackupDir

class RestoreActivity : Activity() {
    private val picked = LinkedHashMap<String, BackupApp>()
    private val boxes = HashMap<String, CheckBox>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val file = intent.getStringExtra("file")
        if (file == null) showList() else showApps(file)
    }

    private fun showList() {
        val files = try {
            BackupDir.list(this)
        } catch (e: Exception) {
            toast(e.message ?: "cannot list folder")
            emptyList()
        }
        restoreList(files) { name ->
            startActivity(Intent(this, RestoreActivity::class.java).putExtra("file", name))
        }
    }

    private fun showApps(name: String) {
        val apps = try {
            BackupCsv.parse(BackupDir.read(this, name))
        } catch (e: Exception) {
            toast(e.message ?: "cannot read backup")
            finish()
            return
        }
        boxes.clear()
        boxes.putAll(restoreApps(apps, onInstall = { installNext() }) { app, checked ->
            if (checked) picked[app.pkg] = app else picked.remove(app.pkg)
        })
    }

    private fun installNext() {
        val app = picked.values.firstOrNull()
        if (app == null) {
            toast("select an app")
            return
        }
        val link = BackupCsv.store(app)
        if (link == null) {
            boxes[app.pkg]?.isChecked = false
            toast("no store for ${app.pkg}")
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.uri)).setPackage(link.store))
            boxes[app.pkg]?.isChecked = false
        } catch (_: ActivityNotFoundException) {
            toast("${link.store} is not installed")
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
