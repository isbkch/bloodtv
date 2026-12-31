package com.bloodtv.tv

import androidx.test.platform.app.InstrumentationRegistry
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/**
 * A provider on this device. `/drop…` sends three seconds and hangs up, `/live…` goes on until the player leaves,
 * `/film…` has a length and serves ranges, `/busy…` answers 503, a path in [pages] gives its text, one in
 * [files] its bytes, and anything else is a web page.
 */
class StreamServer : Closeable {
    private val long = InstrumentationRegistry.getInstrumentation().context.assets.open("clip.ts").use { it.readBytes() }
    private val clip = long.copyOf(long.size / 188 / 8 * 188)
    private val listener = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    private val requests = CopyOnWriteArrayList<String>()
    private val open = CopyOnWriteArrayList<String>()

    /** A path whose next answers are a web page, as when an account expires. */
    @Volatile var expired: String? = null

    /** Playlists and guides by path. One that waits keeps the app loading. */
    val pages = ConcurrentHashMap<String, () -> String>()

    /** A file whose length is announced as the second value, so a shorter one is a broken download. */
    val files = ConcurrentHashMap<String, Pair<ByteArray, Int>>()

    init {
        thread(isDaemon = true) {
            while (true) {
                val s = runCatching { listener.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { s.use(::answer) } }
            }
        }
    }

    fun url(path: String) = "http://127.0.0.1:${listener.localPort}$path"

    fun asked(path: String) = requests.count { it == path }

    /** Paths being streamed right now. */
    fun streaming(): List<String> = open.toList()

    override fun close() = listener.close()

    private fun answer(s: Socket) {
        val lines = generateSequence(s.getInputStream().bufferedReader()::readLine).takeWhile { it.isNotEmpty() }.toList()
        val path = lines.first().split(' ')[1]
        val from = lines.firstOrNull { it.startsWith("Range: bytes=", ignoreCase = true) }
            ?.substringAfter('=')?.substringBefore('-')?.toInt() ?: 0
        requests += path
        val out = s.getOutputStream()
        fun head(status: String, vararg more: String) =
            out.write((listOf("HTTP/1.1 $status", "Connection: close") + more).joinToString("\r\n", postfix = "\r\n\r\n").toByteArray())
        open += path
        try {
            when {
                path == expired -> { head("200 OK", "Content-Type: text/html"); out.write("<html>Expired</html>".toByteArray()) }
                pages.containsKey(path) -> { val text = pages.getValue(path)(); head("200 OK"); out.write(text.toByteArray()) }
                files.containsKey(path) -> {
                    val (bytes, length) = files.getValue(path)
                    head("200 OK", "Content-Length: $length")
                    out.write(bytes)
                }
                path.startsWith("/busy") -> head("503 Service Unavailable", "Content-Length: 0")
                path.startsWith("/drop") -> { head("200 OK", "Content-Type: video/mp2t"); out.write(clip) }
                path.startsWith("/film") -> {
                    val part = "Content-Range: bytes $from-${clip.size - 1}/${clip.size}"
                    head("206 Partial Content", part, "Content-Length: ${clip.size - from}", "Accept-Ranges: bytes")
                    out.write(clip, from, clip.size - from)
                }
                path.startsWith("/live") -> {
                    head("200 OK", "Content-Type: video/mp2t")
                    out.write(long)
                    // Then empty packets, as a provider sends to keep its rate.
                    val filler = ByteArray(188) { 0xFF.toByte() }.also { it[0] = 0x47; it[1] = 0x1F; it[3] = 0x10 }
                    while (true) {
                        out.write(filler)
                        Thread.sleep(30)
                    }
                }
                else -> { head("200 OK", "Content-Type: text/html"); out.write("<html>No such channel</html>".toByteArray()) }
            }
        } finally {
            open -= path
        }
    }
}
