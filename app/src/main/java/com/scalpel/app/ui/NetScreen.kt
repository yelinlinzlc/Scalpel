package com.scalpel.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PowerSettingsNew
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.AppViewModel
import com.scalpel.app.core.Engine
import com.scalpel.app.data.NetSummary
import com.scalpel.app.data.ProcInfo
import com.scalpel.app.data.Proto
import com.scalpel.app.data.SocketInfo
import com.scalpel.app.ui.components.ActionRow
import com.scalpel.app.ui.components.AppIcon
import com.scalpel.app.ui.components.Badge
import com.scalpel.app.ui.components.BigNumber
import com.scalpel.app.ui.components.ConfirmDialog
import com.scalpel.app.ui.components.EmptyState
import com.scalpel.app.ui.components.FilterPill
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.InfoLine
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.SearchField
import com.scalpel.app.ui.components.SegmentedControl
import com.scalpel.app.ui.components.SheetContainer
import com.scalpel.app.ui.components.StatusDot
import com.scalpel.app.ui.components.TabHeader
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.ScalpelPalette
import com.scalpel.app.ui.theme.ScanlineBeam
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 网络页：连接表（TCP/UDP/Unix）轮询、搜索、协议/状态筛选、详情抽屉（复制 / 强停应用 / 强杀进程）。
 * 透明背景；轮询 refreshSockets()，每 2500ms 刷新一次。
 */
@Composable
fun NetScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val sockets by vm.sockets.collectAsState()
    val netSummary by vm.netSummary.collectAsState()
    val netError by vm.netError.collectAsState()
    val engine by vm.engine.collectAsState()
    val procs by vm.procs.collectAsState()

    var query by remember { mutableStateOf("") }
    // 主维度：0 全部 / 1 TCP / 2 UDP / 3 Unix
    var protoFilter by remember { mutableIntStateOf(0) }
    // 附加维度：0 无 / 1 监听 / 2 已连接（互斥，点已选中的取消）
    var stateFilter by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<SocketInfo?>(null) }
    var confirmStop by remember { mutableStateOf(false) }
    var confirmKill by remember { mutableStateOf(false) }
    var acting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            vm.refreshSockets()
            delay(2500)
        }
    }

    val q = query.trim().lowercase()
    val filtered = remember(sockets, q, protoFilter, stateFilter) {
        sockets.filter { s ->
            socketMatchesProto(s, protoFilter) && socketMatchesState(s, stateFilter) && socketMatchesQuery(s, q)
        }
    }

    Column(modifier.fillMaxSize()) {
        TabHeader(title = "网络", subtitle = "共 ${netSummary.total} 条连接")

        Column(Modifier.fillMaxWidth().padding(horizontal = Dim.page)) {
            SearchField(
                value = query,
                onChange = { query = it },
                placeholder = "搜索应用 / 地址 / 端口",
            )
            Spacer(Modifier.height(Dim.gap))
            SegmentedControl(
                options = listOf("全部", "TCP", "UDP", "Unix"),
                selectedIndex = protoFilter,
                onSelect = { protoFilter = it },
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill(
                    text = "监听",
                    selected = stateFilter == 1,
                    onClick = { stateFilter = if (stateFilter == 1) 0 else 1 },
                    count = netSummary.listening,
                )
                FilterPill(
                    text = "已连接",
                    selected = stateFilter == 2,
                    onClick = { stateFilter = if (stateFilter == 2) 0 else 2 },
                    count = netSummary.established,
                )
            }
            Spacer(Modifier.height(4.dp))
        }

        // 行本身无卡片无描边，行间用 RowDivider；区块间距由区块 item 的 bottom padding 承担，
        // 这样行与行之间才能紧贴分隔线（LazyColumn 的 spacedBy 会把分隔线拉开）。
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(start = Dim.page, end = Dim.page, top = 4.dp, bottom = 28.dp),
        ) {
            item(key = "hero") {
                Box(Modifier.fillMaxWidth().padding(bottom = Dim.section)) {
                    GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
                        NetHeroContent(netSummary)
                    }
                    ScanlineBeam(
                        modifier = Modifier.matchParentSize().clip(RoundedCornerShape(Dim.radiusL)),
                        color = pal.accent,
                        durationMs = 5200,
                    )
                }
            }
            val err = netError
            if (err != null) {
                item(key = "error") {
                    val msg = if (engine == Engine.NONE) {
                        "$err\n请点击右上角 ROOT / SHIZUKU 状态胶囊完成授权"
                    } else {
                        err
                    }
                    NetErrorBanner(text = msg, modifier = Modifier.padding(bottom = Dim.section))
                }
            }
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    when {
                        sockets.isEmpty() && err == null -> EmptyState(title = "正在读取连接表…")
                        sockets.isEmpty() -> EmptyState(title = "暂无连接数据")
                        else -> EmptyState(title = "没有匹配的连接", subtitle = "换个关键词或切换筛选")
                    }
                }
            } else {
                itemsIndexed(items = filtered, key = { _, s -> s.key }) { index, s ->
                    Column(Modifier.fillMaxWidth()) {
                        SocketRow(socket = s, compact = pal.compact) { detail = s }
                        if (index < filtered.lastIndex) RowDivider(Modifier.padding(start = 60.dp))
                    }
                }
            }
        }
    }

    val selected = detail
    if (selected != null) {
        val live = sockets.firstOrNull { it.key == selected.key } ?: selected
        SocketDetailSheet(
            socket = live,
            procs = procs,
            engine = engine,
            acting = acting,
            onDismiss = {
                detail = null
                confirmStop = false
                confirmKill = false
            },
            onCopy = { text ->
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("scalpel", text))
                    Toast.makeText(ctx, "已复制", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(ctx, "剪贴板不可用", Toast.LENGTH_SHORT).show()
                }
            },
            onForceStop = { confirmStop = true },
            onKill = { confirmKill = true },
        )
    }

    val target = detail
    if (confirmStop && target != null) {
        val pkg = target.ownerPkg
        ConfirmDialog(
            title = "强停应用",
            text = "将执行 am force-stop ${pkg.orEmpty()}，该应用的全部进程会被结束。",
            confirmText = "强停",
            danger = true,
            onConfirm = {
                confirmStop = false
                if (pkg != null && !acting) {
                    acting = true
                    scope.launch {
                        try {
                            val res = vm.forceStop(pkg)
                            Toast.makeText(
                                ctx,
                                if (res.ok) "已强停 $pkg" else res.text.take(160),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } finally {
                            acting = false
                        }
                        vm.refreshSockets()
                    }
                }
            },
            onDismiss = { confirmStop = false },
        )
    }
    if (confirmKill && target != null) {
        val liveSocket = sockets.firstOrNull { it.key == target.key } ?: target
        val pid = liveSocket.pids.firstOrNull()
        ConfirmDialog(
            title = "强杀进程",
            text = "将向 PID ${pid ?: "?"} 发送 SIGKILL（kill -9），进程会被立即终止且无法捕获。",
            confirmText = "强杀",
            danger = true,
            onDismiss = { confirmKill = false },
            onConfirm = {
                confirmKill = false
                if (pid != null && engine == Engine.ROOT && !acting) {
                    acting = true
                    scope.launch {
                        try {
                            val res = vm.signalProc(pid, "KILL")
                            Toast.makeText(
                                ctx,
                                if (res.ok) "已发送 SIGKILL → PID $pid" else res.text.take(160),
                                Toast.LENGTH_SHORT,
                            ).show()
                        } finally {
                            acting = false
                        }
                        vm.refreshSockets()
                    }
                }
            },
        )
    }
}

