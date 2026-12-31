package com.bloodtv.tv

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The mini-guide, driven with a remote's keys. */
class MiniGuideTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val server = StreamServer()
    private val channels = List(40) { Channel(name = "Channel ${it + 1}", url = server.url("/live-${it + 1}.ts")) }
    private var playing by mutableStateOf(channels[11])
    private var leftPlayer by mutableStateOf(false)

    @After
    fun tearDown() = server.close()

    private fun show(direction: LayoutDirection = LayoutDirection.Ltr) {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                BloodTvTheme {
                    BackHandler { leftPlayer = true }
                    PlayerScreen(
                        channel = playing,
                        epgEntry = null,
                        isFavorite = false,
                        onBack = { leftPlayer = true },
                        onToggleFavorite = {},
                        onZapPrev = {},
                        onZapNext = { playing = channels[channels.indexOf(playing) + 1] },
                        channels = channels,
                        nowTitle = { if (it.name == "Channel 12") "Final" else null },
                        onPick = { playing = it },
                    )
                }
            }
        }
    }

    private fun press(vararg keys: Int) {
        for (key in keys) {
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(key)
            compose.waitForIdle()
        }
    }

    private fun guideIsOpen() = compose.onAllNodesWithTag("mini-guide").fetchSemanticsNodes().isNotEmpty()

    private fun focusedText(): String = compose.onAllNodes(isFocused()).fetchSemanticsNodes()
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString(" | ") { it.text }

    private fun waitForControlsToHide() = compose.waitUntil(15_000) {
        compose.onAllNodesWithText(compose.activity.words(R.string.next_channel)).fetchSemanticsNodes().isEmpty()
    }

    private fun openGuide(key: Int = KeyEvent.KEYCODE_DPAD_RIGHT) {
        waitForControlsToHide()
        press(key)
        assertTrue(guideIsOpen())
    }

    @Test
    fun theArrowTowardItOpensItOnTheChannelBeingWatched() {
        show()
        openGuide()
        assertEquals("12 | Channel 12 | Now: Final", focusedText())
    }

    @Test
    fun theGuideKeyOpensAndClosesItWhereTheSystemPassesItOn() {
        show()
        fun guideKey() {
            compose.runOnUiThread {
                for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                    compose.activity.dispatchKeyEvent(KeyEvent(action, KeyEvent.KEYCODE_GUIDE))
                }
            }
            compose.waitForIdle()
        }
        guideKey()
        assertEquals("12 | Channel 12 | Now: Final", focusedText())
        guideKey()
        assertTrue(!guideIsOpen())
    }

    @Test
    fun okPlaysTheChannelAndClosesIt() {
        show()
        openGuide()
        press(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals("14 | Channel 14", focusedText())
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals("Channel 14", playing.name)
        assertTrue(!guideIsOpen())
        compose.waitUntil(10_000) { server.streaming() == listOf("/live-14.ts") }
        // And again, from where it is now.
        openGuide()
        assertEquals("14 | Channel 14", focusedText())
    }

    @Test
    fun theChannelKeyWorksOnceTheControlsAreHidden() {
        show()
        waitForControlsToHide()
        press(KeyEvent.KEYCODE_CHANNEL_UP)
        assertEquals("Channel 13", playing.name)
    }

    @Test
    fun okShowsTheControlsAndLeavesThemUp() {
        show()
        waitForControlsToHide()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        // Still "Pause": the same press didn't also pause it.
        assertEquals(compose.activity.words(R.string.pause), focusedText())
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertEquals(compose.activity.words(R.string.play), focusedText())
    }

    @Test
    fun aFailedChannelPutsFocusOnRetry() {
        playing = Channel(name = "Gone", url = server.url("/page"))
        show()
        val retry = compose.activity.words(R.string.retry_stream)
        compose.waitUntil(10_000) { focusedText() == retry }
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        compose.waitUntil(10_000) { server.asked("/page") == 2 && focusedText() == retry }
    }

    @Test
    fun backClosesOnlyThePanel() {
        show()
        openGuide()
        press(KeyEvent.KEYCODE_BACK)
        assertTrue(!guideIsOpen())
        assertTrue(!leftPlayer)
        press(KeyEvent.KEYCODE_BACK)
        assertTrue(leftPlayer)
    }

    @Test
    fun theRemoteCannotLeaveThePanel() {
        show()
        openGuide()
        press(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
        assertEquals("12 | Channel 12 | Now: Final", focusedText())
        press(*IntArray(15) { KeyEvent.KEYCODE_DPAD_UP })
        assertEquals("1 | Channel 1", focusedText())
        press(*IntArray(45) { KeyEvent.KEYCODE_DPAD_DOWN })
        assertEquals("40 | Channel 40", focusedText())
        assertTrue(guideIsOpen())
    }

    @Test
    fun theChannelsButtonOpensItWithoutAGuideKey() {
        show()
        waitForControlsToHide()
        val say = compose.activity::words
        // The first press only brings the controls up.
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        assertEquals(say(R.string.pause, emptyArray()), focusedText())
        press(*IntArray(3) { KeyEvent.KEYCODE_DPAD_RIGHT })
        assertEquals(say(R.string.channels, emptyArray()), focusedText())
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        assertTrue(guideIsOpen())
        assertEquals("12 | Channel 12 | Now: Final", focusedText())
    }

    @Test
    fun anEpisodeThatIsNotInTheListOpensItAtTheTop() {
        playing = Channel(name = "Episode", url = server.url("/live-episode.ts"), isVod = true)
        show()
        openGuide()
        assertEquals("1 | Channel 1", focusedText())
    }

    @Test
    fun itSitsOnTheRightInEnglish() {
        show()
        openGuide()
        val box = compose.onNodeWithTag("mini-guide").fetchSemanticsNode().boundsInRoot
        assertTrue(box.left > compose.activity.window.decorView.width / 2)
    }

    @Test
    fun itSitsOnTheLeftInArabic() {
        show(LayoutDirection.Rtl)
        openGuide(KeyEvent.KEYCODE_DPAD_LEFT)
        val box = compose.onNodeWithTag("mini-guide").fetchSemanticsNode().boundsInRoot
        assertTrue(box.right < compose.activity.window.decorView.width / 2)
    }
}
