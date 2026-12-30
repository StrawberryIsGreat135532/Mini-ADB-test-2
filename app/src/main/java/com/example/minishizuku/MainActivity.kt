package com.example.minishizuku

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView
    private lateinit var logOutput: TextView

    @SuppressLint("SetTextI18n")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 60, 40, 40)
        }

        statusText = TextView(this).apply {
            text = "Status: Server Disconnected"
            textSize = 16f
            setTextColor(Color.RED)
            setPadding(0, 0, 0, 20)
        }
        root.addView(statusText)

        val btnPair = Button(this).apply {
            text = "1. Pair with Wireless Debugging"
            setOnClickListener { showPairingDialog() }
        }
        root.addView(btnPair)

        val btnStart = Button(this).apply {
            text = "2. Start MiniShizuku (No PC)"
            setOnClickListener { showStartDialog() }
        }
        root.addView(btnStart)

        val btnTest = Button(this).apply {
            text = "3. Test: Run 'id' as Shell"
            setOnClickListener { runCommand("id && pm get-max-users") }
        }
        root.addView(btnTest)

        val cmdInput = EditText(this).apply {
            hint = "Paste any shell command (e.g. ServiceClock daemon)"
            maxLines = 4
        }
        root.addView(cmdInput)

        val btnRunCmd = Button(this).apply {
            text = "Run Command"
            setOnClickListener {
                val cmd = cmdInput.text.toString().trim()
                if (cmd.isEmpty()) {
                    Toast.makeText(this@MainActivity, "Enter a command first", Toast.LENGTH_SHORT).show()
                } else {
                    runCommand(cmd)
                }
            }
        }
        root.addView(btnRunCmd)

        val btnCopy = Button(this).apply {
            text = "Copy Log"
            setOnClickListener {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("MiniShizuku Log", logOutput.text))
                Toast.makeText(this@MainActivity, "Copied log!", Toast.LENGTH_SHORT).show()
            }
        }
        root.addView(btnCopy)

        val scrollView = ScrollView(this).apply { setPadding(0, 30, 0, 0) }
        logOutput = TextView(this).apply {
            textSize = 12f
            typeface = android.graphics.Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        scrollView.addView(logOutput)
        root.addView(scrollView)

        setContentView(root)

        ServerBridgeProvider.onConnectedListener = {
            runOnUiThread {
                val uid = ServerBridgeProvider.shellService?.uid
                statusText.text = "Status: Connected! (Server UID: $uid)"
                statusText.setTextColor(Color.parseColor("#008000"))
            }
        }
        ServerBridgeProvider.onDisconnectedListener = {
            runOnUiThread {
                statusText.text = "Status: Server Disconnected"
                statusText.setTextColor(Color.RED)
            }
        }

        if (ServerBridgeProvider.shellService != null) {
            ServerBridgeProvider.onConnectedListener?.invoke()
        }
    }

    private fun showPairingDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 10)
        }
        val portInput = EditText(this).apply {
            hint = "Pairing Port (e.g. 37123)"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        val codeInput = EditText(this).apply {
            hint = "6-Digit Pairing Code"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        layout.addView(portInput)
        layout.addView(codeInput)

        AlertDialog.Builder(this)
            .setTitle("Pair Wireless Debugging")
            .setMessage("Developer Options -> Wireless Debugging -> 'Pair device with pairing code'")
            .setView(layout)
            .setPositiveButton("Pair") { _, _ ->
                val port = portInput.text.toString().toIntOrNull() ?: return@setPositiveButton
                val code = codeInput.text.toString().trim()
                logOutput.text = "Pairing with 127.0.0.1:$port..."
                LocalAdbManager.pair(this, port, code) { _, msg ->
                    runOnUiThread {
                        Toast.makeText(this, "Done — check log", Toast.LENGTH_SHORT).show()
                        logOutput.text = msg
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showStartDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(50, 40, 50, 10)
        }
        val portInput = EditText(this).apply {
            hint = "Main Wireless Debugging Port"
            inputType = InputType.TYPE_CLASS_NUMBER
        }
        layout.addView(portInput)

        AlertDialog.Builder(this)
            .setTitle("Start Server")
            .setMessage("Enter the port shown under the Wireless Debugging switch (NOT the pairing popup)")
            .setView(layout)
            .setPositiveButton("Start") { _, _ ->
                val port = portInput.text.toString().toIntOrNull() ?: return@setPositiveButton
                logOutput.text = "Connecting to 127.0.0.1:$port..."
                LocalAdbManager.startServer(this, port) { _, msg ->
                    runOnUiThread {
                        logOutput.text = msg
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun runCommand(cmd: String) {
        val service = ServerBridgeProvider.shellService
        if (service == null) {
            logOutput.text = "Server not connected yet!"
            return
        }
        logOutput.text = "Running:\n$cmd"
        thread {
            val result = try {
                val out = service.exec(cmd)
                if (out.isBlank()) "Done (no output — background daemon should be running)." else out
            } catch (e: Exception) {
                "Error: ${e.message}"
            }
            runOnUiThread {
                logOutput.text = result
            }
        }
    }
}
