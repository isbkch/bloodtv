package com.bloodtv.tv

import org.json.JSONArray
import org.json.JSONObject
import java.nio.charset.StandardCharsets

data class Channel(
    val id: String = "",
    val name: String,
    val url: String,
    val group: String = "All Channels",
    val logo: String = "",
    val tvgName: String = "",
    val userAgent: String = "",
    val referrer: String = "",
    val duration: Long = -1L,
    val isVod: Boolean = false,
) {
    fun epgKey(): String = id.ifBlank { tvgName }.trim().lowercase()
}

data class GroupCount(
    val name: String,
    val count: Int,
)

data class PlaylistPayload(
    val epgUrl: String = "",
    val channels: List<Channel> = emptyList(),
    val groups: List<GroupCount> = emptyList(),
)

data class Program(
    val channelId: String,
    val start: Long,
    val stop: Long,
    val title: String,
    val desc: String = "",
)

data class NowNext(
    val now: Program? = null,
    val next: Program? = null,
    val progress: Float = 0f,
)

data class EpgEntry(
    val channelId: String,
    val nowNext: NowNext,
    val window: List<Program> = emptyList(),
)

data class EpgResponse(
    val totalPrograms: Int = 0,
    val entries: Map<String, EpgEntry> = emptyMap(),
)

data class SavedSource(
    val name: String,
    /** A web address, or the name of a copy in [LocalPlaylists] when [isFile]. */
    val location: String,
    val isXtream: Boolean = false,
    val username: String = "",
    val password: String = "",
    val isFile: Boolean = false,
)

data class SeriesItem(
    val seriesId: String,
    val name: String,
    val group: String = "Series",
    val cover: String = "",
    val plot: String = "",
    val rating: String = "",
)

data class Episode(
    val id: String,
    val season: Int = 1,
    val episodeNum: Int = 1,
    val title: String,
    val url: String,
    val cover: String = "",
    val plot: String = "",
    val durationSecs: Long = 0L,
) {
    fun toChannel(seriesName: String): Channel {
        val s = season.toString().padStart(2, '0')
        val e = episodeNum.toString().padStart(2, '0')
        val label = if (title.isBlank()) "$seriesName · S${s}E${e}" else "$seriesName · S${s}E${e} — $title"
        return Channel(
            id = "ep.$id",
            name = label,
            url = url,
            group = "Series · $seriesName",
            logo = cover,
            duration = durationSecs,
            isVod = true,
        )
    }
}

data class SeriesInfo(
    val seriesId: String = "",
    val name: String = "",
    val plot: String = "",
    val cover: String = "",
    val seasons: List<Int> = emptyList(),
    val episodes: List<Episode> = emptyList(),
)

data class BackupBundle(
    val version: Int = 1,
    val playlists: List<SavedSource> = emptyList(),
    val favorites: List<String> = emptyList(),
    val resumePositionsMs: Map<String, Long> = emptyMap(),
    val epgUrl: String = "",
)

/** A published release. [downloadUrl] is empty when it has no APK, and [sha256] when GitHub gave none. */
data class Release(
    val version: String,
    val pageUrl: String = "",
    val downloadUrl: String = "",
    val sha256: String = "",
)

data class ReleaseCheck(val newer: Boolean, val release: Release)

/**
 * JNI bridge to BloodTV's native `libbloodtv_core.so` compiled from Blood (`core_ffi/`).
 * All M3U, Xtream Codes, XMLTV/gzip EPG, and fuzzy search logic executes in Blood.
 */
object NativeCore {
    init {
        System.loadLibrary("bloodtv_core")
        System.loadLibrary("bloodtv_jni")
    }

    @JvmStatic
    private external fun nativeVersion(): String

    @JvmStatic
    private external fun nativeSampleChannelsJson(): String

    @JvmStatic
    private external fun nativeParseM3uJson(rawBytes: ByteArray): String

    @JvmStatic
    private external fun nativeParseXtreamJson(reqJson: ByteArray): String

    @JvmStatic
    private external fun nativeFilterChannelsJson(reqJson: ByteArray): String

