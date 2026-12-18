package com.scalpel.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.AppViewModel
import com.scalpel.app.ui.components.IconAction
import com.scalpel.app.ui.components.RowDivider
import com.scalpel.app.ui.components.StatusDot
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.ScalpelBackground

enum class MainTab(val label: String, val icon: ImageVector) {
    PROCS("进程", Icons.Outlined.AccountTree),
    NET("网络", Icons.Outlined.Language),
    APPS("应用", Icons.Outlined.Apps),
    SYS("设备", Icons.Outlined.Memory),
    SHELL("终端", Icons.Outlined.Terminal),
}

@Composable
fun AppRoot(vm: AppViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var procPid by rememberSaveable { mutableIntStateOf(-1) }
    var appPkg by rememberSaveable { mutableStateOf("") }
    var showPrivilege by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        ScalpelBackground(Modifier.fillMaxSize())

        when {
            appPkg.isNotEmpty() -> {
                AppDetailScreen(vm = vm, pkg = appPkg, onBack = { appPkg = "" })
            }
            procPid >= 0 -> {
                ProcDetailScreen(
                    vm = vm,
                    pid = procPid,
                    onBack = { procPid = -1 },
                    onOpenApp = { pkg -> appPkg = pkg },
                )
            }
            else -> {
                Column(Modifier.fillMaxSize()) {
                    AppHeader(
                        vm = vm,
                        onOpenPrivilege = { showPrivilege = true },
                        onOpenAppearance = { showAppearance = true },
                    )
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                val forward = targetState > initialState
                                (fadeIn(tween(220)) + slideInHorizontally(tween(280)) { if (forward) it / 14 else -it / 14 }) togetherWith
                                    (fadeOut(tween(150)) + slideOutHorizontally(tween(220)) { if (forward) -it / 14 else it / 14 })
                            },
                            label = "tab",
                            modifier = Modifier.fillMaxSize(),
                        ) { t ->
                            when (t) {
                                0 -> ProcsScreen(vm, onOpenProc = { procPid = it }, modifier = Modifier.fillMaxSize())
                                1 -> NetScreen(vm, modifier = Modifier.fillMaxSize())
                                2 -> AppsScreen(vm, onOpenApp = { appPkg = it }, modifier = Modifier.fillMaxSize())
                                3 -> SysScreen(vm, modifier = Modifier.fillMaxSize())
                                else -> ShellScreen(vm, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                    AppBottomBar(tab = tab, onSelect = { tab = it })
                }
            }
        }

        if (showPrivilege) {
            PrivilegeSheet(vm = vm, onDismiss = { showPrivilege = false })
        }
        if (showAppearance) {
            AppearanceSheet(onDismiss = { showAppearance = false })
        }
    }
}

@Composable
private fun AppHeader(
    vm: AppViewModel,
    onOpenPrivilege: () -> Unit,
    onOpenAppearance: () -> Unit,
) {
    val pal = LocalPalette.current
    val root by vm.root.collectAsState()
    val shizuku by vm.shizuku.collectAsState()
    val ignoreRoot by vm.ignoreRoot.collectAsState()
    val checkingRoot by vm.checkingRoot.collectAsState()

    val rootActive = root.available && !ignoreRoot
    val rootDot = when {
        rootActive -> pal.lime
        checkingRoot || !root.checked -> pal.amber
        else -> pal.text3
    }
    val shzActive = shizuku.running && shizuku.authorized
    val shzDot = when {
        shzActive -> pal.accent
        shizuku.running && !shizuku.authorized -> pal.amber
        else -> pal.text3
    }

    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(48.dp)
            .padding(horizontal = Dim.page),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandMark(25.dp)
        Spacer(Modifier.width(8.dp))
        Text(
            text = "SCALPEL",
            color = pal.text2,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 3.5.sp,
            maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        // One combined engine status capsule: the active engine lights its LED.
        val engineActive = rootActive || shzActive
        val engineLabel = when {
            rootActive -> "ROOT"
            shzActive -> "SHIZUKU"
            checkingRoot || !root.checked || (shizuku.running && !shizuku.authorized) -> "检测中"
            else -> "未授权"
        }
        val engineDot = when {
            rootActive -> pal.lime
            shzActive -> pal.accent
            checkingRoot || !root.checked || (shizuku.running && !shizuku.authorized) -> pal.amber
            else -> pal.text3
        }
        Row(
            Modifier
                .clip(RoundedCornerShape(50))
                .background(pal.surfaceHi)
                .border(1.dp, pal.border, RoundedCornerShape(50))
                .clickable(onClick = onOpenPrivilege)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(engineDot, size = 6.dp, pulse = engineActive)
            Spacer(Modifier.width(6.dp))
            Text(
                text = engineLabel,
                color = if (engineActive) pal.text else pal.text3,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.6.sp,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(2.dp))
        IconAction(
            icon = Icons.Outlined.Palette,
            contentDescription = "外观套件",
            onClick = onOpenAppearance,
            tone = pal.text2,
            size = 36.dp,
        )
    }
}

@Composable
private fun AppBottomBar(tab: Int, onSelect: (Int) -> Unit) {
    val pal = LocalPalette.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(pal.bgBottom.copy(alpha = 0.92f))
            .navigationBarsPadding()
    ) {
        RowDivider()
        Row(
            Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEachIndexed { i, t ->
                val selected = i == tab
                val interaction = remember { MutableInteractionSource() }
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = interaction, indication = null) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = t.icon,
                        contentDescription = t.label,
                        tint = if (selected) pal.text else pal.text3,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = t.label,
                        color = if (selected) pal.text else pal.text3,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                    // A 3dp LED marks the active tab — the only accent color in the bar.
                    Box(
                        Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(if (selected) pal.accent else Color.Transparent)
                    )
                }
            }
        }
    }
}

