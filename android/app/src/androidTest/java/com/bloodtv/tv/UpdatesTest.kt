package com.bloodtv.tv

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch

/** Updates from a stand-in for GitHub, whose release is the APK that is running. */
class UpdatesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val prefs = app.getSharedPreferences("bloodtv_prefs", Context.MODE_PRIVATE)
    private val folder = File(app.cacheDir, "updates")
    private val server = StreamServer()
    private val apk = File(app.applicationInfo.sourceDir).readBytes()
    private val version = app.packageManager.getPackageInfo(app.packageName, 0).versionName!!
    private val sum = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private val release = Release(version, "https://github.com/isbkch/bloodtv", server.url("/get/tv.apk"), sum)

    @Before
    fun startEmpty() {
        // As with a remote. Touch, which an emulator may start in, moves no focus.
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        prefs.edit().clear().commit()
        folder.deleteRecursively()
        server.files["/get/tv.apk"] = apk to apk.size
    }

    @After
    fun tearDown() = server.close()

    private fun updates(
        api: String = "/latest",
        installed: String = "0.0.1",
        installedCode: Long = 0,
        supported: Boolean = true,
    ) = Updates(app, server.url(api), server.url("/get/"), supported, installed, installedCode)

    private fun offer(tag: String = "v$version", file: String = "BloodTV-$version-android-tv-arm64.apk") {
        val asset = JSONObject().put("name", file).put("browser_download_url", release.downloadUrl).put("digest", "sha256:$sum")
        val reply = JSONObject().put("tag_name", tag).put("html_url", release.pageUrl).put("assets", JSONArray().put(asset))
        server.pages["/latest"] = { reply.toString() }
    }

    private fun refused(why: Int, from: Updates = updates(), wanted: Release = release) {
        val err = assertThrows(UiException::class.java) { from.download(wanted) }
        assertEquals(UiText.of(why), err.text)
        assertTrue("Something was left behind", folder.listFiles().isNullOrEmpty())
    }

    private fun model(from: Updates): BloodTvViewModel {
        var made: BloodTvViewModel? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            made = BloodTvViewModel(app.applicationContext as android.app.Application, from)
        }
        return made!!
    }

    private fun BloodTvViewModel.waitFor(what: String, done: (BloodTvUiState) -> Boolean) {
        val end = System.currentTimeMillis() + 10_000
        while (!done(state.value)) {
            assertTrue("Timed out: $what. ${state.value.update}", System.currentTimeMillis() < end)
            Thread.sleep(20)
        }
    }

    private fun show(vm: BloodTvViewModel, direction: LayoutDirection = LayoutDirection.Ltr) = compose.setContent {
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            BloodTvTheme { BloodTvApp(onLanguageChanged = {}, vm = vm) }
        }
    }

    @Test
    fun aCheckedDownloadIsKeptAndUsedAgain() {
        val file = updates().download(release)
        assertArrayEquals(apk, file.readBytes())
        assertEquals(file, updates().download(release))
        assertEquals(1, server.asked("/get/tv.apk"))

        file.writeBytes(apk.copyOf(1000))
        assertArrayEquals(apk, updates().download(release).readBytes())
        assertEquals(2, server.asked("/get/tv.apk"))
    }

    @Test
    fun aDownloadThatIsNotTheReleaseIsThrownAway() {
        refused(R.string.download_damaged, wanted = release.copy(sha256 = "00"))
        refused(R.string.wrong_version, wanted = release.copy(version = "99.0.0"))
        refused(R.string.wrong_version, from = updates(installedCode = Long.MAX_VALUE))
        // GitHub gave no checksum, and it isn't an app
        server.files["/get/tv.apk"] = ByteArray(5000) to 5000
        refused(R.string.download_damaged, wanted = release.copy(sha256 = ""))
    }

    @Test
    fun aDownloadThatIsCutShortCanBeTriedAgain() {
        server.files["/get/tv.apk"] = apk.copyOf(apk.size / 2) to apk.size
        refused(R.string.download_unfinished)
        server.files["/get/tv.apk"] = apk to apk.size
        assertArrayEquals(apk, updates().download(release).readBytes())
    }

    @Test
    fun onlyOurOwnReleasesAreDownloaded() {
        refused(R.string.no_apk_yet, wanted = release.copy(downloadUrl = server.url("/else/tv.apk")))
        refused(R.string.no_apk_yet, wanted = release.copy(downloadUrl = ""))
        assertFalse(Updates(app).canDownload(release))
        assertTrue(Updates(app).canDownload(Release("1.0.0", downloadUrl = "https://github.com/isbkch/bloodtv/releases/download/v1.0.0/a.apk")))
    }

    @Test
    fun aBuildWithoutTheReleaseKeyNeverAsks() {
        assertFalse("This test runs in a debug build", Updates(app).supported)
        offer()
        val vm = model(updates(supported = false))
        show(vm)
        compose.onNodeWithText(app.words(R.string.language)).assertExists()
        compose.onNodeWithText(app.words(R.string.check_for_updates)).assertDoesNotExist()
        assertEquals(UpdateStage.Idle, vm.state.value.update)
        assertEquals(0, server.asked("/latest"))
    }

    @Test
    fun aFailureAtLaunchSaysNothing() {
        val vm = model(updates(api = "/busy"))
        vm.waitFor("the check to end") { it.update == UpdateStage.Idle && server.asked("/busy") == 1 }
        show(vm)
        compose.onNodeWithText(app.words(R.string.check_for_updates)).performClick()
        vm.waitFor("the reason") { it.update == UpdateStage.Failed(UiText.of(R.string.github_unreachable)) }
        compose.onNodeWithText(app.words(R.string.github_unreachable)).assertIsDisplayed()
        compose.onNodeWithText(app.words(R.string.check_again)).assertIsFocused()

        offer()
        server.pages["/busy"] = server.pages.getValue("/latest")
        compose.onNodeWithText(app.words(R.string.check_again)).performClick()
        vm.waitFor("the update") { it.update is UpdateStage.Available }
    }

    @Test
    fun theCheckAtLaunchCanBeTurnedOff() {
        offer()
        val vm = model(updates())
        vm.waitFor("the update") { it.update is UpdateStage.Available }
        vm.setUpdateCheckAtLaunch(false)

        val next = model(updates())
        assertFalse(next.state.value.updateCheckAtLaunch)
        assertEquals(UpdateStage.Idle, next.state.value.update)
        assertEquals(1, server.asked("/latest"))
    }

    @Test
    fun aReleaseWithNothingToInstallIsNotOffered() {
        offer()
        val same = model(updates(installed = version))
        same.waitFor("the check") { it.update == UpdateStage.UpToDate }

        offer(file = "BloodTV-$version-android-tv-arm64-dev.apk")
        val vm = model(updates())
        vm.waitFor("the check to end") { it.update == UpdateStage.Idle && server.asked("/latest") == 2 }
        vm.openUpdateDialog(true)
        vm.waitFor("the reason") { it.update == UpdateStage.Failed(UiText.of(R.string.no_apk_yet)) }
    }

    @Test
    fun theInstallerOpensOnlyWhileTheDialogIsOpen() {
        offer()
        val vm = model(updates())
        vm.waitFor("the update") { it.update is UpdateStage.Available }
        vm.openUpdateDialog(true)
        vm.installUpdate()
        vm.waitFor("the installer") { it.installNow != null }
        assertEquals(1, server.asked("/get/tv.apk"))
        assertNotNull(Updates.installer(app, vm.state.value.installNow!!).resolveActivity(app.packageManager))
        vm.installerOpened(true)
        assertNull(vm.state.value.installNow)

        folder.deleteRecursively()
        val hold = CountDownLatch(1)
        server.pages["/get/tv.apk"] = { hold.await(); "late" }
        vm.installUpdate()
        vm.waitFor("the download") { it.update is UpdateStage.Downloading }
        vm.openUpdateDialog(false)
        server.pages.remove("/get/tv.apk")
        hold.countDown()
        // It fails too, and stays on offer without a message.
        vm.waitFor("the download to end") { it.update is UpdateStage.Available }
        assertNull(vm.state.value.installNow)
        vm.installUpdate()
        vm.waitFor("the next download") { it.update is UpdateStage.Available }
        assertNull("The dialog is closed", vm.state.value.installNow)
        assertTrue(folder.list()!!.single().endsWith(".apk"))
    }

    @Test
    fun theMenuNamesTheUpdateAndTheDialogExplainsIt() {
        offer()
        val vm = model(updates())
        vm.waitFor("the update") { it.update is UpdateStage.Available }
        show(vm, LayoutDirection.Rtl)
        compose.onNodeWithText(app.words(R.string.update_to, version)).performClick()
        compose.onNodeWithText(app.words(R.string.update_available, version)).assertIsDisplayed()
        compose.onNodeWithText(app.words(R.string.update_keeps_data, "0.0.1")).assertIsDisplayed()
        compose.onNodeWithText(app.words(R.string.install_update)).assertIsDisplayed().assertIsFocused()
        compose.onNodeWithText(app.words(R.string.not_now)).performClick()
        assertTrue(compose.onAllNodesWithText(app.words(R.string.install_update)).fetchSemanticsNodes().isEmpty())
        assertFalse(vm.state.value.showUpdateDialog)
    }
}
