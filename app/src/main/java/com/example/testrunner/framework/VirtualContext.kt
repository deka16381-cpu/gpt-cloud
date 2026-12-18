package com.example.testrunner.framework

import android.content.Context
import android.content.ContextWrapper
import java.io.File

class VirtualContext(
    base: Context,
    private val meta: PackageMeta
) : ContextWrapper(base) {

    private val hostContext: Context = base.applicationContext

    val instance: PackageMeta
        get() = meta

    fun createActivityManagerProxy(): Any = VActivityManager(hostContext, meta).createProxy()

    fun createPackageManagerProxy(): Any = VPackageManager(meta).createProxy()

    override fun getFilesDir(): File = ensureDirectory(File(meta.dataFile, "files"))

    override fun getCacheDir(): File = ensureDirectory(File(meta.dataFile, "cache"))

    override fun getDatabasePath(name: String): File {
        val database = File(File(getFilesDir(), "databases"), name)
        ensureDirectory(database.parentFile)
        return database
    }

    // MVP: упрощено, в полной версии — hidden API compatibility для переопределения ContextImpl.
    fun getSharedPreferencesPath(name: String): File {
        val preferences = File(File(getFilesDir(), "shared_prefs"), "$name.xml")
        ensureDirectory(preferences.parentFile)
        return preferences
    }

    override fun getDir(name: String, mode: Int): File =
        ensureDirectory(File(getFilesDir(), "app_$name"))

    override fun getPackageName(): String = meta.packageName

    private fun ensureDirectory(directory: File?): File {
        val validDirectory = requireNotNull(directory) { "Virtual path has no parent directory" }
        if (!validDirectory.isDirectory && !validDirectory.mkdirs() && !validDirectory.isDirectory) {
            throw IllegalStateException("Cannot create virtual directory ${validDirectory.absolutePath}")
        }
        return validDirectory
    }
}
