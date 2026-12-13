package local.userapps.catalog

object StoreLinks {
    private val fdroid = mapOf(
        "org.fdroid.fdroid" to "F-Droid",
        "org.fdroid.basic" to "F-Droid Basic",
        "org.fdroid.fdroid.privileged" to "F-Droid",
    )

    // shortcut: Play has no stable public apk URL (auth + expiring CDN). Leave it empty.
    fun links(packageName: String, versionCode: String, installer: String): Triple<String, String, String> {
        if (installer.isEmpty()) return Triple("unknown", "", "")
        val store = fdroid[installer]
        if (store != null) {
            val apk = if (versionCode.isEmpty()) "" else "https://f-droid.org/repo/${packageName}_$versionCode.apk"
            return Triple(store, "https://f-droid.org/packages/$packageName/", apk)
        }
        if (installer == "com.aurora.store" || installer == "com.aurora.services" || installer.startsWith("com.aurora.store.")) {
            return Triple("Aurora Store", play(packageName), "")
        }
        if (installer == "com.android.vending") return Triple("Google Play", play(packageName), "")
        return Triple(installer, "", "")
    }

    fun selfCheck() {
        val fdroid = links("org.fdroid.fdroid", "1016052", "org.fdroid.fdroid")
        check(fdroid.first == "F-Droid")
        check(fdroid.second == "https://f-droid.org/packages/org.fdroid.fdroid/")
        check(fdroid.third == "https://f-droid.org/repo/org.fdroid.fdroid_1016052.apk")
        val play = links("com.whatsapp", "1", "com.android.vending")
        check(play.first == "Google Play" && play.second.endsWith("id=com.whatsapp") && play.third.isEmpty())
        val aurora = links("com.whatsapp", "1", "com.aurora.store")
        check(aurora.first == "Aurora Store" && aurora.third.isEmpty())
        check(links("com.aurora.store", "1", "com.aurora.store.nightly").first == "Aurora Store")
        check(links("org.foo", "3", "org.fdroid.basic").third == "https://f-droid.org/repo/org.foo_3.apk")
        check(links("com.foo", "1", "") == Triple("unknown", "", ""))
        check(links("com.foo", "1", "dev.imranr.obtainium").first == "dev.imranr.obtainium")
    }

    private fun play(packageName: String) = "https://play.google.com/store/apps/details?id=$packageName"
}
