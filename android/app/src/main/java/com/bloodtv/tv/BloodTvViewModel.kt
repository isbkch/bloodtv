package com.bloodtv.tv

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

const val SYNC_ADDRESS_EXAMPLE = "192.168.1.42:54321/A7K9M2"

/**
 * Escapes a login for a query. Like `escape_login` in `core/xtream.blood`, it keeps a `%XX` that was typed in
 * already escaped.
 */
private fun escapeLogin(value: String): String =
    Uri.encode(value.replace(Regex("%(?![0-9A-Fa-f]{2})"), "%25"), "%")

private fun loginQuery(src: SavedSource): String =
    "username=${escapeLogin(src.username)}&password=${escapeLogin(src.password)}"

private const val MAX_RESUME_POSITIONS = 200

private fun explain(err: Throwable): UiText = when (err) {
    is UiException -> err.text
    is UnknownHostException -> UiText.of(R.string.error_host)
    is ConnectException -> UiText.of(R.string.error_connect)
    is SocketTimeoutException -> UiText.of(R.string.error_timeout)
    is SSLException -> UiText.of(R.string.error_tls)
    is MalformedURLException -> UiText.of(R.string.error_address)
    is HttpStatusException -> UiText.Raw("HTTP ${err.code}")
    is IOException -> UiText.of(R.string.error_network)
    else -> UiText.of(R.string.error_reply)
}

enum class NavSection {
    ALL,
    FAVORITES,
    VOD,
    SERIES,
    TV_GUIDE,
    GROUP,
}

data class BloodTvUiState(
    val coreVersion: String = "0.10.0",
    val channels: List<Channel> = emptyList(),
    val groups: List<GroupCount> = emptyList(),
    val visibleIndices: List<Int> = emptyList(),
    val series: List<SeriesItem> = emptyList(),
    val activeSeries: SeriesInfo? = null,
    val activeSeason: Int = 1,
    val loadingSeriesInfo: Boolean = false,
    val resumePositionsMs: Map<String, Long> = emptyMap(),
    val favorites: Set<String> = emptySet(),
    val sources: List<SavedSource> = emptyList(),
    val activeSourceIndex: Int = -1,
    val section: NavSection = NavSection.ALL,
    val selectedGroup: String = "",
    val query: String = "",
    val epgUrl: String = "",
    val epg: EpgResponse = EpgResponse(),
    val guideOffsetHours: Int = 0,
    val activeChannel: Channel? = null,
    val loading: Boolean = false,
    val status: UiText = UiText.of(R.string.ready),
    val showAddDialog: Boolean = false,
    val showEpgDialog: Boolean = false,
    val showSyncDialog: Boolean = false,
    val showLanguageDialog: Boolean = false,
    /** Whether releases install over this build. */
    val canUpdate: Boolean = false,
    val installedVersion: String = "",
    val update: UpdateStage = UpdateStage.Idle,
    val updateCheckAtLaunch: Boolean = true,
    val showUpdateDialog: Boolean = false,
    /** A downloaded update that Android's installer should open now. */
    val installNow: File? = null,
) {
    /** The channels that previous, next and the mini-guide move through. */
    fun zapList(): List<Channel> =
        if (visibleIndices.isEmpty()) channels else visibleIndices.mapNotNull { channels.getOrNull(it) }
}

