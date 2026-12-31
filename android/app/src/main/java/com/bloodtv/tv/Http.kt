package com.bloodtv.tv

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.MalformedURLException
import java.net.URL

internal class HttpStatusException(val code: Int) : Exception("HTTP $code")

internal fun httpGetBytes(url: String, limit: Long = Long.MAX_VALUE): ByteArray =
    ByteArrayOutputStream().also { httpGet(url, it, limit) }.toByteArray()

/** Copies the reply into [out], and gives up once it is longer than [limit] bytes. */
internal fun httpGet(url: String, out: OutputStream, limit: Long = Long.MAX_VALUE) {
    val conn = URL(url).openConnection() as? HttpURLConnection ?: throw MalformedURLException(url)
    conn.apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        instanceFollowRedirects = true
        setRequestProperty("User-Agent", "BloodTV/0.10.0 (Android TV)")
    }
    try {
        val code = conn.responseCode
        if (code !in 200..299) throw HttpStatusException(code)
        conn.inputStream.use { input ->
            val buf = ByteArray(16 * 1024)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > limit) throw IOException("More than $limit bytes")
                out.write(buf, 0, n)
            }
        }
    } finally {
        conn.disconnect()
    }
}
