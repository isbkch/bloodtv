package com.bloodtv.tv

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.security.MessageDigest

private const val RELEASE_API = "https://api.github.com/repos/isbkch/bloodtv/releases/latest"
private const val DOWNLOADS = "https://github.com/isbkch/bloodtv/releases/download/"

/** SHA-256 of the release key's certificate, as in `scripts/build_android`. */
private const val RELEASE_CERT = "3eb4ee9ecf5bafc62a88cdba16b6a7254aab75836ddf735d1e8f93e0e41e6a62"

sealed interface UpdateStage {
    data object Idle : UpdateStage
    data object Checking : UpdateStage
    data object UpToDate : UpdateStage
    data class Available(val release: Release) : UpdateStage
    data class Downloading(val release: Release) : UpdateStage
    data class Failed(val why: UiText) : UpdateStage
}

/**
 * Finds and downloads BloodTV's own releases. Android's installer has the last word: it refuses an APK that isn't
 * signed with the key of the installed one.
 */
class Updates(
    private val context: Context,
    private val api: String = RELEASE_API,
    private val downloads: String = DOWNLOADS,
    /** A build with another key can't be updated, because no release installs over it. */
    val supported: Boolean = hasReleaseKey(context),
    val installed: String = own(context).versionName.orEmpty(),
    private val installedCode: Long = own(context).longVersionCode,
) {
    private val packages = context.packageManager
    private val folder = File(context.cacheDir, "updates")

    fun latest(): ReleaseCheck {
        val reply = try {
            httpGetBytes(api, limit = 4L shl 20)
        } catch (e: HttpStatusException) {
            val limited = e.code == 403 || e.code == 429
            throw UiException(UiText.of(if (limited) R.string.github_limited else R.string.github_unreachable), e)
        } catch (e: IOException) {
            throw UiException(UiText.of(R.string.github_unreachable), e)
        }
        return NativeCore.androidRelease(reply, installed) ?: throw UiException(UiText.of(R.string.github_odd_reply))
    }

    fun canDownload(release: Release): Boolean = release.downloadUrl.startsWith(downloads)

    /** The checked APK. One that is already here is used again: Android can close the app before it gets installed. */
    fun download(release: Release): File {
        if (!canDownload(release)) throw UiException(UiText.of(R.string.no_apk_yet))
        val apk = File(folder, "BloodTV-${release.version}.apk")
        if (apk.isFile && problem(apk, release) == null) return apk
        clear()
        val partial = File(folder, "download")
        try {
            folder.mkdirs()
            partial.outputStream().use { httpGet(release.downloadUrl, it, limit = 128L shl 20) }
            problem(partial, release)?.let { throw UiException(UiText.of(it)) }
            if (!partial.renameTo(apk)) throw IOException("Couldn't rename $partial")
            return apk
        } catch (e: HttpStatusException) {
            throw UiException(UiText.of(R.string.download_unfinished), e)
        } catch (e: IOException) {
            throw UiException(UiText.of(R.string.download_unfinished), e)
        } finally {
            partial.delete()
        }
    }

    fun clear() {
        folder.deleteRecursively()
    }

    private fun problem(apk: File, release: Release): Int? {
        if (release.sha256.isNotEmpty() && sha256(apk) != release.sha256) return R.string.download_damaged
        val found = packages.getPackageArchiveInfo(apk.path, 0) ?: return R.string.download_damaged
        val expected = found.packageName == context.packageName && found.versionName == release.version &&
            found.longVersionCode > installedCode
        return if (expected) null else R.string.wrong_version
    }

    companion object {
        /** Opens Android's installer, which asks before it installs and offers to open the app afterwards. */
        @Suppress("DEPRECATION") // ACTION_VIEW can end up in a file manager
        fun installer(context: Context, apk: File): Intent =
            Intent(Intent.ACTION_INSTALL_PACKAGE)
                .setDataAndType(
                    FileProvider.getUriForFile(context, "${context.packageName}.updates", apk),
                    "application/vnd.android.package-archive",
                )
                // In its own task: Android 9 closes BloodTV's task to replace the app, and the Open button with it.
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

        /** Opens a web page, or null where no app can: many TVs have only a stub that says so. */
        fun page(context: Context, url: String): Intent? {
            val ask = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            return ask.takeIf { opens(context, it) }
        }

        /** What to tell the user about allowing installs from BloodTV, or null once they are allowed. */
        fun allowNote(context: Context): Int? {
            if (context.packageManager.canRequestPackageInstalls()) return null
            val ask = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            // Without that screen, Android's installer closes again and says nothing.
            return if (opens(context, ask)) R.string.update_must_allow else R.string.update_cannot_allow
        }

        private fun opens(context: Context, ask: Intent): Boolean =
            context.packageManager.queryIntentActivities(ask, PackageManager.MATCH_DEFAULT_ONLY)
                .any { !it.activityInfo.packageName.endsWith("frameworkpackagestubs") }
    }
}

private fun own(context: Context): PackageInfo = context.packageManager.getPackageInfo(context.packageName, 0)

private fun hasReleaseKey(context: Context): Boolean = context.packageManager.hasSigningCertificate(
    context.packageName,
    RELEASE_CERT.chunked(2).map { it.toInt(16).toByte() }.toByteArray(),
    PackageManager.CERT_INPUT_SHA256,
)

private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
}