class BloodTvViewModel @JvmOverloads constructor(
    app: Application,
    private val updates: Updates = Updates(app),
) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("bloodtv_prefs", Context.MODE_PRIVATE)
    private val localPlaylists = LocalPlaylists(app)
    private val _state = MutableStateFlow(BloodTvUiState())
    val state: StateFlow<BloodTvUiState> = _state.asStateFlow()

    // The latest load of each kind. Starting another cancels it, and since results are applied on the main thread,
    // a cancelled load can no longer apply its own.
    private var sourceJob: Job? = null
    private var epgJob: Job? = null
    private var seriesJob: Job? = null
    private var filterJob: Job? = null
    private var importJob: Job? = null

    init {
        val ver = runCatching { NativeCore.version() }.getOrDefault("0.10.0")
        val savedFavs = prefs.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
        val savedSources = loadSavedSources()
        localPlaylists.keepOnly(savedSources.filter { it.isFile }.map { it.location }.toSet())
        val savedResumes = loadResumePositions()
        val savedEpgUrl = prefs.getString("epg_url", "") ?: ""
        val activeIdx = prefs.getInt("active_source", -1)

        val sample = NativeCore.sampleChannels()
        _state.update {
            it.copy(
                coreVersion = ver,
                channels = sample.channels,
                groups = sample.groups,
                visibleIndices = sample.channels.indices.toList(),
                resumePositionsMs = savedResumes,
                favorites = savedFavs,
                sources = savedSources,
                activeSourceIndex = activeIdx,
                epgUrl = savedEpgUrl,
                canUpdate = updates.supported,
                installedVersion = updates.installed,
                updateCheckAtLaunch = prefs.getBoolean("update_check_at_launch", true),
                status = UiText.of(R.string.sample_streams, ver, sample.channels.size),
            )
        }

        if (activeIdx in savedSources.indices) {
            loadSource(activeIdx)
        }
        if (_state.value.updateCheckAtLaunch) checkForUpdate(atLaunch = true)
    }

    fun openUpdateDialog(open: Boolean) {
        // An update that finishes downloading later doesn't open the installer over a channel.
        _state.update { it.copy(showUpdateDialog = open, installNow = null) }
        if (open && _state.value.update !is UpdateStage.Available) checkForUpdate()
    }

    fun setUpdateCheckAtLaunch(on: Boolean) {
        prefs.edit().putBoolean("update_check_at_launch", on).apply()
        _state.update { it.copy(updateCheckAtLaunch = on) }
    }

    fun checkForUpdate(atLaunch: Boolean = false) {
        val now = _state.value
        if (!now.canUpdate || now.update is UpdateStage.Checking || now.update is UpdateStage.Downloading) return
        _state.update { it.copy(update = UpdateStage.Checking) }
        viewModelScope.launch {
            val res = inBackground {
                val found = updates.latest()
                when {
                    !found.newer -> UpdateStage.UpToDate.also { updates.clear() }
                    updates.canDownload(found.release) -> UpdateStage.Available(found.release)
                    else -> UpdateStage.Failed(UiText.of(R.string.no_apk_yet))
                }
            }
            val stage = res.getOrElse { UpdateStage.Failed(explain(it)) }
            _state.update {
                // Nobody asked, so a failure at launch isn't worth a message.
                val quiet = atLaunch && !it.showUpdateDialog && stage is UpdateStage.Failed
                it.copy(update = if (quiet) UpdateStage.Idle else stage)
            }
        }
    }

    fun installUpdate() {
        val release = (_state.value.update as? UpdateStage.Available)?.release ?: return
        _state.update { it.copy(update = UpdateStage.Downloading(release)) }
        viewModelScope.launch {
            val res = inBackground { updates.download(release) }
            _state.update {
                val err = res.exceptionOrNull()
                it.copy(
                    update = if (err != null && it.showUpdateDialog) UpdateStage.Failed(explain(err)) else UpdateStage.Available(release),
                    installNow = res.getOrNull().takeIf { _ -> it.showUpdateDialog },
                )
            }
        }
    }

    fun installerOpened(opened: Boolean) {
        _state.update {
            it.copy(
                installNow = null,
                update = if (opened) it.update else UpdateStage.Failed(UiText.of(R.string.no_installer)),
            )
        }
    }

    fun selectSection(section: NavSection, group: String = "") {
        if (section != NavSection.SERIES) closeSeries()
        _state.update { it.copy(section = section, selectedGroup = group) }
        recomputeFilter()
    }

    fun openSeries(item: SeriesItem) {
        val src = _state.value.sources.getOrNull(_state.value.activeSourceIndex) ?: return
        if (!src.isXtream) return
        _state.update {
            it.copy(
                activeSeries = SeriesInfo(
                    seriesId = item.seriesId,
                    name = item.name,
                    plot = item.plot,
                    cover = item.cover,
                ),
                loadingSeriesInfo = true,
                status = UiText.of(R.string.loading, item.name),
            )
        }
        seriesJob?.cancel()
        seriesJob = viewModelScope.launch {
            val res = inBackground {
                val base = src.location.trimEnd('/')
                val auth = loginQuery(src)
                val raw = httpGetBytes("$base/player_api.php?$auth&action=get_series_info&series_id=${item.seriesId}")
                    .decodeToString()
                NativeCore.parseXtreamSeriesInfo(base, src.username, src.password, item.seriesId, raw)
            }
            res.onSuccess { info ->
                _state.update {
                    it.copy(
                        activeSeries = info,
                        activeSeason = info.seasons.firstOrNull() ?: 1,
                        loadingSeriesInfo = false,
                        status = UiText.of(R.string.episode_count, info.name.ifBlank { item.name }, info.episodes.size),
                    )
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        loadingSeriesInfo = false,
                        status = UiText.of(R.string.series_failed, explain(err)),
                    )
                }
            }
        }
    }

    fun closeSeries() {
        seriesJob?.cancel()
        _state.update { it.copy(activeSeries = null, loadingSeriesInfo = false) }
    }

    fun selectSeason(season: Int) {
        _state.update { it.copy(activeSeason = season) }
    }

    fun playEpisode(ep: Episode, seriesName: String) {
        playChannel(ep.toChannel(seriesName))
    }

    fun saveResumePosition(url: String, positionMs: Long, durationMs: Long) {
        val finished = durationMs > 30_000L && positionMs.toDouble() / durationMs.toDouble() >= 0.95
        _state.update { s ->
            val next = s.resumePositionsMs.toMutableMap()
            // Removed first, so that it goes back in at the end, as the newest.
            next.remove(url)
            if (positionMs >= 5_000L && !finished) next[url] = positionMs
            persistResumePositions(next)
            s.copy(resumePositionsMs = next)
        }
    }

    fun updateQuery(q: String) {
        _state.update { it.copy(query = q) }
        recomputeFilter()
    }

    fun openAddDialog(open: Boolean) {
        _state.update { it.copy(showAddDialog = open) }
    }

    fun openEpgDialog(open: Boolean) {
        _state.update { it.copy(showEpgDialog = open) }
    }

    fun openSyncDialog(open: Boolean) {
        _state.update { it.copy(showSyncDialog = open) }
    }

    fun openLanguageDialog(open: Boolean) {
        _state.update { it.copy(showLanguageDialog = open) }
    }

    fun syncFromLanUrl(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val address = NativeCore.syncAddress(trimmed)
        if (address == null) {
            _state.update { it.copy(status = UiText.of(R.string.enter_sync_address, SYNC_ADDRESS_EXAMPLE)) }
            return
        }
        val (base, code) = address
        _state.update { it.copy(showSyncDialog = false, loading = true, status = UiText.of(R.string.syncing, base)) }
        viewModelScope.launch {
            val res = inBackground {
                val serverKey = try {
                    httpGetBytes("$base/key").toString(Charsets.UTF_8)
                } catch (e: HttpStatusException) {
                    throw UiException(UiText.of(R.string.sync_update_mac), e)
                }
                val request = NativeCore.newSyncRequest(serverKey, code)
                val path = NativeCore.syncRequestPath(request)
                    ?: throw UiException(UiText.of(R.string.sync_update_mac))
                val sealed = try {
                    httpGetBytes("$base$path")
                } catch (e: HttpStatusException) {
                    throw if (e.code == 403) UiException(UiText.of(R.string.sync_wrong_code), e) else e
                }
                NativeCore.openSyncReply(sealed, request)
                    ?: throw UiException(UiText.of(R.string.sync_unverified))
            }
            res.onSuccess { bundle ->
                applyBackupBundle(bundle, R.string.sync_counts)
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        loading = false,
                        status = UiText.of(R.string.sync_failed, explain(err)),
                    )
                }
            }
        }
    }

    fun importBackupJson(rawJson: String) {
        val clean = rawJson.trim()
        if (clean.isEmpty()) return
        _state.update { it.copy(showSyncDialog = false, loading = true, status = UiText.of(R.string.importing)) }
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.IO) { NativeCore.parseBackup(clean.toByteArray(Charsets.UTF_8)) }
            if (bundle == null) {
                _state.update { it.copy(loading = false, status = UiText.of(R.string.bad_backup)) }
            } else {
                applyBackupBundle(bundle, R.string.import_counts)
            }
        }
    }

    fun exportBackupToFile(): String {
        val s = _state.value
        val plArr = JSONArray()
        // A playlist from a file isn't on the device the backup goes to.
        for (src in s.sources.filterNot { it.isFile }) {
            plArr.put(JSONObject().apply {
                put("name", src.name)
                put("location", src.location)
                put("is_file", false)
                put("is_xtream", src.isXtream)
                put("username", src.username)
                put("password", src.password)
            })
        }
        val favArr = JSONArray()
        for (f in s.favorites) favArr.put(f)
        val resArr = JSONArray()
        // Backups list the newest first.
        for ((u, ms) in s.resumePositionsMs.entries.reversed()) {
            resArr.put(JSONObject().apply {
                put("url", u)
                put("position_secs", ms.toDouble() / 1000.0)
                put("duration_secs", 0.0)
            })
        }
        val root = JSONObject().apply {
            put("version", 1)
            put("exported_unix", System.currentTimeMillis() / 1000L)
            put("playlists", plArr)
            put("favorites", favArr)
            put("recents", JSONArray())
            put("resume_positions", resArr)
            put("epg_url", s.epgUrl)
        }
        val outFile = File(getApplication<Application>().filesDir, "bloodtv-backup.json")
        outFile.writeText(root.toString(2))
        _state.update { it.copy(status = UiText.of(R.string.exported_to, outFile.absolutePath)) }
        return outFile.absolutePath
    }

    private fun applyBackupBundle(bundle: BackupBundle, @StringRes counts: Int) {
        var lastIdx = _state.value.activeSourceIndex
        for (src in bundle.playlists) {
            lastIdx = upsertSource(src)
        }
        val mergedFavs = (_state.value.favorites + bundle.favorites).toSet()
        prefs.edit().putStringSet("favorites", mergedFavs).apply()

        val mergedResumes = _state.value.resumePositionsMs.toMutableMap()
        for ((url, ms) in bundle.resumePositionsMs.entries.reversed()) {
            mergedResumes.remove(url)
            mergedResumes[url] = ms
        }
        persistResumePositions(mergedResumes)

        val nextEpg = bundle.epgUrl.ifBlank { _state.value.epgUrl }
        if (nextEpg.isNotBlank()) {
            prefs.edit().putString("epg_url", nextEpg).apply()
        }

        _state.update {
            it.copy(
                favorites = mergedFavs,
                resumePositionsMs = mergedResumes,
                epgUrl = nextEpg,
                loading = false,
                status = UiText.of(counts, bundle.playlists.size, bundle.favorites.size),
            )
        }
        if (lastIdx in _state.value.sources.indices) {
            loadSource(lastIdx)
        } else if (nextEpg.isNotBlank()) {
            loadEpg(nextEpg)
        }
    }

    fun shiftGuideHours(delta: Int) {
        _state.update {
            val next = if (delta == 0) 0 else (it.guideOffsetHours + delta).coerceIn(-12, 24)
            it.copy(guideOffsetHours = next)
        }
    }

    fun toggleFavorite(url: String) {
        _state.update { s ->
            val next = s.favorites.toMutableSet()
            if (!next.add(url)) next.remove(url)
            prefs.edit().putStringSet("favorites", next).apply()
            s.copy(favorites = next)
        }
        recomputeFilter()
    }

    fun playChannel(ch: Channel) {
        _state.update { it.copy(activeChannel = ch) }
    }

    fun closePlayer() {
        _state.update { it.copy(activeChannel = null) }
    }

    fun zapChannel(delta: Int) {
        val s = _state.value
        val cur = s.activeChannel ?: return
        val pool = s.zapList()
        if (pool.isEmpty()) return
        val idx = pool.indexOfFirst { it.url == cur.url }.let { if (it < 0) 0 else it }
        val nextIdx = (idx + delta + pool.size) % pool.size
        _state.update { it.copy(activeChannel = pool[nextIdx]) }
    }

    fun addM3uSource(name: String, url: String, epgUrl: String) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val label = name.trim().ifEmpty { cleanUrl.substringAfterLast('/').ifEmpty { defaultName(R.string.default_m3u_name) } }
        val src = SavedSource(name = label, location = cleanUrl, isXtream = false)
        val idx = upsertSource(src)
        saveEpgUrl(epgUrl)
        _state.update { it.copy(showAddDialog = false) }
        loadSource(idx)
    }

    /** Keeps the guide address given with a playlist, if there is one. */
    private fun saveEpgUrl(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        prefs.edit().putString("epg_url", clean).apply()
        _state.update { it.copy(epgUrl = clean) }
    }

    /** Adds the playlist in a file that the user chose here or opened from another app. */
    fun importPlaylistFile(uri: Uri, name: String = "", epgUrl: String = "") {
        importJob?.cancel()
        importJob = viewModelScope.launch {
            // A file that is already here keeps its name unless a new one is given.
            val known = _state.value.sources.find { it.isFile && it.location == localPlaylists.copyOf(uri) }?.name.orEmpty()
            val label = name.trim().ifEmpty { known }.ifEmpty {
                withContext(Dispatchers.IO) { localPlaylists.nameOf(uri) }.ifEmpty { defaultName(R.string.default_m3u_name) }
            }
            _state.update {
                it.copy(showAddDialog = false, activeChannel = null, loading = true, status = UiText.of(R.string.loading, label))
            }
            inBackground {
                val bytes = localPlaylists.read(uri)
                if (NativeCore.parseM3u(bytes).channels.isEmpty()) throw UiException(UiText.of(R.string.error_no_channels))
                // Another file may have been opened during the read, which cancelling doesn't interrupt.
                ensureActive()
                localPlaylists.save(uri, bytes)
            }.onSuccess { copy ->
                val idx = upsertSource(SavedSource(name = label, location = copy, isFile = true))
                saveEpgUrl(epgUrl)
                loadSource(idx)
            }.onFailure { err ->
                val reason = UiText.of(R.string.source_failed, label, explain(err))
                _state.update { it.copy(loading = sourceJob?.isActive == true, status = reason) }
                // The active playlist may still be loading, and then its guide. Both put their own status over the reason.
                if (sourceJob.ranToEnd() && epgJob.ranToEnd()) _state.update { it.copy(status = reason) }
            }
        }
    }

    /** Waits for a load that is under way. False if it was cancelled, because the user went on to something else. */
    private suspend fun Job?.ranToEnd(): Boolean {
        if (this?.isActive != true) return true
        join()
        return !isCancelled
    }

    fun addXtreamSource(name: String, server: String, username: String, password: String) {
        val cleanServer = server.trim().trimEnd('/')
        if (cleanServer.isEmpty() || username.trim().isEmpty()) return
        val label = name.trim().ifEmpty {
            runCatching { URL(cleanServer).host }.getOrDefault(defaultName(R.string.default_xtream_name))
        }
        val src = SavedSource(
            name = label,
            location = cleanServer,
            isXtream = true,
            username = username.trim(),
            password = password.trim(),
        )
        val idx = upsertSource(src)
        _state.update { it.copy(showAddDialog = false) }
        loadSource(idx)
    }

    fun removeSource(index: Int) {
        val current = _state.value.sources.toMutableList()
        if (index !in current.indices) return
        val removed = current.removeAt(index)
        saveSources(current)
        if (removed.isFile) localPlaylists.delete(removed.location)
        val nextActive = when {
            current.isEmpty() -> -1
            _state.value.activeSourceIndex == index -> 0
            _state.value.activeSourceIndex > index -> _state.value.activeSourceIndex - 1
            else -> _state.value.activeSourceIndex
        }
        prefs.edit().putInt("active_source", nextActive).apply()
        _state.update { it.copy(sources = current, activeSourceIndex = nextActive) }
        if (nextActive in current.indices) {
            loadSource(nextActive)
        } else {
            sourceJob?.cancel()
            epgJob?.cancel()
            filterJob?.cancel()
            closeSeries()
            val sample = NativeCore.sampleChannels()
            _state.update {
                it.copy(
                    channels = sample.channels,
                    groups = sample.groups,
                    visibleIndices = sample.channels.indices.toList(),
                    series = emptyList(),
                    loading = false,
                    status = UiText.of(R.string.switched_to_samples),
                )
            }
        }
    }

    fun loadSource(index: Int) {
        val src = _state.value.sources.getOrNull(index) ?: return
        prefs.edit().putInt("active_source", index).apply()
        closeSeries()
        _state.update {
            it.copy(
                activeSourceIndex = index,
                loading = true,
                status = UiText.of(R.string.loading, src.name),
            )
        }
        sourceJob?.cancel()
        sourceJob = viewModelScope.launch {
            val result = inBackground {
                if (src.isXtream) {
                    val base = src.location.trimEnd('/')
                    val auth = loginQuery(src)
                    val liveCats = httpGetBytes("$base/player_api.php?$auth&action=get_live_categories")
                        .decodeToString()
                    val liveStreams = httpGetBytes("$base/player_api.php?$auth&action=get_live_streams")
                        .decodeToString()
                    val vodCats = runCatching {
                        httpGetBytes("$base/player_api.php?$auth&action=get_vod_categories").decodeToString()
                    }.getOrDefault("[]")
                    val vodStreams = runCatching {
                        httpGetBytes("$base/player_api.php?$auth&action=get_vod_streams").decodeToString()
                    }.getOrDefault("[]")
                    val seriesCats = runCatching {
                        httpGetBytes("$base/player_api.php?$auth&action=get_series_categories").decodeToString()
                    }.getOrDefault("[]")
                    val seriesRaw = runCatching {
                        httpGetBytes("$base/player_api.php?$auth&action=get_series").decodeToString()
                    }.getOrDefault("[]")
                    val payload = NativeCore.parseXtream(
                        server = base,
                        username = src.username,
                        password = src.password,
                        liveCatsJson = liveCats,
                        liveStreamsJson = liveStreams,
                        vodCatsJson = vodCats,
                        vodStreamsJson = vodStreams,
                    )
                    val seriesList = NativeCore.parseXtreamSeries(seriesCats, seriesRaw)
                    Pair(payload, seriesList)
                } else {
                    val raw = if (src.isFile) localPlaylists.load(src.location) else httpGetBytes(src.location)
                    Pair(NativeCore.parseM3u(raw), emptyList<SeriesItem>())
                }
            }
            result.onSuccess { (payload, seriesList) ->
                val resolvedEpg = payload.epgUrl.ifBlank { _state.value.epgUrl }
                _state.update {
                    it.copy(
                        channels = payload.channels,
                        groups = payload.groups,
                        series = seriesList,
                        activeSeries = null,
                        epgUrl = resolvedEpg,
                        loading = false,
                        status = if (seriesList.isNotEmpty()) {
                            UiText.of(R.string.source_loaded_series, src.name, payload.channels.size, seriesList.size)
                        } else {
                            UiText.of(R.string.source_loaded, src.name, payload.channels.size)
                        },
                    )
                }
                recomputeFilter()
                if (resolvedEpg.isNotBlank()) {
                    loadEpg(resolvedEpg)
                }
            }.onFailure { err ->
                _state.update {
                    it.copy(
                        loading = false,
                        status = UiText.of(R.string.source_failed, src.name, explain(err)),
                    )
                }
            }
        }
    }

    fun loadEpg(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        prefs.edit().putString("epg_url", clean).apply()
        _state.update { it.copy(epgUrl = clean, showEpgDialog = false, status = UiText.of(R.string.fetching_epg)) }
        epgJob?.cancel()
        epgJob = viewModelScope.launch {
            val res = inBackground {
                val bytes = httpGetBytes(clean)
                val ids = _state.value.channels.map { it.epgKey() }.filter { it.isNotEmpty() }.distinct()
                val nowUnix = System.currentTimeMillis() / 1000L
                NativeCore.parseXmltv(bytes, ids, nowUnix, 21_600L)
            }
            res.onSuccess { epg ->
                _state.update {
                    it.copy(
                        epg = epg,
                        status = UiText.of(R.string.epg_loaded, epg.totalPrograms),
                    )
                }
            }.onFailure { err ->
                _state.update { it.copy(status = UiText.of(R.string.epg_failed, explain(err))) }
            }
        }
    }

    private suspend fun <T> inBackground(work: () -> T): Result<T> = withContext(Dispatchers.IO) { runCatching(work) }

    private fun recomputeFilter() {
        val s = _state.value
        val channels = s.channels
        val section = s.section
        val group = if (section == NavSection.GROUP) s.selectedGroup else ""
        val onlyFavs = section == NavSection.FAVORITES
        val onlyVod = section == NavSection.VOD
        val query = s.query
        val favs = s.favorites

        filterJob?.cancel()
        filterJob = viewModelScope.launch {
            val idxs = if (query.isBlank() && !onlyFavs && !onlyVod && group.isEmpty()) {
                channels.indices.toList()
            } else {
                withContext(Dispatchers.Default) {
                    NativeCore.filterChannels(
                        channels = channels,
                        group = group,
                        onlyFavorites = onlyFavs,
                        onlyVod = onlyVod,
                        favorites = favs,
                        query = query,
                    )
                }
            }
            _state.update { it.copy(visibleIndices = idxs) }
        }
    }

    /** A saved playlist keeps the name it was given, whatever the language is later. */
    private fun defaultName(@StringRes id: Int): String = AppLanguage.wrap(getApplication()).getString(id)

    private fun upsertSource(src: SavedSource): Int {
        val list = _state.value.sources.toMutableList()
        val existing = list.indexOfFirst { it.location == src.location && it.username == src.username }
        val idx = if (existing >= 0) {
            list[existing] = src
            existing
        } else {
            list.add(src)
            list.lastIndex
        }
        saveSources(list)
        _state.update { it.copy(sources = list) }
        return idx
    }

    private fun loadSavedSources(): List<SavedSource> {
        val raw = prefs.getString("sources_json", null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SavedSource(
                        name = o.optString("name", "Playlist"),
                        location = o.optString("location", ""),
                        isXtream = o.optBoolean("is_xtream", false),
                        username = o.optString("username", ""),
                        password = o.optString("password", ""),
                        isFile = o.optBoolean("is_file", false),
                    )
                )
            }
        }
    }

    private fun saveSources(sources: List<SavedSource>) {
        val arr = JSONArray()
        for (s in sources) {
            arr.put(JSONObject().apply {
                put("name", s.name)
                put("location", s.location)
                put("is_xtream", s.isXtream)
                put("username", s.username)
                put("password", s.password)
                put("is_file", s.isFile)
            })
        }
        prefs.edit().putString("sources_json", arr.toString()).apply()
    }

    private fun loadResumePositions(): Map<String, Long> {
        val raw = prefs.getString("resume_positions_json", null) ?: return emptyMap()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, Long>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optLong(k, 0L)
            if (v >= 5_000L) out[k] = v
        }
        return out
    }

    private fun persistResumePositions(map: Map<String, Long>) {
        val obj = JSONObject()
        // New positions are added at the end, so the last ones are the newest.
        for ((k, v) in map.entries.toList().takeLast(MAX_RESUME_POSITIONS)) {
            obj.put(k, v)
        }
        prefs.edit().putString("resume_positions_json", obj.toString()).apply()
    }
}
