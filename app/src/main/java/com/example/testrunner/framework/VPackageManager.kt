package com.example.testrunner.framework

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

class VPackageManager(private val metadata: PackageMeta) {
    fun createProxy(): Any {
        val interfaceClass = Class.forName("android.content.pm.IPackageManager")
        val loader = interfaceClass.classLoader ?: VPackageManager::class.java.classLoader
        return Proxy.newProxyInstance(loader, arrayOf(interfaceClass), Handler())
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> asInterface(): T = createProxy() as T

    private inner class Handler : InvocationHandler {
        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            val requestedPackage = args?.firstOrNull { it is String } as? String
            val belongsToGuest = requestedPackage == null || requestedPackage == metadata.packageName
            return when (method.name) {
                "getPackageInfo" -> if (belongsToGuest) metadata.toPackageInfo() else null
                "getApplicationInfo" -> if (belongsToGuest) {
                    metadata.toPackageInfo().applicationInfo
                } else {
                    null
                }
                "getPackagesForUid" -> arrayOf(metadata.packageName)
                "getNameForUid" -> metadata.packageName
                "toString" -> "VPackageManager(${metadata.packageName})"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.firstOrNull()
                // MVP: упрощено, в полной версии — полный виртуальный PMS и split APK.
                else -> defaultValue(method.returnType)
            }
        }
    }

    private fun defaultValue(type: Class<*>): Any? = when (type) {
        java.lang.Boolean.TYPE -> false
        java.lang.Byte.TYPE -> 0.toByte()
        java.lang.Short.TYPE -> 0.toShort()
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        java.lang.Character.TYPE -> '\u0000'
        else -> null
    }
}

object PackageManagerCompat {
    fun readArchive(context: Context, apkPath: String): PackageInfo? {
        // MVP: упрощено, в полной версии — PackageParser/ApplicationPackageManager compatibility
        // через AndroidHiddenApiBypass; здесь используется только публичный archive API.
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(
                apkPath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_ACTIVITIES.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(
                apkPath,
                PackageManager.GET_ACTIVITIES
            )
        }
    }
}
