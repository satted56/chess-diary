package com.chessdiary.app.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.chessdiary.app.ui.theme.CDTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private val LightGlassBackdrop = listOf(
    Color(0xFFEAF2FF),
    Color(0xFFF5EFFF),
    Color(0xFFE7F7F4),
)

private val DarkGlassBackdrop = listOf(
    Color(0xFF08111F),
    Color(0xFF12162B),
    Color(0xFF0A1B1C),
)

// Four full-screen backdrops shown behind translucent Glass UI surfaces.
// They cross-fade every 30 seconds and slowly breathe (zoom + scrim pulse).
private val GlassBackdropAssets = listOf(
    "glass/glass_backdrop_1_chess_math.jpg",
    "glass/glass_backdrop_2_chess_hourglass.jpg",
    "glass/glass_backdrop_3_chess_king.jpg",
    "glass/glass_backdrop_4_chess_study.jpg",
)

private const val BACKDROP_CYCLE_MILLIS = 30_000L
private const val BACKDROP_FADE_MILLIS = 2_200L
private const val BACKDROP_BREATH_MILLIS = 8_000.0
private const val BACKDROP_MAX_DIMENSION = 1920

private object GlassBackdropCache {
    private val cache = ConcurrentHashMap<String, ImageBitmap>()

    fun load(context: Context, assetPath: String): ImageBitmap? {
        cache[assetPath]?.let { return it }
        val decoded = decodeSampled(context, assetPath) ?: return null
        cache.putIfAbsent(assetPath, decoded)?.let { return it }
        return decoded
    }

    private fun decodeSampled(context: Context, assetPath: String): ImageBitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open(assetPath).use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            var sampleSize = 1
            while (
                bounds.outWidth / sampleSize > BACKDROP_MAX_DIMENSION ||
                bounds.outHeight / sampleSize > BACKDROP_MAX_DIMENSION
            ) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
            }
            context.assets.open(assetPath).use { stream ->
                BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
            }
        }.getOrNull()
    }
}

@Composable
private fun rememberGlassBackdrops(): List<ImageBitmap> {
    val context = LocalContext.current
    val backdrops = remember { mutableStateOf<List<ImageBitmap>>(emptyList()) }
    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) {
            GlassBackdropAssets.mapNotNull { path ->
                GlassBackdropCache.load(context, path)
            }
        }
        backdrops.value = loaded
    }
    return backdrops.value
}

/**
 * Full-screen backdrop used when Glass UI is enabled. In normal mode this is
 * simply the flat app background. In Glass mode the four bundled photos cycle
 * every 30 seconds with a soft crossfade and a slow breathing zoom/pulse.
 */
