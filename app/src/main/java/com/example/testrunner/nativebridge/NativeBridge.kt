package com.example.testrunner.nativebridge

object NativeBridge {
    init {
        System.loadLibrary("tr-native")
    }

    external fun getPidByPackage(packageName: String): Int

    external fun readRemoteMemory(pid: Int, address: Long, size: Int): ByteArray?

    external fun writeRemoteMemory(pid: Int, address: Long, data: ByteArray): Boolean
}
