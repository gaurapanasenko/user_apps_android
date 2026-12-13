package local.userapps.server

import android.content.Context
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.Security
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

object Identity {
    private val lock = Any()
    private val password = charArrayOf('l', 'o', 'c', 'a', 'l')
    private var cached: Session? = null

    fun peek(): Session? = cached

    fun resetSalt(context: Context) = synchronized(lock) {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val created = bytes.joinToString("") { "%02x".format(it) }
        context.getSharedPreferences("server", Context.MODE_PRIVATE).edit().putString("salt", created).commit()
        cached = null
    }

    fun resetKey(context: Context) = synchronized(lock) {
        File(context.filesDir, "server.p12").delete()
        cached = null
    }

    fun open(context: Context): Session = synchronized(lock) {
        cached?.let { return it }
        val salt = salt(context)
        val ks = keyStore(context)
        val factory = factory(ks)
        Session(salt, factory).also { cached = it }
    }

    private fun salt(context: Context): String {
        val prefs = context.getSharedPreferences("server", Context.MODE_PRIVATE)
        val saved = prefs.getString("salt", "").orEmpty()
        if (saved.length >= 32) return saved
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        val created = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString("salt", created).commit()
        return created
    }

    private fun keyStore(context: Context): KeyStore {
        val file = File(context.filesDir, "server.p12")
        val ks = KeyStore.getInstance("PKCS12")
        if (file.exists()) {
            try {
                file.inputStream().use { ks.load(it, password) }
                if (ks.containsAlias("server")) return ks
            } catch (_: Exception) {
                file.delete()
            }
        }
        val created = create()
        file.outputStream().use { created.store(it, password) }
        return created
    }

    // shortcut: cert has no IP SAN, so clients use -k or accept the browser warning.
    private fun create(): KeyStore {
        Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
        Security.addProvider(BouncyCastleProvider())
        val random = SecureRandom()
        val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048, random) }.generateKeyPair()
        val now = Date()
        val name = X500Name("CN=user-apps")
        val builder = JcaX509v3CertificateBuilder(
            name,
            BigInteger(64, random),
            Date(now.time - 60_000),
            Date(now.time + 3650L * 24 * 60 * 60 * 1000),
            name,
            keys.public,
        )
        builder.addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        builder.addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.digitalSignature or KeyUsage.keyEncipherment))
        builder.addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))
        val signer = JcaContentSignerBuilder("SHA256withRSA").setProvider("BC").build(keys.private)
        val cert = JcaX509CertificateConverter().setProvider("BC").getCertificate(builder.build(signer))
        return KeyStore.getInstance("PKCS12").apply {
            load(null, null)
            setKeyEntry("server", keys.private, password, arrayOf(cert))
        }
    }

    private fun factory(ks: KeyStore) = SSLContext.getInstance("TLS").run {
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keys.init(ks, password)
        init(keys.keyManagers, null, SecureRandom())
        serverSocketFactory
    }
}
