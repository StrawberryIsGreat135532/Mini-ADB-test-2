package com.example.minishizuku

import android.content.Context
import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import kotlin.concurrent.thread

object LocalAdbManager {

    @Volatile
    private var manager: MiniAdbConnectionManager? = null

    @Volatile
    var connected: Boolean = false
        private set

    private fun getManager(context: Context): MiniAdbConnectionManager {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            HiddenApiBypass.addHiddenApiExemptions("L")
        }
        return manager ?: synchronized(this) {
            manager ?: MiniAdbConnectionManager(context.applicationContext).also {
                manager = it
            }
        }
    }

    fun pair(
        context: Context,
        pairingPort: Int,
        pairingCode: String,
        onResult: (Boolean, String) -> Unit
    ) {
        thread {
            try {
                val ok = getManager(context).pair("127.0.0.1", pairingPort, pairingCode)
                if (ok) {
                    onResult(true, "Paired successfully!")
                } else {
                    onResult(false, "Pairing failed. Check port and code.")
                }
            } catch (e: Throwable) {
                onResult(false, "Pairing error:\n${e.stackTraceToString().take(2500)}")
            }
        }
    }

    fun startServer(
        context: Context,
        adbPort: Int,
        onResult: (Boolean, String) -> Unit
    ) {
        thread {
            try {
                val adb = getManager(context)
                if (!adb.connect("127.0.0.1", adbPort)) {
                    connected = false
                    onResult(false, "Connection failed. Make sure Wireless Debugging is on and paired.")
                    return@thread
                }
                connected = true
                val check = exec("id && pm get-max-users")
                onResult(true, "Connected to ADB Shell!\n\n$check")
            } catch (e: Throwable) {
                connected = false
                onResult(false, "Connection error:\n${e.stackTraceToString().take(2500)}")
            }
        }
    }

    fun exec(command: String): String {
        val adb = manager ?: return "Not connected yet — tap Button 2 first."
        if (!connected) return "Not connected yet — tap Button 2 first."

        val sb = StringBuilder()
        var stream: io.github.muntashirakon.adb.AdbStream? = null
        return try {
            stream = adb.openStream("shell:$command")
            try {
                stream.openInputStream().use { input ->
                    val buffer = ByteArray(1024)
                    while (!stream.isClosed) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        sb.append(String(buffer, 0, read))
                    }
                }
            } catch (_: IOException) {
                // Normal end-of-stream in libadb-android
            }
            val out = sb.toString().trim()
            if (out.isEmpty()) "Done (no output — command ran as shell)." else out.takeLast(2500)
        } catch (e: Throwable) {
            "Command error:\n${e.stackTraceToString().take(1500)}"
        } finally {
            try {
                stream?.close()
            } catch (_: Exception) {
            }
        }
    }

    private class MiniAdbConnectionManager(context: Context) : AbsAdbConnectionManager() {
        private val privKey: PrivateKey
        private val cert: Certificate

        init {
            setApi(Build.VERSION.SDK_INT)
            val identity = loadOrCreateIdentity(context)
            privKey = identity.first
            cert = identity.second
        }

        override fun getPrivateKey(): PrivateKey = privKey
        override fun getCertificate(): Certificate = cert
        override fun getDeviceName(): String = "MiniShizuku"

        private fun loadOrCreateIdentity(context: Context): Pair<PrivateKey, Certificate> {
            val keyFile = File(context.filesDir, "adb_priv.pk8")
            val certFile = File(context.filesDir, "adb_cert.der")

            if (keyFile.exists() && certFile.exists()) {
                val keySpec = PKCS8EncodedKeySpec(keyFile.readBytes())
                val privateKey = KeyFactory.getInstance("RSA").generatePrivate(keySpec)
                val certificate = CertificateFactory.getInstance("X.509")
                    .generateCertificate(ByteArrayInputStream(certFile.readBytes()))
                return privateKey to certificate
            }

            val kpg = KeyPairGenerator.getInstance("RSA")
            kpg.initialize(2048)
            val keyPair = kpg.generateKeyPair()

            val now = System.currentTimeMillis()
            val start = Date(now - 86_400_000L)
            val end = Date(now + 10L * 365 * 86_400_000L)
            val subject = X500Name("CN=MiniShizuku")
            val serial = BigInteger.valueOf(now)

            val builder = JcaX509v3CertificateBuilder(
                subject, serial, start, end, subject, keyPair.public
            )
            val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
            val certificate = JcaX509CertificateConverter().getCertificate(builder.build(signer))

            keyFile.writeBytes(keyPair.private.encoded)
            certFile.writeBytes(certificate.encoded)

            return keyPair.private to certificate
        }
    }
}
