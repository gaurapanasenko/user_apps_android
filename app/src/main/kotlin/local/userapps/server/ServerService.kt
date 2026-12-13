package local.userapps.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import local.userapps.R
import local.userapps.core.Prefs

const val RESTART = "local.userapps.RESTART"

class ServerService : Service() {
    companion object {
        fun launch(context: Context) {
            ServerState.userStopped = false
            ServerState.error = ""
            context.startForegroundService(Intent(context, ServerService::class.java))
        }

        fun halt(context: Context) {
            ServerState.userStopped = true
            context.stopService(Intent(context, ServerService::class.java))
            ServerState.running = false
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val restart = intent?.action == RESTART
        startInForeground()
        Thread({
            try {
                if (restart) BackupServer.stop()
                BackupServer.start(applicationContext)
                if (restart) startInForeground()
            } catch (e: Exception) {
                ServerState.running = false
                ServerState.error = e.message ?: e.javaClass.simpleName
                stopSelf()
            }
        }, "https-backup").start()
        return START_STICKY
    }

    override fun onDestroy() {
        BackupServer.stop()
        super.onDestroy()
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("https-backup", "HTTPS backup server", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent().setClassName(this, "local.userapps.ui.MainActivity"),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, "https-backup")
            .setSmallIcon(R.drawable.ic_backup)
            .setContentTitle("HTTPS backup server")
            .setContentText("port ${Prefs.port(this)}")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        try {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } catch (e: SecurityException) {
            ServerState.running = false
            ServerState.error = e.message ?: "notification permission denied"
            stopSelf()
        }
    }
}
