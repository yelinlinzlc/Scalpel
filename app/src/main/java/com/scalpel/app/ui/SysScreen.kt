package com.scalpel.app.ui

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.AppViewModel
import com.scalpel.app.core.Engine
import com.scalpel.app.core.RootState
import com.scalpel.app.data.CpuPolicy
import com.scalpel.app.data.DeviceState
import com.scalpel.app.data.MemInfo
import com.scalpel.app.data.StorageStat
import com.scalpel.app.data.SysInfoRow
import com.scalpel.app.data.ThermalZone
import com.scalpel.app.ui.components.ActionRow
import com.scalpel.app.ui.components.Badge
import com.scalpel.app.ui.components.BigNumber
import com.scalpel.app.ui.components.ConfirmDialog
import com.scalpel.app.ui.components.EmptyState
import com.scalpel.app.ui.components.FilterPill
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.InfoLine
import com.scalpel.app.ui.components.MeterBar
import com.scalpel.app.ui.components.MiniStat
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.SecondaryButton
import com.scalpel.app.ui.components.SectionHeader
import com.scalpel.app.ui.components.SheetContainer
import com.scalpel.app.ui.components.SparkBars
import com.scalpel.app.ui.components.TabHeader
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.ScanlineBeam
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 设备页：CPU（环形仪表 + 各 policy 频率/占用 + 调度器切换）、内存、电池、温度、存储、设备与内核。
 * 透明背景；轮询 refreshDevice()，运行中每 1500ms 刷新一次。
 */