    @JvmStatic
    private external fun nativeParseXmltvJson(
        xmlBytes: ByteArray,
        channelIdsJson: ByteArray,
        nowUnix: Long,
        windowSecs: Long,
    ): String

    @JvmStatic
    private external fun nativeParseXtreamSeriesJson(reqJson: ByteArray): String

    @JvmStatic
    private external fun nativeParseXtreamSeriesInfoJson(reqJson: ByteArray): String

    @JvmStatic
    private external fun nativeParseBackupJson(rawBytes: ByteArray): String

    @JvmStatic
    private external fun nativeSyncAddressJson(rawBytes: ByteArray): String

    @JvmStatic
    private external fun nativeSyncRequestPath(reqJson: ByteArray): String

    @JvmStatic
    private external fun nativeOpenSyncReplyJson(sealed: ByteArray, reqJson: ByteArray): String

    @JvmStatic
    private external fun nativeAndroidReleaseJson(raw: ByteArray, current: ByteArray): String

    fun version(): String = nativeVersion()

    fun sampleChannels(): PlaylistPayload = decodePlaylistPayload(nativeSampleChannelsJson())

    fun parseM3u(rawBytes: ByteArray): PlaylistPayload =
        decodePlaylistPayload(nativeParseM3uJson(rawBytes))

    fun parseXtream(
        server: String,
        username: String,
        password: String,
        liveCatsJson: String,
        liveStreamsJson: String,
        vodCatsJson: String,
        vodStreamsJson: String,
    ): PlaylistPayload {
        val req = JSONObject().apply {
            put("server", server)
            put("username", username)
            put("password", password)
            put("live_cats_json", liveCatsJson)
            put("live_streams_json", liveStreamsJson)
            put("vod_cats_json", vodCatsJson)
            put("vod_streams_json", vodStreamsJson)
        }
        val json = nativeParseXtreamJson(req.toString().toByteArray(StandardCharsets.UTF_8))
        return decodePlaylistPayload(json)
    }

    fun filterChannels(
        channels: List<Channel>,
        group: String,
        onlyFavorites: Boolean,
        onlyVod: Boolean,
        favorites: Set<String>,
        query: String,
    ): List<Int> {
        val chArr = JSONArray()
        for (c in channels) {
            chArr.put(JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("url", c.url)
                put("group", c.group)
                put("logo", c.logo)
                put("tvg_name", c.tvgName)
                put("user_agent", c.userAgent)
                put("referrer", c.referrer)
                put("duration", c.duration)
                put("is_vod", c.isVod)
            })
        }
        val favArr = JSONArray()
        for (f in favorites) favArr.put(f)

