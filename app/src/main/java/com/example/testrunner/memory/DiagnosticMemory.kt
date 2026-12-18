package com.example.testrunner.memory

import android.os.Binder
import android.os.Process
import android.util.Log
import com.example.testrunner.nativebridge.NativeBridge
import java.io.IOException

class DiagnosticMemory {
    fun readMemory(pid: Int, address: Long, size: Int): ByteArray {
        validateRequest(pid, address, size)
        checkCallingUid()
        if (size == 0) return ByteArray(0)
        Log.d(TAG, "read pid=$pid address=0x${address.toString(16)} size=$size")
        return try {
            NativeBridge.readRemoteMemory(pid, address, size)
                ?: throw IOException("Native read failed for pid=$pid; possible EACCES/EPERM")
        } catch (error: Exception) {
            Log.w(TAG, "Memory read rejected or failed for pid=$pid", error)
            throw error
        }
    }

    fun writeMemory(pid: Int, address: Long, data: ByteArray): Boolean {
        validateRequest(pid, address, data.size)
        checkCallingUid()
        Log.d(TAG, "write pid=$pid address=0x${address.toString(16)} size=${data.size}")
        val written = NativeBridge.writeRemoteMemory(pid, address, data)
        if (!written) Log.w(TAG, "Memory write failed for pid=$pid; possible EACCES/EPERM")
        return written
    }

    fun scanMemory(pid: Int, address: Long, size: Int, pattern: ByteArray): List<Long> {
        validateRequest(pid, address, size, MAX_SCAN_SIZE)
        checkCallingUid()
        require(pattern.isNotEmpty()) { "Scan pattern must not be empty" }
        require(size <= MAX_SCAN_SIZE) { "Scan size exceeds $MAX_SCAN_SIZE bytes" }
        if (pattern.size > size) return emptyList()

        val matches = mutableListOf<Long>()
        var currentAddress = address
        var remaining = size
        var buffer = ByteArray(0)
        var bufferStart = address
        var previousEnd: Long? = null

        while (remaining > 0) {
            val count = minOf(SCAN_CHUNK_SIZE, remaining)
            val chunk = readMemory(pid, currentAddress, count)
            val combined = buffer + chunk
            val combinedStart = bufferStart
            var offset = 0
            while (offset <= combined.size - pattern.size) {
                val found = indexOf(combined, pattern, offset)
                if (found < 0) break
                val absoluteAddress = combinedStart + found
                val end = previousEnd
                if (end == null || absoluteAddress + pattern.size > end) {
                    matches += absoluteAddress
                }
                offset = found + 1
            }

            val chunkEnd = currentAddress + count
            previousEnd = chunkEnd
            val keep = minOf(pattern.size - 1, combined.size)
            buffer = if (keep == 0) {
                ByteArray(0)
            } else {
                combined.copyOfRange(combined.size - keep, combined.size)
            }
            bufferStart = chunkEnd - keep
            currentAddress += count
            remaining -= count
        }
        return matches
    }

    private fun validateRequest(
        pid: Int,
        address: Long,
        size: Int,
        maximumSize: Int = MAX_TRANSFER_SIZE
    ) {
        require(pid > 0) { "pid must be positive" }
        require(address >= 0) { "address must be non-negative" }
        require(size >= 0 && size <= maximumSize) {
            "size must be between 0 and $maximumSize"
        }
        require(size.toLong() <= Long.MAX_VALUE - address) { "address range overflows" }
    }

    private fun checkCallingUid() {
        val callingUid = Binder.getCallingUid()
        val runnerUid = Process.myUid()
        if (callingUid != runnerUid) {
            Log.w(TAG, "Rejected caller UID $callingUid; runner UID is $runnerUid")
            throw SecurityException("DiagnosticMemory is restricted to the runner UID")
        }
    }

    private fun indexOf(data: ByteArray, pattern: ByteArray, start: Int): Int {
        for (index in start..data.size - pattern.size) {
            var matched = true
            for (patternIndex in pattern.indices) {
                if (data[index + patternIndex] != pattern[patternIndex]) {
                    matched = false
                    break
                }
            }
            if (matched) return index
        }
        return -1
    }

    private companion object {
        const val TAG = "DiagnosticMemory"
        const val MAX_TRANSFER_SIZE = 16 * 1024 * 1024
        const val MAX_SCAN_SIZE = 64 * 1024 * 1024
        const val SCAN_CHUNK_SIZE = 1024 * 1024
    }
}
