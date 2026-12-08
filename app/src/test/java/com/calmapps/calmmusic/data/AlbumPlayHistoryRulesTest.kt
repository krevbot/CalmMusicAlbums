package com.calmapps.calmmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlbumPlayHistoryRulesTest {

    @Test
    fun tracksOfThirtySecondsOrLessDoNotCountAsMeaningfulAlbumPlay() {
        assertNull(albumPlayHistoryThresholdMs(30_000L))
        assertNull(albumPlayHistoryThresholdMs(10_000L))
    }

    @Test
    fun shorterTracksUseHalfTheirDuration() {
        assertEquals(15_500L, albumPlayHistoryThresholdMs(31_000L))
        assertEquals(120_000L, albumPlayHistoryThresholdMs(240_000L))
    }

    @Test
    fun longerTracksUseFourMinuteThreshold() {
        assertEquals(240_000L, albumPlayHistoryThresholdMs(600_000L))
    }

    @Test
    fun tracksWithoutDurationMetadataUseConservativeFourMinuteThreshold() {
        assertEquals(240_000L, albumPlayHistoryThresholdMs(null))
    }
}
