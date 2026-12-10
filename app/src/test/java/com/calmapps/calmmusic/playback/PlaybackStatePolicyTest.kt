package com.calmapps.calmmusic.playback

import androidx.media3.common.Player
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStatePolicyTest {

    @Test
    fun queueNeedsInitializationWhenNotInitialized() {
        assertTrue(
            PlaybackStatePolicy.needsLocalQueueInitialization(
                queueInitialized = false,
                hasCurrentMediaItem = true,
            )
        )
    }

    @Test
    fun queueNeedsInitializationWhenControllerHasNoMediaItem() {
        assertTrue(
            PlaybackStatePolicy.needsLocalQueueInitialization(
                queueInitialized = true,
                hasCurrentMediaItem = false,
            )
        )
    }

    @Test
    fun initializedQueueWithCurrentMediaItemDoesNotNeedInitialization() {
        assertFalse(
            PlaybackStatePolicy.needsLocalQueueInitialization(
                queueInitialized = true,
                hasCurrentMediaItem = true,
            )
        )
    }

    @Test
    fun playWhenReadyInReadyOrBufferingStateIsActivePlaybackIntent() {
        assertTrue(
            PlaybackStatePolicy.isPlayCommandActive(
                playWhenReady = true,
                playbackState = Player.STATE_READY,
            )
        )
        assertTrue(
            PlaybackStatePolicy.isPlayCommandActive(
                playWhenReady = true,
                playbackState = Player.STATE_BUFFERING,
            )
        )
    }

    @Test
    fun pausedEndedAndIdleStatesAreNotActivePlaybackIntent() {
        assertFalse(
            PlaybackStatePolicy.isPlayCommandActive(
                playWhenReady = false,
                playbackState = Player.STATE_READY,
            )
        )
        assertFalse(
            PlaybackStatePolicy.isPlayCommandActive(
                playWhenReady = true,
                playbackState = Player.STATE_ENDED,
            )
        )
        assertFalse(
            PlaybackStatePolicy.isPlayCommandActive(
                playWhenReady = true,
                playbackState = Player.STATE_IDLE,
            )
        )
    }
}
