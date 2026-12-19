# Fork progress

## 2026-12-19: merged upstream v14 rewrite

Upstream `main` (v14.2.0+97, `814471a8c`) replaced the old `app/` module with the KMP rewrite and has no shared history with this fork. It was merged with `--allow-unrelated-histories`, and the tree now matches upstream exactly. The owner chose to take v14 as is and port the fork's own changes later.

## TODO: port the fork's playlist changes to v14

These five commits (2026-10-31, about 3,000 lines with tests) lived in the deleted `app/` module and are not in v14. The old code is still in the history at `2d4ba68f2` (`git show 2d4ba68f2:app/...`).

- `a12528c21` Show "remove from playlist" in the player menu for the song that is playing from a playlist. v14 only offers removal inside playlist screens (swipe and item menu).
- `111fcd05d` Keep playlist occurrence identity (`setVideoId`) so the right duplicate is removed.
- `1499e515d` Keep the playlist context in the persisted queue so removal still works after restart.
- `dbce2dbe6` Tests for resolving the removal target.
- `2d4ba68f2` Keep the queue intact on removal and recover failed online removals.

v14 already has `set_video_id` storage, `YouTubePlaylistEdits` and `PlaylistMutations` in `shared`, which the port should reuse.
