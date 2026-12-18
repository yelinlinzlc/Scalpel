package com.scalpel.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.AppViewModel
import com.scalpel.app.core.Engine
import com.scalpel.app.core.RootState
import com.scalpel.app.core.ShizukuState
import com.scalpel.app.data.ShellRunResult
import com.scalpel.app.ui.components.Badge
import com.scalpel.app.ui.components.FilterPill
import com.scalpel.app.ui.components.GhostButton
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.IconAction
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.StatusDot
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.rememberPulseAlpha
import kotlinx.coroutines.launch

/** 单条终端记录：命令 + 可选结果（null 表示仍在运行）。 */
private data class ShellBlock(val cmd: String, val result: ShellRunResult? = null)

private val shellErrorRegex = Regex(
    "error|denied|not found|Exception|失败|Permission",
    RegexOption.IGNORE_CASE,
)

private val quickCommands = listOf(
    "id",
    "getenforce",
    "uptime",
    "df -h",
    "ip addr",
    "dumpsys battery",
    "ps -A | wc -l",
    "cat /proc/loadavg",
)

/**
 * 终端页：通过当前权限引擎执行 shell 命令（20 秒超时，支持 cd 跟踪工作目录）。
 * 透明背景；底部输入行随 IME 上移（imePadding），不处理状态栏 / 底部导航栏 inset。
 */
