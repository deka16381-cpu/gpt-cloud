package com.example.testrunner.framework

import android.content.Context
import android.os.Process
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

class VActivityManager(
    private val context: Context,
    private val metadata: PackageMeta
) {
    fun createProxy(): Any {
        val interfaceClass = Class.forName("android.app.IActivityManager")
        val loader = interfaceClass.classLoader ?: VActivityManager::class.java.classLoader
        return Proxy.newProxyInstance(loader, arrayOf(interfaceClass), Handler())
    }

    @Suppress("UNCHECKED_CAST")
    fun <T> asInterface(): T = createProxy() as T

    private inner class Handler : InvocationHandler {
        override fun invoke(proxy: Any, method: Method, args: Array<out Any?>?): Any? {
            return when (method.name) {
                "getCallingPackage" -> metadata.packageName
                "getCallingUid" -> Process.myUid()
                "toString" -> "VActivityManager(${metadata.packageName} host=${context.packageName})"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.firstOrNull()
                // MVP: упрощено, в полной версии — маршрутизация startActivity в virtual AMS.
                "startActivity", "startActivityInPackage" -> defaultValue(method.returnType)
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
