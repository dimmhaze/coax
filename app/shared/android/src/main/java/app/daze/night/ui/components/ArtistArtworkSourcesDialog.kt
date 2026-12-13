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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daze.night.data.artist.ArtistArtworkProviderPolicy
import app.daze.night.data.settings.AppSettings
import app.daze.night.ui.icons.Icon
import app.daze.night.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun ArtistArtworkSourcesDialog(hazeState: HazeState, onDismiss: () -> Unit) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val savedOrder by AppSettings.artistArtworkProviderOrder.collectAsStateWithLifecycle()
    val disabled by AppSettings.disabledArtistArtworkProviders.collectAsStateWithLifecycle()
    val order = ArtistArtworkProviderPolicy.displayOrder(savedOrder)
    val enabled = ArtistArtworkProviderPolicy.availableProviders.toSet() - disabled
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.58f)).clickable(onClick = onDismiss)
            .padding(horizontal = 20.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.width(340.dp).fillMaxWidth().clip(shape)
                .then(if (reduceDynamicBlur) Modifier.background(MaterialTheme.colorScheme.surface) else Modifier.optimizedHazeEffect(state = hazeState, style = HazeMaterials.regular(MaterialTheme.colorScheme.surface)))
                .clickable(onClick = {}).padding(vertical = 18.dp),
        ) {
            Text("Artist artwork sources", Modifier.fillMaxWidth().padding(horizontal = 18.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "Drag to set priority. Apple artwork is accepted only when its music catalog matches the artist.",
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 5.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start,
            )
            ArtistArtworkSourceRows(order, enabled, AppSettings::setArtistArtworkProviderOrder, AppSettings::setArtistArtworkProviderEnabled)
            ArtistArtworkSourceAction("Reset to defaults", onClick = AppSettings::resetArtistArtworkProviderSettings)
            ArtistArtworkSourceAction("Done", emphasized = true, onClick = onDismiss)
        }
    }
}

@Composable
private fun ArtistArtworkSourceRows(order: List<String>, enabled: Set<String>, onReorder: (List<String>) -> Unit, onToggle: (String, Boolean) -> Unit) {
    var liveOrder by remember(order) { mutableStateOf(order) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var totalDrag by remember { mutableStateOf(0f) }
    var startIndex by remember { mutableStateOf(0) }
    var startOrder by remember { mutableStateOf<List<String>>(emptyList()) }
    val heights = remember { mutableStateMapOf<String, Float>() }
    val orderNow by rememberUpdatedState(liveOrder)
    val savedOrderNow by rememberUpdatedState(order)
    val onReorderNow by rememberUpdatedState(onReorder)
    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
        liveOrder.forEach { id ->
            key(id) {
                val apple = id == ArtistArtworkProviderPolicy.APPLE
                Column(
                    Modifier.fillMaxWidth().onSizeChanged { heights[id] = it.height.toFloat() }
                        .zIndex(if (id == dragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (id == dragged) totalDrag - (artistSourceRowTop(liveOrder, id, heights) - artistSourceRowTop(startOrder, startOrder.getOrNull(startIndex), heights)) else 0f
                        }
                        .background(if (id == dragged) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f) else Color.Transparent),
                ) {
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Icon(if (apple) Icons.Rounded.LibraryMusic else Icons.Rounded.PlayCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
                        Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp)) {
                            Text(if (apple) "Apple Music" else "YouTube Music", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(if (apple) "Verified portraits, banners, logos and motion artwork" else "Artist profile image from the artist page", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = id in enabled, onCheckedChange = { onToggle(id, it) })
                        Spacer(Modifier.width(5.dp))
                        Icon(SfIcons.Reorder, "Drag to reorder", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(21.dp).pointerInput(id) {
                            detectDragGestures(
                                onDragStart = { dragged = id; totalDrag = 0f; startOrder = orderNow; startIndex = orderNow.indexOf(id) },
                                onDragEnd = { dragged = null; onReorderNow(orderNow) },
                                onDragCancel = { dragged = null; liveOrder = savedOrderNow },
                            ) { change, delta ->
                                change.consume()
                                totalDrag += delta.y
                                val rowHeights = startOrder.map { heights[it] ?: 0f }
                                if (rowHeights.all { it > 0f }) {
                                    val target = artistArtworkReorderTarget(rowHeights, startIndex, totalDrag)
                                    val current = orderNow
                                    val from = current.indexOf(id)
                                    if (target != from) liveOrder = current.toMutableList().apply { add(target, removeAt(from)) }
                                }
                            }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistArtworkSourceAction(label: String, emphasized: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable(onClick = onClick).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Text(label, color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun artistSourceRowTop(order: List<String>, id: String?, heights: Map<String, Float>): Float {
    val index = order.indexOf(id)
    if (index <= 0) return 0f
    return (0 until index).fold(0f) { total, slot -> total + (heights[order[slot]] ?: 0f) }
}

private fun artistArtworkReorderTarget(heights: List<Float>, from: Int, dragPx: Float): Int {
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
