package com.example.testrunner

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.testrunner.framework.PackageManagerCompat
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
        var dataDirectory: File? = null

        try {
            input.use { source ->
                apkFile.outputStream().use { destination -> source.copyTo(destination) }
            }
            val packageInfo = PackageManagerCompat.readArchive(applicationContext, apkFile.absolutePath)
                ?: throw IOException("APK manifest could not be parsed")
            val packageName = packageInfo.packageName
                ?: throw IOException("APK manifest has no package name")
            dataDirectory = ensureDirectory(File(virtualRoot, "data/$instanceId"))
            val metadata = PackageMeta(
                instanceId = instanceId,
                packageName = packageName,
                versionName = packageInfo.versionName,
                versionCode = PackageMeta.readVersionCode(packageInfo),
                apkPath = apkFile.absolutePath,
                dataDir = dataDirectory.absolutePath
            )
            save(metadata)
            return metadata
        } catch (error: Throwable) {
            apkFile.delete()
            dataDirectory?.deleteRecursively()
            throw error
        }
    }

    fun find(instanceId: String): PackageMeta? {
        if (!isValidInstanceId(instanceId)) return null
        val metadataFile = File(ensureDirectory(File(virtualRoot, "instances")), "$instanceId.json")
        if (!metadataFile.isFile) return null
        return readMetadata(metadataFile)
    }

    fun listInstalled(): List<PackageMeta> {
        val directory = File(virtualRoot, "instances")
        val files = directory.listFiles { file -> file.isFile && file.extension == "json" }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        return files.mapNotNull { readMetadata(it) }
    }

    private fun readMetadata(file: File): PackageMeta? {
        return try {
            val metadata = PackageMeta.fromJson(JSONObject(file.readText()))
            if (!isValidInstanceId(metadata.instanceId)) {
                Log.w(TAG, "Ignoring metadata with invalid instance id ${file.name}")
                return null
            }
            val expectedApk = File(virtualRoot, "apks/${metadata.instanceId}.apk").canonicalFile
            val expectedData = File(virtualRoot, "data/${metadata.instanceId}").canonicalFile
            if (metadata.apkFile.canonicalFile != expectedApk ||
                metadata.dataFile.canonicalFile != expectedData
            ) {
                Log.w(TAG, "Ignoring metadata with paths outside Virtual Space ${file.name}")
                return null
            }
            metadata
        } catch (error: Exception) {
            Log.w(TAG, "Ignoring invalid metadata ${file.name}", error)
            null
        }
    }

    private fun isValidInstanceId(instanceId: String): Boolean = try {
        UUID.fromString(instanceId).toString() == instanceId.lowercase()
    } catch (_: IllegalArgumentException) {
        false
    }

    private fun save(metadata: PackageMeta) {
        require(isValidInstanceId(metadata.instanceId)) { "Invalid instance id" }
        val directory = ensureDirectory(File(virtualRoot, "instances"))
        val destination = File(directory, "${metadata.instanceId}.json")
        val temporary = File(directory, "${metadata.instanceId}.tmp")
        try {
            temporary.writeText(metadata.toJson().toString())
            if (destination.exists()) throw IOException("Metadata already exists: ${destination.name}")
            if (!temporary.renameTo(destination)) {
                throw IOException("Cannot commit metadata ${destination.name}")
            }
        } catch (error: Throwable) {
            temporary.delete()
            throw error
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
