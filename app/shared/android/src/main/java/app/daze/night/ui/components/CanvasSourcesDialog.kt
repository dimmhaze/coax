package app.daze.night.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daze.night.data.canvas.CanvasProviderPolicy
import app.daze.night.data.canvas.CommunityCanvas
import app.daze.night.data.settings.AppSettings
import app.daze.night.ui.icons.Icon
import app.daze.night.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun CanvasSourcesDialog(hazeState: HazeState, onDismiss: () -> Unit) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val savedOrder by AppSettings.canvasProviderOrder.collectAsStateWithLifecycle()
    val preferSpotify by AppSettings.effectivePrioritizeSpotifyCanvas.collectAsStateWithLifecycle()
    val disabled by AppSettings.disabledCanvasProviders.collectAsStateWithLifecycle()
    val spotifyDisabled by AppSettings.disableSpotifyCanvas.collectAsStateWithLifecycle()
    val spotifyCookie by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    val communityStatus by CommunityCanvas.availability.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val order = CanvasProviderPolicy.displayOrder(savedOrder, preferSpotify)
    val enabled = CanvasProviderPolicy.availableProviders.toSet() - disabled -
        if (spotifyDisabled) setOf(CanvasProviderPolicy.SPOTIFY) else emptySet()
    val shape = RoundedCornerShape(22.dp)

    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f))
            .clickable(onClick = onDismiss).padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(340.dp).fillMaxWidth().clip(shape)
                .then(
                    if (reduceDynamicBlur) Modifier.background(MaterialTheme.colorScheme.surface)
                    else Modifier.optimizedHazeEffect(
                        state = hazeState,
                        style = HazeMaterials.regular(MaterialTheme.colorScheme.surface),
                    ),
                )
                .clickable(onClick = {})
                .padding(vertical = 18.dp),
        ) {
            Text(
                "Canvas sources",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                "Drag to set priority. Enabled sources are tried in order, except Spotify is temporarily promoted when Prefer Spotify Canvas is on.",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
            )
            CanvasSourceRows(
                order = order,
                enabled = enabled,
                spotifyConnected = spotifyCookie.isNotBlank(),
                communityStatus = communityStatus,
                onReorder = AppSettings::setCanvasProviderOrder,
                onToggle = AppSettings::setCanvasProviderEnabled,
            )
    CanvasSourceAction("Check Community Canvas", emphasized = false) {
                scope.launch(Dispatchers.IO) { CommunityCanvas.checkAvailability() }
            }
            Text(
                "Community Canvas: $communityStatus",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CanvasSourceAction("Reset to defaults", emphasized = false, onClick = AppSettings::resetCanvasProviderSettings)
            CanvasSourceAction("Done", emphasized = true, onClick = onDismiss)
        }
    }
}

@Composable
private fun CanvasSourceRows(
    order: List<String>,
    enabled: Set<String>,
    spotifyConnected: Boolean,
    communityStatus: String,
    onReorder: (List<String>) -> Unit,
    onToggle: (String, Boolean) -> Unit,
) {
    var liveOrder by remember(order) { mutableStateOf(order) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var totalDrag by remember { mutableStateOf(0f) }
    var startIndex by remember { mutableStateOf(0) }
    var startOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    val heights = remember { mutableStateMapOf<String, Float>() }
    val orderNow by rememberUpdatedState(liveOrder)
    val savedOrderNow by rememberUpdatedState(order)
    val onReorderNow by rememberUpdatedState(onReorder)

    Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState())) {
        liveOrder.forEachIndexed { index, id ->
            key(id) {
                val detail = when (id) {
                    CanvasProviderPolicy.SPOTIFY -> if (spotifyConnected) "Spotify session connected" else "Connect Spotify to use its Canvas"
                    CanvasProviderPolicy.APPLE -> "Apple Music motion artwork · no sign-in required"
                    CanvasProviderPolicy.TIDAL -> "Tidal motion artwork · no sign-in required"
                    else -> "Coax playback index · $communityStatus"
                }
                Column(
                    Modifier.fillMaxWidth()
                        .onSizeChanged { heights[id] = it.height.toFloat() }
                        .zIndex(if (id == dragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (id == dragged) {
                                totalDrag - (rowTop(liveOrder, id, heights) - rowTop(startOrder, startOrder.getOrNull(startIndex), heights))
                            } else 0f
                        }
                        .background(if (id == dragged) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f) else Color.Transparent),
                ) {
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 70.dp)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            providerIcon(id),
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp),
                        )
                        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                            Text(canvasSourceName(id), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = id in enabled, onCheckedChange = { onToggle(id, it) })
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            SfIcons.Reorder,
                            "Drag to reorder",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(21.dp).pointerInput(id) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragged = id
                                        totalDrag = 0f
                                        startOrder = orderNow
                                        startIndex = orderNow.indexOf(id)
                                    },
                                    onDragEnd = { dragged = null; onReorderNow(orderNow) },
                                    onDragCancel = { dragged = null; liveOrder = savedOrderNow },
                                ) { change, delta ->
                                    change.consume()
                                    totalDrag += delta.y
                                    val rowHeights = startOrder.map { heights[it] ?: 0f }
                                    if (rowHeights.all { it > 0f }) {
                                        val target = canvasReorderTarget(rowHeights, startIndex, totalDrag)
                                        val currentOrder = orderNow
                                        val current = currentOrder.indexOf(id)
                                        if (target != current) liveOrder = currentOrder.toMutableList().apply {
                                            add(target, removeAt(current))
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CanvasSourceAction(label: String, emphasized: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable(onClick = onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(label, color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun providerIcon(id: String) = when (id) {
    CanvasProviderPolicy.SPOTIFY -> SfIcons.MusicNote
    CanvasProviderPolicy.APPLE -> SfIcons.LibraryMusic
    CanvasProviderPolicy.TIDAL -> SfIcons.MusicNote
    else -> SfIcons.Extension
}

private fun canvasSourceName(id: String) = when (id) {
    CanvasProviderPolicy.SPOTIFY -> "Spotify"
    CanvasProviderPolicy.APPLE -> "Apple Music"
    CanvasProviderPolicy.TIDAL -> "Tidal"
    CanvasProviderPolicy.COMMUNITY -> "Community Canvas"
    else -> id
}

private fun rowTop(order: List<String>, id: String?, heights: Map<String, Float>): Float {
    val index = order.indexOf(id)
    if (index <= 0) return 0f
    return (0 until index).fold(0f) { total, slot -> total + (heights[order[slot]] ?: 0f) }
}

private fun canvasReorderTarget(heights: List<Float>, from: Int, dragPx: Float): Int {
    val start = from.coerceIn(0, heights.lastIndex)
    var target = start
    var nearest = kotlin.math.abs(dragPx)
    var resting = 0f
    for (slot in start + 1..heights.lastIndex) {
        resting += heights[slot]
        val distance = kotlin.math.abs(dragPx - resting)
        if (distance <= nearest) { nearest = distance; target = slot }
    }
    resting = 0f
    for (slot in start - 1 downTo 0) {
        resting -= heights[slot]
        val distance = kotlin.math.abs(dragPx - resting)
        if (distance < nearest) { nearest = distance; target = slot }
    }
    return target
}
