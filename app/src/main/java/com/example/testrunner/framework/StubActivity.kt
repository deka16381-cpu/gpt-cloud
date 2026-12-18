package com.example.testrunner.framework

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import com.example.testrunner.R

open class StubActivity : Activity() {
    protected lateinit var statusView: TextView
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        statusView = TextView(this).apply {
            setText(R.string.stub_activity_title)
            setPadding(32, 32, 32, 32)
        }
        setContentView(statusView)
    }
}
