package com.calmapps.calmmusic.ui

import kotlin.random.Random

/**
 * Splits a genre tag into individual labels while leaving compound names
 * such as "Rock & Roll" intact.
 */
fun splitGenreLabels(rawGenre: String?): List<String> =
    rawGenre.orEmpty()
        .split(';', '|', '\n', '\r')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinctBy { it.lowercase() }

/**
 * Identifies tracks that belong to the same album. The album ID is preferred;
 * album and artist text are used only when a source did not provide an ID.
 */
private fun albumGroupKey(song: SongUiModel): String =
    song.albumId?.takeIf { it.isNotBlank() }
        ?: song.album?.takeIf { it.isNotBlank() }?.let { albumName ->
            "fallback:${song.artist.trim().lowercase()}:${albumName.trim().lowercase()}"
        }
        ?: "single:${song.id}"

/**
 * Returns every track from each album that has at least one track tagged with
 * the requested genre. This avoids cutting an album short just because only
 * some of its files carry a genre tag.
 */
fun songsForGenre(
    songs: List<SongUiModel>,
    genre: String,
): List<SongUiModel> {
    val targetGenre = genre.trim().lowercase()
    if (targetGenre.isEmpty()) return emptyList()

    val matchingAlbumKeys = songs
        .filter { song -> splitGenreLabels(song.genre).any { it.lowercase() == targetGenre } }
        .map(::albumGroupKey)
        .toSet()

    return songs.filter { albumGroupKey(it) in matchingAlbumKeys }
}

/** Count actual albums represented in a genre, excluding untagged album names. */
fun albumCountForGenre(
    songs: List<SongUiModel>,
    genre: String,
): Int = songsForGenre(songs, genre)
    .filter { !it.album.isNullOrBlank() }
    .map(::albumGroupKey)
    .distinct()
    .size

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

    return songs
        .groupBy(::albumGroupKey)
        .values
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
