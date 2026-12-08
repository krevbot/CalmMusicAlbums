package com.calmapps.calmmusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LastFmTrackLoveParsingTest {

    @Test
    fun parsesLastFmLovedValues() {
        assertTrue(isLastFmTrackLovedValue("1"))
        assertTrue(isLastFmTrackLovedValue("true"))
        assertTrue(isLastFmTrackLovedValue("TRUE"))
        assertFalse(isLastFmTrackLovedValue("0"))
        assertFalse(isLastFmTrackLovedValue("false"))
        assertFalse(isLastFmTrackLovedValue(null))
    }

    @Test
    fun trackKeyIsCaseInsensitiveAndTrimsWhitespace() {
        assertEquals(
            lastFmTrackKey(" Artist ", " Song "),
            lastFmTrackKey("artist", "song"),
        )
    }
}
