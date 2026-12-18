package com.scalpel.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.rememberPulseAlpha

/** Standard card container with themed surface, hairline border and rounded corners. */
@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    glow: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    val borderColor = if (glow && pal.cardGlow) pal.borderHi else pal.border
    var m = modifier
        .clip(shape)
        .background(Brush.verticalGradient(listOf(pal.surfaceTop, pal.surface)), shape)
        .border(1.dp, borderColor, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

/** Section header: accent tick + bold title + optional trailing content. */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val pal = LocalPalette.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(3.dp)
                .height(14.dp)
                .background(pal.accent, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = pal.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp)
        Spacer(Modifier.weight(1f))
        trailing?.invoke(this)
    }
}

/** Tiny monospace badge. */
@Composable
fun Tag(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    fontSize: TextUnit = 9.5.sp,
) {
    val shape = RoundedCornerShape(6.dp)
    val fg = if (filled) {
        if (color.luminance() > 0.5f) Color(0xFF06110F) else Color.White
    } else color
    Box(
        modifier
            .clip(shape)
            .background(if (filled) color else color.copy(alpha = 0.13f))
            .border(1.dp, if (filled) Color.Transparent else color.copy(alpha = 0.34f), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            lineHeight = fontSize * 1.25f,
            maxLines = 1,
        )
    }
}

/** Glowing status dot with optional breathing animation. */
@Composable
fun LiveDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 8.dp,
    pulse: Boolean = true,
) {
    val a = if (pulse) rememberPulseAlpha(min = 0.30f, max = 1f, durationMs = 1400) else 1f
    Canvas(modifier.size(size * 2f)) {
        val r = size.toPx() / 2f
        val c = center
        drawCircle(color.copy(alpha = 0.18f * a), radius = r * 1.95f, center = c)
        drawCircle(color.copy(alpha = 0.35f * a), radius = r * 1.35f, center = c)
        drawCircle(color, radius = r, center = c)
    }
}

/** Thin animated progress bar. */
@Composable
fun ThinBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
    track: Color = LocalPalette.current.surfaceHi,
) {
    val target = fraction.coerceIn(0f, 1f)
    val f by animateFloatAsState(targetValue = target, animationSpec = tween(420), label = "thinBar")
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(track)
    ) {
        if (f > 0.001f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(f)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(color.copy(alpha = 0.65f), color)))
            )
        }
    }
}

