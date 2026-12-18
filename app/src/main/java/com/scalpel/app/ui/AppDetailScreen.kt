package com.scalpel.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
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
import com.scalpel.app.data.AppDetail
import com.scalpel.app.data.PermissionEntry
import com.scalpel.app.data.ProcInfo
import com.scalpel.app.ui.components.ActionRow
import com.scalpel.app.ui.components.AppIcon
import com.scalpel.app.ui.components.Badge
import com.scalpel.app.ui.components.ConfirmDialog
import com.scalpel.app.ui.components.EmptyState
import com.scalpel.app.ui.components.GhostButton
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.IconAction
import com.scalpel.app.ui.components.InfoLine
import com.scalpel.app.ui.components.MiniStat
import com.scalpel.app.ui.components.PrimaryButton
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.SectionHeader
import com.scalpel.app.ui.components.SwitchRow
import com.scalpel.app.ui.components.TopBarDetail
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.ScanlineBeam
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AppAction { FORCE_STOP, FREEZE, DISABLE, CLEAR_DATA, UNINSTALL, RESTORE, EXPORT }

private data class ActionConfirm(
    val title: String,
    val text: String,
    val confirmText: String,
    val danger: Boolean,
)

@Composable
fun AppDetailScreen(vm: AppViewModel, pkg: String, onBack: () -> Unit) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val engine by vm.engine.collectAsState()
    val procs by vm.procs.collectAsState()

    var detail by remember(pkg) { mutableStateOf<AppDetail?>(null) }
    var loaded by remember(pkg) { mutableStateOf(false) }
    var perms by remember(pkg) { mutableStateOf<List<PermissionEntry>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var reloadKey by remember(pkg) { mutableIntStateOf(0) }
    var pending by remember(pkg) { mutableStateOf<AppAction?>(null) }

    BackHandler(onBack = onBack)

    LaunchedEffect(pkg, reloadKey) {
        detail = vm.fetchAppDetail(pkg)
        perms = runCatching { vm.fetchPermissions(pkg) }.getOrDefault(emptyList())
        loaded = true
    }
    LaunchedEffect(Unit) {
        while (true) {
            vm.refreshProcs()
            delay(2500)
        }
    }

    val d = detail
    val running: List<ProcInfo> = if (d == null) {
        emptyList()
    } else {
        procs.filter { it.uid == d.uid && it.isApp }.ifEmpty { d.running }
    }
    val allFrozen = running.isNotEmpty() && running.all { it.state == 'T' || vm.isFrozenByPid(it.pid, it.startTime) }

    val execAction: (AppAction) -> Unit = { act ->
        val cur = detail
        if (cur != null && !busy) {
            busy = true
            scope.launch {
                try {
                    when (act) {
                        AppAction.FORCE_STOP -> {
                            val res = vm.forceStop(pkg)
                            toast(ctx, if (res.ok) "已强行停止 ${cur.label}" else "失败：${res.text.take(160)}")
                            vm.refreshProcs()
                            reloadKey++
                        }
                        AppAction.FREEZE -> {
                            val unfreeze = allFrozen
                            val ps = running
                            val sig = if (unfreeze) "CONT" else "STOP"
                            val verb = if (unfreeze) "解冻" else "冻结"
                            var ok = 0
                            var firstErr = ""
                            for (p in ps) {
                                val r = vm.signalProc(p.pid, sig)
                                if (r.ok) {
                                    ok++
                                } else if (firstErr.isBlank()) {
                                    firstErr = r.text.lineSequence().firstOrNull().orEmpty()
                                }
                            }
                            val msg = when {
                                ps.isEmpty() -> "${verb}失败：应用未在运行"
                                ok == ps.size -> "已${verb} ${ps.size} 个进程（SIG$sig）"
                                ok > 0 -> "${verb}完成：成功 $ok，失败 ${ps.size - ok}" +
                                    if (firstErr.isNotBlank()) "（$firstErr）" else ""
                                else -> "${verb}失败：${firstErr.ifBlank { "未知错误" }}"
                            }
                            toast(ctx, msg)
                            vm.refreshProcs()
                            reloadKey++
                        }
                        AppAction.DISABLE -> {
                            val enable = !cur.enabled
                            val res = vm.setAppEnabled(pkg, enable)
                            toast(
                                ctx,
                                if (res.ok) {
                                    "已${if (enable) "启用" else "禁用"} ${cur.label}"
                                } else {
                                    "失败：${res.text.take(160)}"
                                },
                            )
                            reloadKey++
                        }
                        AppAction.CLEAR_DATA -> {
                            val res = vm.clearAppData(pkg)
                            val line = res.firstLine()
                            toast(ctx, if (res.ok) "已清除 ${cur.label} 的数据（$line）" else "失败：$line")
                            vm.refreshProcs()
                            reloadKey++
                        }
                        AppAction.UNINSTALL -> {
                            val res = vm.uninstallApp(pkg, cur.isSystem)
                            toast(
                                ctx,
                                if (res.ok) {
                                    if (cur.isSystem) "已从当前用户卸载 ${cur.label}，可随时恢复安装"
                                    else "已卸载 ${cur.label}"
                                } else {
                                    "失败：${res.text.take(160)}"
                                },
                            )
                            reloadKey++
                        }
                        AppAction.RESTORE -> {
                            val res = vm.restoreApp(pkg)
                            toast(ctx, if (res.ok) "已恢复安装 ${cur.label}" else "失败：${res.text.take(160)}")
                            reloadKey++
                        }
                        AppAction.EXPORT -> {
                            val res = vm.exportApk(pkg)
                            toast(ctx, if (res.ok) res.out.ifBlank { "导出完成" } else "失败：${res.text.take(200)}")
                        }
                    }
                } finally {
                    busy = false
                }
            }
        }
    }

    val openAppInfo: () -> Unit = {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(intent)
        } catch (_: Throwable) {
            toast(ctx, "无法打开系统应用信息页")
        }
    }

    val refreshAll: () -> Unit = {
        reloadKey++
        scope.launch { vm.refreshProcs() }
    }

    Column(Modifier.fillMaxSize()) {
        TopBarDetail(
            title = d?.label ?: pkg,
            onBack = onBack,
            subtitle = pkg,
            actions = {
                if (engine == Engine.SHIZUKU) {
                    Badge(text = "SHIZUKU", tone = pal.accent)
                    Spacer(Modifier.width(8.dp))
                } else if (engine == Engine.NONE) {
                    Badge(text = "未授权", tone = pal.red)
                    Spacer(Modifier.width(8.dp))
                }
                IconAction(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "刷新",
                    onClick = { refreshAll() },
                    tone = if (busy) pal.accent else pal.text2,
                )
            },
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = Dim.page, end = Dim.page, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(Dim.section),
        ) {
            if (d == null) {
                item(key = "loading") {
                    if (!loaded) {
                        EmptyState(title = "正在读取应用信息…")
                    } else {
                        EmptyState(
                            title = "应用已卸载或不存在",
                            subtitle = "该应用已从设备中完全移除，无法继续读取它的信息。",
                            action = {
                                PrimaryButton(text = "返回应用列表", onClick = { onBack() })
                            },
                        )
                    }
                }
            } else {
                item(key = "hero") {
                    HeroCard(
                        pkg = pkg,
                        detail = d,
                        running = running,
                        perms = perms,
                    )
                }
                item(key = "control") {
                    Column(Modifier.fillMaxWidth()) {
                        SectionHeader(
                            title = "运行控制",
                            eyebrow = "CONTROL",
                            action = {
                                if (busy) {
                                    Text(
                                        text = "执行中…",
                                        color = pal.accent,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                    )
                                }
                            },
                        )
                        Spacer(Modifier.height(Dim.gap))
                        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
                            ActionRow(
                                icon = Icons.Outlined.PowerSettingsNew,
                                title = "强行停止",
                                subtitle = "am force-stop $pkg",
                                tone = pal.red,
                                enabled = !busy,
                                showDivider = false,
                                onClick = { pending = AppAction.FORCE_STOP },
                            )
                            ActionRow(
                                icon = if (allFrozen) Icons.Outlined.PlayArrow else Icons.Outlined.AcUnit,
                                title = if (allFrozen) "解冻" else "冻结",
                                subtitle = if (allFrozen) "kill -CONT" else "kill -STOP",
                                tone = if (allFrozen) pal.accent else pal.amber,
                                enabled = engine == Engine.ROOT && running.isNotEmpty() && !busy,
                                onClick = { pending = AppAction.FREEZE },
                            )
                        }
                    }
                }
                item(key = "package") {
                    Column(Modifier.fillMaxWidth()) {
                        SectionHeader(title = "安装状态", eyebrow = "PACKAGE")
                        Spacer(Modifier.height(Dim.gap))
                        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
                            ActionRow(
                                icon = if (d.enabled) Icons.Outlined.Block else Icons.Outlined.CheckCircle,
                                title = if (d.enabled) "禁用" else "启用",
                                subtitle = if (d.enabled) "pm disable-user --user 0 $pkg" else "pm enable --user 0 $pkg",
                                tone = if (d.enabled) pal.amber else pal.accent,
                                enabled = !busy,
                                showDivider = false,
                                onClick = { pending = AppAction.DISABLE },
                            )
                            if (d.installed) {
                                ActionRow(
                                    icon = Icons.Outlined.Delete,
                                    title = "卸载",
                                    subtitle = if (d.isSystem) "pm uninstall --user 0 $pkg" else "pm uninstall $pkg",
                                    tone = pal.red,
                                    enabled = !busy,
                                    onClick = { pending = AppAction.UNINSTALL },
                                )
                            } else {
                                ActionRow(
                                    icon = Icons.Outlined.RestartAlt,
                                    title = "恢复安装",
                                    subtitle = "pm install-existing --user 0 $pkg",
                                    tone = pal.accent,
                                    enabled = !busy,
                                    onClick = { pending = AppAction.RESTORE },
                                )
                            }
                        }
                    }
                }
                item(key = "data") {
                    Column(Modifier.fillMaxWidth()) {
                        SectionHeader(title = "数据", eyebrow = "DATA")
                        Spacer(Modifier.height(Dim.gap))
                        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
                            ActionRow(
                                icon = Icons.Outlined.DeleteSweep,
                                title = "清除数据",
                                subtitle = "pm clear --user 0 $pkg",
                                tone = pal.red,
                                enabled = !busy,
                                showDivider = false,
                                onClick = { pending = AppAction.CLEAR_DATA },
                            )
                            ActionRow(
                                icon = Icons.Outlined.FileDownload,
                                title = "导出 APK",
                                subtitle = "pm path $pkg → cp",
                                tone = pal.accent,
                                enabled = engine == Engine.ROOT && !busy,
                                onClick = { execAction(AppAction.EXPORT) },
                            )
                        }
                    }
                }
                item(key = "more") {
                    Column(Modifier.fillMaxWidth()) {
                        SectionHeader(title = "其他", eyebrow = "MORE")
                        Spacer(Modifier.height(Dim.gap))
                        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
                            ActionRow(
                                icon = Icons.Outlined.Info,
                                title = "系统设置",
                                subtitle = "打开系统的应用信息页",
                                tone = pal.blue,
                                showDivider = false,
                                onClick = { openAppInfo() },
                            )
                        }
                        if (engine != Engine.ROOT) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "冻结 / 解冻与导出 APK 需要 Root 引擎；当前引擎不支持的操作已置灰。",
                                color = pal.text3,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                    }
                }
                item(key = "procs") {
                    LiveProcessGroup(
                        running = running,
                        isFrozen = { p -> p.state == 'T' || vm.isFrozenByPid(p.pid, p.startTime) },
                    )
                }
                item(key = "perms") {
                    PermissionsGroup(
                        perms = perms,
                        busy = busy,
                        onRefresh = {
                            if (!busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        perms = runCatching { vm.fetchPermissions(pkg) }.getOrDefault(emptyList())
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        },
                        onToggle = { perm, checked ->
                            if (!busy) {
                                busy = true
                                scope.launch {
                                    try {
                                        val res = vm.setPermission(pkg, perm.name, checked)
                                        toast(
                                            ctx,
                                            if (res.ok) {
                                                "已${if (checked) "授予" else "撤销"} ${perm.label}"
                                            } else {
                                                "失败：${res.text.take(140)}"
                                            },
                                        )
                                        perms = runCatching { vm.fetchPermissions(pkg) }.getOrDefault(emptyList())
                                    } finally {
                                        busy = false
                                    }
                                }
                            }
                        },
                    )
                }
                item(key = "info") {
                    AppInfoGroup(detail = d)
                }
            }
        }
    }

    val pendingAct = pending
    if (d != null && pendingAct != null) {
        val spec: ActionConfirm? = when (pendingAct) {
            AppAction.FORCE_STOP -> ActionConfirm(
                title = "强行停止",
                text = "将执行 am force-stop $pkg，结束 ${d.label} 的全部进程并清除其通知。",
                confirmText = "强行停止",
                danger = true,
            )
            AppAction.FREEZE -> if (allFrozen) {
                ActionConfirm(
                    title = "解冻应用",
                    text = "将向 ${running.size} 个进程发送 SIGCONT（kill -CONT），恢复 ${d.label} 的运行。",
                    confirmText = "解冻",
                    danger = false,
                )
            } else {
                ActionConfirm(
                    title = "冻结应用",
                    text = "将向 ${running.size} 个进程发送 SIGSTOP（kill -STOP），${d.label} 会被挂起并停止获得 CPU 时间，直到解冻或强停。",
                    confirmText = "冻结",
                    danger = false,
                )
            }
            AppAction.DISABLE -> if (d.enabled) {
                ActionConfirm(
                    title = "禁用应用",
                    text = "将执行 pm disable-user --user 0 $pkg，${d.label} 会从桌面消失并无法启动，可随时重新启用。",
                    confirmText = "禁用",
                    danger = true,
                )
            } else {
                ActionConfirm(
                    title = "启用应用",
                    text = "将执行 pm enable --user 0 $pkg，重新启用 ${d.label}。",
                    confirmText = "启用",
                    danger = false,
                )
            }
            AppAction.CLEAR_DATA -> ActionConfirm(
                title = "清除数据",
                text = "将执行 pm clear --user 0 $pkg，永久删除 ${d.label} 的全部私有数据（等同于恢复出厂设置）。此操作不可撤销。",
                confirmText = "清除数据",
                danger = true,
            )
            AppAction.UNINSTALL -> if (d.isSystem) {
                val dataPartitionPreload = d.apkPath.startsWith("/data/")
                ActionConfirm(
                    title = "卸载系统应用",
                    text = if (dataPartitionPreload) {
                        "将执行 pm uninstall --user 0 $pkg。该预装应用实际安装在数据分区，卸载后可能无法通过「恢复安装」找回（部分机型可直接从系统分区 APK 重装）。建议先「导出 APK」备份，或改用「禁用」。"
                    } else {
                        "将执行 pm uninstall --user 0 $pkg：仅对当前用户卸载，可随时恢复安装，系统分区不受影响。"
                    },
                    confirmText = "卸载",
                    danger = true,
                )
            } else {
                ActionConfirm(
                    title = "卸载应用",
                    text = "将卸载 ${d.label}（$pkg）及其全部数据，此操作不可撤销。",
                    confirmText = "卸载",
                    danger = true,
                )
            }
            AppAction.RESTORE -> ActionConfirm(
                title = "恢复安装",
                text = "将执行 pm install-existing --user 0 $pkg，为当前用户重新安装 ${d.label}。",
                confirmText = "恢复安装",
                danger = false,
            )
            AppAction.EXPORT -> null
        }
        if (spec != null) {
            ConfirmDialog(
                title = spec.title,
                text = spec.text,
                confirmText = spec.confirmText,
                danger = spec.danger,
                onConfirm = {
                    pending = null
                    execAction(pendingAct)
                },
                onDismiss = { pending = null },
            )
        }
    }
}

