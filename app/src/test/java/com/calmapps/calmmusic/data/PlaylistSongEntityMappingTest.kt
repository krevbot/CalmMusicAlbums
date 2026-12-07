package com.calmapps.calmmusic.data

import com.calmapps.calmmusic.ui.SongUiModel
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistSongEntityMappingTest {

    @Test
    fun preservesAlbumAndTrackMetadataWhenCreatingPlaylistSongRow() {
        val song = SongUiModel(
            id = "youtube-track-123",
            title = "A Track",
            artist = "An Artist",
            discNumber = 2,
            trackNumber = 7,
            sourceType = "YOUTUBE",
            audioUri = "youtube-track-123",
            album = "An Album",
            albumId = "LOCAL_FILE:an-album",
            genre = "Ambient",
        )

        val entity = song.toPlaylistSongEntity()

        assertEquals("An Album", entity.album)
        assertEquals("LOCAL_FILE:an-album", entity.albumId)
        assertEquals(2, entity.discNumber)
        assertEquals(7, entity.trackNumber)
        assertEquals("Ambient", entity.genre)
    }

    @Test
    fun usesSongIdWhenPlaylistTrackHasNoSeparateAudioUri() {
        val song = SongUiModel(
            id = "track-456",
            title = "A Track",
            artist = "An Artist",
        )

        assertEquals(song.id, song.toPlaylistSongEntity().audioUri)
    }
}
