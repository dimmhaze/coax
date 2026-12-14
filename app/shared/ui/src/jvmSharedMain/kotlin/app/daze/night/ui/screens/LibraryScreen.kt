package app.daze.night.ui.screens

import app.daze.night.ui.icons.SfIcons

import app.daze.night.sharedui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import app.daze.night.ui.components.ShelfRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import app.daze.night.ui.icons.Icon
import app.daze.night.ui.icons.LocalIconBounceOnAppear
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daze.night.data.YtMusicRepository
import app.daze.night.data.model.HomeShelf
import app.daze.night.data.model.LibraryPage
import app.daze.night.data.model.ShelfItem
import app.daze.night.data.model.UiState
import app.daze.night.data.settings.LibrarySort
import app.daze.night.ui.AppUi
import app.daze.night.ui.components.LIBRARY_GRID_SPACING
import app.daze.night.ui.components.MessageState
import app.daze.night.ui.components.PAGE_GUTTER
import app.daze.night.ui.components.PullToRefresh
import app.daze.night.ui.components.libraryGrid
import app.daze.night.ui.components.librarySkeleton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    songsTitle: String,
    onShowAll: (HomeShelf) -> Unit,
    replay: @Composable () -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    links: List<LibraryLink>,
    deviceItems: List<ShelfItem>,
    showTitle: Boolean = true,
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val onDevice = stringResource(Res.string.on_device)
    val shelves = (state as? UiState.Success)?.data?.shelves.orEmpty()
    val playlistShelf = (shelves.firstOrNull { it.title == PLAYLISTS } ?: HomeShelf(PLAYLISTS, emptyList()))
        .let { remote ->
            val local = deviceItems.filter { item ->
                item.browseId?.startsWith("local:playlist:") == true ||
                    item.browseId?.startsWith("local:offline:") == true
            }
            remote.copy(items = (remote.items + local).distinctBy { it.browseId ?: it.title })
        }
    val albumsShelf = shelves.firstOrNull { it.title.equals("Albums", ignoreCase = true) }
        ?: HomeShelf("Albums", emptyList())
    val artistsShelf = shelves.firstOrNull { it.title.equals("Artists", ignoreCase = true) }
        ?: HomeShelf("Artists", emptyList())
    val recentItems = (deviceItems.ifEmpty { albumsShelf.items }).take(6)
    CompositionLocalProvider(LocalIconBounceOnAppear provides true) {
        PullToRefresh(
            refreshing = refreshing,
            onRefresh = onRefresh,
            state = pullState,
            modifier = modifier,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = contentPadding,
            ) {
                if (showTitle) {
                    item {
                        Text(
                            text = stringResource(Res.string.library),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                        )
                    }
                }

                // Preserve Replay's existing cards above the compact Library destinations.
                item(key = "replay") { replay() }

                item(key = "category:$PLAYLISTS") {
                    LibraryCategoryRow(
                        title = PLAYLISTS,
                        icon = SfIcons.PlaylistPlay,
                        onClick = { onShowAll(playlistShelf.pinnedFirst(pinnedPlaylists)) },
                        trailingIcon = SfIcons.Add,
                        onTrailingClick = onNewPlaylist,
                    )
                }
                item(key = "category:artists") {
                    LibraryCategoryRow(
                        title = artistsShelf.title,
                        icon = SfIcons.Artist,
                        onClick = { onShowAll(artistsShelf) },
                    )
                }
                item(key = "category:albums") {
                    LibraryCategoryRow(
                        title = albumsShelf.title,
                        icon = SfIcons.Album,
                        onClick = { onShowAll(albumsShelf) },
                    )
                }
                item(key = "category:songs") {
                    val songs = ShelfItem(
                        title = songsTitle,
                        subtitle = "",
                        thumbnailUrl = null,
                        videoId = null,
                        browseId = YtMusicRepository.LIKED_MUSIC,
                    )
                    LibraryCategoryRow(
                        title = songs.title,
                        icon = SfIcons.MusicNote,
                        onClick = { onShelfItemClick(songs) },
                    )
                }
                shelves.filterNot { it.title == PLAYLISTS || it.title == albumsShelf.title || it.title == artistsShelf.title }
                    .forEach { shelf ->
                        item(key = "category:${shelf.title}") {
                            LibraryCategoryRow(
                                title = shelf.title,
                                icon = libraryShelfIcon(shelf.title),
                                onClick = { onShowAll(shelf) },
                            )
                        }
                    }

                if (onImportSpotifyPlaylist != null) {
                    item(key = "import-spotify") {
                        LibraryCategoryRow(
                            title = stringResource(Res.string.import_spotify),
                            icon = SfIcons.Download,
                            logo = Res.drawable.spotify_logo,
                            onClick = onImportSpotifyPlaylist,
                        )
                    }
                }

                links.forEach { link ->
                    item(key = "link:${link.item.browseId ?: link.item.title}") {
                        LibraryCategoryRow(
                            title = link.item.title,
                            icon = link.icon,
                            logo = link.logo,
                            onClick = { onShelfItemClick(link.item) },
                        )
                    }
                }

                if (deviceItems.isNotEmpty()) {
                    item(key = "category:$onDevice") {
                        val onDeviceShelf = HomeShelf(title = onDevice, items = deviceItems)
                        LibraryCategoryRow(
                            title = onDevice,
                            icon = SfIcons.Folder,
                            onClick = { onShowAll(onDeviceShelf) },
                        )
                    }
                }

                if (recentItems.isNotEmpty()) {
                    item(key = "recently-added-title") {
                        Text(
                            text = stringResource(Res.string.library_recently_added),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 22.dp, bottom = 10.dp),
                        )
                    }
                    item(key = "recently-added-grid") {
                        RecentLibraryGrid(
                            items = recentItems,
                            onItemClick = onShelfItemClick,
                            onItemLongPress = onShelfItemLongPress,
                        )
                    }
                }

                if (!signedIn) {
                    item(key = "sign-in") {
                        MessageState(
                            message = stringResource(Res.string.library_sign_in_description),
                            actionLabel = stringResource(Res.string.sign_in),
                            onAction = onSignIn,
                        )
                    }
                } else when (state) {
                    is UiState.Loading -> librarySkeleton()
                    is UiState.Error -> item(key = "library-error") {
                        MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                    }
                    is UiState.Success -> Unit
                }
            }
        }
    }
}