@Composable
private fun HeroCard(
    pkg: String,
    detail: AppDetail,
    running: List<ProcInfo>,
    perms: List<PermissionEntry>?,
) {
    val pal = LocalPalette.current
    val granted = perms?.count { it.granted } ?: 0
    val total = perms?.size ?: 0
    val memKb = running.sumOf { it.rssKb }

    Box(Modifier.fillMaxWidth()) {
        GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg = pkg, label = detail.label, size = 64.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = detail.label,
                        color = pal.text,
                        fontSize = 22.sp,
                        lineHeight = 26.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = "$pkg · v${detail.versionName} (${detail.versionCode})",
                        color = pal.text3,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (running.isNotEmpty()) {
                    Badge(text = "运行中 ${running.size} 进程", tone = pal.lime)
                } else {
                    Badge(text = "未运行", tone = pal.text3)
                }
                if (!detail.installed) {
                    Badge(text = "已移除", tone = pal.red)
                } else if (!detail.enabled) {
                    Badge(text = "已禁用", tone = pal.amber)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (detail.isSystem) "系统应用" else "用户应用",
                    color = pal.text3,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                )
            }
            if (!detail.installed) {
                Spacer(Modifier.height(9.dp))
                Text(
                    text = "当前用户已卸载此应用，可在「安装状态」中恢复安装",
                    color = pal.text3,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }
            Spacer(Modifier.height(14.dp))
            RowDivider()
            Spacer(Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                MiniStat(
                    value = running.size.toString(),
                    label = "进程数",
                    modifier = Modifier.weight(1f),
                )
                MiniStat(
                    value = if (running.isEmpty()) "0 KB" else formatKb(memKb),
                    label = "内存",
                    modifier = Modifier.weight(1f),
                )
                MiniStat(
                    value = if (perms == null) "读取中" else "$granted/$total",
                    label = "已授权权限",
                    modifier = Modifier.weight(1f),
                )
            }
        }
        ScanlineBeam(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(Dim.radiusL)),
            color = pal.accent,
        )
    }
}

