package com.calmapps.calmmusic.playback

import com.calmapps.calmmusic.ui.SongUiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackCoordinatorTest {

    @Test
    fun localPlaybackWindowIsLimitedToConfiguredTrackCount() {
        val queue = List(80) { index ->
            song(index.toString(), "LOCAL_FILE")
        }

        val end = localPlaybackWindowEndIndex(queue, startIndex = 0, maxTracks = 25)

        assertEquals(25, end)
        assertEquals(25, localPlaybackWindowEndIndex(queue, 25, 25) - 25)
        assertEquals(80, localPlaybackWindowEndIndex(queue, 75, 25))
    }

    @Test
    fun localPlaybackWindowDoesNotCrossStreamingSourceBoundary() {
        val queue = listOf(
            song("local-1", "LOCAL_FILE"),
            song("local-2", "LOCAL_FILE"),
            song("download-1", "YOUTUBE_DOWNLOAD"),
            song("youtube-1", "YOUTUBE"),
            song("local-3", "LOCAL_FILE"),
        )

        assertEquals(3, localPlaybackWindowEndIndex(queue, 0, 25))
        assertEquals(3, localPlaybackWindowEndIndex(queue, 2, 25))
        assertEquals(3, localPlaybackWindowEndIndex(queue, 3, 25))
    }

    @Test
    fun coordinatorBuildsOnlyTheRequestedMediaItems() {
        val queue = listOf(
            song("one", "LOCAL_FILE"),
            song("two", "LOCAL_FILE"),
            song("three", "LOCAL_FILE"),
            song("four", "LOCAL_FILE"),
        )
        val coordinator = PlaybackCoordinator()

        coordinator.rebuildPlaybackSubqueues(queue)
        val window = coordinator.buildLocalMediaItems(1, 3)

        assertEquals(2, window.size)
        assertEquals(listOf("two", "three"), window.map { it.mediaId })
    }

    @Test
    fun localWindowSkipsItemsWithoutPlayableUriWithoutCrossingRange() {
        val queue = listOf(
            song("one", "LOCAL_FILE", uri = "content://music/one"),
            song("missing-uri", "LOCAL_FILE", uri = null),
            song("three", "LOCAL_FILE", uri = "content://music/three"),
        )
        val coordinator = PlaybackCoordinator()

        coordinator.rebuildPlaybackSubqueues(queue)
        val window = coordinator.buildLocalMediaItems(0, 3)

        assertEquals(2, window.size)
        assertEquals(listOf("one", "three"), window.map { it.mediaId })
        assertTrue(window.all { it.localConfiguration?.uri != null })
    }

    private fun song(
        id: String,
        sourceType: String,
        uri: String? = "content://music/$id",
    ) = SongUiModel(
        id = id,
        title = "Track $id",
        artist = "Test Artist",
        sourceType = sourceType,
        audioUri = uri,
    )
}
