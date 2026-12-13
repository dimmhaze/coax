package app.daze.night.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import app.daze.night.ui.icons.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.daze.night.data.model.HEADER_ART_PX
import app.daze.night.ui.icons.SfIcons
import kotlinx.coroutines.launch

/** The phone's "Play your Replay": the story, page by page, over the artwork's colours. */
private enum class StoryPage { INTRO, MINUTES, ARTISTS, SONGS, ALBUMS, HABITS, SUMMARY }

@Composable
internal fun DesktopReplayStory(summary: DesktopReplaySummary, onClose: () -> Unit) {
    val pages = remember(summary) {
        StoryPage.entries.filter { it != StoryPage.ALBUMS || summary.albums.isNotEmpty() }
    }
    var current by remember(summary) { mutableIntStateOf(0) }
    val progress = remember { Animatable(0f) }
    val storyLayer = rememberGraphicsLayer()
    val shareScope = rememberCoroutineScope()
    var shareImage by remember(summary) { mutableStateOf<ImageBitmap?>(null) }

    fun step(forward: Boolean) {
        val next = current + if (forward) 1 else -1
        if (next > pages.lastIndex) onClose() else current = next.coerceAtLeast(0)
    }

    // Each page runs its time, then the next comes, as on the phone; the last one closes.
    LaunchedEffect(current, shareImage) {
        if (shareImage != null) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(PAGE_MILLIS, easing = LinearEasing))
        step(forward = true)
    }

    val page = pages[current]
    // The whole window, not a phone-shaped card: the story's colour fills it edge to edge and
    // the words sit in a readable column down the middle.
    Box(Modifier.fillMaxSize().background(Color(0xFF17171A))) {
        Box(
            Modifier.fillMaxSize().background(Color(0xFF17171A)).drawWithContent {
                storyLayer.record { this@drawWithContent.drawContent() }
                drawLayer(storyLayer)
            },
        ) {
            // A click on the left third goes back, anywhere else forward.
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier.weight(0.32f).fillMaxHeight().clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { step(forward = false) },
                )
                Box(
                    Modifier.weight(0.68f).fillMaxHeight().clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { step(forward = true) },
                )
            }
            Crossfade(page, Modifier.fillMaxSize()) { shown ->
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    Column(
                        Modifier.widthIn(max = 640.dp).fillMaxSize()
                            .padding(horizontal = 32.dp).padding(top = 120.dp, bottom = 48.dp),
                    ) {
                        StoryBody(shown, summary)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 960.dp)) {
                Chrome(summary.label, pages.size, current, progress.value, onClose)
            }
        }
        Box(
            Modifier.align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 20.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
                .clickable {
                    shareScope.launch {
                        shareImage = runCatching { storyLayer.toImageBitmap() }.getOrNull()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                SfIcons.Share,
                DesktopStrings["share_my_replay", "Share my Replay"],
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        shareImage?.let { image ->
            DesktopReplayShareDialog(image, summary.label) { shareImage = null }
        }
    }
}

@Composable
private fun Chrome(label: String, count: Int, current: Int, progress: Float, onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
            Icon(
                SfIcons.Close,
                DesktopStrings["close_replay", "Close Replay"],
                tint = Color.White,
                modifier = Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onClose).padding(4.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(count) { index ->
                val fraction = when {
                    index < current -> 1f
                    index > current -> 0f
                    else -> progress
                }
                Box(Modifier.weight(1f).height(2.5.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.28f))) {
                    Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(2.5.dp).background(Color.White))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            if (label.length == 4 && label.all(Char::isDigit)) "Replay ${label.takeLast(2)}" else "Replay · $label",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.W700,
            color = Color.White,
        )
    }
}

@Composable
private fun ColumnScope.StoryBody(page: StoryPage, summary: DesktopReplaySummary) {
    Headline(summary.headline(page))
    when (page) {
        StoryPage.INTRO, StoryPage.MINUTES -> {
            Spacer(Modifier.weight(1f))
            val line = if (page == StoryPage.INTRO) {
                DesktopStrings["replay_private_counting", "Built privately from your listening history on this device"]
            } else {
                buildString {
                    if (summary.hours >= 1) append("${grouped(summary.hours)} hours across ") else append("Across ")
                    append(if (summary.totalPlays == 1) "1 play" else "${grouped(summary.totalPlays.toLong())} plays")
                    summary.peakHour?.let { append(", mostly around ${formatHour(it)}") }
                    append(".")
                }
            }
            Text(line, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.62f))
        }
        StoryPage.SONGS -> Leaderboard(summary.songRows(STORY_ROWS), circular = false)
        StoryPage.ARTISTS -> Leaderboard(summary.artistRows(STORY_ROWS), circular = true)
        StoryPage.ALBUMS -> Leaderboard(summary.albumRows(STORY_ROWS), circular = false)
        StoryPage.HABITS -> {
            Spacer(Modifier.weight(1f))
            if (summary.distinctAlbums > 0) BigStat(grouped(summary.distinctAlbums.toLong()), DesktopStrings["different_albums", "Different albums"])
            summary.busiestDay?.let {
                BigStat(formatDay(it), DesktopStrings.format("your_biggest_day", formatListening(summary.busiestDayMs), fallback = "Your biggest day: %1\$s"))
            }
            summary.peakHour?.let { BigStat(formatHour(it), "When you listen the most") }
        }
        StoryPage.SUMMARY -> {
            Spacer(Modifier.height(20.dp))
            RecapLine(DesktopStrings["minutes", "Minutes"], grouped(summary.minutes))
            summary.songs.firstOrNull()?.let { RecapLine(DesktopStrings["top_song", "Top song"], it.song.title) }
            summary.artists.firstOrNull()?.let { RecapLine(DesktopStrings["top_artist", "Top artist"], it.title) }
            summary.albums.firstOrNull()?.let { RecapLine(DesktopStrings["top_album", "Top album"], it.title) }
        }
    }
}

