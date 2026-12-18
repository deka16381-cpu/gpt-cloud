package com.example.testrunner.framework

import android.os.Bundle
import android.util.Log
import com.example.testrunner.R
import com.example.testrunner.client.GuestLauncher

class StubActivity0 : StubActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val instanceId = intent.getStringExtra(GuestLauncher.EXTRA_INSTANCE_ID)
        val targetClass = intent.getStringExtra(GuestLauncher.EXTRA_TARGET_CLASS)
        if (instanceId.isNullOrBlank() || targetClass.isNullOrBlank()) {
            statusView.setText(R.string.stub_activity_title)
            return
        }

        try {
            val guestClass = GuestLauncher(this).loadGuestActivity(instanceId, targetClass)
            ActivityThreadHook.registerTarget(
                StubActivity0::class.java.name,
                guestClass.name,
                guestClass.classLoader
            )
            ActivityThreadHook.install(this)
            statusView.text = getString(R.string.guest_class_loaded, guestClass.name)
        } catch (error: Throwable) {
            Log.e(TAG, "Guest class loading failed", error)
            statusView.text = getString(R.string.guest_load_failed, error.message ?: error.javaClass.simpleName)
        }
    }

    private companion object {
        const val TAG = "StubActivity0"
    }
}
