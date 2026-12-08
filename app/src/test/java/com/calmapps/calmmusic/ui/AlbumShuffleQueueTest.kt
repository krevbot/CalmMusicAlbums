package com.calmapps.calmmusic.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AlbumShuffleQueueTest {

    @Test
    fun shufflesAlbumGroupsButPreservesDiscAndTrackOrder() {
        val songs = listOf(
            song("a2", "Album A", "album-a", disc = 1, track = 2),
            song("b1", "Album B", "album-b", disc = 1, track = 1),
            song("a1", "Album A", "album-a", disc = 1, track = 1),
            song("a3", "Album A", "album-a", disc = 2, track = 1),
            song("b2", "Album B", "album-b", disc = 1, track = 2),
        )

        val queue = buildAlbumShuffleQueue(songs, Random(42))
        val albumA = queue.filter { it.albumId == "album-a" }.map { it.id }
        val albumB = queue.filter { it.albumId == "album-b" }.map { it.id }

        assertEquals(listOf("a1", "a2", "a3"), albumA)
        assertEquals(listOf("b1", "b2"), albumB)
        assertEquals(songs.map { it.id }.toSet(), queue.map { it.id }.toSet())
        assertEquals(songs.size, queue.size)

        val albumAIndices = queue.mapIndexedNotNull { index, item ->
            index.takeIf { item.albumId == "album-a" }
        }
        val albumBIndices = queue.mapIndexedNotNull { index, item ->
            index.takeIf { item.albumId == "album-b" }
        }
        assertTrue(albumAIndices.last() - albumAIndices.first() == albumA.size - 1)
        assertTrue(albumBIndices.last() - albumBIndices.first() == albumB.size - 1)
    }

    @Test
    fun genreSelectionIncludesWholeAlbumsWhenOneTrackHasTheGenre() {
        val songs = listOf(
            song("post-1", "The Earth Is Not a Cold Dead Place", "post-rock", 1, 1)
                .copy(genre = "Post-Rock"),
            song("post-2", "The Earth Is Not a Cold Dead Place", "post-rock", 1, 2),
            song("jazz-1", "Black Focus", "jazz", 1, 1).copy(genre = "Jazz"),
        )

        val selected = songsForGenre(songs, "post-rock")

        assertEquals(listOf("post-1", "post-2"), selected.map { it.id })
        assertEquals(1, albumCountForGenre(songs, "Post-Rock"))
    }

    @Test
    fun splitsMultipleGenreLabelsWithoutSplittingCompoundNames() {
        assertEquals(
            listOf("Post-Rock", "Rock & Roll", "Jazz"),
            splitGenreLabels("Post-Rock; Rock & Roll | Jazz"),
        )
    }

    @Test
    fun keepsSongsWithoutAlbumMetadataAsIndividualQueueItems() {
        val songs = listOf(
            song("single-1", null, null, disc = null, track = null),
            song("single-2", null, null, disc = null, track = null),
        )

        val queue = buildAlbumShuffleQueue(songs, Random(7))

        assertEquals(2, queue.size)
        assertEquals(setOf("single-1", "single-2"), queue.map { it.id }.toSet())
    }

    @Test
    fun nextAlbumStartsAtTheFirstTrackOfTheNextAlbum() {
        val queue = listOf(
            song("a1", "Album A", "album-a", 1, 1),
            song("a2", "Album A", "album-a", 1, 2),
            song("a3", "Album A", "album-a", 1, 3),
            song("b1", "Album B", "album-b", 1, 1),
            song("b2", "Album B", "album-b", 1, 2),
        )

        assertEquals(
            3,
            findAdjacentAlbumStartIndex(queue, 1, AlbumNavigationDirection.NEXT),
        )
    }

    @Test
    fun previousAlbumStartsAtTheFirstTrackOfThePreviousAlbum() {
        val queue = listOf(
            song("a1", "Album A", "album-a", 1, 1),
            song("a2", "Album A", "album-a", 1, 2),
            song("a3", "Album A", "album-a", 1, 3),
            song("b1", "Album B", "album-b", 1, 1),
            song("b2", "Album B", "album-b", 1, 2),
        )

        assertEquals(
            0,
            findAdjacentAlbumStartIndex(queue, 4, AlbumNavigationDirection.PREVIOUS),
        )
    }

    @Test
    fun albumNavigationReturnsNullWhenThereIsNoAdjacentAlbum() {
        val queue = listOf(
            song("a1", "Album A", "album-a", 1, 1),
            song("a2", "Album A", "album-a", 1, 2),
        )

        assertEquals(null, findAdjacentAlbumStartIndex(queue, 0, AlbumNavigationDirection.PREVIOUS))
        assertEquals(null, findAdjacentAlbumStartIndex(queue, 1, AlbumNavigationDirection.NEXT))
        assertEquals(null, findAdjacentAlbumStartIndex(queue, 5, AlbumNavigationDirection.NEXT))
    }

    @Test
    fun leastRecentlyPlayedShufflePrioritizesNeverPlayedThenOldestAlbums() {
        val songs = listOf(
            song("recent-2", "Recent", "recent", 1, 2),
            song("never-1", "Never", "never", 1, 1),
            song("old-1", "Old", "old", 1, 1),
            song("recent-1", "Recent", "recent", 1, 1),
            song("never-2", "Never", "never", 1, 2),
        )

        val queue = buildLeastRecentlyPlayedAlbumShuffleQueue(
            songs = songs,
            lastPlayedAtByAlbumId = mapOf(
                "old" to 100L,
                "recent" to 300L,
            ),
            random = Random(42),
        )

        val albumOrder = queue.map { it.albumId }.distinct()
        assertEquals(listOf("never", "old", "recent"), albumOrder)
        assertEquals(listOf("never-1", "never-2"), queue.filter { it.albumId == "never" }.map { it.id })
        assertEquals(listOf("old-1"), queue.filter { it.albumId == "old" }.map { it.id })
        assertEquals(listOf("recent-1", "recent-2"), queue.filter { it.albumId == "recent" }.map { it.id })
        assertEquals(songs.size, queue.size)
    }

    private fun song(
        id: String,
        album: String?,
        albumId: String?,
        disc: Int?,
        track: Int?,
    ) = SongUiModel(
        id = id,
        title = id,
        artist = "Test Artist",
        album = album,
        albumId = albumId,
        discNumber = disc,
        trackNumber = track,
    )
}
