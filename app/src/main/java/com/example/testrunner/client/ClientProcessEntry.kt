package com.example.testrunner.client

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.example.testrunner.R
import com.example.testrunner.framework.ActivityThreadHook
import com.example.testrunner.framework.StubActivity

open class ClientProcessEntry : StubActivity() {
    private var instanceReleased = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val instanceId = intent.getStringExtra(GuestLauncher.EXTRA_INSTANCE_ID)
        val targetClass = intent.getStringExtra(GuestLauncher.EXTRA_TARGET_CLASS)
        if (instanceId.isNullOrBlank() || targetClass.isNullOrBlank()) return

        try {
            val guestClass = GuestLauncher(this).loadGuestActivity(instanceId, targetClass)
            ActivityThreadHook.registerTarget(
                this::class.java.name,
                guestClass.name,
                guestClass.classLoader
            )
            ActivityThreadHook.install(this)
            statusView.text = getString(R.string.guest_class_loaded, guestClass.name)
        } catch (error: Exception) {
            Log.e(TAG, "Guest class loading failed in ${this::class.java.simpleName}", error)
            statusView.text = getString(
                R.string.guest_load_failed,
                error.message ?: error.javaClass.simpleName
            )
            releasePoolInstance()
        }
    }

    override fun onDestroy() {
        releasePoolInstance()
        super.onDestroy()
    }

    private fun releasePoolInstance() {
        if (instanceReleased) return
        instanceReleased = true
        intent.getStringExtra(GuestLauncher.EXTRA_INSTANCE_ID)?.let { instanceId ->
            val releaseIntent = Intent(this, ClientProcessReleaseReceiver::class.java)
                .putExtra(GuestLauncher.EXTRA_INSTANCE_ID, instanceId)
            sendBroadcast(releaseIntent)
        }
    }

    private companion object {
        const val TAG = "ClientProcessEntry"
    }
}

class ClientProcessEntryP1 : ClientProcessEntry()
class ClientProcessEntryP2 : ClientProcessEntry()
class ClientProcessEntryP3 : ClientProcessEntry()

class ClientProcessReleaseReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra(GuestLauncher.EXTRA_INSTANCE_ID)?.let { instanceId ->
            ClientProcessPool.release(instanceId)
        }
    }
}

object ClientProcessPool {
    val processNames: List<String> = listOf(":p0", ":p1", ":p2", ":p3")

    private data class Allocation(val processName: String, var references: Int)

    private val allocations = mutableMapOf<String, Allocation>()

    // MVP: упрощено, в полной версии — central lease registry in server process.
    @Synchronized
    fun acquire(instanceId: String): String {
        require(instanceId.isNotBlank()) { "Instance id must not be blank" }
        allocations[instanceId]?.let { allocation ->
            allocation.references += 1
            return allocation.processName
        }
        val occupied = allocations.values.map { it.processName }.toSet()
        val processName = processNames.firstOrNull { it !in occupied }
            ?: throw IllegalStateException("No free client process in :p0..:p3")
        allocations[instanceId] = Allocation(processName, references = 1)
        return processName
    }

    @Synchronized
    fun release(instanceId: String) {
        val allocation = allocations[instanceId] ?: return
        allocation.references -= 1
        if (allocation.references <= 0) allocations.remove(instanceId)
    }

    @Synchronized
    fun snapshot(): Map<String, String> = allocations.mapValues { it.value.processName }
}