@Composable
private fun LiveProcessGroup(
    running: List<ProcInfo>,
    isFrozen: (ProcInfo) -> Boolean,
) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "实时进程",
            eyebrow = "PROCESSES",
            action = {
                if (running.isNotEmpty()) {
                    Text(
                        text = "${running.size} 进程 · ${formatKb(running.sumOf { it.rssKb })}",
                        color = pal.text3,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                    )
                }
            },
        )
        Spacer(Modifier.height(Dim.gap))
        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            if (running.isEmpty()) {
                Text(
                    text = "未在运行",
                    color = pal.text3,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                )
            } else {
                running.forEachIndexed { i, p ->
                    if (i > 0) RowDivider(Modifier.padding(start = 14.dp))
                    val frozen = isFrozen(p)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = p.name,
                            color = pal.text,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "PID ${p.pid}",
                            color = pal.text3,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = formatKb(p.rssKb),
                            color = pal.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(8.dp))
                        Badge(
                            text = if (frozen) "已冻结" else cpuStateName(p.state),
                            tone = procStateTone(p.state, frozen, pal),
                        )
                    }
                }
            }
        }
    }
}

private fun procStateTone(state: Char, frozen: Boolean, pal: com.scalpel.app.ui.theme.ScalpelPalette): Color = when {
    frozen || state == 'T' -> pal.amber
    state == 'R' -> pal.lime
    state == 'Z' -> pal.red
    state == 'D' -> pal.amber
    state == 'S' -> pal.blue
    else -> pal.text2
}