@Composable
fun Modifier.glassAppBackground(): Modifier {
    val colors = CDTheme.colors
    if (!CDTheme.glassEnabled) return background(colors.background)
    val backdrops = rememberGlassBackdrops()
    val frameClock = remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        var lastUpdate = 0L
        while (true) {
            withFrameNanos {
                val now = SystemClock.elapsedRealtime()
                // The breathing motion is slow, so ~30 fps keeps it smooth
                // without redrawing the full-screen backdrop on every frame.
                if (now - lastUpdate >= 32L) {
                    lastUpdate = now
                    frameClock.longValue = now
                }
            }
        }
    }
    val dark = colors.dark
    val base = if (dark) DarkGlassBackdrop else LightGlassBackdrop
    val accentA = if (dark) Color(0xFF2D5BFF).copy(alpha = 0.20f) else Color(0xFF6FA8FF).copy(alpha = 0.24f)
    val accentB = if (dark) Color(0xFF14B8A6).copy(alpha = 0.16f) else Color(0xFFB48CFF).copy(alpha = 0.18f)
    val scrim = if (dark) Color(0xFF060B16) else Color(0xFFF7FAFF)
    return drawBehind {
        drawRect(
            brush = Brush.linearGradient(
                colors = base,
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        val elapsed = frameClock.longValue
        val breath = 0.5f + 0.5f * sin(
            2.0 * PI * (elapsed % BACKDROP_BREATH_MILLIS.toLong()) / BACKDROP_BREATH_MILLIS
        ).toFloat()
        val zoom = 1.045f + 0.06f * breath

        if (backdrops.isNotEmpty()) {
            val count = backdrops.size
            val index = ((elapsed / BACKDROP_CYCLE_MILLIS) % count).toInt()
            val intoCycle = elapsed % BACKDROP_CYCLE_MILLIS
            val fade = (intoCycle.toFloat() / BACKDROP_FADE_MILLIS.toFloat()).coerceIn(0f, 1f)
            if (fade < 1f) {
                val previousIndex = (index - 1 + count) % count
                drawCover(backdrops[previousIndex], alpha = 1f - fade, zoom = zoom)
                drawCover(backdrops[index], alpha = fade, zoom = zoom)
            } else {
                drawCover(backdrops[index], alpha = 1f, zoom = zoom)
            }
        }

        val scrimAlpha = if (dark) {
            0.40f + 0.08f * breath
        } else {
            0.30f + 0.08f * breath
        }
        drawRect(color = scrim.copy(alpha = scrimAlpha))

        val maxDim = maxOf(size.width, size.height)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentA, Color.Transparent),
                center = Offset(size.width * 0.16f, size.height * 0.12f),
                radius = maxDim * 0.62f,
            ),
            radius = maxDim * 0.62f,
            center = Offset(size.width * 0.16f, size.height * 0.12f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentB, Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.86f),
                radius = maxDim * 0.58f,
            ),
            radius = maxDim * 0.58f,
            center = Offset(size.width * 0.88f, size.height * 0.86f),
        )
    }
}

private fun DrawScope.drawCover(
    image: ImageBitmap,
    alpha: Float,
    zoom: Float,
) {
    if (alpha <= 0.001f) return
    val fitScale = max(
        size.width / image.width.toFloat(),
        size.height / image.height.toFloat(),
    )
    val drawScale = fitScale * zoom
    val dstWidth = (image.width * drawScale).roundToInt().coerceAtLeast(1)
    val dstHeight = (image.height * drawScale).roundToInt().coerceAtLeast(1)
    val dstX = ((size.width - dstWidth) / 2f).roundToInt()
    val dstY = ((size.height - dstHeight) / 2f).roundToInt()
    drawImage(
        image = image,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(dstX, dstY),
        dstSize = IntSize(dstWidth, dstHeight),
        alpha = alpha.coerceIn(0f, 1f),
        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
    )
}

/**
 * Frosted translucent panel: soft shadow, diagonal glass fill and a bright
 * rim highlight. Only call this while glass mode is active.
 */
@Composable
fun Modifier.glassSurface(
    shape: Shape = RoundedCornerShape(20.dp),
    strong: Boolean = false,
): Modifier {
    val colors = CDTheme.colors
    val dark = colors.dark
    val top = if (dark) {
        Color.White.copy(alpha = if (strong) 0.20f else 0.13f)
    } else {
        Color.White.copy(alpha = if (strong) 0.88f else 0.70f)
    }
    val bottom = if (dark) {
        Color(0xFF101827).copy(alpha = if (strong) 0.84f else 0.66f)
    } else {
        Color(0xFFF5FAFF).copy(alpha = if (strong) 0.72f else 0.52f)
    }
    val rimTop = if (dark) {
        Color.White.copy(alpha = 0.30f)
    } else {
        Color.White.copy(alpha = 0.96f)
    }
    val rimBottom = if (dark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color(0xFF8FA9CC).copy(alpha = 0.42f)
    }
    val elevation = if (dark) 12.dp else 8.dp
    return this
        .shadow(elevation, shape, clip = false)
        .clip(shape)
        .background(
            brush = Brush.linearGradient(colors = listOf(top, bottom)),
            shape = shape,
        )
        .border(
            width = 1.dp,
            brush = Brush.linearGradient(listOf(rimTop, rimBottom)),
            shape = shape,
        )
}
