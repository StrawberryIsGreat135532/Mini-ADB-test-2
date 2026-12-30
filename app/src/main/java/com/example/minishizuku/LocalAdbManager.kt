package com.example.minishizuku

import android.content.Context
import io.github.muntashirakon.adb.AdbConnection
import io.github.muntashirakon.adb.AdbKeyPair
import io.github.muntashirakon.adb.AdbStream
import io.github.muntashirakon.adb.PairingClient
import java.io.File
import java.net.InetAddress
import kotlin.concurrent.thread

object LocalAdbManager {

    private const val KEY_NAME = "local_adbkey"

    // 1. Get or generate persistent ADB keys inside your app's private storage
    private fun getOrCreateKeyPair(context: Context): AdbKeyPair {
        val privKey = File(context.filesDir, KEY_NAME)
        val pubKey = File(context.filesDir, "$KEY_NAME.pub")
        if (!privKey.exists() || !pubKey.exists()) {
            AdbKeyPair.generate(privKey, pubKey)
        }
        return AdbKeyPair.read(privKey, pubKey)
    }

    // 2. Pair with the device using the 6-digit code shown in Developer Options
    fun pair(
        context: Context,
        pairingPort: Int,
        pairingCode: String,
        onResult: (Boolean, String) -> Unit
    ) {
        thread {
            try {
                val keyPair = getOrCreateKeyPair(context)
                val client = PairingClient(
                    InetAddress.getByName("127.0.0.1"),
                    pairingPort,
                    pairingCode,
                    keyPair
                )
                val success = client.start()
                if (success) {
                    onResult(true, "Paired successfully!")
                } else {
                    onResult(false, "Pairing failed. Check port and code.")
                }
            } catch (e: Exception) {
                onResult(false, "Pairing error: ${e.message}")
            }
        }
    }

    // 3. Connect to the main Wireless Debugging port and launch our ServerMain
    fun startServer(
        context: Context,
        adbPort: Int,
        onResult: (Boolean, String) -> Unit
    ) {
        thread {
            try {
                val keyPair = getOrCreateKeyPair(context)
                val connection = AdbConnection.create(
                    InetAddress.getByName("127.0.0.1"),
                    adbPort,
                    keyPair
                )
                // Connect with a 5-second timeout
                connection.connect(5000)

                // Get APK path dynamically
                val apkPath = context.packageCodePath

                // The command that launches our ServerMain via UID 2000
                val cmd = "CLASSPATH=$apkPath app_process /system/bin com.example.minishizuku.ServerMain\n"

                // Open interactive shell stream and send command
                val stream: AdbStream = connection.openExec(cmd)

                onResult(true, "Server started via on-device ADB!")
                
                // Keep reading output in background
                val buffer = ByteArray(1024)
                while (!stream.isClosed) {
                    stream.read(buffer)
                }
            } catch (e: Exception) {
                onResult(false, "Connection error: ${e.message}")
            }
        }
    }
}
