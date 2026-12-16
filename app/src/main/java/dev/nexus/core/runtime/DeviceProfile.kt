package dev.nexus.core.runtime

import android.app.ActivityManager
import android.content.Context
import android.os.Build

data class DeviceProfile(
    val supportedAbis: List<String>,
    val isArm64: Boolean,
    val totalMemoryMb: Long,
    val availableMemoryMb: Long,
    val recommendedHeapMb: Int,
    val sdkInt: Int
) {
    companion object {
        fun detect(context: Context): DeviceProfile {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memory = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(memory)
            val totalMb = memory.totalMem / (1024L * 1024L)
            val availableMb = memory.availMem / (1024L * 1024L)
            val heapLimit = (Runtime.getRuntime().maxMemory() / (1024L * 1024L)).toInt()
            val safeBudget = (totalMb * 0.35).toInt().coerceAtLeast(256)
            return DeviceProfile(
                supportedAbis = Build.SUPPORTED_ABIS.toList(),
                isArm64 = Build.SUPPORTED_64_BIT_ABIS.any { it == "arm64-v8a" },
                totalMemoryMb = totalMb,
                availableMemoryMb = availableMb,
                recommendedHeapMb = minOf(heapLimit, safeBudget).coerceAtLeast(256),
                sdkInt = Build.VERSION.SDK_INT
            )
        }
    }
}
