package local.userapps.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import local.userapps.catalog.AppsCsv
import local.userapps.catalog.BackupApp
import local.userapps.catalog.BackupCsv
import local.userapps.catalog.ShownApp
import local.userapps.core.BackupDir
import local.userapps.meta.MetaStore
import local.userapps.core.copyText
import local.userapps.core.shareText
import local.userapps.server.BackupServer
import local.userapps.server.ServerService
import local.userapps.server.ServerState
import local.userapps.server.homeText

class MainActivity : Activity() {
    private lateinit var screen: MainScreen

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        screen = MainScreen(
            activity = this,
            onToggle = {
                if (ServerState.running) ServerService.halt(this) else ServerService.launch(this)
                screen.show(homeText(this))
            },
            onCopy = { copyText(this, screen.script()) },
            onShare = { shareText(this, screen.script()) },
            onSave = { saveBackup() },
            onCache = {
                screen.caching(true)
                BackupServer.rebuildCache(applicationContext) { message ->
                    if (isDestroyed) return@rebuildCache
                    screen.caching(false)
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                    if (shownFile.isNotEmpty()) loadApps(shownFile)
                }
            },
            onSettings = { startActivity(Intent(this, SettingsActivity::class.java)) },
            onBackup = { loadApps(it) },
            onOpen = { openStore(it) },
        )
        if (savedInstanceState == null) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            } else {
                ServerService.launch(this)
            }
        }
        loadBackups()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != 1) return
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            ServerService.launch(this)
        } else {
            ServerState.error = "notification permission denied"
            screen.show(homeText(this))
        }
    }

    override fun onResume() {
        super.onResume()
        screen.watch { screen.show(homeText(this)) }
        refreshInstalled()
    }

    override fun onPause() {
        screen.pause()
        super.onPause()
    }

    private fun saveBackup() {
        screen.saving(true)
        Thread({
            val files = try {
                AppsCsv.saveBackup(this)
                BackupDir.list(this)
            } catch (e: Exception) {
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    screen.saving(false)
                    toast(e.message ?: "cannot save backup")
                }
                return@Thread
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                screen.saving(false)
                screen.backups(files)
            }
        }, "save-backup").start()
    }

    private fun loadBackups() {
        Thread({
            val files = try {
                val found = BackupDir.list(this)
                if (found.isEmpty()) listOf(AppsCsv.saveBackup(this)) else found
            } catch (e: Exception) {
                runOnUiThread { if (!isDestroyed) toast(e.message ?: "cannot list backups") }
                return@Thread
            }
            runOnUiThread { if (!isDestroyed) screen.backups(files) }
        }, "list-backups").start()
    }

    private var loadGen = 0
    private var shownFile = ""
    private var shownRows = emptyList<ShownApp>()

    private fun loadApps(name: String) {
        val gen = ++loadGen
        shownFile = name
        Thread({
            val rows = try {
                val names = MetaStore.open(this)
                names.read()
                BackupCsv.shown(BackupCsv.parse(BackupDir.read(this, name)), names)
            } catch (e: Exception) {
                runOnUiThread { if (!isDestroyed && gen == loadGen) toast(e.message ?: "cannot read backup") }
                return@Thread
            }
            runOnUiThread {
                if (isDestroyed || gen != loadGen) return@runOnUiThread
                shownRows = rows
                screen.apps(rows)
                refreshInstalled()
            }
        }, "read-backup").start()
    }

    private fun refreshInstalled() {
        val rows = shownRows
        if (rows.isEmpty()) return
        val gen = loadGen
        Thread({
            val installed = HashMap<String, String>()
            try {
                for (info in packageManager.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))) {
                    val pkg = info.packageName ?: continue
                    installed[pkg] = info.longVersionCode.toString()
                }
            } catch (e: Exception) {
                runOnUiThread { if (!isDestroyed && gen == loadGen) toast(e.message ?: "cannot read installed apps") }
                return@Thread
            }
            val next = rows.map { it.app.pkg to BackupCsv.listed(installed[it.app.pkg], it.app) }
            runOnUiThread { if (!isDestroyed && gen == loadGen) screen.reveal(next) }
        }, "installed").start()
    }

    private fun openStore(app: BackupApp) {
        val link = BackupCsv.store(app, screen.auroraOnly())
        if (link == null) {
            toast("no store for ${app.pkg}")
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link.uri)).setPackage(link.store))
        } catch (_: ActivityNotFoundException) {
            toast("${link.store} is not installed")
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
}