/**
 * Brand logo: the scalpel mark, same geometry as the launcher icon
 * (tip lower-left, handle upper-right, one cyan cutting-edge accent).
 */
@Composable
fun BrandMark(size: Dp = 28.dp, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    Canvas(modifier.size(size)) {
        val w = this.size.width
        // Content spans 52.4 units of the 108-unit icon viewport; crop to 70 so the mark fills the box.
        val s = w / 70f
        val c = Offset(w / 2f, this.size.height / 2f)
        translate(left = c.x - 54f * s, top = c.y - 54f * s) {
            rotate(degrees = -45f, pivot = Offset(54f * s, 54f * s)) {
                val white = pal.text
                val blade = Path().apply {
                    moveTo(47.2f * s, 51.6f * s)
                    cubicTo(43.2f * s, 51.7f * s, 36.2f * s, 52.3f * s, 27.8f * s, 53.2f * s)
                    cubicTo(34.6f * s, 59.4f * s, 42.6f * s, 62.4f * s, 47.8f * s, 60.6f * s)
                    lineTo(47.8f * s, 51.6f * s)
                    close()
                }
                drawPath(blade, white)
                drawRect(white, topLeft = Offset(42.5f * s, 51.9f * s), size = Size(11f * s, 4.1f * s))
                val shoulder = Path().apply {
                    moveTo(49.5f * s, 50.6f * s)
                    lineTo(52f * s, 50.1f * s)
                    lineTo(52f * s, 57.9f * s)
                    lineTo(49.5f * s, 57.4f * s)
                    close()
                }
                drawPath(shoulder, white)
                val handle = Path().apply {
                    fillType = PathFillType.EvenOdd
                    moveTo(51f * s, 50.1f * s)
                    lineTo(76.2f * s, 50.1f * s)
                    arcTo(Rect(72.3f * s, 50.1f * s, 80.1f * s, 57.9f * s), -90f, 180f, false)
                    lineTo(51f * s, 57.9f * s)
                    close()
                    // cut-out grip slot
                    moveTo(61.15f * s, 53.35f * s)
                    lineTo(72.85f * s, 53.35f * s)
                    arcTo(Rect(72.2f * s, 53.35f * s, 73.5f * s, 54.65f * s), -90f, 180f, false)
                    lineTo(61.15f * s, 54.65f * s)
                    arcTo(Rect(60.5f * s, 53.35f * s, 61.8f * s, 54.65f * s), 90f, 180f, false)
                    close()
                }
                drawPath(handle, white)
                val edge = Path().apply {
                    moveTo(28.4f * s, 53.7f * s)
                    cubicTo(35.1f * s, 58.9f * s, 42.6f * s, 61.3f * s, 47.7f * s, 60.2f * s)
                }
                drawPath(edge, pal.accent, style = Stroke(width = 2f * s, cap = StrokeCap.Round))
            }
        }
    }
}
