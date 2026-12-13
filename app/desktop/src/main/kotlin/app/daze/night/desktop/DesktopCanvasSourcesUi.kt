package app.daze.night.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.GraphicEq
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
import app.daze.night.data.canvas.CanvasProviderPolicy
import app.daze.night.ui.icons.Icon
import app.daze.night.ui.icons.SfIcons

@Composable
internal fun DesktopCanvasSourcesDialog(
    order: List<String>,
    enabled: Set<String>,
    spotifyConnected: Boolean,
    communityStatus: String,
    onReorder: (List<String>) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onReset: () -> Unit,
    onCheckCommunity: () -> Unit,
    onDismiss: () -> Unit,
) {
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 450) {
        Column(Modifier.fillMaxWidth().padding(horizontal = panelInset(20.dp), vertical = 18.dp)) {
            Text("Canvas sources", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                "Enabled sources are tried in order. Drag to reorder them; the first match is used.",
                modifier = Modifier.padding(top = 5.dp),
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
            )
        }
        Column(
            Modifier.fillMaxWidth().then(desktopPanelBody(cardMax = 390.dp)).verticalScroll(rememberScrollState()),
        ) {
            ReorderableCanvasSources(order, enabled, spotifyConnected, communityStatus, onReorder, onToggle, onCheckCommunity)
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
private fun ReorderableCanvasSources(
    order: List<String>,
    enabled: Set<String>,
    spotifyConnected: Boolean,
    communityStatus: String,
    onReorder: (List<String>) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onCheckCommunity: () -> Unit,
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

    fun topOf(list: List<String>, index: Int): Float =
        (0 until index.coerceAtMost(list.size)).fold(0f) { total, slot -> total + (heights[list[slot]] ?: 0f) }

    Column {
        liveOrder.forEachIndexed { slot, id ->
            key(id) {
                val label = canvasProviderName(id)
                val detail = when (id) {
                    CanvasProviderPolicy.SPOTIFY -> if (spotifyConnected) "Spotify account connected" else "Connect Spotify to use its Canvas"
                    CanvasProviderPolicy.APPLE -> "Apple Music motion artwork · no sign-in required"
                    CanvasProviderPolicy.TIDAL -> "Tidal motion artwork · no sign-in required"
                    else -> "Daze community index · $communityStatus"
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged { heights[id] = it.height.toFloat() }
                        .zIndex(if (id == dragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (id == dragged) {
                                totalDrag - (topOf(liveOrder, liveOrder.indexOf(id)) - topOf(startOrder, startIndex))
                            } else 0f
                        }
                        .background(if (id == dragged) Color.White.copy(alpha = 0.08f) else Color.Transparent),
                ) {
                    if (slot > 0) DesktopCardRule()
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = panelInset(12.dp), vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val providerIcon = when (id) {
                            CanvasProviderPolicy.SPOTIFY -> Icons.Rounded.MusicNote
                            CanvasProviderPolicy.APPLE -> Icons.Rounded.LibraryMusic
                            CanvasProviderPolicy.TIDAL -> Icons.Rounded.GraphicEq
                            else -> Icons.Rounded.Extension
                        }
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(providerIcon, null, tint = DesktopSecondary, modifier = Modifier.size(19.dp))
                        }
                        Column(Modifier.weight(1f).padding(start = 11.dp, end = 4.dp)) {
                            Text(label, color = Color.White, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                            Text(detail, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                            if (id == CanvasProviderPolicy.COMMUNITY) {
                                TextButton(onClick = onCheckCommunity, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                                    Text("Check availability", color = DesktopAccent, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        Checkbox(checked = id in enabled, onCheckedChange = { onToggle(id, it) })
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            SfIcons.Reorder,
                            "Drag to reorder; use Up and Down arrows when focused",
                            tint = DesktopSecondary,
                            modifier = Modifier.size(20.dp).focusable().onKeyEvent { event ->
                                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                                val currentOrder = orderNow
                                val index = currentOrder.indexOf(id)
                                val target = when (event.key) {
                                    Key.DirectionUp -> index - 1
                                    Key.DirectionDown -> index + 1
                                    else -> return@onKeyEvent false
                                }
                                if (target !in currentOrder.indices) return@onKeyEvent true
                                val reordered = currentOrder.toMutableList().apply { add(target, removeAt(index)) }
                                liveOrder = reordered
                                onReorderNow(reordered)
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

private fun canvasProviderName(id: String) = when (id) {
    CanvasProviderPolicy.SPOTIFY -> "Spotify"
    CanvasProviderPolicy.APPLE -> "Apple Music"
    CanvasProviderPolicy.TIDAL -> "Tidal"
    CanvasProviderPolicy.COMMUNITY -> "Community Canvas"
    else -> id
}
