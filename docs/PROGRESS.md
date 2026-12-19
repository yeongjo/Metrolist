# Fork progress

## 2026-12-19: merged upstream v14 rewrite

Upstream `main` (v14.2.0+97, `814471a8c`) replaced the old `app/` module with the KMP rewrite and has no shared history with this fork. It was merged with `--allow-unrelated-histories`, and the tree now matches upstream exactly. The owner chose to take v14 as is and port the fork's own changes later.

## 2026-12-19: ported "remove the playing song from its playlist"

The five fork commits from 2026-10-31 (`a12528c21`, `111fcd05d`, `1499e515d`, `dbce2dbe6`, `2d4ba68f2`, old code at `git show 2d4ba68f2:app/...`) were rebuilt on v14 rather than copied.

- When the playing song was queued from an editable playlist, the player menu shows "Remove from playlist" with the playlist name as its first row. Tapping it closes the menu, skips to the next song and shows the existing "Removed 1 song from playlist" message with Undo. Undo keeps the song and returns to it.
- The removal is committed when the snackbar closes (10 s fallback), through the same `removeSongsFromStoredPlaylist` path the playlist screens use. Delaying the commit means undo never re-inserts a row, so position and YouTube `setVideoId` stay intact.
- Only the playing occurrence is removed: the queue entry's `playlistSetVideoId` or local row id pins the row, and duplicates without that identity hide the action instead of guessing (`playlistOccurrenceToRemove`, `PlayingSongRemovalTest`).
- v14 already persists `queuePlaylistId` and the row identity in the stored queue, so this works after a restart without extra code.
- Going back to a song that was already removed no longer shows the action. A queue entry that names its row only matches that row, never another copy, so this also holds after a restart and with duplicates. While the undo window or the removal is running, the row is in `PlayingSongRemovals.removingRowIds`; undo or a failed removal takes it out and the action returns. For YouTube playlists the action now needs the song's row in the local playlist cache.
- YouTube is edited first; if it fails, the local row is untouched and "Playlist update failed" is shown.
- Android and the shared mobile (iOS) player menu have it. The desktop player menu does not yet; it would call `rememberRemovePlayingSongAction` and host `PlayingSongRemovalFeedback` the same way.

Code: `shared/.../playlist/PlayingSongRemoval.kt`, `shared/.../ui/menu/RemovePlayingSongAction.kt`.
