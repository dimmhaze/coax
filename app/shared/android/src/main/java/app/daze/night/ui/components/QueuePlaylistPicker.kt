package app.daze.night.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import app.daze.night.R
import app.daze.night.data.OfflinePlaylists
import app.daze.night.data.libraryKey
import app.daze.night.data.model.Song
import app.daze.night.data.model.UserPlaylist
import app.daze.night.ui.MainViewModel

@Composable
fun QueuePlaylistPicker(
    songs: List<Song>,
    viewModel: MainViewModel,
    onNotice: (String) -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val selected = remember { songs.toList() }
    val device = remember { selected.isNotEmpty() && selected.all(::usesDevicePlaylist) }
    val compatible = remember { if (device) selected else selected.filterNot(::usesDevicePlaylist) }
    val incompatible = selected.size - compatible.size
    val signedIn by viewModel.signedIn.collectAsState()
    val offlinePlaylists by OfflinePlaylists.playlists.collectAsState()
    val remotePlaylists by viewModel.playlists.collectAsState()
    val localChoices = remember(offlinePlaylists, context) {
        offlinePlaylists.map { playlist ->
            UserPlaylist(
                playlistId = playlist.browseId,
                title = playlist.title,
                subtitle = context.resources.getQuantityString(
                    R.plurals.song_count_plural, playlist.songs.size, playlist.songs.size,
                ),
                thumbnailUrl = playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl }
                    .takeUnless { playlist.isLiked },
            )
        }
    }
    val choices = remember(device, signedIn, localChoices, remotePlaylists) {
        localChoices + if (!device && signedIn) remotePlaylists else emptyList()
    }
    var submitted by remember { mutableStateOf(false) }
    var finished by remember { mutableStateOf(false) }

    val cancel: () -> Unit = {
        if (!submitted && !finished) {
            finished = true
            onDismiss()
        }
    }
    val complete: (Int, Int, Int) -> Unit = { added, alreadyThere, failed ->
        if (!finished) {
            finished = true
            val base = context.getString(R.string.queue_playlist_added, added, selected.size)
            onNotice(
                if (incompatible == 0 && alreadyThere == 0 && failed == 0) base else context.getString(
                    R.string.queue_playlist_partial, base, incompatible, alreadyThere, failed,
                ),
            )
            onComplete()
        }
    }

    LaunchedEffect(Unit) {
        if (selected.isEmpty()) cancel()
    }
    LaunchedEffect(device, signedIn) { if (!device && signedIn) viewModel.loadPlaylists() }
    if (submitted || finished || selected.isEmpty()) return

    val loading = !device && signedIn && viewModel.playlistsLoading.collectAsState().value

    PlaylistPickerSheet(
        playlists = choices,
        loading = loading,
        songs = selected,
        offline = device || !signedIn,
        onDismiss = cancel,
        onAdd = { picked ->
            if (!submitted && !finished) {
                submitted = true
                when {
                    compatible.isEmpty() -> complete(0, 0, 0)
                    else -> {
                        val local = picked.filter { it.playlistId.startsWith(OfflinePlaylists.PREFIX) }
                        val remote = picked.filterNot { it.playlistId.startsWith(OfflinePlaylists.PREFIX) }
                        val counts = addToDevicePlaylists(local, compatible)
                        if (remote.isNotEmpty()) {
                            viewModel.addSongsToPlaylists(remote, compatible) { added, alreadyThere, failed ->
                                complete(
                                    counts.first + added,
                                    counts.second + alreadyThere,
                                    counts.third + failed,
                                )
                            }
                        } else {
                            complete(counts.first, counts.second, counts.third)
                        }
                    }
                }
            }
        },
        onCreate = { title, privacy ->
            if (!submitted && !finished) {
                submitted = true
                when {
                    compatible.isEmpty() -> complete(0, 0, 0)
                    device -> {
                        val created = runCatching { OfflinePlaylists.create(title, compatible) }.isSuccess
                        val distinct = compatible.distinctBy { it.libraryKey }.size
                        if (created) complete(distinct, compatible.size - distinct, 0)
                        else complete(0, 0, compatible.size)
                    }
                    else -> viewModel.createPlaylist(title, privacy, compatible, complete)
                }
            }
        },
    )
}

private fun usesDevicePlaylist(song: Song): Boolean = song.localUri != null &&
    (song.videoId.startsWith("content://") || song.videoId.startsWith("file://"))

private fun addToDevicePlaylists(
    picked: List<UserPlaylist>,
    songs: List<Song>,
): Triple<Int, Int, Int> {
    val ids = picked.map { it.playlistId.removePrefix(OfflinePlaylists.PREFIX) }.distinct()
    if (ids.isEmpty()) return Triple(0, 0, 0)
    val held = OfflinePlaylists.playlists.value.filter { it.id in ids }
        .associate { playlist -> playlist.id to playlist.songs.mapTo(HashSet()) { it.libraryKey } }
    val distinct = songs.distinctBy { it.libraryKey }
    val alreadyThere = distinct.count { song -> ids.all { song.libraryKey in held[it].orEmpty() } }
    if (runCatching { OfflinePlaylists.add(ids, songs) }.isFailure) return Triple(0, 0, songs.size)
    return Triple(distinct.size - alreadyThere, alreadyThere + songs.size - distinct.size, 0)
}
