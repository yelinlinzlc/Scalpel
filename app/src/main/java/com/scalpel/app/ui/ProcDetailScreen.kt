package com.scalpel.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.AppViewModel
import com.scalpel.app.core.Engine
import com.scalpel.app.data.FdInfo
import com.scalpel.app.data.MappedRegion
import com.scalpel.app.data.ProcDetail
import com.scalpel.app.data.ProcInfo
import com.scalpel.app.data.ThreadInfo
import com.scalpel.app.ui.components.ActionRow
import com.scalpel.app.ui.components.Badge
import com.scalpel.app.ui.components.BigNumber
import com.scalpel.app.ui.components.ConfirmDialog
import com.scalpel.app.ui.components.EmptyState
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.InfoLine
import com.scalpel.app.ui.components.MiniStat
import com.scalpel.app.ui.components.MonoBlock
import com.scalpel.app.ui.components.PrimaryButton
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.SecondaryButton
import com.scalpel.app.ui.components.SectionHeader
import com.scalpel.app.ui.components.SegmentedControl
import com.scalpel.app.ui.components.TopBarDetail
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.ScalpelPalette
import com.scalpel.app.ui.theme.ScanlineBeam
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DETAIL_TABS = listOf("概览", "线程", "文件", "映射", "日志")
private val FD_KIND_ORDER = listOf("socket", "file", "dev", "anon", "pipe", "memfd", "other")

private enum class ProcAction { FREEZE, RESUME, KILL, TERM, STOP_APP }

private data class DialogCfg(
    val title: String,
    val text: String,
    val confirm: String,
    val danger: Boolean,
)

private suspend fun <T> detailSafeCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (t: Throwable) {
    Result.failure(t)
}

private fun actionDialogConfig(action: ProcAction, pid: Int, name: String, pkg: String?): DialogCfg = when (action) {
    ProcAction.FREEZE -> DialogCfg(
        title = "冻结进程",
        text = "向 PID $pid（$name）发送 SIGSTOP，暂停其全部线程，冻结后不再占用 CPU；之后可通过「恢复」继续运行。",
        confirm = "冻结",
        danger = false,
    )
    ProcAction.RESUME -> DialogCfg(
        title = "恢复进程",
        text = "向 PID $pid（$name）发送 SIGCONT，让被冻结的进程继续运行。",
        confirm = "恢复",
        danger = false,
    )
    ProcAction.KILL -> DialogCfg(
        title = "强杀进程",
        text = "向 PID $pid（$name）发送 SIGKILL，进程会被立即强制结束，未保存的数据将丢失，且无法被捕获或忽略。",
        confirm = "强杀",
        danger = true,
    )
    ProcAction.TERM -> DialogCfg(
        title = "终止进程",
        text = "向 PID $pid（$name）发送 SIGTERM，请求进程自行清理并退出，部分进程可能忽略该信号。",
        confirm = "终止",
        danger = false,
    )
    ProcAction.STOP_APP -> DialogCfg(
        title = "停止应用",
        text = "对 ${pkg ?: "-"}（$name）执行 am force-stop，结束其全部进程并移除后台服务与通知。",
        confirm = "停止应用",
        danger = true,
    )
}

private fun detailStateColor(state: Char, pal: ScalpelPalette): Color = when (state) {
    'R' -> pal.lime
    'T', 't' -> pal.amber
    'Z' -> pal.red
    'S' -> pal.blue
    else -> pal.text
}

/** State label + tone for the low-saturation status Badge. */
private fun stateBadge(state: Char, pal: ScalpelPalette): Pair<String, Color> = when (state) {
    'R' -> "运行" to pal.lime
    'T' -> "已冻结" to pal.amber
    't' -> "跟踪" to pal.amber
    'Z' -> "僵尸" to pal.red
    'D' -> "D 等待" to pal.amber
    'I' -> "空闲" to pal.text2
    'S' -> "睡眠" to pal.text2
    else -> state.toString() to pal.text2
}

/** Only sockets carry the accent LED; every other FD kind stays neutral. */
private fun fdKindColor(kind: String, pal: ScalpelPalette): Color = if (kind == "socket") pal.accent else pal.text2

/** Log coloring: only warnings and errors are colored; everything else stays neutral. */
private fun logLineColor(line: String, pal: ScalpelPalette): Color = when {
    line.contains(" E ") || line.contains(" E/") -> pal.red
    line.contains(" W ") -> pal.amber
    line.contains(" D ") -> pal.text3
    else -> pal.text2
}

