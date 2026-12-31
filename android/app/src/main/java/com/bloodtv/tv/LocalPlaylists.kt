package com.bloodtv.tv

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Playlists from files. The app keeps a copy, since a USB drive is unplugged and access to a file ends. */
class LocalPlaylists(private val context: Context, private val maxBytes: Int = 64 * 1024 * 1024) {
    private val dir = File(context.filesDir, "playlists")

    /** The file's own name, without its extension. */
    fun nameOf(uri: Uri): String {
        val shown = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            }
        }.getOrNull()
        val name = (shown ?: uri.lastPathSegment.orEmpty()).substringAfterLast('/')
        return name.replace(Regex("\\.m3u8?$", RegexOption.IGNORE_CASE), "").trim()
    }

    fun read(uri: Uri): ByteArray = orUnreadable {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("No content")
        input.use {
            val out = ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                // A film picked by mistake wouldn't fit in memory.
                if (out.size() + n > maxBytes) throw UiException(UiText.of(R.string.error_file_size))
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
    }

    /** The name of the copy of this file, whether or not there is one yet. */
    fun copyOf(uri: Uri): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(uri.toString().toByteArray())
        return hash.take(16).joinToString("") { "%02x".format(it) } + ".m3u"
    }

    /** Keeps a copy and returns its name. The same file chosen again replaces its earlier copy. */
    fun save(uri: Uri, bytes: ByteArray): String = orUnreadable {
        dir.mkdirs()
        val name = copyOf(uri)
        val file = AtomicFile(File(dir, name))
        val out = file.startWrite()
        try {
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
        name
    }

    fun load(name: String): ByteArray = orUnreadable { AtomicFile(File(dir, name)).readFully() }

    fun delete(name: String) = AtomicFile(File(dir, name)).delete()

    /** Deletes the copies that no playlist uses, left by an import that was replaced or cut short. */
    fun keepOnly(names: Set<String>) {
        // Before Android 11, a write that was cut short leaves the good copy under this ending.
        dir.listFiles()?.filter { it.name.removeSuffix(".bak") !in names }?.forEach { it.delete() }
    }

    private fun <T> orUnreadable(work: () -> T): T = try {
        work()
    } catch (e: IOException) {
        throw UiException(UiText.of(R.string.error_file), e)
    } catch (e: SecurityException) {
        throw UiException(UiText.of(R.string.error_file), e)
    }

    companion object {
        /**
         * Asks a file manager for a file, or null where there is none. The system's own choice won't do on a TV: it
         * takes the photo picker, which passes other files on to a stub that only says no app can open them.
         */
        fun choose(context: Context): Intent? {
            val ask = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE)
            // The photo picker doesn't answer for this type.
            val managers = context.packageManager.queryIntentActivities(Intent(ask).setType("application/octet-stream"), 0)
                .map { it.activityInfo }
                .filterNot { it.packageName.endsWith("frameworkpackagestubs") }
            val first = managers.firstOrNull() ?: return null
            // Every file, because drives and providers label playlists with all kinds of types.
            return ask.setType("*/*").setClassName(first.packageName, first.name)
        }
    }
}
