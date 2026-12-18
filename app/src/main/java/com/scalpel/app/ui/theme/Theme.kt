package com.scalpel.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

// ---------------------------------------------------------------- Appearance

@Immutable
data class AppearanceSettings(
    val presetId: String = "obsidian",
    /** 0 = use the preset accent, otherwise an ARGB color picked by the user. */
    val accentOverride: Long = 0L,
    /** glow | aurora | plain */
    val bgStyle: String = "glow",
    val scanline: Boolean = false,
    val ambient: Boolean = false,
    val pulse: Boolean = true,
    val cardGlow: Boolean = false,
    val compact: Boolean = false,
)

data class ThemePreset(
    val id: String,
    val name: String,
    val desc: String,
    val accent: Long,
    val secondary: Long,
    val bgTop: Long,
    val bgBottom: Long,
    val surface: Long,
    val bgStyle: String,
    val scanline: Boolean,
    val ambient: Boolean,
    val pulse: Boolean,
    val cardGlow: Boolean,
)

object Themes {
    val presets: List<ThemePreset> = listOf(
        ThemePreset(
            "obsidian", "曜石", "石墨黑 · 青釉",
            accent = 0xFF5EEAD4, secondary = 0xFF99F6E4,
            bgTop = 0xFF090A0D, bgBottom = 0xFF050608, surface = 0xFF101216,
            bgStyle = "glow", scanline = false, ambient = false, pulse = true, cardGlow = false,
        ),
        ThemePreset(
            "graphite", "石墨", "纯黑白 · 克制",
            accent = 0xFFD9DEE5, secondary = 0xFFB8C0CA,
            bgTop = 0xFF08090A, bgBottom = 0xFF050506, surface = 0xFF111214,
            bgStyle = "plain", scanline = false, ambient = false, pulse = false, cardGlow = false,
        ),
        ThemePreset(
            "dusk", "暮蓝", "深蓝夜 · 冷蓝",
            accent = 0xFF8FB3FF, secondary = 0xFFB8CCFF,
            bgTop = 0xFF080B13, bgBottom = 0xFF05070C, surface = 0xFF0F131C,
            bgStyle = "glow", scanline = false, ambient = false, pulse = true, cardGlow = false,
        ),
        ThemePreset(
            "amber", "琥珀", "暖黑 · 琥珀",
            accent = 0xFFE6B27C, secondary = 0xFFF2CFA4,
            bgTop = 0xFF0B0907, bgBottom = 0xFF070605, surface = 0xFF141110,
            bgStyle = "glow", scanline = false, ambient = false, pulse = true, cardGlow = false,
        ),
        ThemePreset(
            "aurora", "极光", "紫青 · 流动",
            accent = 0xFFA99BFF, secondary = 0xFF6EE7E0,
            bgTop = 0xFF0A0A16, bgBottom = 0xFF06060D, surface = 0xFF11121E,
            bgStyle = "aurora", scanline = false, ambient = true, pulse = true, cardGlow = false,
        ),
    )

    fun preset(id: String): ThemePreset = presets.firstOrNull { it.id == id } ?: presets.first()

    fun hasPreset(id: String): Boolean = presets.any { it.id == id }

    /** Accent swatches for the appearance kit. */
    val accentSwatches: List<Pair<String, Long>> = listOf(
        "青釉" to 0xFF5EEAD4,
        "月白" to 0xFFE6EAF0,
        "雾蓝" to 0xFF8FB3FF,
        "紫藤" to 0xFFA99BFF,
        "绯樱" to 0xFFF48FB1,
        "琥珀" to 0xFFE6B27C,
        "松绿" to 0xFF6FD39A,
        "柠黄" to 0xFFE2D96B,
        "朱砂" to 0xFFF0737A,
        "银灰" to 0xFFB8C0CA,
    )

    val bgStyles: List<Pair<String, String>> = listOf(
        "glow" to "微光",
        "aurora" to "极光",
        "plain" to "纯黑",
    )
}

