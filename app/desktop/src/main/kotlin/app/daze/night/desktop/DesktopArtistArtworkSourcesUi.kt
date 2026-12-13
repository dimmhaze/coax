package app.daze.night.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.daze.night.data.artist.ArtistArtworkProviderPolicy

@Composable
internal fun DesktopArtistArtworkSourcesDialog(
    order: List<String>,
    enabled: Set<String>,
    onReorder: (List<String>) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 450) {
        Column(Modifier.fillMaxWidth().padding(horizontal = panelInset(20.dp), vertical = 18.dp)) {
            Text("Artist artwork sources", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                "Enabled sources are tried in order. Apple artwork is accepted only when its catalog matches the artist.",
                modifier = Modifier.padding(top = 5.dp),
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
            )
        }
        Column(Modifier.fillMaxWidth().then(desktopPanelBody(cardMax = 240.dp)).verticalScroll(rememberScrollState())) {
            ReorderableArtistArtworkSources(order, enabled, onReorder, onToggle)
        }
        DesktopCardRule()
        Row(Modifier.fillMaxWidth().padding(horizontal = panelInset(12.dp), vertical = 6.dp)) {
            TextButton(onClick = onReset) { Text("Reset to defaults", color = DesktopSecondary) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("Done", color = DesktopAccent) }
        }
    }
}

@Composable
private fun ReorderableArtistArtworkSources(
    order: List<String>,
    enabled: Set<String>,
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

    Column {
        liveOrder.forEachIndexed { slot, id ->
            key(id) {
                Column(
                    Modifier.fillMaxWidth()
                        .onSizeChanged { heights[id] = it.height.toFloat() }
                        .zIndex(if (id == dragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (id == dragged) {
                                totalDrag - (artistRowTop(liveOrder, id, heights) - artistRowTop(startOrder, startOrder.getOrNull(startIndex), heights))
                            } else 0f
                        }
                        .background(if (id == dragged) Color.White.copy(alpha = 0.08f) else Color.Transparent),
                ) {
                    if (slot > 0) DesktopCardRule()
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = panelInset(12.dp), vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val apple = id == ArtistArtworkProviderPolicy.APPLE
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                if (apple) Icons.Rounded.LibraryMusic else Icons.Rounded.PlayCircle,
                                null,
                                tint = DesktopSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column(Modifier.weight(1f).padding(start = 11.dp, end = 4.dp)) {
                            Text(if (apple) "Apple Music" else "YouTube Music", color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(
                                if (apple) "Verified artist portraits, banners, logos and motion art" else "Artist profile thumbnail supplied with the artist page",
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Checkbox(checked = id in enabled, onCheckedChange = { onToggle(id, it) })
                        Spacer(Modifier.width(3.dp))
                        app.daze.night.ui.icons.Icon(
                            app.daze.night.ui.icons.SfIcons.Reorder,
                            "Drag to reorder; use Up and Down arrows when focused",
                            tint = DesktopSecondary,
                            modifier = Modifier.size(20.dp).onKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                                val current = orderNow
                                val index = current.indexOf(id)
                                val target = when (event.key) {
                                    Key.DirectionUp -> index - 1
                                    Key.DirectionDown -> index + 1
                                    else -> return@onKeyEvent false
                                }
                                if (target !in current.indices) return@onKeyEvent true
                                val next = current.toMutableList().apply { add(target, removeAt(index)) }
                                liveOrder = next
                                onReorderNow(next)
                                true
                            }.pointerInput(id) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragged = id
                                        totalDrag = 0f
                                        startOrder = liveOrder
                                        startIndex = liveOrder.indexOf(id)
                                    },
                                    onDragEnd = { dragged = null; onReorderNow(orderNow) },
                                    onDragCancel = { dragged = null; liveOrder = savedOrderNow },
                                ) { change, amount ->
                                    change.consume()
                                    totalDrag += amount.y
                                    val rowHeights = startOrder.map { heights[it] ?: 0f }
                                    if (rowHeights.all { it > 0f }) {
                                        val target = reorderTargetSlot(rowHeights, startIndex, totalDrag)
                                        val current = orderNow
                                        val from = current.indexOf(id)
                                        if (target != from) liveOrder = current.toMutableList().apply { add(target, removeAt(from)) }
                                    }
                                }
                            }.focusable(),
                        )
                    }
                }
            }
        }
    }
}

private fun artistRowTop(order: List<String>, id: String?, heights: Map<String, Float>): Float {
    val index = order.indexOf(id)
    return (0 until index.coerceAtLeast(0)).sumOf { heights[order[it]]?.toDouble() ?: 0.0 }.toFloat()
}
