package com.bloodtv.tv

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * How a live channel goes on after its connection ends. The same rules as `Retry` in `relay/relay.blood`: providers
 * close connections now and then, so only failures in a row count.
 */
class LiveRetry {
    /** Connections in a row that never played. */
    private var empty = 0

    /** Connections in a row that ended within 10 seconds. */
    private var short = 0

    /** Milliseconds to wait before connecting again, or null to give up. */
    fun after(played: Boolean, lastedMs: Long): Long? {
        empty = if (played) 0 else empty + 1
        if (empty >= 3) return null
        short = if (played && lastedMs >= 10_000) 0 else short + 1
        return when {
            short <= 1 -> 600
            short == 2 -> 1200
            short <= 6 -> 2400
            // A provider that keeps hanging up at once isn't hammered.
            else -> 10_000
        }
    }
}

/** Whether connecting again can help. A channel that has [played] is in a format the device can show. */
fun canReconnect(errorCode: Int, played: Boolean): Boolean =
    played ||
        errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW ||
        errorCode == PlaybackException.ERROR_CODE_TIMEOUT ||
        // The ERROR_CODE_IO_ block
        errorCode in 2000..2999

/** A player for [channel] that hasn't connected yet. */
@OptIn(UnstableApi::class)
fun channelPlayer(context: Context, channel: Channel): ExoPlayer {
    val headers = mutableMapOf<String, String>()
    if (channel.referrer.isNotBlank()) headers["Referer"] = channel.referrer
    val http = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setUserAgent(channel.userAgent.ifBlank { "BloodTV/0.10.0 (Android TV)" })
        .setDefaultRequestProperties(headers)
    val sources = DefaultMediaSourceFactory(http)
    if (!channel.isVod && Util.inferContentType(Uri.parse(channel.url)) != C.CONTENT_TYPE_HLS) {
        // One endless download: ExoPlayer's own retries would come on top of LiveConnection's.
        sources.setLoadErrorHandlingPolicy(object : DefaultLoadErrorHandlingPolicy() {
            override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long = C.TIME_UNSET
        })
    }
    return ExoPlayer.Builder(context).setMediaSourceFactory(sources).build().apply {
        setMediaItem(MediaItem.fromUri(channel.url))
        playWhenReady = true
    }
}

/** Opens [player]'s channel and, when it is [live], connects again after it drops. Call on the main thread. */
class LiveConnection(
    private val player: Player,
    private val live: Boolean,
    private val scope: CoroutineScope,
) : Player.Listener {
    var reconnecting by mutableStateOf(false)
        private set

    /** Why playback stopped for good. */
    var failure by mutableStateOf<PlaybackException?>(null)
        private set

    private val retry = LiveRetry()
    private var waiting: Job? = null
    private var openedAt = 0L
    private var played = false
    private var everPlayed = false

    fun open() {
        player.addListener(this)
        connect()
    }

    fun close() {
        waiting?.cancel()
        player.removeListener(this)
        player.release()
    }

    private fun connect() {
        openedAt = SystemClock.elapsedRealtime()
        played = false
        player.prepare()
    }

    override fun onPlaybackStateChanged(state: Int) {
        if (state == Player.STATE_READY) {
            played = true
            everPlayed = true
            reconnecting = false
        } else if (state == Player.STATE_ENDED && live && !player.isCurrentMediaItemSeekable) {
            // A recording in a list of live channels can be seeked, and is over when it ends.
            dropped(PlaybackException("Connection closed", null, PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED))
        }
    }

    override fun onPlayerError(error: PlaybackException) {
        if (live && canReconnect(error.errorCode, everPlayed)) dropped(error) else fail(error)
    }

    private fun dropped(why: PlaybackException) {
        // Hangs up first: many accounts allow one connection.
        player.stop()
        val waitMs = retry.after(played, SystemClock.elapsedRealtime() - openedAt) ?: return fail(why)
        reconnecting = true
        waiting?.cancel()
        waiting = scope.launch {
            delay(waitMs)
            player.seekToDefaultPosition()
            connect()
        }
    }

    private fun fail(why: PlaybackException) {
        reconnecting = false
        failure = why
    }
}
