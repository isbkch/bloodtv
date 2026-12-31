package com.bloodtv.tv

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectTest {
    @Test
    fun waitsLongerWhileConnectionsKeepEndingAtOnce() {
        val retry = LiveRetry()
        val waits = List(9) { retry.after(played = true, lastedMs = 500) }
        assertEquals(listOf(600L, 1200L, 2400L, 2400L, 2400L, 2400L, 10_000L, 10_000L, 10_000L), waits)
        // Ten seconds of picture and the next drop is a fresh one.
        assertEquals(600L, retry.after(played = true, lastedMs = 10_000))
        assertEquals(600L, retry.after(played = true, lastedMs = 3_600_000))
        assertEquals(600L, retry.after(played = true, lastedMs = 9_999))
        assertEquals(1200L, retry.after(played = true, lastedMs = 9_999))
    }

    @Test
    fun givesUpAfterThreeConnectionsInARowThatNeverPlayed() {
        val retry = LiveRetry()
        assertEquals(600L, retry.after(played = false, lastedMs = 20_000))
        assertEquals(1200L, retry.after(played = false, lastedMs = 20_000))
        assertNull(retry.after(played = false, lastedMs = 20_000))

        val between = LiveRetry()
        between.after(played = false, lastedMs = 100)
        between.after(played = false, lastedMs = 100)
        assertEquals(2400L, between.after(played = true, lastedMs = 100))
        assertEquals(2400L, between.after(played = false, lastedMs = 100))
        assertEquals(2400L, between.after(played = false, lastedMs = 100))
        assertNull(between.after(played = false, lastedMs = 100))
    }

    @Test
    fun onlyNetworkErrorsAreRetriedBeforeAChannelHasPlayed() {
        for (code in listOf(
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW,
            PlaybackException.ERROR_CODE_TIMEOUT,
        )) {
            assertTrue("$code", canReconnect(code, played = false))
        }
        for (code in listOf(
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_UNSPECIFIED,
        )) {
            assertFalse("$code", canReconnect(code, played = false))
            // It did play, so the stream was damaged on the way.
            assertTrue("$code", canReconnect(code, played = true))
        }
    }
}
