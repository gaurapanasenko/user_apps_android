package local.userapps.meta

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import local.userapps.core.Prefs
import java.nio.ByteBuffer

class MetaStore private constructor(
    private val context: Context,
) {
    private val table = HashMap<String, AppMeta>()

    fun meta(pkg: String): AppMeta? = synchronized(this) { table[pkg] }

    fun read() = synchronized(this) {
        swap(decodeAll(Prefs.read(context, FILE)))
    }

    fun update(pm: PackageManager) = synchronized(this) {
        val map = decodeAll(Prefs.read(context, FILE))
        val installed = HashSet<String>()
        for (info in pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))) {
            val app = info.applicationInfo ?: continue
            if (app.flags and ApplicationInfo.FLAG_SYSTEM != 0) continue
            val pkg = info.packageName ?: continue
            val version = info.longVersionCode.toString()
            installed.add(pkg)
            val current = map[pkg]
            if (current != null && current.versionCode == version) continue
            map[pkg] = AppMeta(pkg, version, labelOf(pm, app), raster(pm, app))
        }
        map.keys.retainAll(installed)
        val raw = ByteArray(map.size * RECORD)
        var at = 0
        for (meta in map.values) {
            encode(meta).copyInto(raw, at)
            at += RECORD
        }
        Prefs.write(context, FILE, raw)
        swap(map)
    }

    private fun swap(map: HashMap<String, AppMeta>) {
        table.clear()
        table.putAll(map)
    }

    companion object {
        const val FILE = "meta.bin"
        const val RECORD = FixedFields.TEXT + FixedFields.VER + FixedFields.TEXT + IconBmp.BYTES

        fun open(context: Context) = MetaStore(context.applicationContext)

        fun encode(meta: AppMeta): ByteArray {
            val out = ByteArray(RECORD)
            FixedFields.text(meta.pkg).copyInto(out)
            FixedFields.version(meta.versionCode).copyInto(out, FixedFields.TEXT)
            FixedFields.text(meta.label).copyInto(out, FixedFields.TEXT + FixedFields.VER)
            val iconAt = FixedFields.TEXT + FixedFields.VER + FixedFields.TEXT
            check(meta.icon.size == IconBmp.BYTES)
            meta.icon.copyInto(out, iconAt)
            return out
        }

        fun decode(buf: ByteBuffer): AppMeta? {
            if (buf.remaining() < RECORD) return null
            val pkg = ByteArray(FixedFields.TEXT)
            val ver = ByteArray(FixedFields.VER)
            val label = ByteArray(FixedFields.TEXT)
            val icon = ByteArray(IconBmp.BYTES)
            buf.get(pkg)
            buf.get(ver)
            buf.get(label)
            buf.get(icon)
            val name = FixedFields.read(pkg)
            if (name.isEmpty()) return null
            return AppMeta(name, FixedFields.versionText(ver), FixedFields.read(label), icon)
        }

        fun selfCheck() {
            val icon = IconBmp.encode(IntArray(IconBmp.SIDE * IconBmp.SIDE) { 0x01020304 })
            val raw = encode(AppMeta("a.b", "9", "Label", icon))
            check(raw.size == RECORD)
            val back = decode(ByteBuffer.wrap(raw))
            check(back != null && back.pkg == "a.b" && back.versionCode == "9" && back.label == "Label")
            check(back.icon.contentEquals(icon))
        }

        private fun decodeAll(raw: ByteArray): HashMap<String, AppMeta> {
            val buf = ByteBuffer.wrap(raw)
            val map = HashMap<String, AppMeta>()
            while (buf.remaining() >= RECORD) {
                val meta = decode(buf) ?: continue
                map[meta.pkg] = meta
            }
            return map
        }
    }
}

private fun labelOf(pm: PackageManager, app: ApplicationInfo): String {
    val direct = app.nonLocalizedLabel?.toString()?.trim().orEmpty()
    if (direct.isNotEmpty()) return direct
    return pm.getApplicationLabel(app)?.toString().orEmpty()
}

private fun raster(pm: PackageManager, app: ApplicationInfo): ByteArray {
    val drawable = pm.getApplicationIcon(app)
    val bitmap = Bitmap.createBitmap(IconBmp.SIDE, IconBmp.SIDE, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, IconBmp.SIDE, IconBmp.SIDE)
    drawable.draw(canvas)
    val pixels = IntArray(IconBmp.SIDE * IconBmp.SIDE)
    bitmap.getPixels(pixels, 0, IconBmp.SIDE, 0, 0, IconBmp.SIDE, IconBmp.SIDE)
    bitmap.recycle()
    return IconBmp.encode(pixels)
}
