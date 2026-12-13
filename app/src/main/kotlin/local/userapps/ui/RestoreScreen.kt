package local.userapps.ui

import android.app.Activity
import android.widget.Button
import android.widget.CheckBox
import android.widget.TextView
import local.userapps.catalog.BackupApp

fun Activity.restoreList(files: List<String>, onOpen: (String) -> Unit) {
    setContentView(screen {
        addView(heading("CSV backups"))
        if (files.isEmpty()) addView(TextView(this@restoreList).apply { text = "No CSV backups in the chosen folder." })
        for (name in files) {
            addView(Button(this@restoreList).apply {
                text = name
                setOnClickListener { onOpen(name) }
            })
        }
    })
}

fun Activity.restoreApps(
    apps: List<BackupApp>,
    onInstall: () -> Unit,
    onCheck: (BackupApp, Boolean) -> Unit,
): Map<String, CheckBox> {
    val boxes = HashMap<String, CheckBox>()
    setContentView(screen {
        addView(Button(this@restoreApps).apply {
            text = "Install next"
            setOnClickListener { onInstall() }
        })
        if (apps.isEmpty()) addView(TextView(this@restoreApps).apply { text = "No apps in this backup." })
        for (app in apps) {
            addView(CheckBox(this@restoreApps).apply {
                text = "${app.name.ifEmpty { app.pkg }}  ${app.source.ifEmpty { "unknown" }}"
                boxes[app.pkg] = this
                setOnCheckedChangeListener { _, checked -> onCheck(app, checked) }
            })
        }
    })
    return boxes
}
