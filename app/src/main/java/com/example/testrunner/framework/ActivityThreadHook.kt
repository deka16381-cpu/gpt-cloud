package com.example.testrunner.framework

import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.util.Log
import java.lang.reflect.Field
import java.util.concurrent.ConcurrentHashMap

object ActivityThreadHook {
    private data class GuestTarget(
        val className: String,
        val classLoader: ClassLoader
    )

    private val targets = ConcurrentHashMap<String, GuestTarget>()

    @Volatile
    private var installed = false

    @Synchronized
    fun install(context: Context) {
        if (installed) return
        try {
            val activityThread = currentActivityThread() ?: return
            val instrumentationField = findField(activityThread.javaClass, "mInstrumentation")
                ?: throw NoSuchFieldException("mInstrumentation")
            instrumentationField.isAccessible = true
            val original = instrumentationField.get(activityThread) as? Instrumentation
                ?: throw IllegalStateException("ActivityThread has no Instrumentation")
            instrumentationField.set(activityThread, GuestInstrumentation(original))
            installed = true
            Log.d(TAG, "Instrumentation wrapper installed in ${context.packageName}")
        } catch (error: Throwable) {
            // MVP: упрощено, в полной версии — AndroidHiddenApiBypass и проверка на каждой API 34.
            Log.w(TAG, "ActivityThread hook is unavailable on this runtime", error)
        }
    }

    fun registerTarget(stubClassName: String, targetClassName: String, classLoader: ClassLoader) {
        targets[stubClassName] = GuestTarget(targetClassName, classLoader)
    }

    private fun currentActivityThread(): Any? = try {
        val activityThreadClass = Class.forName("android.app.ActivityThread")
        val method = activityThreadClass.getDeclaredMethod("currentActivityThread")
        method.isAccessible = true
        method.invoke(null)
    } catch (error: Throwable) {
        Log.w(TAG, "currentActivityThread reflection failed", error)
        null
    }

    private fun findField(type: Class<*>, name: String): Field? {
        var current: Class<*>? = type
        while (current != null) {
            try {
                return current.getDeclaredField(name)
            } catch (_: NoSuchFieldException) {
                current = current.superclass
            }
        }
        return null
    }

    private class GuestInstrumentation(
        private val delegate: Instrumentation
    ) : Instrumentation() {
        override fun newActivity(
            classLoader: ClassLoader?,
            className: String?,
            intent: Intent?
        ): android.app.Activity {
            val target = className?.let { targets[it] }
            return if (target == null) {
                delegate.newActivity(classLoader, className, intent)
            } else {
                // MVP: упрощено, в полной версии — перехват EXECUTE_TRANSACTION для текущей stub-Activity.
                delegate.newActivity(target.classLoader, target.className, intent)
            }
        }
    }

    private const val TAG = "ActivityThreadHook"
}