@Composable
fun ShellScreen(vm: AppViewModel, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val engine by vm.engine.collectAsState()
    val root by vm.root.collectAsState()
    val shizuku by vm.shizuku.collectAsState()

    val blocks = remember { mutableStateListOf<ShellBlock>() }
    var input by remember { mutableStateOf("") }
    var cwd by remember { mutableStateOf("/") }
    val history = remember { mutableStateListOf<String>() }
    var historyIndex by remember { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    fun run(cmd: String) {
        val c = cmd.trim()
        if (c.isEmpty()) return
        blocks.add(ShellBlock(c))
        input = ""
        historyIndex = -1
        // 历史去重追加
        history.remove(c)
        history.add(c)
        scope.launch {
            listState.animateScrollToItem(blocks.lastIndex.coerceAtLeast(0))
        }
        scope.launch {
            val res = vm.runShell(c, cwd)
            cwd = res.cwd
            val i = blocks.indexOfLast { it.cmd == c && it.result == null }
            if (i >= 0) blocks[i] = ShellBlock(c, res)
            listState.animateScrollToItem(blocks.lastIndex.coerceAtLeast(0))
        }
    }

    fun historyUp() {
        if (history.isEmpty()) return
        historyIndex = if (historyIndex < 0) history.lastIndex else (historyIndex - 1).coerceAtLeast(0)
        input = history[historyIndex]
    }

    fun historyDown() {
        if (history.isEmpty() || historyIndex < 0) return
        if (historyIndex < history.lastIndex) {
            historyIndex += 1
            input = history[historyIndex]
        } else {
            historyIndex = -1
            input = ""
        }
    }

    val dotColor = when (engine) {
        Engine.ROOT -> pal.lime
        Engine.SHIZUKU -> pal.accent
        Engine.NONE -> pal.red
    }
    val engineText = when (engine) {
        Engine.ROOT -> "ROOT · uid 0"
        Engine.SHIZUKU -> "SHIZUKU · uid ${shizuku.uid}"
        Engine.NONE -> "无可用引擎"
    }
    val engineLabel = when (engine) {
        Engine.ROOT -> "ROOT"
        Engine.SHIZUKU -> "SHIZUKU"
        Engine.NONE -> "无引擎"
    }
    val promptHost = if (engine == Engine.ROOT && root.available) "root" else "shell"

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = Dim.page),
    ) {
        // ------------------------------------------------------------ 顶部状态条
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(color = dotColor, size = 7.dp, pulse = engine != Engine.NONE)
            Spacer(Modifier.width(8.dp))
            Text(
                text = engineText,
                color = if (engine == Engine.NONE) pal.red else pal.text,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = cwd,
                color = pal.text3,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(6.dp))
            GhostButton(
                text = "清空",
                onClick = {
                    blocks.clear()
                    historyIndex = -1
                },
                icon = Icons.Outlined.DeleteSweep,
            )
        }

        if (engine == Engine.NONE) {
            GlassCard(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                padding = 12.dp,
                tone = 2,
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    StatusDot(color = pal.red, size = 7.dp, modifier = Modifier.padding(top = 5.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        text = "无可用权限引擎：点击右上角 ROOT / SHIZUKU 胶囊完成授权",
                        color = pal.red,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }

        // ------------------------------------------------------------ 终端容器
        GlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            padding = 0.dp,
            tone = 1,
        ) {
            // 标题栏
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).background(pal.text3, CircleShape))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "$promptHost@android",
                    color = pal.text2,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
                Spacer(Modifier.weight(1f))
                Badge(text = engineLabel, tone = dotColor)
            }
            RowDivider()

            // 输出区
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (blocks.isEmpty()) {
                    item(key = "welcome") {
                        ShellWelcome(engine = engine, root = root, shizuku = shizuku)
                    }
                }
                itemsIndexed(blocks, key = { index, _ -> "block-$index" }) { _, block ->
                    ShellBlockItem(block)
                }
                if (blocks.none { it.result == null }) {
                    item(key = "idle-prompt") {
                        IdlePrompt()
                    }
                }
            }

            RowDivider()

            // 底部：快捷命令 + 输入行
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    quickCommands.forEach { cmd ->
                        FilterPill(
                            text = cmd,
                            selected = false,
                            onClick = { run(cmd) },
                            tone = pal.text2,
                        )
                    }
                }
                Spacer(Modifier.height(9.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val inputShape = RoundedCornerShape(Dim.radiusM)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(Dim.touch)
                            .clip(inputShape)
                            .background(pal.surfaceHi)
                            .border(1.dp, pal.border, inputShape)
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "❯",
                            color = pal.accent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (input.isEmpty()) {
                                Text(
                                    text = "输入 shell 命令…",
                                    color = pal.text3,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = input,
                                onValueChange = {
                                    input = it
                                    historyIndex = -1
                                },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = pal.text,
                                    fontSize = 13.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                ),
                                cursorBrush = SolidColor(pal.accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { run(input) }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    IconAction(
                        icon = Icons.Outlined.KeyboardArrowUp,
                        contentDescription = "上一条历史",
                        onClick = { historyUp() },
                        enabled = history.isNotEmpty(),
                        size = 40.dp,
                    )
                    IconAction(
                        icon = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "下一条历史",
                        onClick = { historyDown() },
                        enabled = history.isNotEmpty() && historyIndex >= 0,
                        size = 40.dp,
                    )
                    IconAction(
                        icon = Icons.Outlined.Send,
                        contentDescription = "发送",
                        onClick = { run(input) },
                        tone = pal.accent,
                        size = 44.dp,
                        filled = true,
                        enabled = input.isNotBlank(),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

// --------------------------------------------------------------- Sub-composables

@Composable
private fun ShellWelcome(engine: Engine, root: RootState, shizuku: ShizukuState) {
    val pal = LocalPalette.current
    val summary = when (engine) {
        Engine.ROOT -> {
            val mgr = root.manager.takeIf { it.isNotBlank() && it != "-" } ?: "su"
            val ver = root.managerVersion.trim()
            if (ver.isNotEmpty()) "ROOT · $mgr $ver" else "ROOT · $mgr"
        }
        Engine.SHIZUKU -> "SHIZUKU · uid ${shizuku.uid}"
        Engine.NONE -> "无可用引擎"
    }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "SCALPEL SHELL",
                color = pal.text2,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.8.sp,
                maxLines = 1,
            )
            Text(
                text = "  $summary",
                color = pal.text3,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "命令 20 秒超时 · 支持 cd",
            color = pal.text3,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "示例：id · getenforce · uptime · df -h · ip addr",
            color = pal.text2,
            fontSize = 11.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = "dumpsys battery · ps -A | wc -l · cat /proc/loadavg",
            color = pal.text2,
            fontSize = 11.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
        )
        Text(
            text = "cd /data/local/tmp · ls -la",
            color = pal.text2,
            fontSize = 11.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun ShellBlockItem(block: ShellBlock) {
    val pal = LocalPalette.current
    val res = block.result
    val failed = res != null && (res.code != 0 || res.timedOut)
    val blockShape = RoundedCornerShape(Dim.radiusS)
    val blockModifier = if (failed) {
        Modifier
            .fillMaxWidth()
            .clip(blockShape)
            .background(pal.redSoft)
            .border(1.dp, pal.red.copy(alpha = 0.25f), blockShape)
            .padding(horizontal = 10.dp, vertical = 9.dp)
    } else {
        Modifier.fillMaxWidth()
    }
    Column(blockModifier) {
        // 命令行
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Text(
                text = "❯",
                color = pal.accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = block.cmd,
                color = pal.text,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.weight(1f),
            )
        }
        if (res == null) {
            Spacer(Modifier.height(4.dp))
            RunningLine()
        } else {
            val lines = if (res.output.isEmpty()) emptyList() else res.output.lines()
            if (lines.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    lines.forEach { line ->
                        val isError = shellErrorRegex.containsMatchIn(line)
                        Text(
                            text = line.ifEmpty { " " },
                            color = if (isError) pal.red else pal.text.copy(alpha = 0.86f),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (res.code != 0) {
                    Badge(text = "exit ${res.code}", tone = pal.red)
                }
                if (res.timedOut) {
                    if (res.code != 0) Spacer(Modifier.width(5.dp))
                    Badge(text = "超时 20s", tone = pal.amber)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatDurationMs(res.durationMs),
                    color = pal.text3,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RunningLine() {
    val pal = LocalPalette.current
    val a = rememberPulseAlpha(min = 0.35f, max = 1f, durationMs = 900)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "运行中…",
            color = pal.text3.copy(alpha = a),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun BlinkingCursor(color: Color, fontSize: TextUnit) {
    val a = rememberPulseAlpha(min = 0.12f, max = 1f, durationMs = 900)
    Text(
        text = "█",
        color = color.copy(alpha = a),
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
    )
}

@Composable
private fun IdlePrompt() {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "❯",
            color = pal.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
        )
        Spacer(Modifier.width(7.dp))
        BlinkingCursor(color = pal.accent, fontSize = 11.5.sp)
    }
}