@Composable
fun ProcDetailScreen(
    vm: AppViewModel,
    pid: Int,
    onBack: () -> Unit,
    onOpenApp: (String) -> Unit,
) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val procs by vm.procs.collectAsState()
    val engine by vm.engine.collectAsState()
    val proc = procs.firstOrNull { it.pid == pid }

    var detail by remember(pid) { mutableStateOf<ProcDetail?>(null) }
    var loaded by remember(pid) { mutableStateOf(false) }
    var tab by remember(pid) { mutableIntStateOf(0) }
    var reloadTick by remember(pid) { mutableIntStateOf(0) }
    var threads by remember(pid) { mutableStateOf<List<ThreadInfo>?>(null) }
    var fds by remember(pid) { mutableStateOf<List<FdInfo>?>(null) }
    var maps by remember(pid) { mutableStateOf<List<MappedRegion>?>(null) }
    var logText by remember(pid) { mutableStateOf<String?>(null) }
    var pending by remember(pid) { mutableStateOf<ProcAction?>(null) }

    val sortedThreads = remember(threads) {
        threads?.sortedWith(compareByDescending<ThreadInfo> { it.utime + it.stime }.thenBy { it.tid })
    }
    val fdKindCounts: Map<String, Int> = remember(fds) {
        fds?.groupingBy { it.kind }?.eachCount().orEmpty()
    }
    val sortedMaps = remember(maps) { maps?.sortedByDescending { it.sizeKb } }

    BackHandler(onBack = onBack)

    LaunchedEffect(pid) {
        while (true) {
            val d = detailSafeCall { vm.fetchProcDetail(pid) }.getOrNull()
            if (d != null) detail = d
            loaded = true
            detailSafeCall { vm.refreshProcs() }
            delay(2000)
        }
    }

    LaunchedEffect(tab, reloadTick, pid) {
        when (tab) {
            1 -> {
                threads = null
                threads = detailSafeCall { vm.fetchThreads(pid) }.getOrDefault(emptyList())
            }
            2 -> {
                fds = null
                fds = detailSafeCall { vm.fetchFds(pid) }.getOrDefault(emptyList())
            }
            3 -> {
                maps = null
                maps = detailSafeCall { vm.fetchMaps(pid) }.getOrDefault(emptyList())
            }
            4 -> {
                logText = null
                logText = detailSafeCall { vm.fetchLog(pid) }.getOrDefault("(读取日志失败)")
            }
        }
    }

    val stat = detail?.stat
    val knownState: Char? = stat?.state ?: proc?.state
    val state: Char = knownState ?: '?'
    val pkg = proc?.pkg
    val displayName: String = proc?.displayName
        ?: detail?.status?.get("Name")?.takeIf { it.isNotBlank() }
        ?: detail?.cmdline?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }
        ?: "PID $pid"
    val subtitle: String = proc?.pkg ?: "PID $pid"
    val rssKb: Long = stat?.rssPages?.let { it * 4L }?.coerceAtLeast(0L) ?: proc?.rssKb ?: 0L
    val exited = loaded && detail?.valid == false && proc == null
    val initialLoading = !loaded && detail == null && proc == null

    val doRefresh: () -> Unit = {
        scope.launch {
            detail = detailSafeCall { vm.fetchProcDetail(pid) }.getOrNull() ?: detail
            reloadTick += 1
            Toast.makeText(ctx, "已刷新", Toast.LENGTH_SHORT).show()
            detailSafeCall { vm.refreshProcs() }
        }
    }
    val doSignal: (String) -> Unit = { sig ->
        scope.launch {
            val msg = detailSafeCall { vm.signalProc(pid, sig) }.fold(
                onSuccess = { r -> if (r.ok) "已发送 SIG$sig" else r.text },
                onFailure = { t -> "执行失败：${t.message ?: "未知错误"}" },
            )
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            detail = detailSafeCall { vm.fetchProcDetail(pid) }.getOrNull() ?: detail
            reloadTick += 1
            detailSafeCall { vm.refreshProcs() }
        }
    }
    val doForceStop: (String) -> Unit = { p ->
        scope.launch {
            val msg = detailSafeCall { vm.forceStop(p) }.fold(
                onSuccess = { r -> if (r.ok) "已停止应用 $p" else r.text },
                onFailure = { t -> "执行失败：${t.message ?: "未知错误"}" },
            )
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            detail = detailSafeCall { vm.fetchProcDetail(pid) }.getOrNull() ?: detail
            reloadTick += 1
            detailSafeCall { vm.refreshProcs() }
        }
    }
    val doCopy: () -> Unit = {
        val text = "PID=$pid 包名=${pkg ?: "-"} 名称=$displayName 内存=${formatKb(rssKb)}"
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("scalpel_proc", text))
            Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBarDetail(
            title = displayName,
            onBack = onBack,
            subtitle = subtitle.ifBlank { null },
            actions = {
                if (!exited && !initialLoading && knownState != null) {
                    val (label, tone) = stateBadge(knownState, pal)
                    Badge(text = label, tone = tone)
                }
            },
        )

        when {
            exited -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = "进程已退出",
                    subtitle = "PID $pid 已终止或不存在",
                    action = { PrimaryButton(text = "返回", onClick = onBack) },
                )
            }

            initialLoading -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(title = "正在读取进程详情…")
            }

            else -> {
                val cpu = detail?.cpu ?: 0f
                val ticks = stat?.let { it.utime + it.stime } ?: proc?.ticks ?: 0L
                val threadCount = stat?.threads ?: proc?.threads ?: 0
                val ppid = stat?.ppid ?: proc?.ppid
                val statusUid = detail?.status?.get("Uid")
                    ?.trim()
                    ?.split(' ', '\t')
                    ?.firstOrNull()
                    ?.toIntOrNull()
                val uidValue = proc?.uid ?: statusUid
                val ppidText = ppid?.toString() ?: "-"
                val uidText = uidValue?.toString() ?: "-"
                val userSuffix = proc?.user
                    ?.takeIf { it.isNotBlank() && it != "?" }
                    ?.let { " ($it)" }
                    .orEmpty()
                val metaLine = "PID $pid · PPID $ppidText · UID $uidText$userSuffix"
                val parentComm = ppid?.let { p -> procs.firstOrNull { it.pid == p }?.comm }
                val pssKb = detail?.smaps?.get("Pss") ?: 0L
                val vsizeKb = ((stat?.vsizeBytes ?: proc?.vsize ?: 0L) / 1024L).coerceAtLeast(0L)
                val oomAdj = detail?.oomAdj ?: proc?.oomAdj ?: 0
                val compact = pal.compact

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Dim.page,
                        end = Dim.page,
                        top = 4.dp,
                        bottom = 28.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(Dim.section),
                ) {
                    item(key = "hero") {
                        ProcHeroCard(
                            cpu = cpu,
                            rssKb = rssKb,
                            threads = threadCount,
                            ticks = ticks,
                            pssKb = pssKb,
                            vsizeKb = vsizeKb,
                            oomAdj = oomAdj,
                            metaLine = metaLine,
                        )
                    }

                    item(key = "actions") {
                        Column(Modifier.fillMaxWidth()) {
                            SectionHeader(title = "操作", eyebrow = "ACTIONS")
                            Spacer(Modifier.height(Dim.gap))
                            ProcActionsCard(
                                root = engine == Engine.ROOT,
                                frozen = state == 'T' ||
                                    (proc != null && vm.isFrozenByPid(proc.pid, proc.startTime)),
                                pkg = pkg,
                                pid = pid,
                                onFreeze = { pending = ProcAction.FREEZE },
                                onResume = { pending = ProcAction.RESUME },
                                onKill = { pending = ProcAction.KILL },
                                onTerm = { pending = ProcAction.TERM },
                                onStopApp = { pending = ProcAction.STOP_APP },
                                onOpenApp = { pkg?.let(onOpenApp) },
                                onCopy = doCopy,
                                onRefresh = doRefresh,
                            )
                        }
                    }

                    item(key = "tabs") {
                        SegmentedControl(
                            options = DETAIL_TABS,
                            selectedIndex = tab,
                            onSelect = { tab = it },
                        )
                    }

                    when (tab) {
                        0 -> {
                            item(key = "ov_basic") {
                                BasicInfoCard(
                                    pid = pid,
                                    detail = detail,
                                    proc = proc,
                                    parentComm = parentComm,
                                )
                            }
                            item(key = "ov_cgroup") {
                                GlassCard(Modifier.fillMaxWidth()) {
                                    SectionHeader(title = "Cgroup", eyebrow = "CGROUP")
                                    Spacer(Modifier.height(Dim.gap))
                                    MonoBlock(
                                        text = detail?.cgroup.orEmpty().joinToString("\n")
                                            .ifBlank { "(无 cgroup 信息)" },
                                        maxLines = 12,
                                    )
                                }
                            }
                            item(key = "ov_cmdline") {
                                GlassCard(Modifier.fillMaxWidth()) {
                                    SectionHeader(title = "命令行", eyebrow = "CMDLINE")
                                    Spacer(Modifier.height(Dim.gap))
                                    MonoBlock(
                                        text = detail?.cmdline.orEmpty().ifBlank { "(内核线程 / 无命令行)" },
                                    )
                                }
                            }
                            val env = detail?.environ.orEmpty()
                            if (env.isNotEmpty()) {
                                item(key = "ov_env") {
                                    GlassCard(Modifier.fillMaxWidth()) {
                                        SectionHeader(
                                            title = "环境变量 (${env.size})",
                                            eyebrow = "ENVIRON",
                                        )
                                        Spacer(Modifier.height(Dim.gap))
                                        MonoBlock(
                                            text = env.joinToString("\n"),
                                            maxLines = 20,
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            val list = sortedThreads
                            if (list == null) {
                                item(key = "th_loading") {
                                    EmptyState(title = "正在读取线程…")
                                }
                            } else if (list.isEmpty()) {
                                item(key = "th_empty") {
                                    EmptyState(title = "没有线程数据")
                                }
                            } else {
                                item(key = "th_head") {
                                    ProcListHeader("共 ${list.size} 个线程", "按 CPU 时间降序")
                                }
                                items(list, key = { "th_${it.tid}" }) { t ->
                                    Column(Modifier.fillMaxWidth()) {
                                        RowDivider(Modifier.padding(start = 60.dp))
                                        ThreadRow(t, compact)
                                    }
                                }
                            }
                        }

                        2 -> {
                            val list = fds
                            if (list == null) {
                                item(key = "fd_loading") {
                                    EmptyState(title = "正在读取文件描述符…")
                                }
                            } else if (list.isEmpty()) {
                                item(key = "fd_empty") {
                                    EmptyState(title = "没有打开的文件描述符")
                                }
                            } else {
                                item(key = "fd_head") {
                                    FdHeader(total = list.size, counts = fdKindCounts)
                                }
                                items(list, key = { "fd_${it.fd}" }) { f ->
                                    Column(Modifier.fillMaxWidth()) {
                                        RowDivider(Modifier.padding(start = 60.dp))
                                        FdRow(f, compact)
                                    }
                                }
                            }
                        }

                        3 -> {
                            val list = sortedMaps
                            if (list == null) {
                                item(key = "map_loading") {
                                    EmptyState(title = "正在读取内存映射…")
                                }
                            } else if (list.isEmpty()) {
                                item(key = "map_empty") {
                                    EmptyState(title = "没有映射信息")
                                }
                            } else {
                                item(key = "map_head") {
                                    ProcListHeader("共 ${list.size} 个映射区域", "按大小降序")
                                }
                                items(list, key = { "map_${it.path}" }) { r ->
                                    Column(Modifier.fillMaxWidth()) {
                                        RowDivider(Modifier.padding(start = 60.dp))
                                        MapRow(r, compact)
                                    }
                                }
                            }
                        }

                        else -> {
                            val log = logText
                            if (log == null) {
                                item(key = "log_loading") {
                                    EmptyState(title = "正在读取 logcat…")
                                }
                            } else {
                                item(key = "log_body") {
                                    ProcLogCard(log)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val act = pending
    if (act != null) {
        val cfg = actionDialogConfig(act, pid, displayName, pkg)
        ConfirmDialog(
            title = cfg.title,
            text = cfg.text,
            confirmText = cfg.confirm,
            danger = cfg.danger,
            onConfirm = {
                pending = null
                when (act) {
                    ProcAction.FREEZE -> doSignal("STOP")
                    ProcAction.RESUME -> doSignal("CONT")
                    ProcAction.KILL -> doSignal("KILL")
                    ProcAction.TERM -> doSignal("TERM")
                    ProcAction.STOP_APP -> pkg?.let { doForceStop(it) }
                }
            },
            onDismiss = { pending = null },
        )
    }
}

/** The single hero: CPU number, three stats and the memory / oom line. */
@Composable
private fun ProcHeroCard(
    cpu: Float,
    rssKb: Long,
    threads: Int,
    ticks: Long,
    pssKb: Long,
    vsizeKb: Long,
    oomAdj: Int,
    metaLine: String,
) {
    val pal = LocalPalette.current
    Box(Modifier.fillMaxWidth()) {
        GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BigNumber(
                    value = formatPercent(cpu).removeSuffix("%"),
                    unit = "%",
                    label = "CPU",
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(Dim.gap))
                MiniStat(
                    value = formatKb(rssKb),
                    label = "内存",
                    modifier = Modifier.weight(1f),
                )
                MiniStat(
                    value = threads.toString(),
                    label = "线程",
                    modifier = Modifier.weight(1f),
                )
                MiniStat(
                    value = formatTicks(ticks),
                    label = "累计 CPU",
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(Dim.gap))
            RowDivider()
            Spacer(Modifier.height(Dim.gap))

            Text(
                text = "PSS ${formatKb(pssKb)} · 虚拟 ${formatKb(vsizeKb)} · oom_score_adj $oomAdj",
                color = pal.text3,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = metaLine,
                color = pal.text3,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ScanlineBeam(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(Dim.radiusL)),
        )
    }
}

/** Compact hardware-style signal key: icon above a two-character label. */
@Composable
private fun SignalKey(
    icon: ImageVector,
    label: String,
    tone: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(14.dp)
    val fg = if (enabled) tone else pal.text3.copy(alpha = 0.7f)
    Column(
        modifier
            .height(62.dp)
            .clip(shape)
            .background(if (enabled) pal.surfaceHi else pal.surfaceHi.copy(alpha = 0.45f))
            .border(1.dp, pal.border, shape)
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(19.dp))
        Spacer(Modifier.height(5.dp))
        Text(label, color = fg, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Signal buttons + grouped list actions (command subtitles). */
@Composable
private fun ProcActionsCard(
    root: Boolean,
    frozen: Boolean,
    pkg: String?,
    pid: Int,
    onFreeze: () -> Unit,
    onResume: () -> Unit,
    onKill: () -> Unit,
    onTerm: () -> Unit,
    onStopApp: () -> Unit,
    onOpenApp: () -> Unit,
    onCopy: () -> Unit,
    onRefresh: () -> Unit,
) {
    val pal = LocalPalette.current
    GlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
        // Four hardware-style signal keys: icon over a two-character label, roomy enough on 360dp.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SignalKey(
                icon = Icons.Outlined.AcUnit,
                label = "冻结",
                tone = pal.amber,
                enabled = root && !frozen,
                onClick = onFreeze,
                modifier = Modifier.weight(1f),
            )
            SignalKey(
                icon = Icons.Outlined.PlayArrow,
                label = "恢复",
                tone = pal.text,
                enabled = root && frozen,
                onClick = onResume,
                modifier = Modifier.weight(1f),
            )
            SignalKey(
                icon = Icons.Outlined.Bolt,
                label = "强杀",
                tone = pal.red,
                enabled = root,
                onClick = onKill,
                modifier = Modifier.weight(1f),
            )
            SignalKey(
                icon = Icons.Outlined.Stop,
                label = "终止",
                tone = pal.amber,
                enabled = root,
                onClick = onTerm,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(10.dp))

        ActionRow(
            icon = Icons.Outlined.Block,
            title = "停止应用",
            onClick = onStopApp,
            subtitle = if (pkg != null) "am force-stop $pkg" else "该进程没有关联包名",
            tone = pal.red,
            enabled = pkg != null,
            showDivider = true,
        )
        ActionRow(
            icon = Icons.Outlined.Info,
            title = "应用信息",
            onClick = onOpenApp,
            subtitle = pkg ?: "该进程没有关联包名",
            tone = pal.blue,
            enabled = pkg != null,
        )
        ActionRow(
            icon = Icons.Outlined.ContentCopy,
            title = "复制信息",
            onClick = onCopy,
            subtitle = "PID · 包名 · 名称 · 内存 → 剪贴板",
            tone = pal.text2,
        )
        ActionRow(
            icon = Icons.Outlined.Refresh,
            title = "刷新",
            onClick = onRefresh,
            subtitle = "cat /proc/$pid/status",
            tone = pal.accent,
        )

        if (!root) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "冻结 / 信号操作需要 Root 引擎；Shizuku(shell) 仅可执行「停止应用」",
                color = pal.text3,
                fontSize = 11.sp,
                lineHeight = 15.5.sp,
            )
        }
    }
}

@Composable
private fun ProcListHeader(
    left: String,
    right: String,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = left,
            color = pal.text2,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = right,
            color = pal.text3,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun BasicInfoCard(
    pid: Int,
    detail: ProcDetail?,
    proc: ProcInfo?,
    parentComm: String?,
) {
    val pal = LocalPalette.current
    val stat = detail?.stat
    val state = stat?.state ?: proc?.state ?: '?'
    val nice = stat?.nice ?: proc?.nice ?: 0
    val ppid = stat?.ppid ?: proc?.ppid
    val selinux = detail?.ctx?.takeIf { it.isNotBlank() }
        ?: proc?.selinux?.takeIf { it.isNotBlank() }
        ?: "-"
    val oomAdj = detail?.oomAdj ?: proc?.oomAdj ?: 0
    val startTime = stat?.startTime ?: proc?.startTime ?: 0L
    val ticks = stat?.let { it.utime + it.stime } ?: proc?.ticks ?: 0L
    val vsizeKb = ((stat?.vsizeBytes ?: proc?.vsize ?: 0L) / 1024L).coerceAtLeast(0L)
    val parentText = when {
        ppid == null -> "-"
        parentComm.isNullOrBlank() -> ppid.toString()
        else -> "$ppid ($parentComm)"
    }
    GlassCard(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "基本信息",
            eyebrow = "STATUS",
            action = {
                Text(
                    text = "/proc/$pid/status",
                    color = pal.text3,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            },
        )
        Spacer(Modifier.height(8.dp))
        InfoLine(
            label = "状态",
            value = "$state · ${cpuStateName(state)}",
            valueColor = detailStateColor(state, pal),
        )
        InfoLine(label = "调度 nice", value = nice.toString())
        InfoLine(label = "SELinux", value = selinux)
        InfoLine(label = "父进程", value = parentText)
        InfoLine(label = "oom_score_adj", value = oomAdj.toString())
        InfoLine(label = "启动计时", value = "$startTime ticks")
        InfoLine(label = "累计 CPU", value = "${formatTicks(ticks)} (${ticks} ticks)")
        InfoLine(label = "虚拟内存", value = formatKb(vsizeKb))
    }
}

@Composable
private fun ThreadRow(
    t: ThreadInfo,
    compact: Boolean,
) {
    val pal = LocalPalette.current
    val (label, tone) = stateBadge(t.state, pal)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 8.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = t.tid.toString(),
            color = pal.text2,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            modifier = Modifier.width(56.dp),
        )
        Text(
            text = t.comm.ifBlank { "-" },
            color = pal.text,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Badge(text = label, tone = tone)
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatTicks(t.utime + t.stime),
            color = pal.text2,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "nice ${t.nice}",
            color = pal.text3,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun FdHeader(
    total: Int,
    counts: Map<String, Int>,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    Column(modifier.fillMaxWidth()) {
        ProcListHeader("共 $total 个文件描述符", "按 fd 升序")
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FD_KIND_ORDER.forEach { kind ->
                val c = counts[kind] ?: 0
                if (c > 0) {
                    Badge(text = "$kind $c", tone = fdKindColor(kind, pal))
                }
            }
        }
    }
}

@Composable
private fun FdRow(
    f: FdInfo,
    compact: Boolean,
) {
    val pal = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 8.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = f.fd,
            color = pal.text2,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            modifier = Modifier.width(38.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = f.target,
            color = pal.text2,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Badge(text = f.kind, tone = fdKindColor(f.kind, pal))
    }
}

@Composable
private fun MapRow(
    r: MappedRegion,
    compact: Boolean,
) {
    val pal = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 8.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = r.path,
            color = pal.text,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatKb(r.sizeKb),
            color = pal.text2,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = "×${r.count}",
            color = pal.text3,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun ProcLogCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    GlassCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "日志",
            eyebrow = "LOGCAT",
            action = {
                Text(
                    text = "logcat · tail 160",
                    color = pal.text3,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            },
        )
        Spacer(Modifier.height(Dim.gap))
        val styled = remember(text, pal) {
            buildAnnotatedString {
                text.lines().forEachIndexed { i, line ->
                    if (i > 0) append('\n')
                    withStyle(SpanStyle(color = logLineColor(line, pal))) {
                        append(line)
                    }
                }
            }
        }
        val inner = RoundedCornerShape(Dim.radiusS)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(inner)
                .background(pal.bgBottom.copy(alpha = 0.65f))
                .border(1.dp, pal.border.copy(alpha = 0.55f), inner)
                .padding(10.dp)
        ) {
            Text(
                text = styled,
                fontSize = 10.5.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
