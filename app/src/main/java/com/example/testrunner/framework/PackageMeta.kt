package com.example.testrunner.framework

import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import org.json.JSONObject
import java.io.File

data class PackageMeta(
    val instanceId: String,
    val packageName: String,
    val versionName: String?,
    val versionCode: Long,
    val apkPath: String,
    val dataDir: String
) {
    val apkFile: File
        get() = File(apkPath)

    val dataFile: File
        get() = File(dataDir)

    fun toJson(): JSONObject = JSONObject()
        .put("instanceId", instanceId)
        .put("packageName", packageName)
        .put("versionName", versionName ?: JSONObject.NULL)
        .put("versionCode", versionCode)
        .put("apkPath", apkPath)
        .put("dataDir", dataDir)

    fun toPackageInfo(): PackageInfo = PackageInfo().apply {
        packageName = this@PackageMeta.packageName
        versionName = this@PackageMeta.versionName
        applyVersionCode(this, this@PackageMeta.versionCode)
        applicationInfo = ApplicationInfo().apply {
            packageName = this@PackageMeta.packageName
            sourceDir = this@PackageMeta.apkPath
            publicSourceDir = this@PackageMeta.apkPath
        }
    }

    @Suppress("DEPRECATION")
    private fun applyVersionCode(target: PackageInfo, value: Long) {
        try {
            target.javaClass.getField("versionCodeLong").setLong(target, value)
        } catch (_: Exception) {
            target.versionCode = value.toInt()
        }
    }

    companion object {
        @Suppress("DEPRECATION")
        fun readVersionCode(packageInfo: PackageInfo): Long = try {
            packageInfo.javaClass.getField("versionCodeLong").getLong(packageInfo)
        } catch (_: Exception) {
            packageInfo.versionCode.toLong()
        }

        fun fromJson(json: JSONObject): PackageMeta = PackageMeta(
            instanceId = json.getString("instanceId"),
            packageName = json.getString("packageName"),
            versionName = if (json.has("versionName") && !json.isNull("versionName")) {
                json.getString("versionName")
            } else {
                null
            },
            versionCode = json.getLong("versionCode"),
            apkPath = json.getString("apkPath"),
            dataDir = json.getString("dataDir")
        )
    }
}
