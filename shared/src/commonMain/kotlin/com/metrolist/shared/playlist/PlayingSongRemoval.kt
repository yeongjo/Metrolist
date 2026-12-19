package com.metrolist.shared.playlist

import com.metrolist.shared.api.YouTubeRepository
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.db.entities.PlaylistSongMap
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.playlist_update_failed
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.playback.PlaybackSnackbarEvents
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString

/** The exact playlist row a queue entry was played from. */
class PlayingPlaylistOccurrence(
    val playlistId: String,
    val playlistName: String,
    val song: SongItem,
)

/** Finds the playlist row of a song queued from a playlist, or null when it is not editable, already removed or ambiguous. */
suspend fun findPlayingPlaylistOccurrence(
    database: MusicDatabase,
    repository: YouTubeRepository,
    song: SongItem,
): PlayingPlaylistOccurrence? {
    val playlistId = song.queuePlaylistId ?: return null
    val entity = database.dao().findPlaylistEntity(playlistId) ?: return null
    if (!entity.isEditable) return null
    val remote = remotePlaylistId(entity, playlistId) != null
    if (remote && !repository.canManagePlaylists()) return null
    val rows = database.dao().playlistSongMaps(song.id).filter { it.playlistId == entity.id }
    val target = playlistOccurrenceToRemove(song, remote, rows) ?: return null
    if (target.playlistLocalMappingId in PlayingSongRemovals.removingRowIds.value) return null
    return PlayingPlaylistOccurrence(entity.id, entity.name, target)
}

/**
 * Pins [song] to one row of its playlist so a duplicate elsewhere in the playlist is never removed instead.
 * [rows] are the playlist's rows for this song. Returns null when the row is gone or cannot be told apart from a duplicate.
 */
internal fun playlistOccurrenceToRemove(
    song: SongItem,
    remote: Boolean,
    rows: List<PlaylistSongMap>,
): SongItem? {
    val mappingId = song.playlistLocalMappingId
    val setVideoId = song.playlistSetVideoId
    val row =
        if (mappingId == null && setVideoId == null) {
            rows.singleOrNull()
        } else {
            // No fallback to another copy: a known row that is missing was already removed.
            rows.firstOrNull { it.id == mappingId } ?: rows.firstOrNull { setVideoId != null && it.setVideoId == setVideoId }
        }
    if (row == null || (remote && row.setVideoId == null)) return null
    return song.copy(playlistLocalMappingId = row.id, playlistSetVideoId = row.setVideoId)
}

class PendingPlaylistRemoval internal constructor(
    private val decision: CompletableDeferred<Boolean>,
    private val onUndo: () -> Unit,
) {
    fun undo() {
        if (decision.complete(false)) onUndo()
    }

    fun commit() {
        decision.complete(true)
    }
}

/** Removes after the undo window, so undo never has to re-insert a row and lose its position or YouTube identity. */
object PlayingSongRemovals {
    // Backs up the snackbar, which commits on dismissal, in case no UI is showing it.
    private const val UNDO_WINDOW_MS = 10_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _pending = MutableSharedFlow<PendingPlaylistRemoval>(extraBufferCapacity = 4)
    val pending = _pending.asSharedFlow()
    private val _removingRowIds = MutableStateFlow<Set<Int?>>(emptySet())

    /** Playlist rows waiting for undo or being removed. */
    val removingRowIds = _removingRowIds.asStateFlow()

    fun remove(
        database: MusicDatabase,
        repository: YouTubeRepository,
        target: PlayingPlaylistOccurrence,
        onUndo: () -> Unit,
    ) {
        val decision = CompletableDeferred<Boolean>()
        val rowId = target.song.playlistLocalMappingId
        _removingRowIds.update { it + rowId }
        scope.launch {
            val result =
                try {
                    withTimeoutOrNull(UNDO_WINDOW_MS) { decision.await() }
                    decision.complete(true)
                    if (!decision.await()) return@launch
                    // The shared mutation removes on YouTube first and keeps the local row when that fails.
                    removeSongsFromStoredPlaylist(database, repository, target.playlistId, listOf(target.song))
                } finally {
                    _removingRowIds.update { it - rowId }
                }
            result.onFailure { PlaybackSnackbarEvents.emit(getString(Res.string.playlist_update_failed)) }
        }
        _pending.tryEmit(PendingPlaylistRemoval(decision, onUndo))
    }
}
