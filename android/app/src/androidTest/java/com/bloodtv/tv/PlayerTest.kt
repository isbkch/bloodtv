package com.bloodtv.tv

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.activity.ComponentActivity
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Plays real streams from [StreamServer] and counts what the provider is asked for. */
class PlayerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val server = StreamServer()
    private val scope = CoroutineScope(Dispatchers.Main)
    private var player: ExoPlayer? = null
    private lateinit var connection: LiveConnection

    @After
    fun tearDown() {
        onMain { if (player != null) connection.close() }
        scope.cancel()
        server.close()
    }

    private fun <T> onMain(work: () -> T): T {
        var got: Result<T>? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync { got = runCatching(work) }
        return got!!.getOrThrow()
    }

    private fun waitUntil(what: String, ms: Long = 15_000, done: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!done()) {
            assertTrue("Timed out: $what", System.currentTimeMillis() < end)
            Thread.sleep(20)
        }
    }

    private fun play(path: String, isVod: Boolean = false) = onMain {
        val channel = Channel(name = path, url = server.url(path), isVod = isVod)
        val made = channelPlayer(InstrumentationRegistry.getInstrumentation().targetContext, channel)
        player = made
        connection = LiveConnection(made, live = !isVod, scope).also { it.open() }
    }

    @Test
    fun aDroppedLiveChannelComesBackByItself() {
        play("/drop.ts")
        waitUntil("three connections") { server.asked("/drop.ts") >= 3 }
        assertNull(onMain { connection.failure })
        waitUntil("picture after a drop") { onMain { player!!.playbackState == Player.STATE_READY && !connection.reconnecting } }
    }

    @Test
    fun aBusyProviderIsAskedThreeTimes() {
        play("/busy.ts")
        waitUntil("the error") { onMain { connection.failure != null } }
        Thread.sleep(3_000)
        assertEquals(3, server.asked("/busy.ts"))
        assertTrue(!onMain { connection.reconnecting })
    }

    @Test
    fun aPageThatIsNoStreamFailsAtOnce() {
        play("/page")
        waitUntil("the error") { onMain { connection.failure != null } }
        Thread.sleep(1_500)
        assertEquals(1, server.asked("/page"))
    }

    @Test
    fun anAccountThatExpiresWhileWatchingIsNotAskedForever() {
        play("/drop.ts")
        waitUntil("picture") { onMain { player!!.playbackState == Player.STATE_READY } }
        server.expired = "/drop.ts"
        val before = server.asked("/drop.ts")
        waitUntil("the error", 20_000) { onMain { connection.failure != null } }
        assertEquals(before + 3, server.asked("/drop.ts"))
    }

    @Test
    fun aRecordingEndsOnceEvenInAListOfLiveChannels() {
        for (isVod in listOf(true, false)) {
            val path = "/film-$isVod.ts"
            play(path, isVod)
            waitUntil("the end") { onMain { player!!.playbackState == Player.STATE_ENDED } }
            val asked = server.asked(path)
            Thread.sleep(1_500)
            assertEquals(asked, server.asked(path))
            assertEquals(Player.STATE_ENDED, onMain { player!!.playbackState })
            onMain { connection.close() }
            player = null
        }
    }

    @Test
    fun closingCancelsAWaitingReconnect() {
        play("/drop.ts")
        waitUntil("a drop") { onMain { connection.reconnecting } }
        val asked = server.asked("/drop.ts")
        onMain { connection.close() }
        player = null
        Thread.sleep(1_500)
        assertEquals(asked, server.asked("/drop.ts"))
    }

    @Test
    fun changingChannelLeavesOneConnectionAndNoOldError() {
        var channel by mutableStateOf(Channel(name = "Gone", url = server.url("/page")))
        compose.setContent {
            BloodTvTheme {
                PlayerScreen(
                    channel = channel,
                    epgEntry = null,
                    isFavorite = false,
                    onBack = {},
                    onToggleFavorite = {},
                    onZapPrev = {},
                    onZapNext = {},
                )
            }
        }
        val failed = compose.activity.words(R.string.stream_error)
        fun shown(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        compose.waitUntil(15_000) { shown(failed) }

        channel = Channel(name = "One", url = server.url("/live-1.ts"))
        compose.waitUntil(10_000) { server.streaming() == listOf("/live-1.ts") }
        assertTrue(!shown(failed))

        channel = Channel(name = "Two", url = server.url("/live-2.ts"))
        compose.waitUntil(10_000) { server.streaming() == listOf("/live-2.ts") }
        Thread.sleep(1_500)
        assertEquals(listOf("/live-2.ts"), server.streaming())
        assertEquals(1, server.asked("/live-1.ts"))
    }
}
