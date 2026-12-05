package com.calmapps.calmmusic.ui

import kotlin.random.Random

/**
 * Builds a queue by shuffling album groups while retaining each album's
 * original disc and track sequence. Songs without album metadata are kept
 * in the queue as individual one-track groups.
 */
fun buildAlbumShuffleQueue(
    songs: List<SongUiModel>,
    random: Random = Random.Default,
): List<SongUiModel> {
    if (songs.isEmpty()) return emptyList()

    val albumGroups = songs.groupBy { song ->
        song.albumId?.takeIf { it.isNotBlank() }
            ?: song.album?.takeIf { it.isNotBlank() }?.let { albumName ->
                "fallback:${song.artist.trim().lowercase()}:${albumName.trim().lowercase()}"
            }
            ?: "single:${song.id}"
    }

    return albumGroups.values
        .map { albumSongs ->
            albumSongs.sortedWith(
                compareBy<SongUiModel> { it.discNumber ?: 1 }
                    .thenBy { it.trackNumber ?: Int.MAX_VALUE }
                    .thenBy { it.title.lowercase() },
            )
        }
        .shuffled(random)
        .flatten()
}
