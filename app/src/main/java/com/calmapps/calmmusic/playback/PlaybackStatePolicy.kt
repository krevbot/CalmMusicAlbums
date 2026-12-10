package com.calmapps.calmmusic.playback

import androidx.media3.common.Player

/**
 * Small, pure decisions used by local playback controls.
 *
 * MediaController can retain playWhenReady across IDLE/ENDED states. Those states
 * are not active playback and need an explicit prepare/seek recovery before play.
 */
internal object PlaybackStatePolicy {
    fun needsLocalQueueInitialization(
        queueInitialized: Boolean,
        hasCurrentMediaItem: Boolean,
    ): Boolean = !queueInitialized || !hasCurrentMediaItem

    fun isPlayCommandActive(
        playWhenReady: Boolean,
        playbackState: Int,
    ): Boolean = playWhenReady &&
            playbackState != Player.STATE_ENDED &&
            playbackState != Player.STATE_IDLE
}
