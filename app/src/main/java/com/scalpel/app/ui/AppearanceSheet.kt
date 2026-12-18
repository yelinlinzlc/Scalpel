package com.scalpel.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scalpel.app.ui.components.FilterPill
import com.scalpel.app.ui.components.GhostButton
import com.scalpel.app.ui.components.GlassCard
import com.scalpel.app.ui.components.SectionHeader
import com.scalpel.app.ui.components.SheetContainer
import com.scalpel.app.ui.components.SwitchRow
import com.scalpel.app.ui.theme.AppearanceManager
import com.scalpel.app.ui.theme.Dim
import com.scalpel.app.ui.theme.LocalPalette
import com.scalpel.app.ui.theme.ThemePreset
import com.scalpel.app.ui.theme.Themes

/**
 * Appearance sheet v3 ("调色板"): a horizontal strip of live mini-preview preset cards, a ring
 * swatch picker for the accent, a calm background selector and the effect switches.
 */
@Composable
fun AppearanceSheet(onDismiss: () -> Unit) {
    val pal = LocalPalette.current
    val settings by AppearanceManager.settings.collectAsState()

    SheetContainer(onDismiss = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("外观套件", color = pal.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text("调色板 · 实时预览 · 自动保存", color = pal.text2, fontSize = 12.5.sp)
                }
                GhostButton(
                    text = "恢复默认",
                    icon = Icons.Outlined.RestartAlt,
                    onClick = { AppearanceManager.reset() },
                )
            }

            Spacer(Modifier.height(Dim.section))

            // ----------------------------------------------------------- Presets
            SectionHeader("预设主题")
            Spacer(Modifier.height(Dim.gap))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Themes.presets.forEach { preset ->
                    PresetCard(
                        preset = preset,
                        selected = settings.presetId == preset.id,
                        onClick = { AppearanceManager.applyPreset(preset.id) },
                    )
                }
            }

            Spacer(Modifier.height(Dim.section))

            // ------------------------------------------------------- Accent color
            SectionHeader(
                title = "强调色",
                action = {
                    FilterPill(
                        text = "跟随预设",
                        selected = settings.accentOverride == 0L,
                        onClick = { AppearanceManager.update(settings.copy(accentOverride = 0L)) },
                    )
                },
            )
            Spacer(Modifier.height(Dim.gap + 2.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Themes.accentSwatches.chunked(5).forEach { rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        rowItems.forEach { (name, argb) ->
                            val isSelected = settings.accentOverride == argb
                            val c = Color(argb)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { AppearanceManager.update(settings.copy(accentOverride = argb)) }
                                    .padding(vertical = 4.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    // outer ring only when selected
                                    Box(
                                        Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) Color.White.copy(alpha = 0.10f) else Color.Transparent),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(c)
                                                .border(
                                                    1.dp,
                                                    Color.White.copy(alpha = 0.14f),
                                                    CircleShape,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Outlined.Check,
                                                    contentDescription = null,
                                                    tint = if (c.luminance() > 0.5f) Color(0xFF06110F) else Color.White,
                                                    modifier = Modifier.size(17.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    name,
                                    color = if (isSelected) pal.text else pal.text3,
                                    fontSize = 10.5.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(Dim.section))

            // --------------------------------------------------------- Background
            SectionHeader("背景")
            Spacer(Modifier.height(Dim.gap))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Themes.bgStyles.forEach { (id, name) ->
                    FilterPill(
                        text = name,
                        selected = settings.bgStyle == id,
                        onClick = { AppearanceManager.update(settings.copy(bgStyle = id)) },
                    )
                }
            }

            Spacer(Modifier.height(Dim.section))

            // ------------------------------------------------------------ Effects
            SectionHeader("动态效果")
            Spacer(Modifier.height(Dim.gap))
            GlassCard(padding = 0.dp) {
                SwitchRow(
                    title = "扫描光带",
                    subtitle = "主视觉卡片上的流光扫描线",
                    checked = settings.scanline,
                    onChange = { AppearanceManager.update(settings.copy(scanline = it)) },
                    showDivider = false,
                )
                SwitchRow(
                    title = "环境光流动",
                    subtitle = "背景光晕缓慢漂移，关闭后静止省电",
                    checked = settings.ambient,
                    onChange = { AppearanceManager.update(settings.copy(ambient = it)) },
                )
                SwitchRow(
                    title = "呼吸脉冲",
                    subtitle = "实时状态指示灯的明暗呼吸",
                    checked = settings.pulse,
                    onChange = { AppearanceManager.update(settings.copy(pulse = it)) },
                )
                SwitchRow(
                    title = "紧凑模式",
                    subtitle = "列表行更密集，一屏显示更多条目",
                    checked = settings.compact,
                    onChange = { AppearanceManager.update(settings.copy(compact = it)) },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Horizontal theme card with a live mini mock of the preset (background, card, meter, accent dots). */
@Composable
private fun PresetCard(preset: ThemePreset, selected: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val accent = Color(preset.accent)
    val secondary = Color(preset.secondary)
    val surface = Color(preset.surface)
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .width(108.dp)
            .clip(shape)
            .background(if (selected) pal.surfaceHi else pal.surface)
            .border(1.dp, if (selected) pal.borderHi else pal.border, shape)
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        // Mini mock of the UI rendered in the preset's palette.
        Box(
            Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(Brush.verticalGradient(listOf(Color(preset.bgTop), Color(preset.bgBottom))))
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(11.dp)),
        ) {
            Column(Modifier.padding(10.dp)) {
                Box(
                    Modifier
                        .width(24.dp)
                        .height(4.dp)
                        .background(Color.White.copy(alpha = 0.86f), RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .width(38.dp)
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(2.dp))
                )
                Spacer(Modifier.weight(1f))
                // meter
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.09f), RoundedCornerShape(2.dp))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.62f)
                            .height(3.dp)
                            .background(accent, RoundedCornerShape(2.dp))
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(accent, CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.size(8.dp).background(secondary, CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Box(Modifier.size(8.dp).background(surface, CircleShape).border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape))
                }
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(16.dp)
                        .background(accent, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Outlined.Check,
                        contentDescription = "当前",
                        tint = if (accent.luminance() > 0.5f) Color(0xFF06110F) else Color.White,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = preset.name,
            color = pal.text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = preset.desc,
            color = pal.text3,
            fontSize = 10.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
