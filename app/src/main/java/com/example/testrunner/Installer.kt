package com.example.testrunner

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.testrunner.framework.PackageMeta
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

class Installer(private val context: Context) {
    private val applicationContext = context.applicationContext
    private val virtualRoot: File
        get() = File(applicationContext.filesDir, "virtual")

    fun install(uri: Uri): PackageMeta {
        val instanceId = UUID.randomUUID().toString()
        val apkDirectory = ensureDirectory(File(virtualRoot, "apks"))
        val apkFile = File(apkDirectory, "$instanceId.apk")
        val input = applicationContext.contentResolver.openInputStream(uri)
            ?: throw IOException("Content resolver returned no stream for $uri")

        try {
            input.use { source ->
                apkFile.outputStream().use { destination -> source.copyTo(destination) }
            }
            val packageInfo = readPackageInfo(apkFile.absolutePath)
                ?: throw IOException("APK manifest could not be parsed")
            val packageName = packageInfo.packageName
                ?: throw IOException("APK manifest has no package name")
            val dataDirectory = ensureDirectory(File(virtualRoot, "data/$instanceId"))
            val metadata = PackageMeta(
                instanceId = instanceId,
                packageName = packageName,
                versionName = packageInfo.versionName,
                versionCode = versionCode(packageInfo),
                apkPath = apkFile.absolutePath,
                dataDir = dataDirectory.absolutePath
            )
            save(metadata)
            return metadata
        } catch (error: Throwable) {
            apkFile.delete()
            throw error
        }
    }

    fun find(instanceId: String): PackageMeta? {
        val metadataFile = File(ensureDirectory(File(virtualRoot, "instances")), "$instanceId.json")
        if (!metadataFile.isFile) return null
        return try {
            PackageMeta.fromJson(JSONObject(metadataFile.readText()))
        } catch (error: Exception) {
            Log.w(TAG, "Cannot read metadata ${metadataFile.name}", error)
            null
        }
    }

    fun listInstalled(): List<PackageMeta> {
        val directory = File(virtualRoot, "instances")
        val files = directory.listFiles { file -> file.isFile && file.extension == "json" }
            ?.sortedBy { it.name }
            .orEmpty()
        return files.mapNotNull { file ->
            try {
                PackageMeta.fromJson(JSONObject(file.readText()))
            } catch (error: Exception) {
                Log.w(TAG, "Ignoring invalid metadata ${file.name}", error)
                null
            }
        }
    }

    private fun readPackageInfo(apkPath: String): PackageInfo? {
        // MVP: упрощено, в полной версии — собственный парсер манифеста с поддержкой split APK.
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

    @Suppress("DEPRECATION")
    private fun versionCode(packageInfo: PackageInfo): Long = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
    ) {
        packageInfo.versionCodeLong
    } else {
        packageInfo.versionCode.toLong()
    }

    private fun save(metadata: PackageMeta) {
        val directory = ensureDirectory(File(virtualRoot, "instances"))
        val destination = File(directory, "${metadata.instanceId}.json")
        val temporary = File(directory, "${metadata.instanceId}.tmp")
        temporary.writeText(metadata.toJson().toString())
        if (!temporary.renameTo(destination) && !destination.delete()) {
            temporary.delete()
            throw IOException("Cannot commit metadata ${destination.name}")
        }
    }

    private fun ensureDirectory(directory: File): File {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Cannot create ${directory.absolutePath}")
        }
        return directory
    }

    private companion object {
        const val TAG = "TestRunnerInstaller"
    }
}
