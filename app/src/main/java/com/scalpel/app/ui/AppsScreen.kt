package com.scalpel.app.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.AppViewModel
import com.scalpel.app.data.AppInfo
import com.scalpel.app.ui.components.AppIcon
import com.scalpel.app.ui.components.Badge
import com.scalpel.app.ui.components.EmptyState
import com.scalpel.app.ui.components.FilterPill
import com.scalpel.app.ui.components.GhostButton
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.IconAction
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.SearchField
import com.scalpel.app.ui.components.SectionHeader
import com.scalpel.app.ui.components.SegmentedControl
import com.scalpel.app.ui.components.StatusDot
import com.scalpel.app.ui.components.TabHeader
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val RUNNING_PREVIEW = 6

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsScreen(vm: AppViewModel, onOpenApp: (String) -> Unit, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val scope = rememberCoroutineScope()

    val apps by vm.apps.collectAsState()
    val appsLoaded by vm.appsLoaded.collectAsState()
    val appsRefreshing by vm.appsRefreshing.collectAsState()

    var query by remember { mutableStateOf("") }
    var segment by remember { mutableIntStateOf(0) } // 0 用户 / 1 系统 / 2 全部
    var onlyRunning by remember { mutableStateOf(false) }
    var onlyDisabled by remember { mutableStateOf(false) }
    var onlyRemoved by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.ensureApps()
        while (true) {
            vm.refreshProcs()
            delay(3000)
        }
    }

    val userCount = remember(apps) { apps.count { !it.isSystem } }
    val sysCount = remember(apps) { apps.count { it.isSystem } }
    val runningCount = remember(apps) { apps.count { it.isRunning } }
    val disabledCount = remember(apps) { apps.count { !it.enabled && it.installed } }
    val removedCount = remember(apps) { apps.count { !it.installed } }

    val q = query.trim().lowercase()
    val filtered = remember(apps, q, segment, onlyRunning, onlyDisabled, onlyRemoved) {
        apps.filter { a ->
            val segOk = when (segment) {
                1 -> a.isSystem
                2 -> true
                else -> !a.isSystem
            }
            segOk &&
                (!onlyRunning || a.isRunning) &&
                (!onlyDisabled || (!a.enabled && a.installed)) &&
                (!onlyRemoved || !a.installed) &&
                appMatchesQuery(a, q)
        }
    }

    val runningApps = remember(filtered) { filtered.filter { it.isRunning }.sortedByDescending { it.runningMemKb } }
    val showRunningBlock = runningApps.isNotEmpty() &&
        (onlyRunning || (q.isEmpty() && segment != 1 && !onlyDisabled && !onlyRemoved))

    val groups: List<Pair<String, List<AppInfo>>> = remember(filtered) {
        filtered
            .groupBy { groupKey(it.label) }
            .toList()
            .sortedWith(compareBy({ if (it.first == "#") 1 else 0 }, { it.first }))
            .map { (key, list) -> key to list.sortedBy { it.label.lowercase() } }
    }

    Column(modifier.fillMaxSize()) {
        TabHeader(
            title = "应用",
            subtitle = "${apps.size} 个 · 用户 $userCount · 系统 $sysCount",
            actions = {
                IconAction(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = "刷新",
                    onClick = { scope.launch { vm.ensureApps(true) } },
                    tone = if (appsRefreshing) pal.accent else pal.text2,
                )
            },
        )

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Dim.page)
        ) {
            SearchField(
                value = query,
                onChange = { query = it },
                placeholder = "搜索应用 / 包名",
            )
            Spacer(Modifier.height(Dim.gap))
            SegmentedControl(
                options = listOf("用户", "系统", "全部"),
                selectedIndex = segment,
                onSelect = { segment = it },
            )
            Spacer(Modifier.height(Dim.gap))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterPill(
                    text = "运行中",
                    selected = onlyRunning,
                    onClick = { onlyRunning = !onlyRunning },
                    count = runningCount,
                    tone = pal.lime,
                )
                FilterPill(
                    text = "已禁用",
                    selected = onlyDisabled,
                    onClick = { onlyDisabled = !onlyDisabled },
                    count = disabledCount,
                    tone = pal.amber,
                )
                if (removedCount > 0) {
                    FilterPill(
                        text = "已移除",
                        selected = onlyRemoved,
                        onClick = { onlyRemoved = !onlyRemoved },
                        count = removedCount,
                        tone = pal.red,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = Dim.page, end = Dim.page, top = 4.dp, bottom = 28.dp),
        ) {
            when {
                !appsLoaded -> item(key = "loading") {
                    EmptyState(title = "正在读取应用列表…")
                }

                filtered.isEmpty() -> item(key = "empty") {
                    EmptyState(title = "没有匹配的应用", subtitle = "换个关键词或切换筛选")
                }

                else -> {
                    if (showRunningBlock) {
                        item(key = "running") {
                            Column(Modifier.fillMaxWidth()) {
                                SectionHeader(
                                    title = "正在运行",
                                    eyebrow = "RUNNING",
                                    action = {
                                        GhostButton(
                                            text = if (onlyRunning) "显示全部" else "查看全部",
                                            onClick = { onlyRunning = !onlyRunning },
                                        )
                                    },
                                )
                                Spacer(Modifier.height(Dim.gap))
                                GlassCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
                                    runningApps.take(RUNNING_PREVIEW).forEachIndexed { i, a ->
                                        if (i > 0) RowDivider(Modifier.padding(start = 60.dp))
                                        AppRow(
                                            app = a,
                                            compact = pal.compact,
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            onClick = { onOpenApp(a.pkg) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(Dim.section))
                            }
                        }
                    }

                    groups.forEach { (key, list) ->
                        stickyHeader(key = "group_$key") {
                            GroupHeader(key = key, count = list.size)
                        }
                        itemsIndexed(
                            items = list,
                            key = { _, a -> "row_${a.pkg}" },
                        ) { i, a ->
                            Column(Modifier.fillMaxWidth()) {
                                if (i > 0) RowDivider(Modifier.padding(start = 60.dp))
                                AppRow(
                                    app = a,
                                    compact = pal.compact,
                                    onClick = { onOpenApp(a.pkg) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(key: String, count: Int) {
    val pal = LocalPalette.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(pal.bgBottom.copy(alpha = 0.92f))
            .padding(top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = key,
            color = pal.text2,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = count.toString(),
            color = pal.text3,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
    }
}

@Composable
private fun AppRow(
    app: AppInfo,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val pal = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .height(if (compact) 50.dp else Dim.row)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(pkg = app.pkg, label = app.label, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = app.label,
                color = if (app.installed) pal.text else pal.text2,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = app.pkg,
                color = pal.text3,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        when {
            app.isRunning -> Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(color = pal.lime, pulse = true)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = formatKb(app.runningMemKb),
                    color = pal.text,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }

            !app.installed -> Badge(text = "已移除", tone = pal.red)

            !app.enabled -> Badge(text = "已禁用", tone = pal.amber)

            else -> Spacer(Modifier.width(0.dp))
        }
    }
}

private fun groupKey(label: String): String {
    val ch = label.trim().firstOrNull() ?: return "#"
    return when {
        ch.isLetter() -> ch.uppercaseChar().toString()
        ch.code > 0x2E80 -> ch.toString()
        else -> "#"
    }
}

private fun appMatchesQuery(a: AppInfo, q: String): Boolean {
    if (q.isEmpty()) return true
    return a.label.lowercase().contains(q) ||
        a.pkg.lowercase().contains(q) ||
        a.versionName.lowercase().contains(q) ||
        a.versionCode.toString().contains(q)
}