// ---------------------------------------------------------------------- Hero

@Composable
private fun NetHeroContent(summary: NetSummary) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NetHeroStat("已连接", summary.established, pal.accent, Modifier.weight(1f))
        NetHeroStat("监听", summary.listening, pal.amber, Modifier.weight(1f))
        NetHeroStat("UDP", summary.udp, pal.text2, Modifier.weight(1f))
        NetHeroStat("Unix", summary.unix, pal.text3, Modifier.weight(1f))
    }
}

/** One hero stat: white tabular number; the semantic color lives only in a tiny LED next to the label. */
@Composable
private fun NetHeroStat(label: String, value: Int, led: Color, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(led, size = 5.dp)
            Spacer(Modifier.width(5.dp))
            Text(label, color = pal.text3, fontSize = 11.5.sp, lineHeight = 15.sp, maxLines = 1)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = value.toString(),
            color = pal.text,
            fontSize = 26.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = (-0.5).sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun NetErrorBanner(text: String, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    GlassCard(modifier = modifier.fillMaxWidth(), padding = 12.dp, tone = 2) {
        Row(verticalAlignment = Alignment.Top) {
            StatusDot(color = pal.red, modifier = Modifier.padding(top = 5.dp), size = 7.dp)
            Spacer(Modifier.width(9.dp))
            Text(text = text, color = pal.red, fontSize = 12.5.sp, lineHeight = 18.sp)
        }
    }
}

// ----------------------------------------------------------------------- Row

@Composable
private fun SocketRow(socket: SocketInfo, compact: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val address = when {
        socket.isUnix -> socket.unixPath ?: "(匿名)"
        socket.isListening -> socket.local
        else -> "${socket.local} → ${socket.remote}"
    }
    val pidText = when {
        socket.pids.isNotEmpty() -> "PID ${socket.pids.joinToString(",")}"
        socket.uid >= 0 -> "uid ${socket.uid}"
        else -> null
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = if (compact) 7.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(pkg = socket.ownerPkg, label = socket.ownerLabel, size = 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = socket.ownerLabel,
                    color = pal.text,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(7.dp))
                Badge(text = socket.stateLabel, tone = stateColor(socket.stateGroup, pal))
            }
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = socket.proto.label,
                    color = pal.text3,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = address,
                    color = pal.text2,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (pidText != null) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = pidText,
                color = pal.text3,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// --------------------------------------------------------------------- Sheet

@Composable
private fun SocketDetailSheet(
    socket: SocketInfo,
    procs: List<ProcInfo>,
    engine: Engine,
    acting: Boolean,
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
    onForceStop: () -> Unit,
    onKill: () -> Unit,
) {
    val pal = LocalPalette.current
    val procText = if (socket.pids.isEmpty()) {
        ""
    } else {
        socket.pids.joinToString(", ") { pid ->
            val p = procs.firstOrNull { it.pid == pid }
            if (p != null) "$pid ${p.displayName}" else pid.toString()
        }
    }
    val hint = when {
        engine != Engine.ROOT && socket.ownerPkg == null -> "该连接未关联到具体应用；强杀进程需要 Root 引擎"
        engine != Engine.ROOT -> "强杀进程需要 Root 引擎；当前引擎仅可强停已关联的应用"
        socket.ownerPkg == null -> "该连接未关联到具体应用，仅支持强杀持有它的进程"
        else -> null
    }
    val subtitle = socket.ownerPkg
        ?: socket.ownerUser.ifBlank { if (socket.uid >= 0) "uid ${socket.uid}" else "" }
    val copyValue = (if (socket.isUnix) {
        socket.unixPath ?: socket.local
    } else {
        socket.remote.ifBlank { socket.local }
    }).ifBlank { "(空)" }
    val killPid = socket.pids.firstOrNull()

    SheetContainer(onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(pkg = socket.ownerPkg, label = socket.ownerLabel, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = socket.ownerLabel,
                        color = pal.text,
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(8.dp))
                    Badge(text = socket.stateLabel, tone = stateColor(socket.stateGroup, pal))
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    color = pal.text3,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        GlassCard(padding = 12.dp, tone = 2) {
            InfoLine(label = "协议", value = socket.proto.label)
            InfoLine(label = "状态", value = "${socket.stateLabel} (${socket.stateGroup})")
            InfoLine(label = "本地地址", value = socket.local)
            if (socket.remote.isNotBlank()) InfoLine(label = "远端地址", value = socket.remote)
            if (socket.uid >= 0) InfoLine(label = "UID", value = socket.uid.toString())
            InfoLine(label = "Inode", value = socket.inode.toString())
            InfoLine(label = "发送队列", value = "${socket.txQueue} B")
            InfoLine(label = "接收队列", value = "${socket.rxQueue} B")
            if (procText.isNotEmpty()) InfoLine(label = "进程", value = procText)
        }
        Spacer(Modifier.height(Dim.gap))

        GlassCard(padding = 0.dp, tone = 2) {
            ActionRow(
                icon = Icons.Outlined.ContentCopy,
                title = "复制远端",
                subtitle = copyValue,
                tone = pal.text2,
                showDivider = false,
                onClick = { onCopy(copyValue) },
            )
            ActionRow(
                icon = Icons.Outlined.PowerSettingsNew,
                title = "强制停止应用",
                subtitle = socket.ownerPkg?.let { "am force-stop $it" } ?: "该连接未关联到具体应用",
                tone = pal.red,
                enabled = socket.ownerPkg != null && !acting,
                onClick = onForceStop,
            )
            ActionRow(
                icon = Icons.Outlined.Bolt,
                title = "强制结束进程",
                subtitle = killPid?.let { "kill -9 $it" } ?: "未找到持有该连接的进程",
                tone = pal.amber,
                enabled = engine == Engine.ROOT && socket.pids.isNotEmpty() && !acting,
                onClick = onKill,
            )
        }
        if (hint != null) {
            Spacer(Modifier.height(10.dp))
            Text(text = hint, color = pal.text3, fontSize = 11.sp, lineHeight = 16.sp)
        }
    }
}

// ------------------------------------------------------------------- Helpers

private fun stateColor(group: String, pal: ScalpelPalette): Color = when (group) {
    "ESTABLISHED" -> pal.lime
    "LISTEN" -> pal.amber
    else -> pal.text2
}

private fun socketMatchesProto(s: SocketInfo, filter: Int): Boolean = when (filter) {
    1 -> s.proto == Proto.TCP || s.proto == Proto.TCP6
    2 -> s.proto == Proto.UDP || s.proto == Proto.UDP6
    3 -> s.isUnix
    else -> true
}

private fun socketMatchesState(s: SocketInfo, filter: Int): Boolean = when (filter) {
    1 -> s.isListening && !s.isUnix
    2 -> s.isEstablished && !s.isUnix
    else -> true
}

private fun socketMatchesQuery(s: SocketInfo, q: String): Boolean {
    if (q.isEmpty()) return true
    if (s.ownerLabel.lowercase().contains(q)) return true
    if (s.ownerPkg?.lowercase()?.contains(q) == true) return true
    if (s.ownerUser.lowercase().contains(q)) return true
    if (s.local.lowercase().contains(q)) return true
    if (s.remote.lowercase().contains(q)) return true
    if (s.unixPath?.lowercase()?.contains(q) == true) return true
    if (s.proto.label.lowercase().contains(q)) return true
    if (s.stateLabel.lowercase().contains(q)) return true
    if (s.pids.any { it.toString().contains(q) }) return true
    if (s.localPort.toString().contains(q) || s.remotePort.toString().contains(q)) return true
    if (s.uid >= 0 && "uid ${s.uid}".contains(q)) return true
    return false
}
