package com.scalpel.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette

// ============================================================ Containers / layout

/**
 * Primary surface container. Depth comes from tonal steps + a whisper of top light, never from
 * colored outlines. `highlighted` only raises the surface one step and brightens the hairline.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: Dp = Dim.card,
    tone: Int = 1,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val pal = LocalPalette.current
    val bg = when {
        highlighted -> pal.surfaceHi
        tone == 1 -> pal.surface
        tone == 2 -> pal.surfaceHi
        else -> pal.surfaceTop
    }
    val shape = RoundedCornerShape(Dim.radiusL)
    val borderColor = if (highlighted) pal.borderHi.copy(alpha = 0.75f) else pal.border
    val topLight = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = 0.022f), Color.Transparent),
        startY = 0f,
        endY = 140f,
    )
    var m = modifier
        .clip(shape)
        .background(bg, shape)
        .background(topLight, shape)
        .border(1.dp, borderColor, shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(padding), content = content)
}

/**
 * Section header: bold Chinese title + optional trailing action. The `eyebrow` parameter is kept
 * for source compatibility but intentionally not rendered (English micro-labels read as template noise).
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val pal = LocalPalette.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            color = pal.text,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        action?.invoke()
    }
}

/** Hairline divider that fades at both ends (never a full-width hard line). */
@Composable
fun RowDivider(modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, pal.border.copy(alpha = 0.75f), pal.border.copy(alpha = 0.75f), Color.Transparent)
                )
            )
    )
}

/** Per-tab large title: strong Chinese typography, quiet subtitle, trailing icon actions. */
@Composable
fun TabHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val pal = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = Dim.page, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = pal.text,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.sp,
                maxLines = 1,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = pal.text2,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions?.invoke(this)
    }
}

/** Full-screen detail page header with back action. */
@Composable
fun TopBarDetail(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val pal = LocalPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(icon = Icons.Outlined.ArrowBack, contentDescription = "返回", onClick = onBack)
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = pal.text,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = pal.text3,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions?.invoke(this)
    }
}

// ==================================================================== Data display

/** Hero number: large monospace value with optional unit and caption. */
@Composable
fun BigNumber(
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    label: String? = null,
    color: Color = LocalPalette.current.text,
    size: TextUnit = 30.sp,
) {
    val pal = LocalPalette.current
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                color = color,
                fontSize = size,
                lineHeight = size * 1.08f,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = (-1).sp,
                maxLines = 1,
            )
            if (unit != null) {
                Spacer(Modifier.width(4.dp))
                Text(
                    text = unit,
                    color = pal.text3,
                    fontSize = (size.value * 0.38f).sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(bottom = (size.value * 0.10f).dp),
                )
            }
        }
        if (label != null) {
            Spacer(Modifier.height(3.dp))
            Text(label, color = pal.text3, fontSize = 11.5.sp, lineHeight = 15.sp, maxLines = 1)
        }
    }
}

/** Small stat: value (mono) over caption. */
@Composable
fun MiniStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    color: Color = LocalPalette.current.text,
) {
    val pal = LocalPalette.current
    Column(modifier) {
        Text(
            text = value,
            color = color,
            fontSize = 14.5.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = FontFamily.Monospace,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(1.dp))
        Text(label, color = pal.text3, fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1)
    }
}

/** Label / value line for info blocks. */
@Composable
fun InfoLine(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = LocalPalette.current.text,
    mono: Boolean = true,
) {
    val pal = LocalPalette.current
    Row(modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = pal.text3, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.width(96.dp))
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

/** Precision meter bar (animated). */
@Composable
fun MeterBar(
    fraction: Float,
    tone: Color,
    modifier: Modifier = Modifier,
    height: Dp = 4.dp,
) {
    val pal = LocalPalette.current
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(450), label = "meter")
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(pal.surfaceTop)
    ) {
        if (f > 0.004f) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(f)
                    .clip(RoundedCornerShape(50))
                    .background(Brush.horizontalGradient(listOf(tone.copy(alpha = 0.55f), tone)))
            )
        }
    }
}

/** Mini equalizer-style bars (per-core load...). */
@Composable
fun SparkBars(
    values: List<Float>,
    modifier: Modifier = Modifier,
    tone: Color = LocalPalette.current.accent,
    height: Dp = 30.dp,
) {
    Row(modifier.height(height), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
        values.forEach { v ->
            val f by animateFloatAsState(v.coerceIn(0f, 1f), tween(350), label = "spark")
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(maxOf(f, 0.05f))
                        .clip(RoundedCornerShape(2.dp))
                        .background(Brush.verticalGradient(listOf(tone.copy(alpha = 0.9f), tone.copy(alpha = 0.28f))))
                )
            }
        }
    }
}

/** Small status dot; pulse only for live indicators (animated in the draw phase, no recomposition). */
@Composable
fun StatusDot(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 6.dp,
    pulse: Boolean = false,
) {
    if (!pulse) {
        Box(modifier.size(size).background(color, CircleShape))
        return
    }
    val transition = rememberInfiniteTransition(label = "dotPulse")
    val a by transition.animateFloat(
        0.35f,
        1f,
        infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "dotAlpha",
    )
    Canvas(modifier.size(size)) {
        drawCircle(color.copy(alpha = a), radius = this.size.minDimension / 2f)
    }
}

/** Low-key status badge (state only, never decoration). */
@Composable
fun Badge(text: String, tone: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(5.dp))
            .background(tone.copy(alpha = 0.11f))
            .padding(horizontal = 5.dp, vertical = 1.5.dp)
    ) {
        Text(text, color = tone, fontSize = 10.sp, lineHeight = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val pal = LocalPalette.current
    Column(
        modifier.fillMaxWidth().padding(vertical = 44.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = pal.text2, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = pal.text3, fontSize = 12.5.sp, lineHeight = 18.sp)
        }
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            action()
        }
    }
}