data class LibraryLink(val item: ShelfItem, val icon: ImageVector, val logo: DrawableResource? = null)

@Composable
private fun LibraryCategoryRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    trailingIcon: ImageVector? = null,
    onTrailingClick: (() -> Unit)? = null,
    logo: DrawableResource? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(start = PAGE_GUTTER)
            .clickable(onClick = onClick),
    ) {
        if (logo != null) {
            Icon(
                painter = painterResource(logo),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(LIBRARY_ROW_ICON_SIZE),
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(LIBRARY_ROW_ICON_SIZE),
            )
        }
        Spacer(Modifier.width(LIBRARY_ROW_ICON_GAP))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingIcon != null && onTrailingClick != null) {
            Icon(
                imageVector = trailingIcon,
                contentDescription = stringResource(Res.string.new_playlist),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(44.dp)
                    .clickable(onClick = onTrailingClick)
                    .padding(10.dp),
            )
        }
        Icon(
            imageVector = SfIcons.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
            modifier = Modifier.padding(end = 16.dp).size(20.dp),
        )
    }
    HorizontalDivider(
        modifier = Modifier.padding(start = PAGE_GUTTER + LIBRARY_ROW_ICON_SIZE + LIBRARY_ROW_ICON_GAP),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outline,
    )
}

@Composable
private fun RecentLibraryGrid(
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
) {
    val visibleItems = items.take(6)
    val cardKeys = remember(visibleItems) { shelfCardKeys(visibleItems) }
    BoxWithConstraints(Modifier.padding(horizontal = PAGE_GUTTER, vertical = 4.dp)) {
        val columns = 2
        val gap = LIBRARY_GRID_SPACING
        val tileWidth = (maxWidth - gap * (columns - 1)) / columns
        val rows = (visibleItems.size + columns - 1) / columns
        val rowHeight = tileWidth + 64.dp
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            userScrollEnabled = false,
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.fillMaxWidth().height(rowHeight * rows + 18.dp * (rows - 1)),
        ) {
            items(visibleItems.size, key = { cardKeys[it] }) { index ->
                val item = visibleItems[index]
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    modifier = Modifier.width(tileWidth),
                )
            }
        }
    }
}

