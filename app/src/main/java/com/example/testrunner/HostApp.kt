package com.example.testrunner

import android.app.Application
import android.util.Log

class HostApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Host application created in process ${android.os.Process.myPid()}")
    }

    private companion object {
        const val TAG = "TestRunnerHostApp"
    }
}