object AppearanceManager {
    private val _settings = MutableStateFlow(AppearanceSettings())
    val settings: StateFlow<AppearanceSettings> = _settings.asStateFlow()
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences("scalpel_appearance", Context.MODE_PRIVATE)
        prefs = p
        val defaults = AppearanceSettings()
        val storedPreset = p.getString("preset", defaults.presetId) ?: defaults.presetId
        val storedBg = p.getString("bg_style", defaults.bgStyle) ?: defaults.bgStyle
        // Presets from older versions fall back to the new default (and reset their effect switches).
        val presetValid = Themes.hasPreset(storedPreset)
        _settings.value = AppearanceSettings(
            presetId = if (presetValid) storedPreset else defaults.presetId,
            accentOverride = p.getLong("accent", defaults.accentOverride),
            bgStyle = if (presetValid && Themes.bgStyles.any { it.first == storedBg }) storedBg else defaults.bgStyle,
            scanline = if (presetValid) p.getBoolean("scanline", defaults.scanline) else defaults.scanline,
            ambient = if (presetValid) p.getBoolean("ambient", defaults.ambient) else defaults.ambient,
            pulse = if (presetValid) p.getBoolean("pulse", defaults.pulse) else defaults.pulse,
            cardGlow = if (presetValid) p.getBoolean("card_glow", defaults.cardGlow) else defaults.cardGlow,
            compact = p.getBoolean("compact", defaults.compact),
        )
    }

    fun update(s: AppearanceSettings) {
        _settings.value = s
        prefs?.edit()
            ?.putString("preset", s.presetId)
            ?.putLong("accent", s.accentOverride)
            ?.putString("bg_style", s.bgStyle)
            ?.putBoolean("scanline", s.scanline)
            ?.putBoolean("ambient", s.ambient)
            ?.putBoolean("pulse", s.pulse)
            ?.putBoolean("card_glow", s.cardGlow)
            ?.putBoolean("compact", s.compact)
            ?.apply()
    }

    /** Apply a preset: resets accent override and effect switches to the preset defaults. */
    fun applyPreset(id: String) {
        val p = Themes.preset(id)
        update(
            _settings.value.copy(
                presetId = p.id,
                accentOverride = 0L,
                bgStyle = p.bgStyle,
                scanline = p.scanline,
                ambient = p.ambient,
                pulse = p.pulse,
                cardGlow = p.cardGlow,
            )
        )
    }

    fun reset() {
        update(AppearanceSettings())
    }
}

// ------------------------------------------------------------------- Palette

@Immutable
data class ScalpelPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val surface: Color,
    val surfaceHi: Color,
    val surfaceTop: Color,
    val border: Color,
    val borderHi: Color,
    val accent: Color,
    val accent2: Color,
    val onAccent: Color,
    val lime: Color,
    val amber: Color,
    val red: Color,
    val blue: Color,
    val violet: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val bgStyle: String,
    val scanline: Boolean,
    val ambient: Boolean,
    val pulse: Boolean,
    val cardGlow: Boolean,
    val compact: Boolean,
) {
    val accentSoft: Color get() = accent.copy(alpha = 0.13f)
    val accentBorder: Color get() = accent.copy(alpha = 0.52f)
    val accentGlow: Color get() = accent.copy(alpha = 0.24f)
    val limeSoft: Color get() = lime.copy(alpha = 0.14f)
    val amberSoft: Color get() = amber.copy(alpha = 0.14f)
    val redSoft: Color get() = red.copy(alpha = 0.15f)
    val blueSoft: Color get() = blue.copy(alpha = 0.14f)
    val violetSoft: Color get() = violet.copy(alpha = 0.14f)
    val textDim: Color get() = text3
}

fun mix(a: Color, b: Color, t: Float): Color {
    val k = t.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * k,
        green = a.green + (b.green - a.green) * k,
        blue = a.blue + (b.blue - a.blue) * k,
        alpha = 1f,
    )
}

