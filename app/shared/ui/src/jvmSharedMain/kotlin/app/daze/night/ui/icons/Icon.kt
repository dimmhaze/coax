package app.daze.night.ui.icons

import androidx.compose.runtime.compositionLocalOf

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.sfsymbols.SfEffectScope
import com.composables.sfsymbols.SfRenderingMode
import com.composables.sfsymbols.SfSymbol
import com.composables.sfsymbols.SfSymbolEffect
import com.composables.sfsymbols.SfSymbolIcon
import com.composables.sfsymbols.SfSymbolTransition
import com.composables.sfsymbols.SfWeight
import androidx.compose.material3.Icon as MaterialIcon

// One shared instance: SfSymbolIcon restarts its effect whenever the effect object changes.
private val Bounce = SfSymbolEffect.Bounce(scope = SfEffectScope.ByLayer)

// Convx's motion policy: transport controls, chevrons and the ellipsis never bounce.
private fun isStill(name: String) = name.startsWith("chevron.") || name.startsWith("ellipsis") || name in setOf(
    "play", "play.fill", "pause", "pause.fill", "forward", "forward.fill", "backward", "backward.fill",
    "forward.end", "forward.end.fill", "backward.end", "backward.end.fill", "gobackward", "goforward",
)

// Keep the legacy player glyph mappings aligned with the standard SF Symbols names.
private val dazeSymbols: Map<ImageVector, String> by lazy {
    with(DazeIcons) {
        mapOf(
            Queue to "list.bullet", LyricsQuote to "quote.bubble", Play to "play.fill", Home to "house.fill",
            TabExplore to "square.grid.2x2.fill", TabLibrary to "music.note.square.stack.fill",
            TabSearch to "magnifyingglass", TabRadio to "dot.radiowaves.left.and.right", Search to "magnifyingglass",
            Explore to "square.grid.2x2.fill", Shuffle to "shuffle", Repeat to "repeat", Infinity to "infinity",
            MusicNote to "music.note", Instrumental to "pianokeys", Lyrics to "quote.bubble",
            ChevronRight to "chevron.right", Heart to "heart", HeartFilled to "heart.fill", Star to "star",
            StarFilled to "star.fill", Plus to "plus", Check to "checkmark", Download to "arrow.down.circle",
            Clock to "clock", Pin to "pin", Performance to "speedometer", FrameRate to "gauge.with.needle",
            Library to "music.note.square.stack.fill", GridView to "square.grid.2x2", ListView to "list.bullet",
            AirPlay to "airplayaudio",
        )
    }
}

private fun symbolOf(vector: ImageVector): SfSymbol? =
    (SfIcons.symbolFor(vector) ?: dazeSymbols[vector])?.let { runCatching { SfSymbol.named(it) }.getOrNull() }

/** Only the page that owns these icons can suppress their bounce. */
val LocalIconBounceLocked = compositionLocalOf { false }

/** A page can ask its visible icons to bounce together after a shared motion event. */
val LocalIconBounceTrigger = compositionLocalOf { 0 }

@Composable
fun Icon(
    imageVector: ImageVector,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    val symbol = remember(imageVector) { symbolOf(imageVector) }
    if (symbol == null) {
        MaterialIcon(imageVector, contentDescription, modifier, tint)
        return
    }
    val still = LocalIconBounceLocked.current || isStill(symbol.name)
    var taps by remember { mutableIntStateOf(0) }
    var first by remember { mutableStateOf(true) }
    val bounceOnAppear = LocalIconBounceOnAppear.current
    val bounceTrigger = LocalIconBounceTrigger.current
    LaunchedEffect(symbol.name, bounceTrigger) {
        if (first) {
            first = false
            if (bounceOnAppear && !still) taps++
        } else if (!still) taps++
    }
    BoxWithConstraints(
        modifier.then(IconIntrinsics).then(
            if (still) Modifier else Modifier.pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // A drag cancels the gesture, so scrolling past an icon never bounces it.
                    if (waitForUpOrCancellation(PointerEventPass.Initial) != null) taps++
                }
            },
        ),
        contentAlignment = Alignment.Center,
    ) {
        val side: Dp = if (constraints.hasBoundedWidth && constraints.minWidth == constraints.maxWidth) maxWidth
        else if (constraints.hasBoundedHeight && constraints.minHeight == constraints.maxHeight) maxHeight
        else 24.dp
        SfSymbolIcon(
            symbol = symbol,
            modifier = Modifier.size(side),
            size = side,
            weight = SfWeight.Bold,
            mode = SfRenderingMode.Monochrome,
            tint = tint,
            effect = if (still) null else Bounce,
            trigger = taps,
            transition = SfSymbolTransition.MagicReplace,
            contentDescription = contentDescription,
        )
    }
}

@Composable
fun Icon(painter: Painter, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    MaterialIcon(painter, contentDescription, modifier, tint)

@Composable
fun Icon(bitmap: ImageBitmap, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    MaterialIcon(bitmap, contentDescription, modifier, tint)

// BoxWithConstraints can't answer intrinsic size queries (menus sized to their content ask them), so answer for it.
private class IconIntrinsicsNode : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }

    private fun IntrinsicMeasureScope.side() = 24.dp.roundToPx()
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = side()
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = side()
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = side()
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurable: IntrinsicMeasurable, width: Int) = side()
}

private data object IconIntrinsics : ModifierNodeElement<IconIntrinsicsNode>() {
    override fun create() = IconIntrinsicsNode()
    override fun update(node: IconIntrinsicsNode) = Unit
}

/** Settings-style pages set this so their icons bounce once as they come into view. */
val LocalIconBounceOnAppear = compositionLocalOf { false }
