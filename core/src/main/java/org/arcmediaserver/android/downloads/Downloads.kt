package org.arcmediaserver.android.downloads

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.arcmediaserver.android.data.ApiException
import org.arcmediaserver.android.data.ArcApi
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.DownloadManifest
import org.arcmediaserver.android.data.DownloadQuality
import org.arcmediaserver.android.data.Item
import org.arcmediaserver.android.data.MediaFile
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Downloads on this device (docs/DOWNLOADS-OFFLINE-API.md, "Client integration"): Arc is asked to
 * prepare each one, the app waits for it, reads its manifest, fetches its files one at a time
 * (Arc allows one transfer per profile and device), checks them and keeps them. Once a download
 * is complete Arc is told to let its copy go; the files here stay until they're deleted here.
 *
 * Only the signed-in server and profile's downloads are worked on and shown. Watching one keeps its
 * resume point here: Arc has no way yet to take offline progress, so none is sent.
 */
class Downloads(
    val store: DownloadStore,
    private val api: () -> ArcApi?,
    private val scope: CoroutineScope,
    /** The signed-in server (its address) and profile, or nulls. */
    private val current: () -> Pair<String?, String?>,
    private val freeBytes: (File) -> Long = { it.usableSpace },
    /** Download Quality (Settings): "original" or a preset id. */
    private val chosenQuality: () -> String = { org.arcmediaserver.android.data.SessionStore.ORIGINAL },
    private val log: ArcLog = ArcLog.Android,
    private val now: () -> Long = System::currentTimeMillis,
    /** Waits between asking whether Arc has finished preparing, longest last. */
    private val pollMs: List<Long> = listOf(2_000, 3_000, 5_000, 8_000, 15_000),
) {
    val all: StateFlow<List<LocalDownload>> get() = store.all

    private val _busy = MutableStateFlow(false)
    /** Whether a download is being worked on now (the phone keeps a notification up meanwhile). */
    val busy: StateFlow<Boolean> = _busy

    private val _running = MutableStateFlow<String?>(null)
    /** The download being worked on now. */
    val running: StateFlow<String?> = _running

    private val _access = MutableStateFlow<DownloadAccess?>(null)
    /** Whether this profile may download from this server, as last asked; null until then. */
    val access: StateFlow<DownloadAccess?> = _access

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var worker: Job? = null
    @Volatile private var job: Job? = null

    /** The signed-in profile's downloads, newest first. */
    fun mine(list: List<LocalDownload> = all.value): List<LocalDownload> {
        val (server, profile) = current()
        return list.filter { it.inScope(server, profile) }.sortedByDescending { it.createdAt }
    }

    /** This profile's download of [itemId], if it has one. */
    fun of(itemId: String, list: List<LocalDownload> = all.value): LocalDownload? = mine(list).firstOrNull { it.itemId == itemId }

    /** Asks Arc once per profile whether it can download (and which smaller copies it makes). */
    suspend fun checkAccess(): DownloadAccess? {
        _access.value?.let { return it }
        val api = api() ?: return null
        val caps = try {
            api.capabilities()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.debug("downloads: capabilities unavailable (${e.javaClass.simpleName})")
            return null
        }
        return DownloadAccess(caps.usable("downloads_original"), caps.usable("downloads_converted"), caps.downloadQualities).also { _access.value = it }
    }

    /** A different profile: ask again. */
    fun forgetAccess() {
        _access.value = null
    }

    /**
     * Downloads [item] at the profile's Download Quality (the original, unless Arc makes smaller
     * copies and the file is bigger than the preset). Null when it can't be downloaded here.
     */
    fun download(item: Item, file: MediaFile? = item.files.firstOrNull(::downloadable)): LocalDownload? {
        val a = _access.value ?: return null
        if (file == null || !a.any) return null
        var quality = qualityFor(chosenQuality(), a.qualities, a.converted, file)
        // A server that only makes smaller copies: the largest.
        if (quality == null && !a.original) quality = a.qualities.firstOrNull()?.id ?: return null
        return add(item, file, quality)
    }

    /**
     * Downloads [item], reading its files from Arc first when the list it came from didn't carry
     * them (a season's episodes). Null when it can't be downloaded.
     */
    suspend fun downloadTitle(item: Item): LocalDownload? {
        of(item.id)?.let { return it }
        val full = if (item.files.any(::downloadable)) item else api()?.let { runCatching { it.item(item.id) }.getOrNull() } ?: return null
        return download(full)
    }

    /** Downloads each of [items] not already downloaded (a season); how many were added. */
    suspend fun downloadAll(items: List<Item>): Int {
        var added = 0
        for (item in items.filter { it.playable && it.available && of(it.id) == null }) {
            if (downloadTitle(item) != null) added++
        }
        return added
    }

    /** Starts working through the queue (once; again after the app restarts). */
    fun start() {
        if (worker?.isActive == true) return
        worker = scope.launch { work() }
    }

    /** Something changed (a profile, the connection): look at the queue again. */
    fun kick(stopRunning: Boolean = false) {
        if (stopRunning) job?.cancel()
        wake.trySend(Unit)
    }

    /**
     * Queues [item]'s [file]: the original, or a smaller copy at [quality]. Already downloaded (or
     * downloading) for this profile, it's left as it is.
     */
    fun add(item: Item, file: MediaFile, quality: String?): LocalDownload? {
        val (server, profile) = current()
        if (server == null || profile == null) return null
        of(item.id)?.let { return it }
        val d = LocalDownload(
            key = UUID.randomUUID().toString(),
            server = server,
            profileId = profile,
            itemId = item.id,
            fileId = file.id,
            quality = quality,
            kind = item.kind,
            title = item.title,
            year = item.year,
            overview = item.overview,
            seriesId = item.parentId.takeIf { item.isEpisode },
            seriesTitle = item.seriesTitle,
            season = item.seasonNumber,
            episode = item.episodeNumber,
            durationMs = file.durationMs,
            poster = item.images?.primary,
            positionMs = item.resumeMs,
            createdAt = now(),
        )
        store.add(d)
        log.info("downloads: queued a ${item.kind} (${quality ?: "original"})")
        kick()
        return d
    }

    fun pause(key: String) {
        store.update(key) { it.copy(paused = true) }
        if (_running.value == key) job?.cancel()
        kick()
    }

    fun resume(key: String) {
        store.update(key) { it.copy(paused = false) }
        kick()
    }

    /** A failed download, tried again from the start (a new request to Arc). */
    fun retry(key: String) {
        val d = store.get(key) ?: return
        d.downloadId?.let { release(it) }
        store.folder(key).deleteRecursively()
        store.update(key) { it.restarted() }
        kick()
    }

    /** Deletes the download from this device (and lets Arc forget it, if it still has it). */
    fun delete(key: String) {
        val d = store.get(key) ?: return
        if (_running.value == key) job?.cancel()
        store.remove(key)
        d.downloadId?.takeIf { d.state != DownloadState.Available }?.let { release(it) }
        log.info("downloads: deleted one (${d.state.name.lowercase()})")
        kick()
    }

    /**
     * Deletes every download of the signed-in profile (before signing out), letting Arc forget
     * the unfinished ones while the device can still ask it to (a few seconds at most).
     */
    suspend fun deleteMine() {
        val gone = mine()
        val api = api()
        gone.forEach { d ->
            if (_running.value == d.key) job?.cancel()
            store.remove(d.key)
        }
        log.info("downloads: deleted ${gone.size} on signing out")
        val unfinished = gone.filter { it.state != DownloadState.Available }.mapNotNull { it.downloadId }
        if (api != null && unfinished.isNotEmpty()) {
            withTimeoutOrNull(3_000) { unfinished.forEach { id -> runCatching { api.releaseDownload(id) } } }
        }
        kick()
    }

    /** Where it was stopped, and whether it was finished, on this device. */
    fun savePosition(key: String, positionMs: Long, played: Boolean) {
        store.update(key) { it.copy(positionMs = if (played) 0 else positionMs, played = played || (it.played && positionMs == 0L)) }
    }

    fun markPlayed(key: String, played: Boolean) {
        store.update(key) { it.copy(played = played, positionMs = 0) }
    }

    /** A downloaded file's address for the player or a picture. */
    fun fileOf(d: LocalDownload, asset: LocalAsset): File = store.file(d, asset)

    private fun release(id: String) {
        val api = api() ?: return
        scope.launch { runCatching { api.releaseDownload(id) }.onFailure { log.debug("downloads: releasing one failed (${it.javaClass.simpleName})") } }
    }

    // --- the queue ---

    private suspend fun work() {
        while (true) {
            val next = mine().sortedBy { it.createdAt }.firstOrNull { it.active && !it.paused }
            val api = api()
            if (next == null || api == null) {
                _busy.value = false
                wake.receive()
                continue
            }
            _busy.value = true
            _running.value = next.key
            val j = scope.launch { process(api, next.key) }
            job = j
            j.join()
            job = null
            _running.value = null
        }
    }

    /** A pause between tries that ends early when something changes ([kick]). */
    private suspend fun rest(ms: Long) {
        if (ms <= 0) return
        withTimeoutOrNull(ms) { wake.receive() }
    }

    private var failures = 0

    private suspend fun process(api: ArcApi, key: String) {
        try {
            prepare(api, key)?.let { manifest -> takeManifest(key, manifest) }
            val d = store.get(key) ?: return
            if (d.state == DownloadState.Failed) return
            fetchAll(api, d)
            failures = 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            when {
                e.status == 422 -> fail(key, "not_downloadable")
                e.status == 401 || e.status == 403 -> fail(key, "not_allowed")
                // Arc no longer knows it (a new sign-in, a restore): asked for again, afresh.
                e.status == 404 || e.status == 409 -> again(key)
                else -> waitForServer(key, retryAfter = if (e.status == 429 || e.status == 503) 3_000 else null)
            }
        } catch (e: IOException) {
            waitForServer(key, retryAfter = null)
        }
    }

    /** Asks Arc for the download (once) and waits for it to be ready; its manifest, or null if it failed. */
    private suspend fun prepare(api: ArcApi, key: String): DownloadManifest? {
        var d = store.get(key) ?: return null
        if (d.assets.isNotEmpty() && d.revision != null) return null
        if (d.downloadId == null) {
            val info = api.createDownload(d.itemId, d.fileId, d.quality, d.requestKey)
            d = store.update(key) { it.copy(downloadId = info.id, state = DownloadState.Preparing, preparePercent = info.progressPercent, waiting = false) } ?: return null
            log.info("downloads: Arc is preparing one (${d.quality ?: "original"})")
        }
        val id = d.downloadId ?: return null
        var step = 0
        val started = now()
        while (true) {
            val info = api.download(id)
            when (info.state) {
                "ready" -> break
                "failed" -> {
                    fail(key, info.reasonCode ?: "failed")
                    return null
                }
                else -> {
                    store.update(key, persist = false) { it.copy(state = DownloadState.Preparing, preparePercent = info.progressPercent, waiting = false) }
                    rest(pollMs[step.coerceAtMost(pollMs.size - 1)])
                    step++
                }
            }
        }
        log.info("downloads: ready on Arc after ${(now() - started) / 1000} s")
        return api.downloadManifest(id)
    }

    private fun takeManifest(key: String, m: DownloadManifest) {
        var subtitles = 0
        val assets = m.assets.filter { it.size > 0 && it.sha256.isNotBlank() }.map { a ->
            val name = when (a.role) {
                LocalDownload.SUBTITLE -> "subtitle-${subtitles++}"
                else -> a.role.filter { it.isLetterOrDigit() }.ifEmpty { "file" }
            } + extensionFor(a.mediaType, m.item.container.takeIf { a.role == LocalDownload.MEDIA })
            LocalAsset(a.id, a.role, a.url, a.mediaType, a.size, a.sha256, a.language, a.forced, a.hearingImpaired, file = name)
        }
        store.update(key) {
            it.copy(
                state = DownloadState.Downloading,
                revision = m.revision,
                assets = assets,
                bytesTotal = assets.sumOf { a -> a.size },
                bytesDone = 0,
                preparePercent = null,
                // What it is, as Arc prepared it (fixed for this download).
                title = m.item.title.ifBlank { it.title },
                kind = m.item.kind.ifBlank { it.kind },
                overview = m.item.overview ?: it.overview,
                year = m.item.year ?: it.year,
                seriesId = m.item.seriesId ?: it.seriesId,
                seriesTitle = m.item.seriesTitle ?: it.seriesTitle,
                season = m.item.season ?: it.season,
                episode = m.item.episode ?: it.episode,
                durationMs = m.item.durationMs.takeIf { d -> d > 0 } ?: it.durationMs,
            )
        }
        if (assets.none { it.role == LocalDownload.MEDIA }) fail(key, "bundle_unavailable")
    }

    private suspend fun fetchAll(api: ArcApi, start: LocalDownload) {
        var d = start
        // Room for what's still to come, and a little over.
        val left = d.assets.filterNot { it.done }.sumOf { a -> a.size - File(store.file(d, a).path + ".part").let { if (it.exists()) it.length() else 0 } }
        if (freeBytes(store.root.also { it.mkdirs() }) < left + RESERVE) {
            fail(d.key, "no_space")
            return
        }
        val started = now()
        for (asset in d.assets) {
            if (asset.done) continue
            val before = d.assets.filter { it.done }.sumOf { it.size }
            var lastSaved = 0L
            var lastShown = 0L
            val transfer = AssetTransfer(
                open = { url, from -> api.openAsset(url, from) },
                onBytes = { got ->
                    val t = now()
                    if (t - lastShown >= 250) {
                        lastShown = t
                        val persist = t - lastSaved >= 5_000
                        if (persist) lastSaved = t
                        store.update(d.key, persist) { it.copy(bytesDone = before + got, waiting = false) }
                    }
                },
                onVerifying = { if (asset.role == LocalDownload.MEDIA) store.update(d.key, persist = false) { it.copy(state = DownloadState.Verifying) } },
            )
            while (true) {
                when (val r = transfer.fetch(asset, store.file(d, asset))) {
                    TransferResult.Done -> break
                    is TransferResult.Retry -> rest(r.afterMs)
                    TransferResult.Stale -> { again(d.key); return }
                    is TransferResult.Refused -> { fail(d.key, "not_allowed"); return }
                    TransferResult.Mismatch -> { fail(d.key, "digest_mismatch"); return }
                    TransferResult.NoSpace -> { fail(d.key, "no_space"); return }
                }
            }
            d = store.update(d.key) { it.copy(assets = it.assets.map { a -> if (a.id == asset.id) a.copy(done = true) else a }, bytesDone = before + asset.size, state = DownloadState.Downloading) } ?: return
        }
        store.update(d.key) { it.copy(state = DownloadState.Available, waiting = false, problem = null, bytesDone = it.bytesTotal) }
        log.info("downloads: one is on this device (${d.bytesTotal / 1_000_000} MB in ${(now() - started) / 1000} s)")
        // Arc keeps its copy until it's let go (a smaller copy takes room on the server).
        d.downloadId?.let { release(it) }
    }

    private fun fail(key: String, reason: String) {
        log.warn("downloads: one failed ($reason)")
        store.update(key) { it.copy(state = DownloadState.Failed, problem = reason, waiting = false) }
    }

    /** Arc no longer has this download: ask for it again, once; a second time it fails. */
    private fun again(key: String) {
        val d = store.get(key) ?: return
        if (d.attempt >= 1 && d.state != DownloadState.Queued) {
            fail(key, "gone")
            return
        }
        log.info("downloads: Arc no longer has one; asking again")
        d.downloadId?.let { release(it) }
        store.folder(key).deleteRecursively()
        store.update(key) { it.restarted() }
    }

    /** No answer from Arc: shown as waiting for the connection, tried again later. */
    private suspend fun waitForServer(key: String, retryAfter: Long?) {
        failures++
        if (failures == 1) log.info("downloads: can't reach Arc; waiting")
        store.update(key, persist = false) { it.copy(waiting = true) }
        rest(retryAfter ?: (5_000L shl (failures - 1).coerceAtMost(4)).coerceAtMost(60_000))
    }

    companion object {
        /** Left free beside a download, so the phone isn't filled to the last byte. */
        const val RESERVE = 256L * 1024 * 1024

        /** The file's extension, from its type (or the media's container). */
        fun extensionFor(mediaType: String, container: String?): String = when (mediaType.substringBefore(';').trim().lowercase()) {
            "video/mp4" -> ".mp4"
            "video/x-matroska", "video/matroska" -> ".mkv"
            "video/webm" -> ".webm"
            "video/quicktime" -> ".mov"
            "video/mp2t" -> ".ts"
            "video/x-msvideo" -> ".avi"
            "application/x-subrip" -> ".srt"
            "text/vtt" -> ".vtt"
            "image/jpeg" -> ".jpg"
            "image/png" -> ".png"
            "image/webp" -> ".webp"
            else -> container?.substringBefore(',')?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it.all(Char::isLetterOrDigit) }?.let { ".$it" } ?: ""
        }

        /**
         * The preset to ask Arc for: the profile's Download Quality when Arc can make smaller copies
         * and the file is bigger than the preset (a smaller copy of a smaller file gains nothing);
         * otherwise the original (null).
         */
        fun qualityFor(chosen: String, presets: List<DownloadQuality>, converted: Boolean, file: MediaFile): String? {
            if (!converted || chosen == org.arcmediaserver.android.data.SessionStore.ORIGINAL) return null
            val preset = presets.firstOrNull { it.id == chosen } ?: return null
            val height = file.streams.firstOrNull { it.kind == "video" }?.height ?: 0
            val kbps = file.bitrate / 1000
            val bigger = (height > 0 && height > preset.maxHeight) || (kbps > 0 && kbps > preset.videoKbps * 5 / 4)
            return if (bigger || (height == 0 && kbps == 0L)) preset.id else null
        }

        /** A file this device can download: one part, there on Arc. */
        fun downloadable(file: MediaFile): Boolean = !file.missing && file.part == 0
    }
}

/** What this profile may download: the original, smaller copies (at [qualities]), or neither. */
data class DownloadAccess(val original: Boolean, val converted: Boolean, val qualities: List<DownloadQuality>) {
    val any: Boolean get() = original || (converted && qualities.isNotEmpty())
}

/** Starts again: a new request to Arc (a new key), nothing fetched yet. */
private fun LocalDownload.restarted() = copy(
    state = DownloadState.Queued,
    attempt = attempt + 1,
    downloadId = null,
    revision = null,
    assets = emptyList(),
    bytesDone = 0,
    bytesTotal = 0,
    preparePercent = null,
    problem = null,
    waiting = false,
)
