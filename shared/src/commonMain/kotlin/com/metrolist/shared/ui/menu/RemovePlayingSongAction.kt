package com.metrolist.shared.ui.menu

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.metrolist.shared.db.MusicDatabase
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.remove_from_playlist
import com.metrolist.shared.generated.resources.removed_songs_from_playlist
import com.metrolist.shared.generated.resources.undo
import com.metrolist.shared.playback.PlayerSession
import com.metrolist.shared.playlist.PlayingPlaylistOccurrence
import com.metrolist.shared.playlist.PlayingSongRemovals
import com.metrolist.shared.playlist.findPlayingPlaylistOccurrence
import com.metrolist.shared.state.GlobalYouTubeRepository
import com.metrolist.shared.ui.components.PlayerMenuAction
import com.metrolist.shared.ui.icons.MetrolistIcons
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** Player menu action that removes the playing song from the playlist it was queued from and moves on to the next song. */
@Composable
fun rememberRemovePlayingSongAction(
    session: PlayerSession?,
    database: MusicDatabase,
    onDismiss: () -> Unit,
): PlayerMenuAction? {
    val entry = session?.currentQueueEntry()
    val removing by PlayingSongRemovals.removingRowIds.collectAsState()
    val target by produceState<PlayingPlaylistOccurrence?>(null, entry?.key, entry?.song, removing) {
        value = entry?.let { findPlayingPlaylistOccurrence(database, GlobalYouTubeRepository.instance, it.song) }
    }
    val occurrence = target ?: return null
    if (session == null || entry == null) return null
    return PlayerMenuAction(
        icon = MetrolistIcons.Outlined.Delete,
        title = stringResource(Res.string.remove_from_playlist),
        description = occurrence.playlistName,
    ) {
        onDismiss()
        val skipped = session.canSkipNext.value
        if (skipped) session.skipToNextTrack()
        PlayingSongRemovals.remove(database, GlobalYouTubeRepository.instance, occurrence) {
            val queue = session.queueState.value
            if (skipped && queue.entries.any { it.key == entry.key }) session.skipToQueueEntry(entry.key)
        }
    }
}

/** Shows each removal with Undo; the removal goes ahead when the snackbar closes any other way. */
@Composable
fun PlayingSongRemovalFeedback(host: SnackbarHostState) {
    LaunchedEffect(host) {
        PlayingSongRemovals.pending.collectLatest { removal ->
            var undone = false
            try {
                undone =
                    host.showSnackbar(
                        message = getPluralString(Res.plurals.removed_songs_from_playlist, 1, 1),
                        actionLabel = getString(Res.string.undo),
                        duration = SnackbarDuration.Short,
                    ) == SnackbarResult.ActionPerformed
            } finally {
                if (undone) removal.undo() else removal.commit()
            }
        }
    }
}