/** Key/value row with fixed label column. */
@Composable
fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = LocalPalette.current.text,
    mono: Boolean = true,
    labelWidth: Dp = 92.dp,
) {
    val pal = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(vertical = 4.5.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = pal.text2, fontSize = 12.5.sp, modifier = Modifier.width(labelWidth))
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Compact metric: big monospace value above a small label. */
@Composable
fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color? = null,
    valueSize: TextUnit = 17.sp,
) {
    val pal = LocalPalette.current
    Column(modifier) {
        Text(
            text = value,
            color = accent ?: pal.text,
            fontSize = valueSize,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(label, color = pal.text3, fontSize = 10.5.sp, maxLines = 1)
    }
}

/** Centered stat: value + label. */
@Composable
fun StatBlock(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    color: Color = LocalPalette.current.text,
    valueSize: TextUnit = 18.sp,
) {
    val pal = LocalPalette.current
    Column(modifier) {
        Text(
            text = value,
            color = color,
            fontSize = valueSize,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(label, color = pal.text3, fontSize = 10.5.sp, maxLines = 1)
    }
}

/** Horizontal scrollable single-select filter chips. */
@Composable
fun ChipRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        options.forEachIndexed { i, label ->
            val selected = i == selectedIndex
            val shape = RoundedCornerShape(50)
            Box(
                Modifier
                    .clip(shape)
                    .background(if (selected) pal.accentSoft else pal.surface.copy(alpha = 0.72f))
                    .border(1.dp, if (selected) pal.accentBorder else pal.border, shape)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = label,
                    color = if (selected) pal.accent else pal.text2,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Rounded search input with leading magnifier and clear button. */
@Composable
fun SearchPill(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(13.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(pal.surface)
            .border(1.dp, pal.border, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = pal.text3, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, color = pal.text3, fontSize = 13.sp, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = pal.text, fontSize = 13.5.sp),
                cursorBrush = SolidColor(pal.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "清空",
                tint = pal.text3,
                modifier = Modifier
                    .size(18.dp)
                    .clickable { onChange("") },
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            trailing()
        }
    }
}

/** Small outlined pill button (e.g. sort selector, header actions). */
@Composable
fun MiniPill(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    active: Boolean = false,
    color: Color? = null,
    onClick: () -> Unit,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(10.dp)
    val fg = color ?: if (active) pal.accent else pal.text2
    Row(
        modifier
            .clip(shape)
            .background(if (active) pal.accentSoft else pal.surface)
            .border(1.dp, if (active) pal.accentBorder else pal.border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(text, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Tonal action button used for privileged operations. */
@Composable
fun ActionButton(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    filled: Boolean = false,
    onClick: () -> Unit,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(12.dp)
    val bg = when {
        !enabled -> pal.surfaceHi.copy(alpha = 0.45f)
        filled -> color
        else -> color.copy(alpha = 0.13f)
    }
    val fg = when {
        !enabled -> pal.text3
        filled -> if (color.luminance() > 0.5f) Color(0xFF06110F) else Color.White
        else -> color
    }
    val borderColor = when {
        !enabled -> pal.border.copy(alpha = 0.5f)
        filled -> Color.Transparent
        else -> color.copy(alpha = 0.34f)
    }
    Row(
        modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Styled confirmation dialog for destructive / privileged actions. */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String = "确认",
    danger: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val pal = LocalPalette.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.surface,
        titleContentColor = pal.text,
        textContentColor = pal.text2,
        shape = RoundedCornerShape(20.dp),
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = { Text(text, fontSize = 13.5.sp, lineHeight = 20.sp) },
        confirmButton = {
            TextButton(onClick = {
                onConfirm()
            }) {
                Text(confirmText, color = if (danger) pal.red else pal.accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = pal.text2)
            }
        },
    )
}

/** Centered subtle hint when a list is empty. */
@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    Box(modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = pal.text3, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

/** Red error banner. */
@Composable
fun ErrorBanner(text: String, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pal.redSoft)
            .border(1.dp, pal.red.copy(alpha = 0.35f), shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = pal.red, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = pal.red, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
    }
}

/** Monospace code block (cmdline, raw output...). */
@Composable
fun MonoBlock(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = LocalPalette.current.text2,
    fontSize: TextUnit = 11.5.sp,
    maxLines: Int = Int.MAX_VALUE,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(pal.bgBottom.copy(alpha = 0.65f))
            .border(1.dp, pal.border.copy(alpha = 0.55f), shape)
            .padding(10.dp)
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = fontSize,
            fontFamily = FontFamily.Monospace,
            lineHeight = fontSize * 1.45f,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Process state badge: 运行 / 睡眠 / 已冻结 / 僵尸 ... */
@Composable
fun ProcStateTag(state: Char) {
    val pal = LocalPalette.current
    val (label, color) = when (state) {
        'R' -> "运行" to pal.lime
        'T' -> "已冻结" to pal.amber
        't' -> "跟踪" to pal.amber
        'Z' -> "僵尸" to pal.red
        'D' -> "D 等待" to pal.amber
        'I' -> "空闲" to pal.text2
        'S' -> "睡眠" to pal.blue
        else -> state.toString() to pal.text2
    }
    Tag(label, color)
}

/** Styled Material3 bottom sheet wrapper. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetContainer(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pal = LocalPalette.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = pal.surface,
        contentColor = pal.text,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 4.dp)) {
                Box(
                    Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .background(pal.borderHi, RoundedCornerShape(50))
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            content = content,
        )
    }
}

/** Small circular icon badge (used in headers / stats). */
@Composable
fun IconTile(
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(color.copy(alpha = 0.13f))
            .border(1.dp, color.copy(alpha = 0.30f), shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(size * 0.52f))
    }
}

/** Tiny unobtrusive spacer helper */
@Composable
fun VSpace(h: Dp) = Spacer(Modifier.height(h))

/** Small circle dot (no animation). */
@Composable
fun Dot(color: Color, size: Dp = 6.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(color, CircleShape))
}