@Composable
fun SysScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val device by vm.device.collectAsState()
    val storage by vm.storage.collectAsState()
    val engine by vm.engine.collectAsState()
    val root by vm.root.collectAsState()
    val sysRows by vm.sysRows.collectAsState()
    val checkingRoot by vm.checkingRoot.collectAsState()

    LaunchedEffect(Unit) {
        while (true) {
            runCatching { vm.refreshDevice() }
            delay(1500)
        }
    }

    var govTarget by remember { mutableStateOf<CpuPolicy?>(null) }
    var govBusy by remember { mutableStateOf(false) }
    var selinuxConfirm by remember { mutableStateOf(false) }
    var selinuxBusy by remember { mutableStateOf(false) }

    val dev = device
    val subtitle = remember(sysRows) {
        val d = sysRows.firstOrNull { it.label == "设备" }?.value
        val s = sysRows.firstOrNull { it.label == "系统" }?.value
        listOfNotNull(d?.takeIf { it.isNotBlank() }, s?.takeIf { it.isNotBlank() })
            .joinToString(" · ")
            .ifBlank { null }
    }

    Column(modifier.fillMaxSize()) {
        TabHeader(title = "设备", subtitle = subtitle)

        if (dev == null) {
            EmptyState(
                title = "正在采集设备数据…",
                modifier = Modifier.weight(1f),
                subtitle = if (engine == Engine.NONE && !checkingRoot) {
                    "无可用权限引擎：请点击右上角 ROOT / SHIZUKU 胶囊完成授权"
                } else {
                    null
                },
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = Dim.page, end = Dim.page, top = 4.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(Dim.section),
            ) {
                item(key = "cpu") {
                    Box(Modifier.fillMaxWidth()) {
                        GlassCard(modifier = Modifier.fillMaxWidth(), highlighted = true) {
                            CpuCardContent(device = dev, onOpenGovernor = { govTarget = it })
                        }
                        ScanlineBeam(
                            modifier = Modifier.matchParentSize().clip(RoundedCornerShape(Dim.radiusL)),
                            color = pal.accent,
                            durationMs = 5200,
                        )
                    }
                }
                item(key = "mem") {
                    MemoryCard(dev.mem, Modifier.fillMaxWidth())
                }
                item(key = "battery") {
                    BatteryCard(dev, Modifier.fillMaxWidth())
                }
                if (dev.thermal.isNotEmpty()) {
                    item(key = "thermal") {
                        ThermalCard(dev.thermal, Modifier.fillMaxWidth())
                    }
                }
                val st = storage
                if (st != null) {
                    item(key = "storage") {
                        StorageCard(st, Modifier.fillMaxWidth())
                    }
                }
                item(key = "device") {
                    DeviceInfoCard(
                        device = dev,
                        root = root,
                        checkingRoot = checkingRoot,
                        engine = engine,
                        selinuxBusy = selinuxBusy,
                        sysRows = sysRows,
                        onRequestToggleSelinux = { selinuxConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }

    val policy = govTarget
    if (policy != null) {
        GovernorSheet(
            policy = policy,
            canWrite = engine == Engine.ROOT,
            busy = govBusy,
            onDismiss = { if (!govBusy) govTarget = null },
            onPick = { gov ->
                if (!govBusy && engine == Engine.ROOT) {
                    govBusy = true
                    scope.launch {
                        val res = vm.setGovernor(gov)
                        govBusy = false
                        Toast.makeText(ctx, res.text, Toast.LENGTH_SHORT).show()
                        govTarget = null
                    }
                }
            },
        )
    }

    if (selinuxConfirm && dev != null) {
        val toPermissive = dev.selinux == "Enforcing"
        ConfirmDialog(
            title = if (toPermissive) "切换 SELinux 为 Permissive？" else "恢复 SELinux 为 Enforcing？",
            text = if (toPermissive) {
                "Permissive（宽容模式）下内核只记录而不拦截越权访问，任何应用都可能借此绕过沙箱读取其他应用的数据。仅在调试或特殊场景临时使用，完成后建议立即恢复 Enforcing。"
            } else {
                "Enforcing（强制模式）会重新拦截违反安全策略的访问，系统安全性恢复正常。"
            },
            confirmText = if (toPermissive) "切到 Permissive" else "恢复 Enforcing",
            danger = toPermissive,
            onConfirm = {
                selinuxConfirm = false
                selinuxBusy = true
                scope.launch {
                    val res = vm.setSelinux(!toPermissive)
                    selinuxBusy = false
                    Toast.makeText(ctx, res.text, Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { selinuxConfirm = false },
        )
    }
}

// ----------------------------------------------------------------------- CPU

@Composable
private fun CpuCardContent(device: DeviceState, onOpenGovernor: (CpuPolicy) -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        CpuDonut(usage = device.totalCpuUsage)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            val policies = device.policies
            if (policies.isEmpty()) {
                Text("无法读取 cpufreq", color = pal.text3, fontSize = 12.sp, lineHeight = 17.sp)
            } else {
                policies.forEachIndexed { index, p ->
                    if (index > 0) {
                        Spacer(Modifier.height(if (pal.compact) 7.dp else 9.dp))
                        RowDivider()
                        Spacer(Modifier.height(if (pal.compact) 7.dp else 9.dp))
                    }
                    CpuPolicyBlock(p = p, onOpenGovernor = { onOpenGovernor(p) })
                }
            }
        }
    }

    val perCore = device.perCoreUsage
    if (perCore.isNotEmpty()) {
        Spacer(Modifier.height(if (pal.compact) 10.dp else 14.dp))
        Text("每核负载", color = pal.text3, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 1)
        Spacer(Modifier.height(6.dp))
        SparkBars(
            values = perCore.entries.sortedBy { it.key }.map { it.value / 100f },
            modifier = Modifier.fillMaxWidth(),
            tone = pal.accent,
            height = 30.dp,
        )
    }
}

@Composable
private fun CpuDonut(usage: Int, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val clamped = usage.coerceIn(0, 100)
    val animated by animateFloatAsState(
        targetValue = clamped.toFloat(),
        animationSpec = tween(durationMillis = 450),
        label = "cpuGauge",
    )
    Box(modifier.size(104.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokePx = 8.dp.toPx()
            val inset = strokePx / 2f + 2.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)

            drawArc(
                color = pal.surfaceTop,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            val sweep = animated.coerceIn(0f, 100f) / 100f * 360f
            if (sweep > 0.4f) {
                drawArc(
                    color = pal.accent,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }
        BigNumber(value = clamped.toString(), unit = "%", size = 22.sp)
    }
}

@Composable
private fun CpuPolicyBlock(p: CpuPolicy, onOpenGovernor: () -> Unit) {
    val pal = LocalPalette.current
    val usageColor = when {
        p.usage >= 70 -> pal.red
        p.usage >= 40 -> pal.amber
        else -> pal.lime
    }
    val freqFraction = if (p.maxKhz > 0L) p.curKhz.toFloat() / p.maxKhz.toFloat() else 0f
    val govText = p.governor.ifEmpty { "默认" }
    val canPick = p.governor.isNotEmpty() && p.availGovernors.isNotEmpty()

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = p.id,
                color = pal.text,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${p.cores.size} 核",
                color = pal.text3,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            if (canPick) {
                FilterPill(
                    text = govText,
                    selected = true,
                    onClick = onOpenGovernor,
                )
            } else {
                Badge(text = govText, tone = pal.text2)
            }
        }
        Spacer(Modifier.height(if (pal.compact) 4.dp else 6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${formatKhz(p.curKhz)} / ${formatKhz(p.maxKhz)}",
                color = pal.text2,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${p.usage}%",
                color = usageColor,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
        Spacer(Modifier.height(5.dp))
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            MeterBar(fraction = freqFraction, tone = pal.accent, modifier = Modifier.fillMaxWidth(), height = 4.dp)
            MeterBar(fraction = p.usage / 100f, tone = usageColor, modifier = Modifier.fillMaxWidth(), height = 4.dp)
        }
    }
}

@Composable
private fun GovernorSheet(
    policy: CpuPolicy,
    canWrite: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val pal = LocalPalette.current
    SheetContainer(onDismiss = onDismiss) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "CPU 调度器",
                    color = pal.text,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${policy.id} · ${policy.cores.size} 核",
                    color = pal.text3,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            Badge(text = policy.governor.ifEmpty { "默认" }, tone = pal.accent)
        }
        Spacer(Modifier.height(Dim.gap))

        if (!canWrite) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = pal.amber,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "需要 Root 引擎才能修改调度器，当前为只读",
                    color = pal.amber,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(Dim.gap))
        }

        if (policy.availGovernors.isEmpty()) {
            Text("该 policy 未暴露可用调度器", color = pal.text3, fontSize = 12.sp, lineHeight = 17.sp)
        } else {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                padding = 0.dp,
                tone = 2,
            ) {
                policy.availGovernors.forEachIndexed { index, gov ->
                    val current = gov == policy.governor
                    ActionRow(
                        icon = Icons.Outlined.Tune,
                        title = if (current) "$gov · 当前" else gov,
                        onClick = { onPick(gov) },
                        subtitle = governorDesc(gov),
                        tone = if (current) pal.accent else pal.text2,
                        enabled = canWrite && !busy,
                        showDivider = index > 0,
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

private fun governorDesc(gov: String): String = when (gov.lowercase(Locale.US)) {
    "performance" -> "性能优先"
    "schedutil" -> "调度器驱动"
    "walt" -> "负载跟踪"
    "conservative" -> "保守省电"
    "powersave" -> "省电"
    "interactive" -> "交互式"
    "ondemand" -> "按需"
    "userspace" -> "用户空间"
    else -> gov
}

// ------------------------------------------------------------------ Memory

@Composable
private fun MemoryCard(mem: MemInfo, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val total = mem.totalKb.coerceAtLeast(0L)
    val used = (mem.totalKb - mem.availableKb).coerceAtLeast(0L)
    val usedFraction = if (total > 0L) used.toFloat() / total.toFloat() else 0f
    val usedPct = (usedFraction * 100f).roundToInt().coerceIn(0, 100)
    val cacheKb = mem.cachedKb + mem.buffersKb
    val swapText = if (mem.swapTotalKb > 0L) {
        val usedSwap = (mem.swapTotalKb - mem.swapFreeKb).coerceAtLeast(0L)
        "${formatGb(usedSwap)}/${formatGb(mem.swapTotalKb)}"
    } else {
        "未启用"
    }

    GlassCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = "内存", eyebrow = "MEMORY")
        Spacer(Modifier.height(if (pal.compact) 8.dp else 10.dp))
        BigNumber(
            value = "${formatGb(used)} / ${formatGb(total)}",
            unit = "GB",
            label = "已用 / 总量 · $usedPct%",
            size = 22.sp,
        )
        Spacer(Modifier.height(9.dp))
        MeterBar(fraction = usedFraction, tone = pal.accent, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(if (pal.compact) 9.dp else 12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStat(value = formatKb(mem.availableKb), label = "可用", modifier = Modifier.weight(1.2f))
            MiniStat(value = formatKb(mem.anonKb), label = "应用内存", modifier = Modifier.weight(1.05f))
            MiniStat(value = formatKb(cacheKb), label = "缓存 (可回收)", modifier = Modifier.weight(1.25f))
            MiniStat(value = swapText, label = "交换 (GB)", modifier = Modifier.weight(1.15f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "已用 = 总量 − 可用；可用包含可回收缓存，各项不作简单相加。",
            color = pal.text3,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
        )
    }
}

// ----------------------------------------------------------------- Battery

@Composable
private fun BatteryCard(device: DeviceState, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val status = device.batteryStatus.ifBlank { "未知" }
    val charging = status == "充电中" || status == "已充满"
    val statusColor = if (charging) pal.lime else pal.text2
    val level = device.batteryLevel
    val levelColor = when {
        level in 0..15 -> pal.red
        charging -> pal.lime
        else -> pal.text
    }
    val tempColor = when {
        device.batteryTempC > 45f -> pal.red
        device.batteryTempC > 40f -> pal.amber
        else -> pal.text
    }

    GlassCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = "电池",
            eyebrow = "BATTERY",
            action = { Badge(text = status, tone = statusColor) },
        )
        Spacer(Modifier.height(if (pal.compact) 8.dp else 11.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniStat(
                value = if (level >= 0) "$level%" else "未知",
                label = "电量",
                modifier = Modifier.weight(1f),
                color = levelColor,
            )
            MiniStat(
                value = String.format(Locale.US, "%.1f°C", device.batteryTempC),
                label = "温度",
                modifier = Modifier.weight(1f),
                color = tempColor,
            )
            MiniStat(
                value = String.format(Locale.US, "%.2f V", device.batteryVoltageV),
                label = "电压",
                modifier = Modifier.weight(1f),
            )
            MiniStat(
                value = if (device.batteryCurrentMa != 0) kotlin.math.abs(device.batteryCurrentMa).toString() else "未知",
                label = when {
                    device.batteryCurrentMa == 0 -> "电流"
                    status == "放电中" -> "放电 mA"
                    status == "充电中" -> "充电 mA"
                    else -> "电流 mA"
                },
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(if (pal.compact) 6.dp else 8.dp))
        InfoLine(label = "健康状态", value = device.batteryHealth, mono = false)
    }
}

// ----------------------------------------------------------------- Thermal

@Composable
private fun ThermalCard(zones: List<ThermalZone>, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    GlassCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = "温度", eyebrow = "THERMAL")
        Spacer(Modifier.height(if (pal.compact) 8.dp else 10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(if (pal.compact) 7.dp else 10.dp)) {
            zones.forEach { z ->
                // Silicon junctions run much hotter than the shell: separate thresholds per group.
                val hotPart = z.type == "CPU" || z.type == "GPU" || z.type == "基带"
                val amberAt = if (hotPart) 58f else 42f
                val redAt = if (hotPart) 75f else 50f
                val c = when {
                    z.tempC >= redAt -> pal.red
                    z.tempC >= amberAt -> pal.amber
                    else -> pal.text
                }
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = z.type,
                            color = pal.text2,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = String.format(Locale.US, "%.1f°C", z.tempC),
                            color = c,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    MeterBar(
                        fraction = z.tempC / 100f,
                        tone = if (c == pal.text) pal.text3 else c,
                        modifier = Modifier.fillMaxWidth(),
                        height = 3.dp,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "各组取该类传感器最高值；CPU / GPU / 基带 为芯片结温，阈值高于机身。",
            color = pal.text3,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
        )
    }
}

// ----------------------------------------------------------------- Storage

@Composable
private fun StorageCard(storage: Pair<StorageStat, StorageStat>, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    GlassCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = "存储", eyebrow = "STORAGE")
        Spacer(Modifier.height(if (pal.compact) 8.dp else 10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(if (pal.compact) 9.dp else 12.dp)) {
            StorageRow(label = "内部存储", path = "/data", stat = storage.first)
            StorageRow(label = "共享存储", path = "/storage/emulated/0", stat = storage.second)
        }
    }
}

@Composable
private fun StorageRow(label: String, path: String, stat: StorageStat) {
    val pal = LocalPalette.current
    val fraction = stat.usedFraction
    val pct = (fraction * 100f).roundToInt().coerceIn(0, 100)
    val high = fraction > 0.9f
    val barColor = if (high) pal.red else pal.accent
    Column(Modifier.fillMaxWidth()) {
        InfoLine(
            label = label,
            value = "${formatBytes(stat.usedBytes)} / ${formatBytes(stat.totalBytes)} · $pct%",
            valueColor = if (high) pal.red else pal.text,
        )
        Text(
            text = path,
            color = pal.text3,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 96.dp),
        )
        Spacer(Modifier.height(6.dp))
        MeterBar(fraction = fraction, tone = barColor, modifier = Modifier.fillMaxWidth(), height = 5.dp)
    }
}

// ----------------------------------------------------------- Device & kernel

@Composable
private fun DeviceInfoCard(
    device: DeviceState,
    root: RootState,
    checkingRoot: Boolean,
    engine: Engine,
    selinuxBusy: Boolean,
    sysRows: List<SysInfoRow>,
    onRequestToggleSelinux: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    val selinux = device.selinux
    val selinuxColor = when (selinux) {
        "Enforcing" -> pal.lime
        "Permissive" -> pal.amber
        else -> pal.text2
    }
    val toPermissive = selinux == "Enforcing"
    val canToggle = selinux == "Enforcing" || selinux == "Permissive"
    val rootText = if (root.available) {
        listOf(root.manager, root.managerVersion)
            .filter { it.isNotBlank() && it != "-" }
            .joinToString(" · ")
            .ifEmpty { "su" }
    } else if (checkingRoot) {
        "检测中…"
    } else {
        "未授权"
    }
    // 设备 / 系统 已出现在页签副标题里，这里不再重复。
    val extraRows = sysRows.filterNot { it.label == "设备" || it.label == "系统" }

    GlassCard(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = "设备与内核", eyebrow = "SYSTEM")
        Spacer(Modifier.height(if (pal.compact) 6.dp else 8.dp))
        InfoLine(
            label = "SELinux",
            value = selinux,
            valueColor = selinuxColor,
        )
        // The toggle sits on its own row: the value never wraps and the button keeps its full label.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            SecondaryButton(
                text = if (toPermissive) "切到 Permissive" else "恢复 Enforcing",
                onClick = onRequestToggleSelinux,
                icon = if (toPermissive) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                enabled = engine == Engine.ROOT && canToggle && !selinuxBusy,
                tone = if (toPermissive) pal.amber else pal.accent,
            )
        }
        Spacer(Modifier.height(if (pal.compact) 6.dp else 8.dp))
        RowDivider()
        Spacer(Modifier.height(if (pal.compact) 4.dp else 6.dp))
        InfoLine(
            label = "Root 方案",
            value = rootText,
            valueColor = if (root.available) pal.text else pal.text2,
        )
        InfoLine(label = "运行时间", value = formatUptime(device.uptimeSec))
        if (device.loads.isNotEmpty()) {
            InfoLine(
                label = "负载",
                value = device.loads.joinToString(" ") { String.format(Locale.US, "%.2f", it) },
            )
        }
        if (device.coreCount > 0) {
            InfoLine(label = "CPU 核心", value = device.coreCount.toString())
        }
        val selinuxCtx = root.context
        if (root.available && selinuxCtx.isNotBlank() && selinuxCtx != "-") {
            InfoLine(label = "SELinux 上下文", value = selinuxCtx, valueColor = pal.text2)
        }
        if (extraRows.isNotEmpty()) {
            Spacer(Modifier.height(if (pal.compact) 4.dp else 6.dp))
            RowDivider()
            Spacer(Modifier.height(if (pal.compact) 4.dp else 6.dp))
            extraRows.forEach { r ->
                InfoLine(label = r.label, value = r.value, mono = r.mono)
            }
        }
    }
}

// ------------------------------------------------------------------ Helpers

private fun formatGb(kb: Long): String = String.format(Locale.US, "%.1f", kb.coerceAtLeast(0L) / 1048576.0)
