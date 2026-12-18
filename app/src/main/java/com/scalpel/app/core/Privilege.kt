package com.scalpel.app.core

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.scalpel.app.BuildConfig
import com.scalpel.app.IUserService
import com.scalpel.app.ShizukuUserService
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

enum class Engine { NONE, ROOT, SHIZUKU }

data class RootState(
    val checked: Boolean = false,
    val available: Boolean = false,
    val uid: Int = -1,
    val context: String = "-",
    val manager: String = "-",
    val managerVersion: String = "",
    val selinux: String = "-",
)

data class ShizukuState(
    val installed: Boolean = false,
    val running: Boolean = false,
    val authorized: Boolean = false,
    val version: Int = -1,
    val uid: Int = -1,
    val selinux: String = "",
    val denied: Boolean = false,
    val binding: Boolean = false,
)

/**
 * Dual privilege engine: Root (libsu) is preferred, Shizuku (user service) is the fallback.
 * All system commands in the app go through [exec].
 */
object Privilege {
    private const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    private const val REQ_SHIZUKU_PERMISSION = 4201

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _root = MutableStateFlow(RootState())
    val root: StateFlow<RootState> = _root.asStateFlow()

    private val _shizuku = MutableStateFlow(ShizukuState())
    val shizuku: StateFlow<ShizukuState> = _shizuku.asStateFlow()

    private val _ignoreRoot = MutableStateFlow(false)
    val ignoreRoot: StateFlow<Boolean> = _ignoreRoot.asStateFlow()

    private val _engine = MutableStateFlow(Engine.NONE)
    val engine: StateFlow<Engine> = _engine.asStateFlow()

    private val _checkingRoot = MutableStateFlow(false)
    val checkingRoot: StateFlow<Boolean> = _checkingRoot.asStateFlow()

    private var appCtx: Context? = null
    private var initialized = false

    @Volatile
    private var shell: Shell? = null

    @Volatile
    private var userService: IUserService? = null

    private val bindMutex = Mutex()
    private var bindDeferred: CompletableDeferred<Boolean>? = null
    private val rootMutex = Mutex()

    private val rootInfoScript = """
        echo "CTX=$(cat /proc/self/attr/current 2>/dev/null)"
        echo "SEL=$(getenforce 2>/dev/null)"
        echo "KSU=$(ls -d /data/adb/ksu 2>/dev/null)"
        echo "MAGISK=$(ls -d /data/adb/magisk 2>/dev/null)"
        echo "AP=$(ls -d /data/adb/ap 2>/dev/null)"
        echo "KSVER=$(ksud -V 2>/dev/null | head -n 1)"
        echo "MAGVER=$(magisk -v 2>/dev/null | head -n 1)"
        echo "APVER=$(apd -V 2>/dev/null | head -n 1)"
    """.trimIndent().replace("\n", "; ")

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        val app = context.applicationContext
        appCtx = app
        val prefs = app.getSharedPreferences("scalpel", Context.MODE_PRIVATE)
        _ignoreRoot.value = prefs.getBoolean("ignore_root", false)

        try {
            Shizuku.addBinderReceivedListenerSticky { refreshShizuku() }
            Shizuku.addBinderDeadListener { onShizukuDead() }
            Shizuku.addRequestPermissionResultListener { _, grantResult ->
                _shizuku.update {
                    it.copy(
                        authorized = grantResult == PackageManager.PERMISSION_GRANTED,
                        denied = grantResult != PackageManager.PERMISSION_GRANTED,
                    )
                }
                refreshShizuku()
            }
        } catch (_: Throwable) {
        }