private fun libraryShelfIcon(title: String): ImageVector = when {
    title.contains("album", ignoreCase = true) -> SfIcons.Album
    title.contains("artist", ignoreCase = true) || title.contains("subscription", ignoreCase = true) -> SfIcons.Artist
    title.contains("song", ignoreCase = true) || title.contains("track", ignoreCase = true) -> SfIcons.MusicNote
    else -> SfIcons.PlaylistPlay
}

private val LIBRARY_ROW_ICON_SIZE = 24.dp
private val LIBRARY_ROW_ICON_GAP = 16.dp

@Composable
private fun PlaylistShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    onShowAll: () -> Unit,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val creationCards: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) {
            NewShelfCard(
                icon = SfIcons.Add,
                label = stringResource(Res.string.new_playlist),
                subtitle = stringResource(Res.string.saved_to_youtube_music),
                onClick = onNewPlaylist,
            )
            if (onImportSpotifyPlaylist != null) {
                NewShelfCard(
                    icon = SfIcons.Download,
                    label = stringResource(Res.string.import_spotify),
                    subtitle = stringResource(Res.string.import_spotify_subtitle),
                    onClick = onImportSpotifyPlaylist,
                    logo = Res.drawable.spotify_logo,
                )
            }
        }
    }

    val hasPlaylists = shelf.items.isNotEmpty()

    LibraryGridShelf(
        shelf = shelf,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onShowAll = onShowAll,
        pinnedPlaylists = pinnedPlaylists,
        leadingCard = if (!hasPlaylists) creationCards else null,
        trailingCard = if (hasPlaylists) creationCards else null,
    )
}

private const val LIBRARY_ROW_MAX_ITEMS = 5

@Composable
internal fun LibraryGridShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCard: (@Composable () -> Unit)? = null,
    trailingCard: (@Composable () -> Unit)? = null,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val extraCount = (if (leadingCard != null) 1 else 0) + (if (trailingCard != null) 1 else 0)
    val visibleItems = shelf.items.take((LIBRARY_ROW_MAX_ITEMS - extraCount).coerceAtLeast(0))
    val cardKeys = remember(visibleItems) { shelfCardKeys(visibleItems) }
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            onShowAll = onShowAll.takeIf { shelf.items.size + extraCount > LIBRARY_ROW_MAX_ITEMS },
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            flingBehavior = ScrollableDefaults.flingBehavior(),
        ) {
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(visibleItems.size, key = { cardKeys[it] }) { index ->
                val item = visibleItems[index]
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
            trailingCard?.let { card -> item(key = "trailing") { card() } }
        }
    }
}

internal fun shelfCardKeys(items: List<ShelfItem>): List<String> {
    val seen = HashMap<String, Int>()
    return items.map { item ->
        val base = "card:" + (item.browseId ?: item.videoId ?: item.title)
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        if (count == 1) base else "$base#$count"
    }
}

@Composable
fun LibraryGridPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNewPlaylist: (() -> Unit)? = null,
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val sortedShelf = shelf.pinnedFirst(pinnedPlaylists).sortedForLibrary(librarySort)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(grid.columns),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
        ) {
            if (onNewPlaylist != null) {
                item(key = "leading") {
                    NewShelfCard(
                        icon = SfIcons.Add,
                        label = stringResource(Res.string.new_playlist),
                        subtitle = stringResource(Res.string.saved_to_youtube_music),
                        onClick = onNewPlaylist,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(sortedShelf.items, key = { it.browseId ?: it.title }) { item ->
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    modifier = Modifier.fillMaxWidth(),
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
        }
    }
}

private fun HomeShelf.pinnedFirst(pinned: List<String>): HomeShelf {
    if (pinned.isEmpty()) return this
    val byId = items.filter { it.browseId != null }.associateBy { it.browseId }
    val pinnedItems = pinned.mapNotNull { byId[it] }
    if (pinnedItems.isEmpty()) return this
    val pinnedSet = pinnedItems.toSet()
    return copy(items = pinnedItems + items.filter { it !in pinnedSet })
}

private fun HomeShelf.sortedForLibrary(sort: LibrarySort): HomeShelf = when (sort) {
    LibrarySort.DEFAULT -> this
    LibrarySort.TITLE_ASC -> copy(items = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }))
    LibrarySort.TITLE_DESC -> copy(
        items = items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }),
    )
}

private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF
