package com.scalpel.app.ui.components

import android.content.Context
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.scalpel.app.ui.theme.LocalPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lazy LRU cache of app icons as ImageBitmaps. */
object IconCache {
    private val cache = object : LruCache<String, ImageBitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val failed = object : LruCache<String, Boolean>(2048) {}

    fun peek(pkg: String): ImageBitmap? = cache.get(pkg)

    suspend fun load(context: Context, pkg: String): ImageBitmap? {
        cache.get(pkg)?.let { return it }
        if (failed.get(pkg) == true) return null
        return withContext(Dispatchers.IO) {
            try {
                val pm = context.packageManager
                val info = pm.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES)
                val drawable = info.loadIcon(pm)
                val bmp = drawable.toBitmap(width = 112, height = 112).asImageBitmap()
                cache.put(pkg, bmp)
                bmp
            } catch (_: Throwable) {
                failed.put(pkg, true)
                null
            }
        }
    }

    fun clear() {
        cache.evictAll()
        failed.evictAll()
    }
}

fun avatarGlyph(label: String): String {
    val cleaned = label.trim().trimStart('[')
    val ch = cleaned.firstOrNull { it.isLetterOrDigit() || it.code > 0x2E80 }
    return (ch?.uppercaseChar() ?: '?').toString()
}

/**
 * App icon loaded lazily from PackageManager. When there is no package (kernel threads, root
 * daemons...) it falls back to a quiet neutral monogram tile — never a saturated gradient.
 */
@Composable
fun AppIcon(
    pkg: String?,
    label: String,
    size: Dp = 38.dp,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val pal = LocalPalette.current
    var bmp by remember(pkg) { mutableStateOf(if (pkg != null) IconCache.peek(pkg) else null) }
    LaunchedEffect(pkg) {
        if (pkg != null && bmp == null) bmp = IconCache.load(ctx, pkg)
    }
    val shape = RoundedCornerShape(size * 0.28f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(pal.surfaceHi)
            .border(1.dp, pal.border, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                text = avatarGlyph(label),
                color = pal.text2,
                fontWeight = FontWeight.SemiBold,
                fontSize = (size.value * 0.38f).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