// ======================================================================== Controls

/** Segmented control: iOS-style neutral thumb, never tinted by the accent color. */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    val outer = RoundedCornerShape(Dim.radiusM)
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(outer)
            .background(pal.surfaceHi)
            .border(1.dp, pal.border, outer)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEachIndexed { i, label ->
            val selected = i == selectedIndex
            val inner = RoundedCornerShape(Dim.radiusS)
            val bg by animateColorAsState(
                if (selected) pal.surfaceTop else Color.Transparent,
                tween(200),
                label = "segBg",
            )
            val fg by animateColorAsState(
                if (selected) pal.text else pal.text2,
                tween(200),
                label = "segFg",
            )
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(inner)
                    .background(bg)
                    .then(
                        if (selected) Modifier.border(1.dp, pal.borderHi.copy(alpha = 0.7f), inner)
                        else Modifier
                    )
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Secondary filter chip (neutral; tone is intentionally ignored for selection color). */
@Composable
fun FilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null,
    tone: Color? = null,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .clip(shape)
            .background(if (selected) pal.surfaceTop else pal.surfaceHi)
            .border(1.dp, if (selected) pal.borderHi else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            color = if (selected) pal.text else pal.text2,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
        if (count != null) {
            Spacer(Modifier.width(5.dp))
            Text(
                text = count.toString(),
                color = if (selected) pal.text2 else pal.text3,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
            )
        }
    }
}

/** The single main intent of a screen / sheet. One per context. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(Dim.radiusM)
    val bg = if (enabled) pal.accent else pal.surfaceHi
    val fg = if (enabled) pal.onAccent else pal.text3
    Row(
        modifier
            .heightIn(min = 46.dp)
            .clip(shape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, color = fg, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/**
 * Secondary action. Neutral actions (tone == accent) are rendered monochrome; only semantic
 * tones (amber / red / blue...) color the icon + label. The surface itself stays neutral.
 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tone: Color = LocalPalette.current.accent,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(Dim.radiusM)
    val neutral = tone == pal.accent
    val fg = when {
        !enabled -> pal.text3
        neutral -> pal.text
        else -> tone
    }
    Row(
        modifier
            .heightIn(min = Dim.touch)
            .clip(shape)
            .background(if (enabled) pal.surfaceHi else pal.surfaceHi.copy(alpha = 0.55f))
            .border(1.dp, pal.border, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = text,
            color = fg,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Tertiary action: no fill, no border. */
@Composable
fun GhostButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    tone: Color = LocalPalette.current.text2,
) {
    val pal = LocalPalette.current
    val fg = if (enabled) tone else pal.text3
    Row(
        modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(Dim.radiusS))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, color = fg, fontSize = 12.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Compact icon action: bare line icon by default; `filled` only for the main icon action (send). */
@Composable
fun IconAction(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: Color = LocalPalette.current.text2,
    size: Dp = 38.dp,
    filled: Boolean = false,
    enabled: Boolean = true,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(12.dp)
    val fg = when {
        !enabled -> pal.text3
        filled -> pal.onAccent
        else -> tone
    }
    val bg = when {
        filled && enabled -> pal.accent
        filled -> pal.accent.copy(alpha = 0.26f)
        else -> Color.Transparent
    }
    Box(
        modifier
            .size(size)
            .clip(shape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(size * 0.54f))
    }
}

/**
 * Settings-style action row: bare line icon + title + command hint + chevron.
 * Neutral actions use a monochrome icon; semantic tones (red/amber/blue) color only icon + label.
 */
@Composable
fun ActionRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    tone: Color = LocalPalette.current.accent,
    enabled: Boolean = true,
    showDivider: Boolean = true,
) {
    val pal = LocalPalette.current
    val neutral = tone == pal.accent
    val fg = when {
        !enabled -> pal.text3
        neutral -> pal.text
        else -> tone
    }
    val iconTint = when {
        !enabled -> pal.text3
        neutral -> pal.text2
        else -> tone
    }
    Column(modifier.fillMaxWidth()) {
        if (showDivider) RowDivider(Modifier.padding(start = 52.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = fg,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = pal.text3,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = pal.text3.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

/** Switch row for toggles (permissions, effects). */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    showDivider: Boolean = true,
) {
    val pal = LocalPalette.current
    Column(modifier.fillMaxWidth()) {
        if (showDivider) RowDivider(Modifier.padding(start = 16.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) { onChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (enabled) pal.text else pal.text3,
                    fontSize = 14.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(subtitle, color = pal.text3, fontSize = 11.5.sp, lineHeight = 16.sp)
                }
            }
            Spacer(Modifier.width(10.dp))
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = pal.onAccent,
                    checkedTrackColor = pal.accent,
                    uncheckedThumbColor = pal.text2,
                    uncheckedTrackColor = pal.surfaceTop,
                    uncheckedBorderColor = pal.border,
                ),
            )
        }
    }
}

/** Refined search input. */
@Composable
fun SearchField(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(Dim.radiusM)
    Row(
        modifier
            .fillMaxWidth()
            .height(Dim.touch)
            .clip(shape)
            .background(pal.surfaceHi)
            .border(1.dp, pal.border, shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = pal.text3, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(9.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(placeholder, color = pal.text3, fontSize = 13.5.sp, maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = pal.text, fontSize = 14.sp),
                cursorBrush = SolidColor(pal.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                Icons.Outlined.Close,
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
