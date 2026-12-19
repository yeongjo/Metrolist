package com.metrolist.shared.playlist

import com.metrolist.shared.db.entities.PlaylistSongMap
import com.metrolist.shared.model.SongItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayingSongRemovalTest {
    private val song = SongItem(id = "song", title = "Song", thumbnail = null, artists = emptyList(), album = null)
    private val first = PlaylistSongMap(id = 1, playlistId = "p", songId = "song", position = 0, setVideoId = "set-1")
    private val second = PlaylistSongMap(id = 2, playlistId = "p", songId = "song", position = 5, setVideoId = "set-2")
    private val duplicates = listOf(first, second)

    @Test
    fun removesOnlyThePlayingDuplicate() {
        // A queue entry from the playlist screen carries the row it came from.
        assertEquals("set-2", playlistOccurrenceToRemove(song.copy(playlistSetVideoId = "set-2"), true, duplicates)?.playlistSetVideoId)
        assertEquals("set-2", playlistOccurrenceToRemove(song.copy(playlistLocalMappingId = 2), true, duplicates)?.playlistSetVideoId)
        assertEquals(2, playlistOccurrenceToRemove(song.copy(playlistLocalMappingId = 2), false, duplicates)?.playlistLocalMappingId)
    }

    @Test
    fun alreadyRemovedRowIsNotOffered() {
        // The queue entry still names the removed row, with no copy left or with another copy left.
        val played = song.copy(playlistLocalMappingId = 2, playlistSetVideoId = "set-2")
        for (remaining in listOf(emptyList(), listOf(first))) {
            assertNull(playlistOccurrenceToRemove(played, true, remaining))
            assertNull(playlistOccurrenceToRemove(played, false, remaining))
            assertNull(playlistOccurrenceToRemove(played.copy(playlistLocalMappingId = null), true, remaining))
            assertNull(playlistOccurrenceToRemove(played.copy(playlistSetVideoId = null), false, remaining))
        }
        assertEquals(1, playlistOccurrenceToRemove(song.copy(playlistSetVideoId = "set-1"), true, listOf(first))?.playlistLocalMappingId)
    }

    @Test
    fun neverGuessesBetweenDuplicates() {
        assertNull(playlistOccurrenceToRemove(song, true, duplicates))
        assertNull(playlistOccurrenceToRemove(song, false, duplicates))
        // A stale row id must not fall through to another copy of the song.
        assertNull(playlistOccurrenceToRemove(song.copy(playlistLocalMappingId = 99), false, duplicates))
        // A single copy is unambiguous even when the queue lost its row identity, for example after a restore.
        assertEquals("set-1", playlistOccurrenceToRemove(song, true, listOf(first))?.playlistSetVideoId)
        assertNull(playlistOccurrenceToRemove(song, true, listOf(first.copy(setVideoId = null))))
    }
}