@Composable
private fun PermissionsGroup(
    perms: List<PermissionEntry>?,
    busy: Boolean,
    onRefresh: () -> Unit,
    onToggle: (PermissionEntry, Boolean) -> Unit,
) {
    val pal = LocalPalette.current
    val granted = perms?.count { it.granted } ?: 0
    val total = perms?.size ?: 0
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "运行时权限 ($granted/$total)",
            eyebrow = "PERMISSIONS",
            action = {
                GhostButton(
                    text = "刷新",
                    onClick = { onRefresh() },
                    icon = Icons.Outlined.Refresh,
                )
            },
        )
        Spacer(Modifier.height(Dim.gap))
        GlassCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            when {
                perms == null -> Text(
                    text = "读取中…",
                    color = pal.text3,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                )

                perms.isEmpty() -> Text(
                    text = "此应用没有可切换的运行时权限",
                    color = pal.text3,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                )

                else -> perms.forEachIndexed { i, perm ->
                    SwitchRow(
                        title = perm.label,
                        checked = perm.granted,
                        onChange = { checked -> onToggle(perm, checked) },
                        subtitle = perm.shortName,
                        enabled = !busy,
                        showDivider = i > 0,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppInfoGroup(detail: AppDetail) {
    Column(Modifier.fillMaxWidth()) {
        SectionHeader(title = "应用信息", eyebrow = "INFO")
        Spacer(Modifier.height(Dim.gap))
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            InfoLine(label = "UID", value = detail.uid.toString())
            InfoLine(label = "版本", value = "${detail.versionName.ifEmpty { "-" }} (${detail.versionCode})")
            InfoLine(label = "SDK", value = "targetSdk ${detail.targetSdk} / minSdk ${detail.minSdk}")
            InfoLine(label = "安装时间", value = formatDate(detail.firstInstallTime))
            InfoLine(label = "更新时间", value = formatDate(detail.lastUpdateTime))
            if (detail.dataDir.isNotBlank()) InfoLine(label = "数据目录", value = detail.dataDir)
            if (detail.apkPath.isNotBlank()) InfoLine(label = "APK 路径", value = detail.apkPath)
            InfoLine(label = "声明权限", value = "${detail.permissionsDeclared} 项")
            if (detail.abi.isNotBlank()) InfoLine(label = "ABI", value = detail.abi)
        }
    }
}

private fun toast(ctx: Context, msg: String) {
    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}