fun buildPalette(s: AppearanceSettings): ScalpelPalette {
    val p = Themes.preset(s.presetId)
    val accent = if (s.accentOverride != 0L) Color(s.accentOverride) else Color(p.accent)
    val accent2 = if (s.accentOverride != 0L) mix(accent, Color.White, 0.25f) else Color(p.secondary)
    val bgTop = Color(p.bgTop)
    val bgBottom = Color(p.bgBottom)
    val surface = Color(p.surface)
    // Tonal surface steps + neutral hairlines: depth comes from layering, never colored outlines.
    val surfaceHi = mix(surface, Color.White, 0.045f)
    val surfaceTop = mix(surface, Color.White, 0.095f)
    val border = mix(surface, Color.White, 0.07f)
    val borderHi = mix(surface, Color.White, 0.16f)
    val onAccent = if (accent.luminance() > 0.52f) Color(0xFF06110F) else Color.White
    return ScalpelPalette(
        bgTop = bgTop,
        bgBottom = bgBottom,
        surface = surface,
        surfaceHi = surfaceHi,
        surfaceTop = surfaceTop,
        border = border,
        borderHi = borderHi,
        accent = accent,
        accent2 = accent2,
        onAccent = onAccent,
        lime = Color(0xFF8FD46A),
        amber = Color(0xFFE8B05A),
        red = Color(0xFFF0646C),
        blue = Color(0xFF7FA8F0),
        violet = Color(0xFFB39DF5),
        text = Color(0xFFF1F3F5),
        text2 = Color(0xFF9AA3AD),
        text3 = Color(0xFF626B76),
        bgStyle = s.bgStyle,
        scanline = s.scanline && s.bgStyle != "plain",
        ambient = s.ambient && s.bgStyle != "plain",
        pulse = s.pulse,
        cardGlow = s.cardGlow,
        compact = s.compact,
    )
}

val LocalPalette = staticCompositionLocalOf { buildPalette(AppearanceSettings()) }
val LocalAppearance = staticCompositionLocalOf { AppearanceSettings() }

// -------------------------------------------------------------------- Theme

/** Layout constants shared by every screen. */
object Dim {
    /** Page side margin. */
    val page = 16.dp
    /** Vertical gap between sections. */
    val section = 18.dp
    /** Gap between cards / rows inside a section. */
    val gap = 12.dp
    /** Inner padding of cards. */
    val card = 16.dp
    val radiusL = 20.dp
    val radiusM = 14.dp
    val radiusS = 10.dp
    val row = 60.dp
    val touch = 44.dp
}

/**
 * Five-step type scale. Numbers / identifiers use FontFamily.Monospace; Chinese prose uses the
 * system sans. Nothing below 10.5sp, nothing between 13.5 and 14.5 except body.
 */
private val ScalpelTypography = Typography(
    displayLarge = TextStyle(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    displayMedium = TextStyle(fontSize = 30.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    displaySmall = TextStyle(fontSize = 24.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontSize = 12.5.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 11.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 10.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun ScalpelTheme(settings: AppearanceSettings, content: @Composable () -> Unit) {
    val palette = remember(settings) { buildPalette(settings) }
    val scheme = remember(palette) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentSoft,
            onPrimaryContainer = palette.accent,
            secondary = palette.accent2,
            onSecondary = palette.onAccent,
            secondaryContainer = palette.accentSoft,
            onSecondaryContainer = palette.accent,
            tertiary = palette.lime,
            onTertiary = Color(0xFF10200A),
            background = palette.bgBottom,
            onBackground = palette.text,
            surface = palette.surface,
            onSurface = palette.text,
            surfaceVariant = palette.surfaceHi,
            onSurfaceVariant = palette.text2,
            outline = palette.border,
            outlineVariant = palette.border,
            error = palette.red,
            onError = Color.White,
            scrim = Color(0xCC000000),
        )
    }
    CompositionLocalProvider(
        LocalPalette provides palette,
        LocalAppearance provides settings,
    ) {
        MaterialTheme(colorScheme = scheme, typography = ScalpelTypography, content = content)
    }
}
