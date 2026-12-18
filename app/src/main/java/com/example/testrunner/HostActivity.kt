package com.example.testrunner

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.example.testrunner.client.GuestLauncher
import java.util.concurrent.Executors

class HostActivity : AppCompatActivity() {
    private lateinit var installer: Installer
    private lateinit var statusView: TextView
    private var currentInstanceId: String? = null
    private val worker = Executors.newSingleThreadExecutor()

    private val openDocument = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) install(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_host)
        installer = Installer(this)
        statusView = findViewById(R.id.status_text)
        val launchButton = findViewById<Button>(R.id.launch_button)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS
            )
        }

        findViewById<Button>(R.id.install_button).setOnClickListener {
            openDocument.launch(
                arrayOf("application/vnd.android.package-archive", "application/octet-stream")
            )
        }
        launchButton.setOnClickListener {
            val instanceId = currentInstanceId ?: installer.listInstalled().firstOrNull()?.instanceId
            if (instanceId == null) {
                statusView.setText(R.string.host_ready)
                return@setOnClickListener
            }
            launch(instanceId, launchButton)
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun install(uri: android.net.Uri) {
        statusView.setText(R.string.installing)
        worker.execute {
            try {
                val metadata = installer.install(uri)
                currentInstanceId = metadata.instanceId
                runOnUiThread {
                    statusView.text = getString(R.string.installed, metadata.packageName, metadata.instanceId)
                    findViewById<Button>(R.id.launch_button).isEnabled = true
                }
            } catch (error: Exception) {
                Log.e(TAG, "APK installation failed", error)
                showError(error)
            }
        }
    }

    private fun launch(instanceId: String, launchButton: Button) {
        try {
            DaemonService.start(this)
            val launcher = GuestLauncher(this)
            launcher.launch(instanceId)
            statusView.text = getString(
                R.string.launching,
                instanceId,
                launcher.lastProcessName ?: ":pN"
            )
            launchButton.isEnabled = true
        } catch (error: Exception) {
            Log.e(TAG, "Guest launch failed", error)
            showError(error)
        }
    }

    private fun showError(error: Exception) {
        runOnUiThread {
            statusView.text = getString(R.string.operation_failed, error.message ?: error.javaClass.simpleName)
        }
    }

    private companion object {
        const val TAG = "HostActivity"
        const val REQUEST_NOTIFICATIONS = 4102
    }
}
