package com.example.testrunner

import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.testrunner.client.GuestLauncher
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class HostActivity : AppCompatActivity() {
    private lateinit var installer: Installer
    private lateinit var statusView: TextView
    private lateinit var installButton: Button
    private lateinit var launchButton: Button
    private var currentInstanceId: String? = null
    private val worker = Executors.newSingleThreadExecutor()

    private val openDocument = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            install(uri)
        } else {
            installButton.isEnabled = true
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_host)
        installer = Installer(this)
        statusView = findViewById(R.id.status_text)
        installButton = findViewById(R.id.install_button)
        launchButton = findViewById(R.id.launch_button)
        currentInstanceId = installer.listInstalled().firstOrNull()?.instanceId
        launchButton.isEnabled = currentInstanceId != null

        requestNotificationPermissionIfNeeded()

        installButton.setOnClickListener {
            openDocument.launch(
                arrayOf("application/vnd.android.package-archive", "application/octet-stream")
            )
        }
        launchButton.setOnClickListener {
            val instanceId = currentInstanceId
            if (instanceId == null) {
                statusView.setText(R.string.host_ready)
                return@setOnClickListener
            }
            launch(instanceId)
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                REQUEST_NOTIFICATIONS
            )
        }
    }

    private fun install(uri: Uri) {
        setControlsEnabled(false)
        statusView.setText(R.string.installing)
        try {
            worker.execute {
                try {
                    val metadata = installer.install(uri)
                    updateUi {
                        currentInstanceId = metadata.instanceId
                        statusView.text = getString(
                            R.string.installed,
                            metadata.packageName,
                            metadata.instanceId
                        )
                        setControlsEnabled(true)
                        // Непосредственно после установки выбранный guest можно запустить сразу.
                        launch(metadata.instanceId)
                    }
                } catch (error: Exception) {
                    Log.e(TAG, "APK installation failed", error)
                    showError(error)
                }
            }
        } catch (error: RejectedExecutionException) {
            showError(error)
        }
    }

    private fun launch(instanceId: String) {
        currentInstanceId = instanceId
        setControlsEnabled(false)
        try {
            try {
                DaemonService.start(this)
            } catch (error: Exception) {
                // Daemon является дополнительным сервисом и не должен блокировать запуск guest.
                Log.w(TAG, "Daemon start failed; continuing guest launch", error)
            }
            val launcher = GuestLauncher(this)
            launcher.launch(instanceId)
            statusView.text = getString(
                R.string.launching,
                instanceId,
                launcher.lastProcessName ?: ":pN"
            )
        } catch (error: Exception) {
            Log.e(TAG, "Guest launch failed", error)
            showError(error)
        } finally {
            setControlsEnabled(true)
        }
    }

    private fun showError(error: Exception) {
        Log.w(TAG, "Operation failed", error)
        updateUi {
            statusView.text = getString(
                R.string.operation_failed,
                error.message ?: error.javaClass.simpleName
            )
            setControlsEnabled(true)
        }
    }

    private fun setControlsEnabled(enabled: Boolean) {
        installButton.isEnabled = enabled
        launchButton.isEnabled = enabled && currentInstanceId != null
    }

    private fun updateUi(action: () -> Unit) {
        if (isDestroyed || isFinishing) return
        runOnUiThread {
            if (!isDestroyed && !isFinishing) action()
        }
    }

    private companion object {
        const val TAG = "HostActivity"
        const val REQUEST_NOTIFICATIONS = 4102
    }
}
