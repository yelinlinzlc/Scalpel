package com.scalpel.app

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scalpel.app.core.Engine
import com.scalpel.app.core.ExecResult
import com.scalpel.app.core.Privilege
import com.scalpel.app.core.RootState
import com.scalpel.app.core.Scripts
import com.scalpel.app.core.ShizukuState
import com.scalpel.app.data.AppDetail
import com.scalpel.app.data.AppIndex
import com.scalpel.app.data.AppInfo
import com.scalpel.app.data.CpuUsageTracker
import com.scalpel.app.data.DeviceState
import com.scalpel.app.data.FdInfo
import com.scalpel.app.data.MappedRegion
import com.scalpel.app.data.NetSummary
import com.scalpel.app.data.Parsers
import com.scalpel.app.data.PermissionEntry
import com.scalpel.app.data.ProcDetail
import com.scalpel.app.data.ProcInfo
import com.scalpel.app.data.ProcSummary
import com.scalpel.app.data.ShellRunResult
import com.scalpel.app.data.SocketInfo
import com.scalpel.app.data.SocketParser
import com.scalpel.app.data.StorageStat
import com.scalpel.app.data.SysInfoRow
import com.scalpel.app.data.ThreadInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val app: Application = application
    private val pm: PackageManager get() = app.packageManager
    private val prefs = app.getSharedPreferences("scalpel", Context.MODE_PRIVATE)

    // ------------------------------------------------------------- Privilege

    val root: StateFlow<RootState> = Privilege.root
    val shizuku: StateFlow<ShizukuState> = Privilege.shizuku
    val engine: StateFlow<Engine> = Privilege.engine
    val ignoreRoot: StateFlow<Boolean> = Privilege.ignoreRoot
    val checkingRoot: StateFlow<Boolean> = Privilege.checkingRoot

    // ------------------------------------------------------------- Processes

    private val _procs = MutableStateFlow<List<ProcInfo>>(emptyList())
    val procs: StateFlow<List<ProcInfo>> = _procs.asStateFlow()

    private val _procSummary = MutableStateFlow(ProcSummary())
    val procSummary: StateFlow<ProcSummary> = _procSummary.asStateFlow()

    private val _procError = MutableStateFlow<String?>(null)
    val procError: StateFlow<String?> = _procError.asStateFlow()

    private val procsMutex = Mutex()
    private var lastProcAt = 0L
    private var lastProcTicks: Map<Int, Long> = emptyMap()
    private val uidUsers = ConcurrentHashMap<Int, String>()

    /** pids we sent SIGSTOP to (pid -> startTime), so we can offer 解冻 even while the stop is still pending (OEM freezers). */
    private val frozenByUs = ConcurrentHashMap<Int, Long>()

    fun isFrozenByPid(pid: Int, startTime: Long): Boolean = frozenByUs[pid] == startTime

    // --------------------------------------------------------------- Network

    private val _sockets = MutableStateFlow<List<SocketInfo>>(emptyList())
    val sockets: StateFlow<List<SocketInfo>> = _sockets.asStateFlow()

    private val _netSummary = MutableStateFlow(NetSummary())
    val netSummary: StateFlow<NetSummary> = _netSummary.asStateFlow()

    private val _netError = MutableStateFlow<String?>(null)
    val netError: StateFlow<String?> = _netError.asStateFlow()

    private val netMutex = Mutex()

    // ------------------------------------------------------------------ Apps

    private val appsLock = Any()
    private var appsBase: List<AppInfo> = emptyList()

    @Volatile
    private var appIndex: AppIndex? = null

    private val _apps = MutableStateFlow<List<AppInfo>>(emptyList())
    val apps: StateFlow<List<AppInfo>> = _apps.asStateFlow()

    private val _appsLoaded = MutableStateFlow(false)
    val appsLoaded: StateFlow<Boolean> = _appsLoaded.asStateFlow()

    private val _appsRefreshing = MutableStateFlow(false)
    val appsRefreshing: StateFlow<Boolean> = _appsRefreshing.asStateFlow()

    private val appsMutex = Mutex()

    /**
     * System/preload apps we uninstalled for user 0. Most stay visible via `pm list packages -u`,
     * but some preloads (e.g. data-partition keyboard bundles) vanish from PackageManager entirely.
     * Keep our own record (persisted) so they still show under 已移除 and can be restored.
     */
    private val removedSys = ConcurrentHashMap<String, AppInfo>()

    private fun loadRemovedSys() {
        val set = prefs.getStringSet("removed_sys", emptySet<String>()).orEmpty()
        for (s in set) {
            val f = s.split("\u0001")
            if (f.size < 8) continue
            try {
                val a = AppInfo(
                    pkg = f[0],
                    uid = f[1].toInt(),
                    label = f[2],
                    isSystem = true,
                    enabled = false,
                    installed = false,
                    versionName = f[3],
                    versionCode = f[4].toLongOrNull() ?: 0L,
                    targetSdk = f[5].toIntOrNull() ?: 0,
                    minSdk = f[6].toIntOrNull() ?: 0,
                    apkPath = f[7],
                )
                removedSys[a.pkg] = a
            } catch (_: Throwable) {
            }
        }
    }

    private fun saveRemovedSys() {
        val set = removedSys.values.map {
            listOf(
                it.pkg, it.uid.toString(), it.label, it.versionName,
                it.versionCode.toString(), it.targetSdk.toString(), it.minSdk.toString(), it.apkPath,
            ).joinToString("\u0001")
        }.toSet()
        prefs.edit().putStringSet("removed_sys", set).apply()
    }

    // ---------------------------------------------------------------- Device

    private val _device = MutableStateFlow<DeviceState?>(null)
    val device: StateFlow<DeviceState?> = _device.asStateFlow()

    private val _sysRows = MutableStateFlow<List<SysInfoRow>>(emptyList())
    val sysRows: StateFlow<List<SysInfoRow>> = _sysRows.asStateFlow()

    private val _storage = MutableStateFlow<Pair<StorageStat, StorageStat>?>(null)
    val storage: StateFlow<Pair<StorageStat, StorageStat>?> = _storage.asStateFlow()

    private val deviceMutex = Mutex()
    private val cpuTracker = CpuUsageTracker()

    private val detailCpuSamples = ConcurrentHashMap<Int, Pair<Long, Long>>()

    init {
        loadRemovedSys()
        viewModelScope.launch(Dispatchers.IO) { buildSysRows() }
    }

    // ============================================================== Processes

    private fun resolveOwner(p: ProcInfo, idx: AppIndex?): Pair<String?, String?> {
        if (idx == null || p.isKernel) return null to null
        // Match by process name first (works for shared-uid system apps like com.android.settings too).
        val base = p.name.substringBefore(':')
        idx.byPkg[base]?.let { return it.pkg to it.label }
        if (p.uid >= 10000) idx.byUid[p.uid]?.firstOrNull()?.let { return it.pkg to it.label }
        return null to null
    }

    private fun withRunning(base: List<AppInfo>, procs: List<ProcInfo>): List<AppInfo> {
        val byUid = procs.asSequence().filter { it.isApp }.groupBy { it.uid }
        return base.map { a ->
            val ps = byUid[a.uid].orEmpty()
            if (ps.isEmpty()) {
                if (a.runningPids.isEmpty() && !a.frozen) a else a.copy(runningPids = emptyList(), runningMemKb = 0L, frozen = false)
            } else {
                a.copy(
                    runningPids = ps.map { it.pid },
                    runningMemKb = ps.sumOf { it.rssKb },
                    frozen = ps.all { it.state == 'T' },
                )
            }
        }
    }

    private fun publishRunning() {
        synchronized(appsLock) {
            if (appsBase.isEmpty()) return
            _apps.value = withRunning(appsBase, _procs.value)
        }
    }

    suspend fun refreshProcs() {
        if (!procsMutex.tryLock()) return
        try {
            if (appIndex == null && !_appsLoaded.value) {
                try {
                    ensureApps()
                } catch (_: Throwable) {
                }
            }
            val res = Privilege.exec(Scripts.procs, 12_000)
            val raw = Parsers.parseProcs(res.out)
            if (raw.isEmpty()) {
                _procError.value = res.err.ifBlank { res.text }.ifBlank { "读取进程列表失败" }
                return
            }
            _procError.value = null
            for (p in raw) {
                if (p.uid >= 0 && p.user != "?") {
                    val old = uidUsers[p.uid]
                    if (old == null || old.startsWith("u0_a") || old.startsWith("u10_a")) uidUsers[p.uid] = p.user
                }
            }
            val now = SystemClock.elapsedRealtime()
            val dt = now - lastProcAt
            val last = lastProcTicks
            val idx = appIndex
            val newTicks = HashMap<Int, Long>(raw.size)
            val enriched = raw.map { p ->
                newTicks[p.pid] = p.ticks
                val cpu = if (dt in 120..30_000) {
                    val lt = last[p.pid]
                    if (lt != null && p.ticks >= lt) {
                        (((p.ticks - lt).toDouble() / 100.0) / (dt / 1000.0) * 100.0).toFloat().coerceIn(0f, 1600f)
                    } else 0f
                } else 0f
                val (pkg, label) = resolveOwner(p, idx)
                p.copy(cpu = cpu, pkg = pkg, appLabel = label)
            }
            lastProcAt = now
            lastProcTicks = newTicks
            _procs.value = enriched
            if (frozenByUs.isNotEmpty()) {
                val starts = HashMap<Int, Long>(enriched.size)
                for (p in enriched) starts[p.pid] = p.startTime
                val it = frozenByUs.entries.iterator()
                while (it.hasNext()) {
                    val e = it.next()
                    if (starts[e.key] != e.value) it.remove()
                }
            }

            val mi = ActivityManager.MemoryInfo()
            (app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
            _procSummary.value = ProcSummary(
                total = enriched.size,
                appCount = enriched.count { it.isApp },
                systemCount = enriched.count { it.isSystem },
                kernelCount = enriched.count { it.isKernel },
                threadCount = enriched.sumOf { it.threads },
                cachedCount = enriched.count { it.isCached },
                cachedMemKb = enriched.sumOf { if (it.isCached) it.rssKb else 0L },
                memTotalKb = mi.totalMem / 1024,
                memAvailKb = mi.availMem / 1024,
                zombies = enriched.count { it.state == 'Z' },
                frozen = enriched.count { it.state == 'T' },
            )
            publishRunning()
        } finally {
            procsMutex.unlock()
        }
    }

    suspend fun killCachedProcs(): String {
        if (Privilege.engine.value != Engine.ROOT) {
            return "需要 Root 引擎：Shizuku(shell) 无权结束其他应用的进程"
        }
        val targets = _procs.value.filter { it.isCached }
        if (targets.isEmpty()) return "没有可清理的缓存进程"
        val pids = targets.joinToString(" ") { it.pid.toString() }
        val res = Privilege.exec("kill -9 $pids 2>&1", 10_000)
        val freed = targets.sumOf { it.rssKb }
        val extra = if (!res.ok && res.text.isNotBlank() && res.text != "(无输出)") "（部分失败：${res.text.lineSequence().first()}）" else ""
        delay(150)
        refreshProcs()
        return "已结束 ${targets.size} 个缓存进程，释放约 ${com.scalpel.app.ui.formatKb(freed)}$extra"
    }

    // ========================================================== Process detail

    suspend fun fetchProcDetail(pid: Int): ProcDetail {
        val res = Privilege.exec(Scripts.procDetail(pid), 10_000)
        val d = Parsers.parseProcDetail(pid, res.out)
        val stat = d.stat
        val cpu = if (stat != null) {
            val ticks = stat.utime + stat.stime
            val now = SystemClock.elapsedRealtime()
            val prev = detailCpuSamples.put(pid, ticks to now)
            if (prev != null) {
                val dt = now - prev.second
                if (dt in 100..30_000 && ticks >= prev.first) {
                    (((ticks - prev.first).toDouble() / 100.0) / (dt / 1000.0) * 100.0).toFloat().coerceIn(0f, 1600f)
                } else 0f
            } else 0f
        } else 0f
        return d.copy(cpu = cpu)
    }

    suspend fun fetchThreads(pid: Int): List<ThreadInfo> =
        Parsers.parseThreads(Privilege.exec(Scripts.procThreads(pid), 10_000).out)

    suspend fun fetchFds(pid: Int): List<FdInfo> =
        Parsers.parseFds(Privilege.exec(Scripts.procFds(pid), 10_000).out)

    suspend fun fetchMaps(pid: Int): List<MappedRegion> =
        Parsers.parseMaps(Privilege.exec(Scripts.procMaps(pid), 10_000).out)

    suspend fun fetchLog(pid: Int): String {
        val res = Privilege.exec(Scripts.procLog(pid), 12_000)
        val out = (res.out + "\n" + res.err).trim()
        return out.ifBlank { "(暂无日志输出)" }
    }

    suspend fun signalProc(pid: Int, sig: String): ExecResult {
        val res = Privilege.exec("kill -$sig $pid 2>&1", 8_000)
        if (res.ok) {
            when (sig) {
                "STOP" -> frozenByUs[pid] = _procs.value.firstOrNull { it.pid == pid }?.startTime ?: 0L
                "CONT" -> frozenByUs.remove(pid)
            }
        }
        return res
    }

    suspend fun forceStop(pkg: String): ExecResult = Privilege.exec("am force-stop $pkg 2>&1", 10_000)

    fun engineIsRoot(): Boolean = Privilege.engine.value == Engine.ROOT

    // ================================================================ Network

    suspend fun refreshSockets() {
        if (!netMutex.tryLock()) return
        try {
            if (_procs.value.isEmpty()) {
                try {
                    refreshProcs()
                } catch (_: Throwable) {
                }
            }
            val includeFd = Privilege.engine.value == Engine.ROOT
            val res = Privilege.exec(Scripts.sockets(includeFd), 15_000)
            if (res.out.isBlank()) {
                _netError.value = res.err.ifBlank { res.text }.ifBlank { "读取网络连接失败" }
                return
            }
            _netError.value = null
            val (raw, inodePids) = SocketParser.parse(res.out, includeFd)
            val list = SocketParser.resolve(raw, inodePids, HashMap(uidUsers), appIndex, _procs.value)
            _sockets.value = list
            _netSummary.value = NetSummary(
                total = list.size,
                established = list.count { it.isEstablished && !it.isUnix },
                listening = list.count { it.isListening && !it.isUnix },
                udp = list.count { it.proto.label.startsWith("UDP") },
                unix = list.count { it.isUnix },
            )
        } finally {
            netMutex.unlock()
        }
    }

    // =================================================================== Apps

    suspend fun ensureApps(force: Boolean = false) {
        if (_appsLoaded.value && !force) return
        appsMutex.withLock {
            if (_appsLoaded.value && !force) return
            _appsRefreshing.value = true
            try {
                loadAppsInternal()
            } finally {
                _appsRefreshing.value = false
            }
        }
    }

    private fun parsePkgSet(text: String?): Set<String> =
        text.orEmpty().lineSequence()
            .map { it.trim() }
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:").trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    private suspend fun loadAppsInternal() {
        val script = "echo '###I'; pm list packages --user 0 2>/dev/null; " +
            "echo '###D'; pm list packages -d --user 0 2>/dev/null; " +
            "echo '###U'; pm list packages -u --user 0 2>/dev/null"
        val res = Privilege.exec(script, 20_000)
        val sec = Parsers.splitSections("###X\n" + res.out)
        val installed = parsePkgSet(sec["I"])
        val disabled = parsePkgSet(sec["D"])
        val all = parsePkgSet(sec["U"])
        val names = LinkedHashSet<String>()
        if (installed.isNotEmpty()) {
            names.addAll(installed)
            names.addAll(disabled)
            names.addAll(all)
        } else {
            pm.getInstalledApplications(0).forEach { names.add(it.packageName) }
        }
        // Include system apps we removed earlier that PackageManager no longer remembers.
        names.addAll(removedSys.keys)
        val list = ArrayList<AppInfo>(names.size)
        for (pkg in names) {
            try {
                val ai = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                val pi = try {
                    pm.getPackageInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                } catch (_: Throwable) {
                    null
                }
                val label = ai.loadLabel(pm).toString().ifBlank { pkg }
                val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                val isInstalled = if (installed.isNotEmpty()) pkg in installed else true
                val enabled = if (installed.isNotEmpty()) pkg !in disabled else ai.enabled
                list.add(
                    AppInfo(
                        pkg = pkg,
                        uid = ai.uid,
                        label = label,
                        isSystem = isSystem,
                        enabled = enabled,
                        installed = isInstalled,
                        versionName = pi?.versionName.orEmpty(),
                        versionCode = pi?.longVersionCode ?: 0L,
                        targetSdk = ai.targetSdkVersion,
                        minSdk = ai.minSdkVersion,
                        apkPath = ai.sourceDir.orEmpty(),
                    )
                )
            } catch (_: Throwable) {
                removedSys[pkg]?.let { list.add(it) }
            }
        }
        // Drop stale records for apps that PackageManager reports as installed again.
        if (removedSys.isNotEmpty()) {
            val installedNow = list.filter { it.installed }.map { it.pkg }.toSet()
            if (removedSys.keys.removeAll(installedNow)) saveRemovedSys()
        }
        val coll = Collator.getInstance(Locale.CHINA)
        list.sortWith { a, b ->
            if (a.installed != b.installed) (if (a.installed) -1 else 1)
            else coll.compare(a.label, b.label)
        }
        synchronized(appsLock) {
            appsBase = list
            appIndex = AppIndex(list)
            _apps.value = withRunning(list, _procs.value)
            _appsLoaded.value = true
        }
    }

    fun findApp(pkg: String): AppInfo? = _apps.value.firstOrNull { it.pkg == pkg } ?: appsBase.firstOrNull { it.pkg == pkg }

    fun uidUserName(uid: Int): String = uidUsers[uid] ?: when (uid) {
        0 -> "root"
        1000 -> "system"
        else -> "uid $uid"
    }

    suspend fun fetchAppDetail(pkg: String): AppDetail? {
        return withContext(Dispatchers.IO) {
            try {
                val ai = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                val pi = try {
                    pm.getPackageInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                } catch (_: Throwable) {
                    null
                }
                val base = findApp(pkg)
                val label = ai.loadLabel(pm).toString().ifBlank { pkg }
                val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                val running = _procs.value.filter { it.uid == ai.uid && it.isApp }
                AppDetail(
                    pkg = pkg,
                    uid = ai.uid,
                    label = label,
                    isSystem = isSystem,
                    enabled = base?.enabled ?: ai.enabled,
                    installed = base?.installed ?: true,
                    versionName = pi?.versionName.orEmpty(),
                    versionCode = pi?.longVersionCode ?: 0L,
                    targetSdk = ai.targetSdkVersion,
                    minSdk = ai.minSdkVersion,
                    apkPath = ai.sourceDir.orEmpty(),
                    firstInstallTime = pi?.firstInstallTime ?: 0L,
                    lastUpdateTime = pi?.lastUpdateTime ?: 0L,
                    permissionsDeclared = pi?.requestedPermissions?.size ?: 0,
                    running = running,
                    dataDir = ai.dataDir.orEmpty(),
                    abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
                )
            } catch (_: Throwable) {
                // PackageManager forgot this package (e.g. preload removed for user 0): use our cached record.
                removedSys[pkg]?.let { a ->
                    AppDetail(
                        pkg = a.pkg,
                        uid = a.uid,
                        label = a.label,
                        isSystem = true,
                        enabled = false,
                        installed = false,
                        versionName = a.versionName,
                        versionCode = a.versionCode,
                        targetSdk = a.targetSdk,
                        minSdk = a.minSdk,
                        apkPath = a.apkPath,
                        firstInstallTime = 0L,
                        lastUpdateTime = 0L,
                        permissionsDeclared = 0,
                        running = emptyList(),
                        dataDir = "",
                        abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty(),
                    )
                }
            }
        }
    }

    suspend fun setAppEnabled(pkg: String, enabled: Boolean): ExecResult {
        val cmd = if (enabled) "pm enable --user 0 $pkg 2>&1" else "pm disable-user --user 0 $pkg 2>&1"
        val r = Privilege.exec(cmd, 12_000)
        delay(120)
        ensureApps(true)
        refreshProcs()
        return r
    }

    suspend fun clearAppData(pkg: String): ExecResult {
        val r = Privilege.exec("pm clear --user 0 $pkg 2>&1", 15_000)
        delay(120)
        refreshProcs()
        return r
    }

    suspend fun uninstallApp(pkg: String, system: Boolean): ExecResult {
        val cmd = if (system) "pm uninstall --user 0 $pkg 2>&1" else "pm uninstall $pkg 2>&1"
        val r = Privilege.exec(cmd, 25_000)
        if (r.ok && system) {
            findApp(pkg)?.let {
                removedSys[pkg] = it.copy(installed = false, enabled = false)
                saveRemovedSys()
            }
        }
        delay(200)
        ensureApps(true)
        refreshProcs()
        return r
    }

    suspend fun restoreApp(pkg: String): ExecResult {
        val r = Privilege.exec("pm install-existing --user 0 $pkg 2>&1", 20_000)
        if (r.ok) {
            removedSys.remove(pkg)
            saveRemovedSys()
        }
        delay(200)
        ensureApps(true)
        refreshProcs()
        return r
    }

    suspend fun exportApk(pkg: String): ExecResult {
        if (Privilege.engine.value != Engine.ROOT) return ExecResult(-1, "", "导出 APK 需要 Root 引擎")
        val pathRes = Privilege.exec("pm path $pkg 2>/dev/null | head -n 1", 8_000)
        val apk = pathRes.out.lineSequence().map { it.trim() }.firstOrNull { it.startsWith("package:") }
            ?.removePrefix("package:")?.trim()
        if (apk.isNullOrEmpty()) return ExecResult(-1, "", "未找到 APK 路径")
        val app = findApp(pkg)
        val ver = (app?.versionName.orEmpty()).replace(Regex("[^A-Za-z0-9._-]"), "_")
        val dest = "/sdcard/Download/Scalpel/${pkg}-${ver.ifEmpty { "v" + (app?.versionCode ?: 0L) }}.apk"
        val cmd = "mkdir -p /sdcard/Download/Scalpel 2>&1; cp '$apk' '$dest' 2>&1; " +
            "if [ -f '$dest' ]; then chmod 644 '$dest' 2>/dev/null; echo \"EXPORTED:$dest\"; else echo EXPORT_FAILED; fi"
        val r = Privilege.exec(cmd, 20_000)
        val line = r.out.lineSequence().firstOrNull { it.startsWith("EXPORTED:") }
        return if (line != null) {
            ExecResult(0, "已导出到 ${line.removePrefix("EXPORTED:")}")
        } else {
            ExecResult(-1, r.out, r.err.ifBlank { "导出失败" })
        }
    }

    suspend fun fetchPermissions(pkg: String): List<PermissionEntry> {
        val res = Privilege.exec("dumpsys package $pkg 2>/dev/null", 15_000)
        return Parsers.parseRuntimePermissions(res.out)
    }

    suspend fun setPermission(pkg: String, perm: String, grant: Boolean): ExecResult {
        val cmd = if (grant) "pm grant --user 0 $pkg $perm 2>&1" else "pm revoke --user 0 $pkg $perm 2>&1"
        return Privilege.exec(cmd, 12_000)
    }

    // ================================================================= Device

    private suspend fun buildSysRows() {
        val rows = ArrayList<SysInfoRow>()
        rows.add(SysInfoRow("设备", "${Build.MANUFACTURER} ${Build.MODEL}"))
        rows.add(SysInfoRow("系统", "Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})"))
        rows.add(SysInfoRow("内核", System.getProperty("os.version") ?: "-"))
        rows.add(SysInfoRow("ABI", Build.SUPPORTED_ABIS.joinToString(", ")))
        rows.add(SysInfoRow("安全补丁", Build.VERSION.SECURITY_PATCH ?: "-"))
        rows.add(SysInfoRow("构建号", Build.DISPLAY ?: "-"))
        rows.add(SysInfoRow("指纹", Build.FINGERPRINT ?: "-"))
        _sysRows.value = rows
    }

    private data class BatterySnap(
        val level: Int,
        val status: String,
        val tempC: Float,
        val voltageV: Float,
        val currentMa: Int,
        val health: String,
    )

    private fun batterySnapshot(): BatterySnap {
        val bm = app.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val intent = try {
            app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Throwable) {
            null
        }
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        var pct = if (level >= 0 && scale > 0) level * 100 / scale else -1
        if (pct < 0) {
            pct = try {
                bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            } catch (_: Throwable) {
                -1
            }
        }
        val statusInt = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val status = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "充电中"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "放电中"
            BatteryManager.BATTERY_STATUS_FULL -> "已充满"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "未充电"
            else -> "未知"
        }
        val tempC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val voltageV = (intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000f
        val healthInt = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
        val health = when (healthInt) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "良好"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "过热"
            BatteryManager.BATTERY_HEALTH_DEAD -> "损坏"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "过压"
            BatteryManager.BATTERY_HEALTH_COLD -> "过冷"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "未知故障"
            else -> "未知"
        }
        val curUa = try {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: 0
        } catch (_: Throwable) {
            0
        }
        val curMa = if (curUa == Int.MIN_VALUE || curUa == 0) 0 else curUa / 1000
        return BatterySnap(pct, status, tempC, voltageV, curMa, health)
    }

    private fun statFs(path: String): StorageStat {
        return try {
            val sf = StatFs(path)
            StorageStat(sf.totalBytes, sf.availableBytes)
        } catch (_: Throwable) {
            StorageStat(0, 0)
        }
    }

    suspend fun refreshDevice() {
        if (!deviceMutex.tryLock()) return
        try {
            val res = Privilege.exec(Scripts.device, 10_000)
            val out = res.out
            if (out.isBlank()) return
            val parsed = Parsers.parseDevice(out, cpuTracker)
            val b = batterySnapshot()
            _device.value = parsed.copy(
                batteryLevel = b.level,
                batteryStatus = b.status,
                batteryTempC = b.tempC,
                batteryVoltageV = b.voltageV,
                batteryCurrentMa = b.currentMa,
                batteryHealth = b.health,
            )
            _storage.value = statFs(Environment.getDataDirectory().path) to statFs(Environment.getExternalStorageDirectory().path)
        } finally {
            deviceMutex.unlock()
        }
    }

    suspend fun setGovernor(gov: String): ExecResult {
        if (Privilege.engine.value != Engine.ROOT) return ExecResult(-1, "", "调整调度器需要 Root 引擎")
        Privilege.exec(
            "for f in /sys/devices/system/cpu/cpufreq/policy*/scaling_governor /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; " +
                "do [ -f \"\$f\" ] && echo $gov > \"\$f\" 2>/dev/null; done; echo applied",
            8_000,
        )
        delay(160)
        refreshDevice()
        val cur = _device.value?.policies?.map { it.governor }?.filter { it.isNotEmpty() }.orEmpty()
        return if (cur.any { it == gov }) {
            ExecResult(0, "已切换调度器为 $gov（当前 ${cur.distinct().joinToString(" / ")}）")
        } else {
            ExecResult(-1, "", "写入被内核拒绝，当前仍为 ${cur.distinct().joinToString(" / ").ifEmpty { "未知" }}")
        }
    }

    suspend fun setSelinux(enforcing: Boolean): ExecResult {
        if (Privilege.engine.value != Engine.ROOT) return ExecResult(-1, "", "切换 SELinux 需要 Root 引擎")
        val r = Privilege.exec("setenforce ${if (enforcing) 1 else 0} 2>&1; getenforce 2>&1", 8_000)
        val last = r.out.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.lastOrNull().orEmpty()
        val ok = last.equals(if (enforcing) "Enforcing" else "Permissive", ignoreCase = true)
        delay(100)
        refreshDevice()
        return if (ok) ExecResult(0, "SELinux 已切换为 $last") else ExecResult(-1, r.out, "切换失败（可能被内核或 Root 方案限制）")
    }

    // =============================================================== Terminal

    private fun shQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"

    suspend fun runShell(raw: String, cwd: String): ShellRunResult {
        val start = SystemClock.elapsedRealtime()
        val cmd = raw.trim()
        if (cmd.isEmpty()) return ShellRunResult(0, "", cwd, 0, false)
        val cdMatch = Regex("^cd(?:\\s+(.*))?$").matchEntire(cmd)
        if (cdMatch != null) {
            val arg = cdMatch.groupValues[1].trim().ifEmpty { "~" }
            val res = Privilege.exec("cd ${shQuote(cwd)} 2>/dev/null; cd $arg 2>/dev/null && pwd", 8_000)
            val newCwd = res.out.lineSequence().map { it.trim() }.lastOrNull { it.startsWith("/") }
            val dur = SystemClock.elapsedRealtime() - start
            return if (newCwd != null) ShellRunResult(0, "", newCwd, dur, false)
            else ShellRunResult(1, "cd: $arg: 目录不存在或不可进入", cwd, dur, false)
        }
        val script = "cd ${shQuote(cwd)} 2>/dev/null; timeout 20 sh -c ${shQuote(cmd)} 2>&1; echo \"__SC_EXIT__=\$?\""
        val res = Privilege.exec(script, 28_000)
        val dur = SystemClock.elapsedRealtime() - start
        val lines = res.out.lines().toMutableList()
        var code: Int? = null
        val idx = lines.indexOfLast { it.startsWith("__SC_EXIT__=") }
        if (idx >= 0) {
            code = lines[idx].removePrefix("__SC_EXIT__=").trim().toIntOrNull()
            lines.removeAt(idx)
        }
        var output = lines.joinToString("\n").trimEnd('\n')
        if (output.isBlank() && res.err.isNotBlank()) output = res.err.trim()
        val finalCode = code ?: res.code
        val timedOut = finalCode == 124
        return ShellRunResult(
            code = finalCode,
            output = output,
            cwd = cwd,
            durationMs = dur,
            timedOut = timedOut,
        )
    }

    // ============================================================== Privilege

    suspend fun recheckRoot(): RootState = Privilege.checkRoot()

    fun requestShizukuPermission() = Privilege.requestShizukuPermission()

    fun refreshShizukuState() = Privilege.refreshShizuku()

    suspend fun startShizukuViaRoot(): String = Privilege.startShizukuViaRoot()

    fun setIgnoreRoot(value: Boolean) = Privilege.setIgnoreRoot(value)
}