        refreshShizuku()
        scope.launch { checkRoot() }
    }

    fun setIgnoreRoot(value: Boolean) {
        _ignoreRoot.value = value
        appCtx?.getSharedPreferences("scalpel", Context.MODE_PRIVATE)
            ?.edit()?.putBoolean("ignore_root", value)?.apply()
        recompute()
        if (value) scope.launch { ensureShizukuService() }
    }

    // ---------------------------------------------------------------- Root

    suspend fun checkRoot(): RootState {
        if (!rootMutex.tryLock()) {
            withTimeoutOrNull(30_000) { _root.first { it.checked } }
            return _root.value
        }
        try {
            return checkRootLocked()
        } finally {
            rootMutex.unlock()
        }
    }

    private suspend fun checkRootLocked(): RootState = withContext(Dispatchers.IO) {
        _checkingRoot.value = true
        try {
            var s = shell
            if (s != null && !s.isAlive) {
                shell = null
                s = null
            }
            if (s == null) {
                val fresh = try {
                    Shell.Builder.create().setTimeout(25).build()
                } catch (_: Throwable) {
                    null
                }
                if (fresh == null) {
                    val st = RootState(checked = true, available = false)
                    recompute(rootState = st)
                    _root.value = st
                    return@withContext st
                }
                val probe = runOn(fresh, "id", 25_000)
                if (probe.out.contains("uid=0")) {
                    shell = fresh
                    s = fresh
                } else {
                    try {
                        fresh.close()
                    } catch (_: Throwable) {
                    }
                }
            }
            if (s == null) {
                val st = RootState(checked = true, available = false)
                recompute(rootState = st)
                _root.value = st
                return@withContext st
            }
            val info = runOn(s, rootInfoScript, 8_000)
            val map = info.out.lineSequence()
                .mapNotNull { line ->
                    val i = line.indexOf('=')
                    if (i > 0) line.substring(0, i) to line.substring(i + 1).trim() else null
                }
                .toMap()
            val manager: String
            val managerVer: String
            when {
                !map["KSU"].isNullOrEmpty() -> {
                    manager = "KernelSU"
                    managerVer = map["KSVER"].orEmpty()
                }
                !map["MAGISK"].isNullOrEmpty() -> {
                    manager = "Magisk"
                    managerVer = map["MAGVER"].orEmpty()
                }
                !map["AP"].isNullOrEmpty() -> {
                    manager = "APatch"
                    managerVer = map["APVER"].orEmpty()
                }
                else -> {
                    manager = "su"
                    managerVer = ""
                }
            }
            val st = RootState(
                checked = true,
                available = true,
                uid = 0,
                context = map["CTX"].orEmpty().ifEmpty { "-" },
                manager = manager,
                managerVersion = managerVer,
                selinux = map["SEL"].orEmpty().ifEmpty { "-" },
            )
            // Publish the engine before the state, so coroutines waiting on _root see the new engine.
            recompute(rootState = st)
            _root.value = st
            st
        } finally {
            _checkingRoot.value = false
        }
    }

    private fun runOn(s: Shell, cmd: String, timeoutMs: Long): ExecResult {
        val out = mutableListOf<String>()
        val err = mutableListOf<String>()
        return try {
            val future = s.newJob().add(cmd).to(out, err).enqueue()
            val r = future.get(timeoutMs, TimeUnit.MILLISECONDS)
            ExecResult(r.code, out.joinToString("\n"), err.joinToString("\n"))
        } catch (_: TimeoutException) {
            ExecResult(-2, out.joinToString("\n"), "命令超时")
        } catch (t: Throwable) {
            ExecResult(-1, out.joinToString("\n"), t.message ?: t.javaClass.simpleName)
        }
    }

    // ------------------------------------------------------------- Shizuku

    fun refreshShizuku() {
        val ctx = appCtx ?: return
        val installed = try {
            ctx.packageManager.getPackageInfo(SHIZUKU_PKG, 0)
            true
        } catch (_: Throwable) {
            false
        }
        val running = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        var version = -1
        var authorized = false
        var uid = -1
        var sel = ""
        if (running) {
            try {
                version = Shizuku.getVersion()
                authorized = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                if (authorized) {
                    uid = Shizuku.getUid()
                    sel = try {
                        Shizuku.getSELinuxContext()
                    } catch (_: Throwable) {
                        ""
                    }
                }
            } catch (_: Throwable) {
            }
        }
        val prev = _shizuku.value
        _shizuku.value = ShizukuState(
            installed = installed,
            running = running,
            authorized = running && authorized,
            version = version,
            uid = uid,
            selinux = sel,
            denied = prev.denied && !authorized,
            binding = prev.binding,
        )
        onShizukuChanged()
    }

    private fun onShizukuDead() {
        userService = null
        bindDeferred?.complete(false)
        refreshShizuku()
    }

    private fun onShizukuChanged() {
        // The user service is bound lazily on first exec (or when the user forces the Shizuku engine),
        // so a Root-engine session never spawns an idle Shizuku service process.
        recompute()
    }

    fun requestShizukuPermission() {
        val s = _shizuku.value
        if (!s.running) return
        try {
            Shizuku.requestPermission(REQ_SHIZUKU_PERMISSION)
        } catch (_: Throwable) {
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            userService = if (binder != null && binder.pingBinder()) IUserService.asInterface(binder) else null
            _shizuku.update { it.copy(binding = false) }
            bindDeferred?.complete(userService != null)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            _shizuku.update { it.copy(binding = false) }
            bindDeferred?.complete(false)
        }
    }

    suspend fun ensureShizukuService(): Boolean = bindMutex.withLock {
        val existing = userService
        if (existing != null) {
            val alive = try {
                existing.asBinder().pingBinder()
            } catch (_: Throwable) {
                false
            }
            if (alive) return true
            userService = null
        }
        val s = _shizuku.value
        if (!s.running || !s.authorized) return false
        val ctx = appCtx ?: return false
        val deferred = CompletableDeferred<Boolean>()
        bindDeferred = deferred
        _shizuku.update { it.copy(binding = true) }
        try {
            val args = Shizuku.UserServiceArgs(ComponentName(ctx.packageName, ShizukuUserService::class.java.name))
                .daemon(false)
                .processNameSuffix("service")
                .debuggable(false)
                .version(BuildConfig.VERSION_CODE)
            Shizuku.bindUserService(args, serviceConnection)
        } catch (_: Throwable) {
            _shizuku.update { it.copy(binding = false) }
            bindDeferred = null
            return false
        }
        val ok = withTimeoutOrNull(20_000) { deferred.await() } ?: false
        _shizuku.update { it.copy(binding = false) }
        bindDeferred = null
        ok
    }

    private suspend fun execShizuku(cmd: String): ExecResult {
        if (!ensureShizukuService()) {
            return ExecResult(-1, "", "Shizuku 服务未就绪（未运行或未授权）")
        }
        val svc = userService ?: return ExecResult(-1, "", "Shizuku 服务未就绪")
        return withContext(Dispatchers.IO) {
            try {
                val raw = svc.run(cmd) ?: ""
                val marker = "\n__SC_EXIT__="
                val idx = raw.lastIndexOf(marker)
                if (idx >= 0) {
                    val out = raw.substring(0, idx)
                    val code = raw.substring(idx + marker.length).trim().toIntOrNull() ?: -1
                    ExecResult(code, out, "")
                } else {
                    ExecResult(0, raw, "")
                }
            } catch (t: Throwable) {
                userService = null
                scope.launch { refreshShizuku() }
                ExecResult(-1, "", "Shizuku 调用失败: ${t.message ?: t.javaClass.simpleName}")
            }
        }
    }

    /** Start Shizuku server through root using libshizuku.so extracted from the Shizuku APK. */
    suspend fun startShizukuViaRoot(): String {
        if (_engine.value != Engine.ROOT) return "需要 Root 引擎"
        val pathRes = exec("pm path $SHIZUKU_PKG 2>/dev/null | head -n 1", 8_000)
        val apk = pathRes.out.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith("package:") }
            ?.removePrefix("package:")
            ?.trim()
        if (apk.isNullOrEmpty()) return "未安装 Shizuku，无法拉起。"
        val dir = apk.substringBeforeLast('/')
        // Kill orphaned user-service processes left behind by a previous Shizuku server instance.
        val cleanup = "for p in \$(ps -A -o PID,NAME 2>/dev/null | grep '${appCtx?.packageName ?: "com.scalpel.app"}:service' | awk '{print \$1}'); do kill -9 \$p 2>/dev/null; done; "
        val cmd = cleanup +
            "LIB=\$(ls $dir/lib/*/libshizuku.so 2>/dev/null | head -n 1); " +
            "if [ -z \"\$LIB\" ]; then echo NO_LIB; else " +
            "cp \"\$LIB\" /data/local/tmp/scalpel_shizuku; chmod 755 /data/local/tmp/scalpel_shizuku; " +
            "/data/local/tmp/scalpel_shizuku >/data/local/tmp/scalpel_shizuku.log 2>&1; " +
            "cat /data/local/tmp/scalpel_shizuku.log; fi"
        val res = exec(cmd, 20_000)
        // The starter forks the server and exits; a fresh binder may take a moment to appear.
        var up = false
        for (i in 0 until 4) {
            delay(600)
            refreshShizuku()
            if (_shizuku.value.running) {
                up = true
                break
            }
        }
        val tail = res.text.takeLast(520)
        val status = if (up) {
            "状态：已检测到 Shizuku 服务（v${_shizuku.value.version}，${if (_shizuku.value.authorized) "已授权" else "等待授权"}）"
        } else {
            "状态：服务端已启动。若界面仍显示「未运行」，请重启本应用以重新获取 Shizuku 服务。"
        }
        return tail + "\n" + status
    }

    // --------------------------------------------------------------- Engine

    private fun recompute(
        rootState: RootState = _root.value,
        shizukuState: ShizukuState = _shizuku.value,
    ) {
        val ignore = _ignoreRoot.value
        _engine.value = when {
            !ignore && rootState.available -> Engine.ROOT
            shizukuState.running && shizukuState.authorized -> Engine.SHIZUKU
            else -> Engine.NONE
        }
    }

    suspend fun exec(cmd: String, timeoutMs: Long = 15_000): ExecResult {
        // If Root detection is still in flight, wait briefly so a fresh app start does not route
        // its first commands through Shizuku while Root is about to win the engine election.
        if (!_root.value.checked && !_ignoreRoot.value) {
            if (!_checkingRoot.value) scope.launch { checkRoot() }
            withTimeoutOrNull(15_000) { _root.first { it.checked } }
        }
        return when (_engine.value) {
            Engine.ROOT -> {
                var s = shell
                if (s == null || !s.isAlive) {
                    checkRoot()
                    s = shell
                }
                if (s == null || !s.isAlive) {
                    ExecResult(-1, "", "Root 引擎不可用")
                } else {
                    withContext(Dispatchers.IO) { runOn(s, cmd, timeoutMs) }
                }
            }
            Engine.SHIZUKU -> execShizuku(cmd)
            Engine.NONE -> ExecResult(-1, "", "无可用权限引擎（Root 未授权且 Shizuku 未就绪）")
        }
    }

    fun shutdown() {
        try {
            shell?.close()
        } catch (_: Throwable) {
        }
        shell = null
    }
}