private class Run(val text: String, val bold: Boolean)

/** The phone's headlines (ReplayModel.storyHeadline), the bold run being the point of the page. */
private fun DesktopReplaySummary.headline(page: StoryPage): List<Run> {
    fun s(key: String, fallback: String) = DesktopStrings[key, fallback].trim()
    return when (page) {
        StoryPage.INTRO -> listOf(Run(s("replay_intro_start", "Your"), false), Run("Replay", true), Run(s("replay_intro_end", "is ready."), false))
        StoryPage.MINUTES -> listOf(Run(s("replay_minutes_start", "You spent"), false), Run("${grouped(minutes)} minutes", true), Run(s("replay_minutes_end", "with music."), false))
        StoryPage.SONGS -> listOf(
            Run(s("replay_songs_start", "In total,"), false),
            Run(if (totalPlays == 1) "1 song" else "${grouped(totalPlays.toLong())} songs", true),
            Run(s("replay_songs_end", "filled your month."), false),
        )
        StoryPage.ARTISTS -> listOf(Run(s("replay_artist_start", "All month,"), false), Run(s("replay_artist_focus", "One artist"), true), Run(s("replay_artist_end", "kept coming back."), false))
        StoryPage.ALBUMS -> listOf(Run(s("replay_album_start", "This time,"), false), Run(s("replay_album_focus", "One album"), true), Run(s("replay_album_end", "held your attention."), false))
        StoryPage.HABITS -> listOf(
            Run(s("replay_habits_start", "You explored"), false),
            Run(if (distinctSongs == 1) "1 song" else "${grouped(distinctSongs.toLong())} songs", true),
            Run(s("replay_habits_middle", "from"), false),
            Run((if (distinctArtists == 1) "1 artist" else "${grouped(distinctArtists.toLong())} artists") + ".", true),
        )
        StoryPage.SUMMARY -> listOf(Run(s("replay_summary_start", "Your listening had a"), false), Run(label.ifBlank { period.chip }, true), Run("in music.", false))
    }
}

private fun DesktopReplaySummary.storyArtwork(page: StoryPage): String? {
    val pinned = when (page) {
        StoryPage.SONGS -> songs.firstOrNull()?.song?.thumbnailUrl
        StoryPage.ARTISTS -> artists.firstOrNull()?.artworkUrl
        StoryPage.ALBUMS -> albums.firstOrNull()?.artworkUrl
        else -> null
    }
    if (pinned != null) return pinned
    val pool = (songs.map { it.song.thumbnailUrl } + artists.map { it.artworkUrl } + albums.map { it.artworkUrl }).filterNotNull().distinct()
    return pool.getOrNull(page.ordinal % pool.size.coerceAtLeast(1))
}

@Composable
private fun Headline(runs: List<Run>) {
    Text(
        buildAnnotatedString {
            runs.forEachIndexed { index, run ->
                if (index > 0) append(" ")
                withStyle(
                    SpanStyle(
                        fontWeight = if (run.bold) FontWeight.W800 else FontWeight.W600,
                        color = if (run.bold) Color.White else Color.White.copy(alpha = 0.62f),
                    ),
                ) { append(run.text) }
            }
        },
        style = MaterialTheme.typography.displayLarge,
        fontSize = 44.sp,
        lineHeight = 50.sp,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ColumnScope.Leaderboard(rows: List<DesktopReplayRow>, circular: Boolean) {
    val lead = rows.firstOrNull() ?: return
    val shape = if (circular) CircleShape else RoundedCornerShape(10.dp)
    Spacer(Modifier.height(18.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        DesktopArtwork(lead.artworkUrl, Modifier.size(116.dp).clip(shape), px = HEADER_ART_PX)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(lead.title, style = MaterialTheme.typography.headlineMedium, fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.W800, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            lead.subtitle?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Spacer(Modifier.height(4.dp))
            Text(
                "${formatListening(lead.ms)} · " + if (lead.plays == 1) "1 play" else "${grouped(lead.plays.toLong())} plays",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.55f),
            )
        }
    }
    Spacer(Modifier.weight(1f))
    rows.drop(1).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${row.rank}", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.6f), modifier = Modifier.width(22.dp))
            DesktopArtwork(row.artworkUrl, Modifier.size(36.dp).clip(shape), px = 96)
            Spacer(Modifier.width(12.dp))
            Text(row.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.W600, color = Color.White.copy(alpha = 0.92f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(formatListening(row.ms), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.5f))
        }
    }
}

@Composable
private fun BigStat(value: String, label: String) {
    Column(Modifier.padding(bottom = 22.dp)) {
        Text(value, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.W800, color = Color.White)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.58f))
    }
}

@Composable
private fun RecapLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.5f), modifier = Modifier.width(96.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.W700, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}

private const val STORY_ROWS = 5
private const val PAGE_MILLIS = 14_000

/** The story drawn over the whole window, above the sidebar and bars; set while it is open. */
internal object DesktopReplayStoryHost {
    var summary by androidx.compose.runtime.mutableStateOf<DesktopReplaySummary?>(null)
}