        val req = JSONObject().apply {
            put("channels", chArr)
            put("group", group)
            put("only_favorites", onlyFavorites)
            put("only_vod", onlyVod)
            put("favorites", favArr)
            put("query", query)
        }
        val raw = nativeFilterChannelsJson(req.toString().toByteArray(StandardCharsets.UTF_8))
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) add(arr.optInt(i))
        }
    }

    fun parseXmltv(
        xmlBytes: ByteArray,
        channelIds: List<String>,
        nowUnix: Long,
        windowSecs: Long = 10_800L,
    ): EpgResponse {
        val idsArr = JSONArray()
        for (id in channelIds) idsArr.put(id)
        val raw = nativeParseXmltvJson(
            xmlBytes,
            idsArr.toString().toByteArray(StandardCharsets.UTF_8),
            nowUnix,
            windowSecs,
        )
        return decodeEpgResponse(raw)
    }

    fun parseXtreamSeries(seriesCatsJson: String, seriesJson: String): List<SeriesItem> {
        val req = JSONObject().apply {
            put("series_cats_json", seriesCatsJson)
            put("series_json", seriesJson)
        }
        val raw = nativeParseXtreamSeriesJson(req.toString().toByteArray(StandardCharsets.UTF_8))
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val sid = o.optString("series_id", "")
                if (sid.isEmpty()) continue
                add(
                    SeriesItem(
                        seriesId = sid,
                        name = o.optString("name", "Series $sid"),
                        group = o.optString("group", "Series"),
                        cover = o.optString("cover", ""),
                        plot = o.optString("plot", ""),
                        rating = o.optString("rating", ""),
                    )
                )
            }
        }
    }

    fun parseXtreamSeriesInfo(
        server: String,
        username: String,
        password: String,
        seriesId: String,
        infoJson: String,
    ): SeriesInfo {
        val req = JSONObject().apply {
            put("server", server)
            put("username", username)
            put("password", password)
            put("series_id", seriesId)
            put("info_json", infoJson)
        }
        val raw = nativeParseXtreamSeriesInfoJson(req.toString().toByteArray(StandardCharsets.UTF_8))
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return SeriesInfo(seriesId = seriesId)
        val sArr = obj.optJSONArray("seasons") ?: JSONArray()
        val seasons = buildList(sArr.length()) {
            for (i in 0 until sArr.length()) add(sArr.optInt(i, 1))
        }
        val eArr = obj.optJSONArray("episodes") ?: JSONArray()
        val episodes = buildList(eArr.length()) {
            for (i in 0 until eArr.length()) {
                val e = eArr.optJSONObject(i) ?: continue
                add(
                    Episode(
                        id = e.optString("id", ""),
                        season = e.optInt("season", 1),
                        episodeNum = e.optInt("episode_num", i + 1),
                        title = e.optString("title", "Episode ${i + 1}"),
                        url = e.optString("url", ""),
                        cover = e.optString("cover", ""),
                        plot = e.optString("plot", ""),
                        durationSecs = e.optLong("duration_secs", 0L),
                    )
                )
            }
        }
        return SeriesInfo(
            seriesId = obj.optString("series_id", seriesId),
            name = obj.optString("name", ""),
            plot = obj.optString("plot", ""),
            cover = obj.optString("cover", ""),
            seasons = seasons,
            episodes = episodes,
        )
    }

    /** Splits a typed sync address into (base URL, pairing code), or null when it isn't one. */
    fun syncAddress(typed: String): Pair<String, String>? {
        val raw = nativeSyncAddressJson(typed.toByteArray(Charsets.UTF_8))
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return obj.optString("base") to obj.optString("code")
    }

    /** Pairing inputs for one sync attempt, with a fresh one-time secret. */
    fun newSyncRequest(serverKey: String, code: String): ByteArray {
        val secret = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        return JSONObject().apply {
            put("secret", secret.joinToString("") { "%02x".format(java.util.Locale.ROOT, it) })
            put("server_key", serverKey)
            put("code", code)
        }.toString().toByteArray(Charsets.UTF_8)
    }

    /** Path to request from the Mac, or null when its key is unusable. */
    fun syncRequestPath(request: ByteArray): String? = nativeSyncRequestPath(request).ifEmpty { null }

    fun openSyncReply(sealed: ByteArray, request: ByteArray): BackupBundle? =
        decodeBackup(nativeOpenSyncReplyJson(sealed, request))

    fun parseBackup(rawBytes: ByteArray): BackupBundle? = decodeBackup(nativeParseBackupJson(rawBytes))

    private fun decodeBackup(raw: String): BackupBundle? {
        if (raw.isBlank()) return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val pArr = obj.optJSONArray("playlists") ?: JSONArray()
        val playlists = buildList(pArr.length()) {
            for (i in 0 until pArr.length()) {
                val p = pArr.optJSONObject(i) ?: continue
                val loc = p.optString("location", "").trim()
                val isFile = p.optBoolean("is_file", false)
                if (loc.isEmpty() || isFile) continue
                add(
                    SavedSource(
                        name = p.optString("name", "Playlist"),
                        location = loc,
                        isXtream = p.optBoolean("is_xtream", false),
                        username = p.optString("username", ""),
                        password = p.optString("password", ""),
                    )
                )
            }
        }
        val fArr = obj.optJSONArray("favorites") ?: JSONArray()
        val favs = buildList(fArr.length()) {
            for (i in 0 until fArr.length()) {
                val f = fArr.optString(i, "")
                if (f.isNotEmpty()) add(f)
            }
        }
        val rArr = obj.optJSONArray("resume_positions") ?: JSONArray()
        val resumes = LinkedHashMap<String, Long>()
        for (i in 0 until rArr.length()) {
            val r = rArr.optJSONObject(i) ?: continue
            val u = r.optString("url", "")
            val posSec = r.optDouble("position_secs", 0.0)
            if (u.isNotEmpty() && posSec >= 5.0) {
                resumes[u] = (posSec * 1000.0).toLong()
            }
        }
        return BackupBundle(
            version = obj.optInt("version", 1),
            playlists = playlists,
            favorites = favs,
            resumePositionsMs = resumes,
            epgUrl = obj.optString("epg_url", ""),
        )
    }

    /** Reads GitHub's reply about the latest release, or null when it isn't one. */
    fun androidRelease(raw: ByteArray, current: String): ReleaseCheck? {
        val text = nativeAndroidReleaseJson(raw, current.toByteArray(Charsets.UTF_8))
        val obj = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val release = obj.optJSONObject("release") ?: return null
        return ReleaseCheck(
            newer = obj.optBoolean("newer"),
            release = Release(
                version = release.optString("version"),
                pageUrl = release.optString("page_url"),
                downloadUrl = release.optString("download_url"),
                sha256 = release.optString("sha256"),
            ),
        )
    }

    private fun decodePlaylistPayload(json: String): PlaylistPayload {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return PlaylistPayload()
        val epgUrl = obj.optString("epg_url", "")
        val chArr = obj.optJSONArray("channels") ?: JSONArray()
        val channels = buildList(chArr.length()) {
            for (i in 0 until chArr.length()) {
                val c = chArr.optJSONObject(i) ?: continue
                add(
                    Channel(
                        id = c.optString("id", ""),
                        name = c.optString("name", ""),
                        url = c.optString("url", ""),
                        group = c.optString("group", "All Channels"),
                        logo = c.optString("logo", ""),
                        tvgName = c.optString("tvg_name", ""),
                        userAgent = c.optString("user_agent", ""),
                        referrer = c.optString("referrer", ""),
                        duration = c.optLong("duration", -1L),
                        isVod = c.optBoolean("is_vod", false),
                    )
                )
            }
        }
        val gArr = obj.optJSONArray("groups") ?: JSONArray()
        val groups = buildList(gArr.length()) {
            for (i in 0 until gArr.length()) {
                val g = gArr.optJSONObject(i) ?: continue
                add(GroupCount(name = g.optString("name", ""), count = g.optInt("count", 0)))
            }
        }
        return PlaylistPayload(epgUrl = epgUrl, channels = channels, groups = groups)
    }

    private fun decodeProgram(obj: JSONObject?): Program? {
        if (obj == null) return null
        val title = obj.optString("title", "")
        if (title.isEmpty()) return null
        return Program(
            channelId = obj.optString("channel_id", ""),
            start = obj.optLong("start", 0L),
            stop = obj.optLong("stop", 0L),
            title = title,
            desc = obj.optString("desc", ""),
        )
    }

    private fun decodeEpgResponse(json: String): EpgResponse {
        val obj = runCatching { JSONObject(json) }.getOrNull() ?: return EpgResponse()
        val total = obj.optInt("total_programs", 0)
        val arr = obj.optJSONArray("entries") ?: JSONArray()
        val map = LinkedHashMap<String, EpgEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val cid = e.optString("channel_id", "").trim().lowercase()
            if (cid.isEmpty()) continue
            val nnObj = e.optJSONObject("now_next")
            val nowNext = NowNext(
                now = decodeProgram(nnObj?.optJSONObject("now")),
                next = decodeProgram(nnObj?.optJSONObject("next")),
                progress = nnObj?.optDouble("progress", 0.0)?.toFloat() ?: 0f,
            )
            val wArr = e.optJSONArray("window") ?: JSONArray()
            val window = buildList(wArr.length()) {
                for (j in 0 until wArr.length()) {
                    decodeProgram(wArr.optJSONObject(j))?.let { add(it) }
                }
            }
            map[cid] = EpgEntry(channelId = cid, nowNext = nowNext, window = window)
        }
        return EpgResponse(totalPrograms = total, entries = map)
    }
}
