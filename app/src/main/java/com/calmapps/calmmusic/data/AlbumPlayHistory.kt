package com.calmapps.calmmusic.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/**
 * Album listening history is stored separately from the scanned albums table.
 * Local library rescans can rebuild albums without deleting this history.
 */
@Entity(tableName = "album_play_history")
data class AlbumPlayHistoryEntity(
    @PrimaryKey val albumId: String,
    val lastPlayedAtMillis: Long,
)

@Dao
interface AlbumPlayHistoryDao {
    @Query("SELECT * FROM album_play_history")
    suspend fun getAll(): List<AlbumPlayHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(history: AlbumPlayHistoryEntity)
}

/**
 * Count a track toward album listening history using the same meaningful-play
 * threshold as Last.fm: tracks over 30 seconds need half their duration or
 * four minutes of actual playback, whichever comes first. When a streaming
 * source does not provide duration metadata, use the conservative four-minute
 * threshold rather than counting an unverified short preview.
 */
fun albumPlayHistoryThresholdMs(durationMs: Long?): Long? {
    if (durationMs == null) return 4 * 60 * 1000L
    if (durationMs <= 30_000L) return null
    return minOf(durationMs / 2L, 4 * 60 * 1000L)
}
