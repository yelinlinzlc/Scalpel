package com.scalpel.app.data

// ------------------------------------------------------------------ Processes

enum class ProcType { APP, SYSTEM, KERNEL }

data class ProcInfo(
    val pid: Int,
    val ppid: Int,
    val state: Char,
    val threads: Int,
    val nice: Int,
    val startTime: Long,
    val utime: Long,
    val stime: Long,
    val rssPages: Long,
    val vsize: Long,
    val oomAdj: Int,
    val selinux: String,
    val comm: String,
    val uid: Int,
    val user: String,
    val name: String,
    val pkg: String? = null,
    val appLabel: String? = null,
    val cpu: Float = 0f,
    val isKernel: Boolean = false,
) {
    val rssKb: Long get() = rssPages * 4L
    val ticks: Long get() = utime + stime
    val isApp: Boolean get() = uid >= 10000 && !isKernel
    val isCached: Boolean get() = isApp && oomAdj >= 700
    val isSystem: Boolean get() = !isApp && !isKernel
    val displayName: String get() = appLabel ?: name.ifEmpty { comm }
    val type: ProcType get() = when {
        isKernel -> ProcType.KERNEL
        isApp -> ProcType.APP
        else -> ProcType.SYSTEM
    }
}

data class ProcSummary(
    val total: Int = 0,
    val appCount: Int = 0,
    val systemCount: Int = 0,
    val kernelCount: Int = 0,
    val threadCount: Int = 0,
    val cachedCount: Int = 0,
    val cachedMemKb: Long = 0,
    val memTotalKb: Long = 0,
    val memAvailKb: Long = 0,
    val zombies: Int = 0,
    val frozen: Int = 0,
)

data class StatInfo(
    val state: Char,
    val ppid: Int,
    val utime: Long,
    val stime: Long,
    val nice: Int,
    val threads: Int,
    val startTime: Long,
    val vsizeBytes: Long,
    val rssPages: Long,
)

data class ProcDetail(
    val pid: Int,
    val stat: StatInfo? = null,
    val status: Map<String, String> = emptyMap(),
    val cmdline: String = "",
    val cgroup: List<String> = emptyList(),
    val smaps: Map<String, Long> = emptyMap(),
    val oomAdj: Int? = null,
    val ctx: String = "",
    val environ: List<String> = emptyList(),
    val cpu: Float = 0f,
    val valid: Boolean = true,
)

data class ThreadInfo(
    val tid: Int,
    val comm: String,
    val state: Char,
    val utime: Long,
    val stime: Long,
    val nice: Int,
)

data class FdInfo(val fd: String, val target: String) {
    val kind: String
        get() = when {
            target.startsWith("socket:") -> "socket"
            target.startsWith("/dev/") -> "dev"
            target.startsWith("anon_inode:") -> "anon"
            target.startsWith("/memfd:") -> "memfd"
            target.startsWith("/") -> "file"
            target.startsWith("pipe:") -> "pipe"
            else -> "other"
        }
}

data class MappedRegion(val path: String, val sizeKb: Long, val count: Int)

// ------------------------------------------------------------------- Network

enum class Proto(val label: String) { TCP("TCP"), TCP6("TCP6"), UDP("UDP"), UDP6("UDP6"), UNIX("UNIX") }

data class SocketInfo(
    val key: String,
    val proto: Proto,
    val stateLabel: String,
    val stateGroup: String,
    val local: String,
    val remote: String,
    val localPort: Int,
    val remotePort: Int,
    val uid: Int,
    val inode: Long,
    val unixPath: String? = null,
    val pids: List<Int> = emptyList(),
    val ownerLabel: String = "",
    val ownerPkg: String? = null,
    val ownerUser: String = "",
    val txQueue: Long = 0,
    val rxQueue: Long = 0,
) {
    val isListening: Boolean get() = stateGroup == "LISTEN"
    val isEstablished: Boolean get() = stateGroup == "ESTABLISHED"
    val isUnix: Boolean get() = proto == Proto.UNIX
}

data class NetSummary(
    val total: Int = 0,
    val established: Int = 0,
    val listening: Int = 0,
    val udp: Int = 0,
    val unix: Int = 0,
)

// ---------------------------------------------------------------------- Apps

data class AppInfo(
    val pkg: String,
    val uid: Int,
    val label: String,
    val isSystem: Boolean,
    val enabled: Boolean,
    val installed: Boolean,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val apkPath: String,
    val runningPids: List<Int> = emptyList(),
    val runningMemKb: Long = 0,
    val frozen: Boolean = false,
) {
    val isRunning: Boolean get() = runningPids.isNotEmpty()
}

class AppIndex(val apps: List<AppInfo>) {
    val byPkg: Map<String, AppInfo> = apps.associateBy { it.pkg }
    val byUid: Map<Int, List<AppInfo>> = apps.groupBy { it.uid }
    val labelByUid: Map<Int, String> = apps.groupBy { it.uid }.mapValues { it.value.first().label }
}

data class PermissionEntry(
    val name: String,
    val shortName: String,
    val label: String,
    val granted: Boolean,
    val flags: String,
)

// -------------------------------------------------------------------- Device

data class MemInfo(
    val totalKb: Long = 0,
    val availableKb: Long = 0,
    val freeKb: Long = 0,
    val buffersKb: Long = 0,
    val cachedKb: Long = 0,
    val swapTotalKb: Long = 0,
    val swapFreeKb: Long = 0,
    val anonKb: Long = 0,
    val kernelKb: Long = 0,
)

data class CpuPolicy(
    val id: String,
    val cores: List<Int>,
    val curKhz: Long,
    val minKhz: Long,
    val maxKhz: Long,
    val hwMaxKhz: Long,
    val governor: String,
    val availGovernors: List<String>,
    val usage: Int = 0,
)

data class ThermalZone(val type: String, val tempC: Float)

data class DeviceState(
    val loaded: Boolean = false,
    val mem: MemInfo = MemInfo(),
    val policies: List<CpuPolicy> = emptyList(),
    val perCoreUsage: Map<Int, Int> = emptyMap(),
    val totalCpuUsage: Int = 0,
    val loads: List<Float> = emptyList(),
    val uptimeSec: Long = 0,
    val thermal: List<ThermalZone> = emptyList(),
    val selinux: String = "-",
    val coreCount: Int = 0,
    // battery (from Android framework)
    val batteryLevel: Int = -1,
    val batteryStatus: String = "-",
    val batteryTempC: Float = 0f,
    val batteryVoltageV: Float = 0f,
    val batteryCurrentMa: Int = 0,
    val batteryHealth: String = "-",
)

data class StorageStat(val totalBytes: Long, val freeBytes: Long) {
    val usedBytes: Long get() = (totalBytes - freeBytes).coerceAtLeast(0)
    val usedFraction: Float get() = if (totalBytes > 0) usedBytes.toFloat() / totalBytes else 0f
}

data class SysInfoRow(val label: String, val value: String, val mono: Boolean = true)

// ------------------------------------------------------------------- Extras

data class AppDetail(
    val pkg: String,
    val uid: Int,
    val label: String,
    val isSystem: Boolean,
    val enabled: Boolean,
    val installed: Boolean,
    val versionName: String,
    val versionCode: Long,
    val targetSdk: Int,
    val minSdk: Int,
    val apkPath: String,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val permissionsDeclared: Int,
    val running: List<ProcInfo>,
    val dataDir: String,
    val abi: String,
)

data class ShellRunResult(
    val code: Int,
    val output: String,
    val cwd: String,
    val durationMs: Long,
    val timedOut: Boolean,
)
