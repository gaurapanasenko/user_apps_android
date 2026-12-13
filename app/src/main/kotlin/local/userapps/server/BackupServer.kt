package local.userapps.server

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import fi.iki.elonen.NanoHTTPD
import local.userapps.core.Prefs
import local.userapps.meta.MetaStore

object BackupServer {
    private val lock = Any()
    private var http: NanoHTTPD? = null
    private var names: MetaStore? = null
    private var cpu: PowerManager.WakeLock? = null
    private var epoch = 0

    fun start(context: Context) {
        val mine = synchronized(lock) { epoch }
        val session = Identity.open(context)
        val store = MetaStore.open(context)
        store.read()
        val stay = context.applicationContext.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "local.userapps:serve")
        stay.setReferenceCounted(false)
        val server = AppServer(Prefs.port(context), session.salt, context.packageManager, store, session.factory) {
            stay.acquire(60_000)
        }
        synchronized(lock) {
            if (mine != epoch || http?.isAlive == true) return
            server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
            http = server
            names = store
            cpu = stay
            ServerState.running = true
            ServerState.error = ""
        }
    }

    fun stop() = synchronized(lock) {
        epoch++
        try {
            http?.stop()
        } catch (_: Exception) {
        }
        http = null
        names = null
        val stay = cpu
        cpu = null
        if (stay?.isHeld == true) stay.release()
        ServerState.running = false
    }

    fun reload() = synchronized(lock) {
        names?.read()
    }

    fun rebuildCache(context: Context, done: (String) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        Thread({
            val message = try {
                MetaStore.open(context).update(context.packageManager)
                reload()
                "cache ready"
            } catch (e: Exception) {
                e.message ?: e.javaClass.simpleName
            }
            main.post { done(message) }
        }, "name-cache").start()
    }
}
