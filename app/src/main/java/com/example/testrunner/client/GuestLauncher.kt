package com.example.testrunner.client

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.testrunner.Installer
import com.example.testrunner.framework.PackageMeta
import com.example.testrunner.framework.VirtualContext
import dalvik.system.DexClassLoader
import java.io.File

class GuestLauncher(private val context: Context) {
    private val applicationContext = context.applicationContext

    var lastProcessName: String? = null
        private set

    fun launch(instanceId: String): VirtualContext {
        val metadata = Installer(applicationContext).find(instanceId)
            ?: throw IllegalArgumentException("Unknown virtual instance $instanceId")
        return launch(metadata)
    }

    fun launch(metadata: PackageMeta): VirtualContext {
        val virtualContext = VirtualContext(applicationContext, metadata)
        val targetClass = findLaunchActivity(metadata)
            ?: throw IllegalArgumentException("APK ${metadata.packageName} has no launch activity")
        loadGuestActivity(metadata, targetClass)

        val processName = ClientProcessPool.acquire(metadata.instanceId)
        try {
            val entryClass = when (processName) {
                ":p0" -> ClientProcessEntry::class.java
                ":p1" -> ClientProcessEntryP1::class.java
                ":p2" -> ClientProcessEntryP2::class.java
                ":p3" -> ClientProcessEntryP3::class.java
                else -> throw IllegalStateException("Unknown client process $processName")
            }
            val intent = Intent(applicationContext, entryClass).apply {
                putExtra(EXTRA_INSTANCE_ID, metadata.instanceId)
                putExtra(EXTRA_TARGET_CLASS, targetClass)
                putExtra(EXTRA_PROCESS_NAME, processName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            applicationContext.startActivity(intent)
            lastProcessName = processName
        } catch (error: Exception) {
            ClientProcessPool.release(metadata.instanceId)
            throw error
        }
        return virtualContext
    }

    fun loadGuestActivity(instanceId: String, targetClassName: String): Class<out Activity> {
        val metadata = Installer(applicationContext).find(instanceId)
            ?: throw IllegalArgumentException("Unknown virtual instance $instanceId")
        return loadGuestActivity(metadata, targetClassName)
    }

    fun createGuestClassLoader(
        metadata: PackageMeta,
        virtualContext: VirtualContext = VirtualContext(applicationContext, metadata)
    ): DexClassLoader {
        val optimizedDirectory = File(virtualContext.getFilesDir(), "guest_dex")
        if (!optimizedDirectory.isDirectory && !optimizedDirectory.mkdirs()) {
            throw IllegalStateException("Cannot create ${optimizedDirectory.absolutePath}")
        }
        return DexClassLoader(
            metadata.apkPath,
            optimizedDirectory.absolutePath,
            null,
            applicationContext.classLoader
        )
    }

    private fun loadGuestActivity(
        metadata: PackageMeta,
        targetClassName: String
    ): Class<out Activity> {
        val virtualContext = VirtualContext(applicationContext, metadata)
        val guestClass = createGuestClassLoader(metadata, virtualContext).loadClass(targetClassName)
        if (!Activity::class.java.isAssignableFrom(guestClass)) {
            throw IllegalArgumentException("$targetClassName is not an Activity")
        }
        @Suppress("UNCHECKED_CAST")
        return guestClass as Class<out Activity>
    }

    private fun findLaunchActivity(metadata: PackageMeta): String? {
        val packageInfo = readPackageInfo(metadata.apkPath) ?: return null
        // MVP: упрощено, в полной версии — выбор LAUNCHER activity по intent-filter и split manifest.
        val activity = packageInfo.activities?.firstOrNull { it.enabled } ?: return null
        return resolveClassName(metadata.packageName, activity.name)
    }

    private fun readPackageInfo(apkPath: String): PackageInfo? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            applicationContext.packageManager.getPackageArchiveInfo(
                apkPath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            applicationContext.packageManager.getPackageArchiveInfo(
                apkPath,
                PackageManager.GET_ACTIVITIES
            )
        }
    }

    private fun resolveClassName(packageName: String, className: String?): String? {
        if (className.isNullOrBlank()) return null
        return when {
            className.startsWith(".") -> packageName + className
            !className.contains(".") -> "$packageName.$className"
            else -> className
        }
    }

    companion object {
        const val EXTRA_INSTANCE_ID = "com.example.testrunner.extra.INSTANCE_ID"
        const val EXTRA_TARGET_CLASS = "com.example.testrunner.extra.TARGET_CLASS"
        const val EXTRA_PROCESS_NAME = "com.example.testrunner.extra.PROCESS_NAME"
    }
}
