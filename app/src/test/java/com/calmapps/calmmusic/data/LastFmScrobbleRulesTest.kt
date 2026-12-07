package com.calmapps.calmmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LastFmScrobbleRulesTest {

    @Test
    fun tracksThirtySecondsOrShorterAreNotScrobbled() {
        assertNull(lastFmScrobbleThresholdMs(0L))
        assertNull(lastFmScrobbleThresholdMs(30_000L))
    }

    @Test
    fun shortTracksUseHalfTheirDurationAsThreshold() {
        assertEquals(15_000L, lastFmScrobbleThresholdMs(30_001L))
        assertEquals(30_000L, lastFmScrobbleThresholdMs(60_000L))
        assertEquals(150_000L, lastFmScrobbleThresholdMs(5 * 60 * 1000L))
    }

    @Test
    fun longTracksUseFourMinuteThreshold() {
        assertEquals(4 * 60 * 1000L, lastFmScrobbleThresholdMs(8 * 60 * 1000L))
        assertEquals(4 * 60 * 1000L, lastFmScrobbleThresholdMs(20 * 60 * 1000L))
    }
}
