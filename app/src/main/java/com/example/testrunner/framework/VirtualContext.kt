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

    override fun getExternalFilesDir(type: String?): File =
        externalDirectory("external_files", type)

    override fun getExternalCacheDir(): File = externalDirectory("external_cache", null)

    override fun getDatabasePath(name: String): File {
        val database = resolveChild(File(getFilesDir(), "databases"), name)
        ensureDirectory(database.parentFile)
        return database
    }

    // MVP: упрощено, в полной версии — hidden API compatibility для переопределения ContextImpl.
    fun getSharedPreferencesPath(name: String): File {
        requireSimpleName(name)
        val preferences = resolveChild(File(getFilesDir(), "shared_prefs"), "$name.xml")
        ensureDirectory(preferences.parentFile)
        return preferences
    }

    override fun getDir(name: String, mode: Int): File {
        requireSimpleName(name)
        return ensureDirectory(resolveChild(File(getFilesDir()), "app_$name"))
    }

    override fun getPackageName(): String = meta.packageName

    // MVP: упрощено, в полной версии — GOT/PLT hooks for open/openat/fopen/stat/access.
    fun redirectPath(path: String): File {
        val guestRoot = listOf(
            "/data/data/${meta.packageName}",
            "/data/user/0/${meta.packageName}"
        ).firstOrNull { pathMatches(path, it) }
        val externalRoot = listOf("/sdcard", "/storage/emulated/0")
            .firstOrNull { pathMatches(path, it) }
        val (sourceRoot, targetRoot) = when {
            guestRoot != null -> guestRoot to meta.dataFile
            externalRoot != null -> externalRoot to File(meta.dataFile, "sdcard")
            else -> return File(path).canonicalFile
        }

        val relative = path.substring(sourceRoot.length).trimStart('/')
        val canonicalRoot = targetRoot.canonicalFile
        val target = File(canonicalRoot, relative).canonicalFile
        if (target != canonicalRoot &&
            !target.path.startsWith(canonicalRoot.path + File.separator)
        ) {
            throw SecurityException("Virtual path escapes its instance root")
        }
        return target
    }

    private fun pathMatches(path: String, root: String): Boolean =
        path == root || path.startsWith("$root/")

    private fun externalDirectory(kind: String, type: String?): File {
        val parent = ensureDirectory(File(meta.dataFile, kind))
        if (type.isNullOrEmpty()) return parent
        return ensureDirectory(resolveChild(parent, type))
    }

    private fun resolveChild(parent: File, name: String): File {
        requireSimpleName(name)
        val canonicalParent = parent.canonicalFile
        val child = File(canonicalParent, name).canonicalFile
        if (child != canonicalParent &&
            !child.path.startsWith(canonicalParent.path + File.separator)
        ) {
            throw SecurityException("Virtual child path escapes its root")
        }
        return child
    }

    private fun requireSimpleName(name: String) {
        require(
            name.isNotBlank() && name != "." && name != ".." && !name.contains('/')
        ) { "Invalid virtual path name" }
    }

    private fun ensureDirectory(directory: File?): File {
        val validDirectory = requireNotNull(directory) { "Virtual path has no parent directory" }
        if (!validDirectory.isDirectory && !validDirectory.mkdirs() && !validDirectory.isDirectory) {
            throw IllegalStateException("Cannot create virtual directory ${validDirectory.absolutePath}")
        }
        return validDirectory
    }
}
