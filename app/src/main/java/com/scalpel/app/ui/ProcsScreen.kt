package com.scalpel.app.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.SwapVert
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.AppViewModel
import com.scalpel.app.core.Engine
import com.scalpel.app.data.ProcInfo
import com.scalpel.app.data.ProcSummary
import com.scalpel.app.data.ProcType
import com.scalpel.app.ui.components.AppIcon
import com.scalpel.app.ui.components.Badge
import com.scalpel.app.ui.components.BigNumber
import com.scalpel.app.ui.components.ConfirmDialog
import com.scalpel.app.ui.components.EmptyState
import com.scalpel.app.ui.components.FilterPill
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.IconAction
import com.scalpel.app.ui.components.MeterBar
import com.scalpel.app.ui.components.MiniStat
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.SearchField
import com.scalpel.app.ui.components.SecondaryButton
import com.scalpel.app.ui.components.SegmentedControl
import com.scalpel.app.ui.components.StatusDot
import com.scalpel.app.ui.components.TabHeader
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.ScanlineBeam
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PROC_SORTS = listOf("内存↓", "CPU↓", "名称", "PID")

private suspend fun <T> procsSafeCall(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (t: Throwable) {
    Result.failure(t)
}

/** One-line sub caption: a single field, never padded with placeholders. */
private fun procSubtitle(p: ProcInfo): String = when (p.type) {
    ProcType.APP -> p.name.ifBlank { p.comm }.ifBlank { "PID ${p.pid}" }
    ProcType.KERNEL -> "内核线程"
    ProcType.SYSTEM -> p.user.takeIf { it.isNotBlank() && it != "?" } ?: "uid ${p.uid}"
}

@Composable
fun ProcsScreen(
    vm: AppViewModel,
    onOpenProc: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val procs by vm.procs.collectAsState()
    val summary by vm.procSummary.collectAsState()
    val procError by vm.procError.collectAsState()
    val engine by vm.engine.collectAsState()

    var query by remember { mutableStateOf("") }
    var sortIndex by remember { mutableIntStateOf(0) }
    var typeIndex by remember { mutableIntStateOf(0) }
    var cachedOnly by remember { mutableStateOf(false) }
    var confirmClean by remember { mutableStateOf(false) }
    var cleaning by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            procsSafeCall { vm.refreshProcs() }
            delay(2000)
        }
    }

    val visible = remember(procs, query, typeIndex, cachedOnly, sortIndex) {
        val q = query.trim().lowercase()
        val filtered = procs.filter { p ->
            val typeOk = when (typeIndex) {
                1 -> p.isApp
                2 -> p.isSystem
                3 -> p.isKernel
                else -> true
            }
            if (!typeOk) return@filter false
            if (cachedOnly && !p.isCached) return@filter false
            if (q.isEmpty()) return@filter true
            p.displayName.lowercase().contains(q) ||
                p.name.lowercase().contains(q) ||
                p.comm.lowercase().contains(q) ||
                (p.pkg?.lowercase()?.contains(q) == true) ||
                p.pid.toString().contains(q) ||
                p.user.lowercase().contains(q)
        }
        when (sortIndex) {
            1 -> filtered.sortedWith(
                compareByDescending<ProcInfo> { it.cpu }
                    .thenByDescending { it.rssKb }
                    .thenBy { it.pid }
            )
            2 -> filtered.sortedWith(
                compareBy<ProcInfo> { it.displayName.lowercase() }.thenBy { it.pid }
            )
            3 -> filtered.sortedBy { it.pid }
            else -> filtered.sortedWith(
                compareByDescending<ProcInfo> { it.rssKb }
                    .thenByDescending { it.cpu }
                    .thenBy { it.pid }
            )
        }
    }

    val cycleSort: () -> Unit = { sortIndex = (sortIndex + 1) % PROC_SORTS.size }

    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TabHeader(
                title = "进程",
                modifier = Modifier.padding(top = 6.dp),
                subtitle = "${summary.total} 进程 · ${summary.threadCount} 线程",
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Dim.page)
            ) {
                SearchField(
                    value = query,
                    onChange = { query = it },
                    placeholder = "搜索进程 / 包名 / PID",
                    trailing = {
                        FilterPill(
                            text = PROC_SORTS[sortIndex],
                            selected = false,
                            onClick = cycleSort,
                        )
                    },
                )
                Spacer(Modifier.height(8.dp))
                SegmentedControl(
                    options = listOf("全部", "应用", "系统", "内核"),
                    selectedIndex = typeIndex,
                    onSelect = { typeIndex = it },
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterPill(
                        text = "缓存",
                        selected = cachedOnly,
                        onClick = { cachedOnly = !cachedOnly },
                        count = summary.cachedCount,
                        tone = pal.amber,
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = Dim.page, end = Dim.page, top = 4.dp, bottom = 28.dp),
            ) {
                item(key = "hero") {
                    ProcHeroCard(
                        summary = summary,
                        canClean = engine == Engine.ROOT && summary.cachedCount > 0,
                        cleaning = cleaning,
                        onClean = { confirmClean = true },
                        modifier = Modifier.padding(bottom = Dim.section),
                    )
                }

                val err = procError
                if (err != null) {
                    item(key = "error") {
                        ProcErrorCard(
                            text = if (engine == Engine.NONE) {
                                "$err\n请点击右上角 ROOT / SHIZUKU 状态胶囊完成授权"
                            } else {
                                err
                            },
                            modifier = Modifier.padding(bottom = Dim.section),
                        )
                    }
                }

                if (visible.isEmpty()) {
                    if (err == null) {
                        item(key = "empty") {
                            if (procs.isEmpty()) {
                                EmptyState(title = "正在扫描进程…")
                            } else {
                                EmptyState(
                                    title = "没有匹配的进程",
                                    subtitle = "换个关键词或切换筛选",
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = visible,
                        key = { _, p -> "proc_${p.pid}" },
                    ) { index, p ->
                        Column(Modifier.fillMaxWidth()) {
                            if (index > 0) RowDivider(Modifier.padding(start = 60.dp))
                            ProcRow(
                                proc = p,
                                compact = pal.compact,
                                onClick = { onOpenProc(p.pid) },
                            )
                        }
                    }
                }
            }
        }

        if (confirmClean) {
            ConfirmDialog(
                title = "清理缓存进程",
                text = "将结束 ${summary.cachedCount} 个缓存进程，预计释放 ${formatKb(summary.cachedMemKb)}。\n" +
                    "此操作需要 Root 引擎，后台应用之后可能需要重新加载。",
                confirmText = "清理",
                danger = true,
                onConfirm = {
                    confirmClean = false
                    if (!cleaning) {
                        cleaning = true
                        scope.launch {
                            val msg = procsSafeCall { vm.killCachedProcs() }
                                .getOrElse { "清理失败：${it.message ?: "未知错误"}" }
                            cleaning = false
                            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = { confirmClean = false },
            )
        }
    }
}

/** The single hero of this tab: process count, memory meter, cache stats and the clean action. */
@Composable
private fun ProcHeroCard(
    summary: ProcSummary,
    canClean: Boolean,
    cleaning: Boolean,
    onClean: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    val usedKb = (summary.memTotalKb - summary.memAvailKb).coerceAtLeast(0L)
    val fraction = if (summary.memTotalKb > 0L) {
        usedKb.toFloat() / summary.memTotalKb.toFloat()
    } else {
        0f
    }
    val pct = (fraction * 100f).toInt().coerceIn(0, 100)

    val cleanHint = when {
        cleaning -> "正在结束缓存进程…"
        summary.cachedCount <= 0 -> "没有可清理的缓存进程"
        !canClean -> "清理缓存需要 Root 引擎"
        else -> ""
    }

    Box(modifier.fillMaxWidth()) {
        GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = true, padding = 18.dp) {
            Row(verticalAlignment = Alignment.Top) {
                BigNumber(
                    value = summary.total.toString(),
                    unit = "进程",
                    size = 38.sp,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(Dim.gap))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatKb(usedKb),
                        color = pal.text,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "内存 $pct% · 共 ${formatKb(summary.memTotalKb)}",
                        color = pal.text3,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "系统 ${summary.systemCount} · 应用 ${summary.appCount} · 内核 ${summary.kernelCount}",
                color = pal.text2,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(10.dp))
            MeterBar(
                fraction = fraction,
                tone = pal.accent,
                modifier = Modifier.fillMaxWidth(),
                height = 3.dp,
            )
            Spacer(Modifier.height(14.dp))
            RowDivider()
            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "缓存 ${summary.cachedCount} 个 ${formatKb(summary.cachedMemKb)} · 已冻结 ${summary.frozen}" +
                        if (summary.zombies > 0) " · 僵尸 ${summary.zombies}" else "",
                    color = pal.text3,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                SecondaryButton(
                    text = if (cleaning) "清理中…" else "清理缓存",
                    onClick = onClean,
                    enabled = canClean && !cleaning,
                    tone = pal.accent,
                )
            }
            if (cleanHint.isNotEmpty() && !canClean) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = cleanHint,
                    color = pal.text3,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ScanlineBeam(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(Dim.radiusL)),
        )
    }
}

/** Error banner: raised tone, red text, red status dot. */
@Composable
private fun ProcErrorCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    GlassCard(modifier = modifier.fillMaxWidth(), padding = 12.dp, tone = 2) {
        Row(verticalAlignment = Alignment.Top) {
            StatusDot(color = pal.red, modifier = Modifier.padding(top = 5.dp))
            Spacer(Modifier.width(9.dp))
            Text(
                text = text,
                color = pal.red,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Borderless list row: icon, name + minimal badges, mono sub line, memory / CPU / threads. */
@Composable
private fun ProcRow(
    proc: ProcInfo,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val pal = LocalPalette.current
    val frozen = proc.state == 'T'

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = if (compact) 8.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(pkg = proc.pkg, label = proc.displayName, size = 36.dp)
        Spacer(Modifier.width(10.dp))

        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = proc.displayName,
                    color = if (frozen) pal.text2 else pal.text,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = if (proc.isKernel) FontFamily.Monospace else FontFamily.Default,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (frozen) Badge("已冻结", pal.amber)
                if (proc.state == 'Z') Badge("僵尸", pal.red)
                if (proc.isCached) Badge("缓存", pal.amber)
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = procSubtitle(proc),
                color = pal.text3,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(8.dp))

        Column(horizontalAlignment = Alignment.End) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (proc.cpu > 0.05f) {
                    Text(
                        text = formatPercent(proc.cpu),
                        color = if (proc.cpu >= 20f) pal.red else pal.amber,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
                Text(
                    text = formatKb(proc.rssKb),
                    color = if (frozen) pal.text2 else pal.text,
                    fontSize = 13.5.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "PID ${proc.pid}",
                color = pal.text3,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}
