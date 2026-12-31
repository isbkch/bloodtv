package com.bloodtv.tv

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch

/** Opens playlists that belong to another app, [TestFiles], the way a file manager hands them over. */
class LocalPlaylistTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val copies = File(app.filesDir, "playlists")
    private val prefs = app.getSharedPreferences("bloodtv_prefs", Context.MODE_PRIVATE)
    private val server = StreamServer()
    private var activity: ActivityScenario<MainActivity>? = null

    @Before
    fun startEmpty() {
        prefs.edit().clear().commit()
        copies.deleteRecursively()
    }

    @After
    fun tearDown() {
        activity?.close()
        server.close()
    }

    private fun playlist(vararg names: String) =
        names.joinToString("\n", "#EXTM3U\n") { "#EXTINF:-1,$it\nhttp://127.0.0.1:9/$it.ts" }

    private fun fileOf(name: String, text: String): Uri {
        val uri = Uri.parse("content://com.bloodtv.tv.test.files/$name")
        app.contentResolver.insert(uri, ContentValues().apply { put("text", text) })
        return uri
    }

    private fun view(uri: Uri) = Intent(Intent.ACTION_VIEW, uri).setPackage(app.packageName)

    private fun open(uri: Uri) {
        activity?.close()
        activity = ActivityScenario.launch(view(uri))
    }

    /** Playlists from the web that were added earlier, the first of them active. */
    private fun saved(vararg names: String) {
        val all = JSONArray()
        for (name in names) all.put(JSONObject().put("name", name).put("location", server.url("/$name.m3u")))
        prefs.edit().putString("sources_json", all.toString()).putInt("active_source", 0).commit()
    }

    private fun <T> vm(work: (BloodTvViewModel) -> T): T {
        var got: T? = null
        activity!!.onActivity { got = work(ViewModelProvider(it)[BloodTvViewModel::class.java]) }
        return got!!
    }

    private fun state() = vm { it.state.value }

    private fun status() = state().status.say(app)

    private fun waitFor(what: String, done: (BloodTvUiState) -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done(state())) {
            assertTrue("Timed out: $what. ${status()}", System.currentTimeMillis() < end)
            Thread.sleep(20)
        }
    }

    private fun BloodTvUiState.shows(vararg names: String) = !loading && channels.map { it.name } == names.toList()

    @Test
    fun aFileManagerFindsBloodTvForPlaylists() {
        val found = { uri: String, type: String ->
            val ask = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), type).setPackage(app.packageName)
            app.packageManager.resolveActivity(ask, 0) != null
        }
        assertTrue(found("content://files/42", "audio/x-mpegurl"))
        assertTrue(found("content://files/42", "application/vnd.apple.mpegurl"))
        assertTrue(found("content://files/usb/TV.m3u", "application/octet-stream"))
        assertTrue(found("content://files/usb/TV.m3u8", "text/plain"))
        assertTrue(found("content://files/42", "application/x-mpegURL"))
        assertTrue(found("content://files/usb/My.TV.m3u", "application/octet-stream"))
        assertTrue(found("content://files/com.some.app/files/TV.1.2.3.m3u8", "application/octet-stream"))
        assertTrue(found("content://files/usb/TV.M3U", "application/octet-stream"))
        assertTrue(!found("content://files/usb/TV.m3u.zip", "application/octet-stream"))
        assertTrue(!found("content://files/usb/film.mp4", "video/mp4"))
        assertTrue(!found("content://files/usb/notes.txt", "text/plain"))
    }

    @Test
    fun aPlaylistStaysAfterTheDriveIsGone() {
        val uri = fileOf("My TV.m3u", playlist("One", "Two"))
        open(uri)
        waitFor("the channels") { it.shows("One", "Two") }
        val src = state().sources.single()
        assertEquals("My TV", src.name)
        assertTrue(src.isFile)

        app.contentResolver.delete(uri, null, null)
        activity!!.close()
        activity = ActivityScenario.launch(MainActivity::class.java)
        waitFor("the channels after a restart") { it.shows("One", "Two") }
    }

    @Test
    fun openingTheSameFileAgainUpdatesIt() {
        open(fileOf("a.m3u", playlist("Old")))
        waitFor("the channels") { it.shows("Old") }
        // The app is already open now.
        val uri = fileOf("a.m3u", playlist("New", "Newer"))
        app.startActivity(view(uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        waitFor("the new channels") { it.shows("New", "Newer") }
        assertEquals(1, state().sources.size)

        vm { it.importPlaylistFile(fileOf("b.m3u", playlist("Other")), " Named ") }
        waitFor("the other file") { it.shows("Other") }
        assertEquals(listOf("a", "Named"), state().sources.map { it.name })
        assertEquals(2, copies.list()!!.size)

        vm { it.importPlaylistFile(fileOf("b.m3u", playlist("Another"))) }
        waitFor("the other file again") { it.shows("Another") }
        assertEquals(listOf("a", "Named"), state().sources.map { it.name })
        vm { it.importPlaylistFile(fileOf("b.m3u", playlist("Last")), "Renamed") }
        waitFor("the other file with a new name") { it.shows("Last") }
        assertEquals(listOf("a", "Renamed"), state().sources.map { it.name })
    }

    @Test
    fun aFileWithoutChannelsIsNotAdded() {
        open(fileOf("page.m3u", "<html><a href=\"http://h/1.ts\">Expired</a></html>"))
        waitFor("the reason") { !it.loading && status().contains(app.words(R.string.error_no_channels)) }
        assertTrue(state().sources.isEmpty())
        assertTrue(copies.list().isNullOrEmpty())

        val gone = Uri.parse("content://com.bloodtv.tv.test.files/unplugged.m3u")
        vm { it.importPlaylistFile(gone, epgUrl = server.url("/guide.xml")) }
        waitFor("the reason") { !it.loading && status().contains(app.words(R.string.error_file)) }
        assertTrue(state().sources.isEmpty())
        assertEquals("", state().epgUrl)
    }

    @Test
    fun theReasonOutlastsAPlaylistThatIsStillLoading() {
        val web = CountDownLatch(1)
        val guide = CountDownLatch(1)
        server.pages["/Web.m3u"] = { web.await(); playlist("One") }
        server.pages["/guide.xml"] = { guide.await(); "<tv></tv>" }
        saved("Web")
        prefs.edit().putString("epg_url", server.url("/guide.xml")).commit()
        val reason = app.words(R.string.error_no_channels)

        open(fileOf("bad.m3u", "nothing"))
        waitFor("the reason") { status().contains(reason) }
        assertTrue(state().loading)
        web.countDown()
        waitFor("the guide to load") { it.shows("One") && status() == app.words(R.string.fetching_epg) }
        guide.countDown()
        waitFor("the reason after the guide") { status().contains(reason) }
    }

    @Test
    fun theReasonStaysAwayOnceAnotherPlaylistIsChosen() {
        val web = CountDownLatch(1)
        server.pages["/Web.m3u"] = { web.await(); playlist("One") }
        server.pages["/Other.m3u"] = { playlist("Two") }
        saved("Web", "Other")

        open(fileOf("bad.m3u", "nothing"))
        waitFor("the reason") { status().contains(app.words(R.string.error_no_channels)) }
        vm { it.loadSource(1) }
        waitFor("the other playlist") { it.shows("Two") }
        val shown = status()
        // The load that was cancelled ends only now.
        web.countDown()
        Thread.sleep(500)
        assertEquals(shown, status())
    }

    @Test
    fun theAddDialogTakesAFileFromThePicker() {
        fileOf("picked.m3u", playlist("Picked"))
        val guide = server.url("/guide.xml")
        activity = ActivityScenario.launch(MainActivity::class.java)
        compose.onNodeWithText(app.words(R.string.add_source)).performClick()
        compose.onNodeWithText(app.words(R.string.playlist_name)).performTextInput("From USB")
        compose.onNodeWithText(app.words(R.string.epg_url)).performTextInput(" $guide ")
        compose.onNodeWithText(app.words(R.string.choose_file)).performClick()
        waitFor("the channels") { it.shows("Picked") }
        assertEquals("From USB", state().sources.single().name)
        assertTrue(!state().showAddDialog)
        assertEquals(guide, state().epgUrl)
        assertEquals(guide, prefs.getString("epg_url", ""))
        waitFor("the guide") { server.asked("/guide.xml") == 1 }
    }

    @Test
    fun aHugeFileIsRefusedWhileItIsRead() {
        val text = playlist("One")
        val uri = fileOf("big.m3u", text)
        assertArrayEquals(text.toByteArray(), LocalPlaylists(app, maxBytes = text.length).read(uri))
        val refused = assertThrows(UiException::class.java) { LocalPlaylists(app, maxBytes = text.length - 1).read(uri) }
        assertEquals(UiText.of(R.string.error_file_size), refused.text)
    }

    @Test
    fun aReplacedImportLeavesNoCopy() {
        activity = ActivityScenario.launch(MainActivity::class.java)
        vm { it.importPlaylistFile(fileOf("slow.m3u", playlist("First")), "First") }
        Thread.sleep(300)
        vm { it.importPlaylistFile(fileOf("b.m3u", playlist("Second"))) }
        waitFor("the second file") { it.shows("Second") }
        // The first one's read ends only now.
        Thread.sleep(1500)
        assertEquals(1, copies.list()!!.size)
        assertEquals(listOf("b"), state().sources.map { it.name })
    }

    @Test
    fun aRestartClearsOnlyCopiesWithoutAPlaylist() {
        open(fileOf("a.m3u", playlist("One")))
        waitFor("the channels") { it.shows("One") }
        val used = copies.listFiles()!!.single()
        activity!!.close()
        File(copies, "left.m3u").writeText("x")
        // As a write that was cut short leaves it on older systems.
        assertTrue(used.renameTo(File(copies, used.name + ".bak")))

        activity = ActivityScenario.launch(MainActivity::class.java)
        waitFor("the channels after a restart") { it.shows("One") }
        assertEquals(listOf(used.name), copies.list()!!.toList())
    }

    @Test
    fun removingItDeletesTheCopyAndBackupsLeaveItOut() {
        open(fileOf("a.m3u", playlist("One")))
        waitFor("the channels") { it.shows("One") }
        val backup = JSONObject(File(vm { it.exportBackupToFile() }).readText())
        assertEquals(0, backup.getJSONArray("playlists").length())
        assertEquals(1, copies.list()!!.size)
        vm { it.removeSource(0) }
        assertEquals(0, copies.list()!!.size)
        assertTrue(state().sources.isEmpty())
    }
}
