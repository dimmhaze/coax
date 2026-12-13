package app.daze.night.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

internal val LocalPlayerChrome = compositionLocalOf { false }

internal val LocalChromeSoftened = compositionLocalOf { false }

internal const val CHROME_FULL_ALPHA = 0.73f

private const val CHROME_ALPHA_DROP = 0.15f

@Composable
@ReadOnlyComposable
internal fun chromeWhite(alpha: Float): Color =
    Color.White.copy(alpha = if (LocalPlayerChrome.current) alpha - CHROME_ALPHA_DROP else alpha)

internal val VibrantChromeInk = Color(0xFF999999).copy(alpha = 1f - CHROME_ALPHA_DROP)

private const val VIBRANT_CHROME_FLOOR = 0.12f

// A blended layer is clipped to its bounds, so give it room for icons that bounce past their box.
private val CHROME_BLEED = 12.dp

private fun CacheDrawScope.bleedLayer(): GraphicsLayer =
    obtainGraphicsLayer().apply { CHROME_BLEED.roundToPx().let { topLeft = IntOffset(-it, -it) } }

private fun ContentDrawScope.recordBled(layer: GraphicsLayer) {
    val bleed = -layer.topLeft.x
    layer.record(IntSize(size.width.toInt() + bleed * 2, size.height.toInt() + bleed * 2)) {
        translate(bleed.toFloat(), bleed.toFloat()) { this@recordBled.drawContent() }
    }
}

fun Modifier.additiveChrome(enabled: Boolean): Modifier =
    if (!enabled) {
        this
    } else {
        drawWithCache {
            val layer = bleedLayer().apply { blendMode = BlendMode.Plus }
            onDrawWithContent {
                recordBled(layer)
                drawLayer(layer)
            }
        }
    }

internal fun Modifier.vibrantChrome(enabled: Boolean): Modifier =
    if (!enabled || !BlendMode.ColorDodge.isSupported()) {
        additiveChrome(enabled)
    } else {
        drawWithCache {
            val floor = bleedLayer().apply {
                blendMode = BlendMode.Plus
                alpha = VIBRANT_CHROME_FLOOR
            }
            val dodge = bleedLayer().apply { blendMode = BlendMode.ColorDodge }
            onDrawWithContent {
                recordBled(floor)
                recordBled(dodge)
                drawLayer(floor)
                drawLayer(dodge)
            }
        }
    }
