package org.arcmediaserver.android.ui.mobile

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.HlsSegmentFormat
import com.google.android.gms.cast.HlsVideoSegmentFormat
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.MediaTrack
import com.google.android.gms.cast.TextTrackStyle
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.cast.framework.media.NotificationOptions
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.arcmediaserver.android.data.ArcApi
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.PlaybackRequest
import org.arcmediaserver.android.data.ProgressReport
import org.arcmediaserver.android.playback.CastPlan
import org.arcmediaserver.android.ui.components.UiError
import org.arcmediaserver.android.ui.components.toUiError
import org.arcmediaserver.android.ui.player.CastStart
import kotlin.coroutines.resume

/**
 * The Cast SDK's settings (named in the manifest): Google's Default Media Receiver, which plays
 * what Arc sends as it is, and a notification that opens the app. Google's SDK isn't open source;
 * LICENSE-EXCEPTION.md allows linking with it.
 */
class ArcCastOptions : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
        .setCastMediaOptions(
            CastMediaOptions.Builder()
                .setNotificationOptions(NotificationOptions.Builder().setTargetActivityClassName("org.arcmediaserver.android.MainActivity").build())
                .build(),
        )
        .setStopReceiverApplicationWhenEndingSession(true)
        .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/** The Cast SDK, once; null where the phone has no Google Play services (casting then never shows). */
internal object ArcCast {
    private var tried = false
    private var shared: CastContext? = null

    fun context(context: Context): CastContext? {
        if (!tried) {
            tried = true
            shared = try {
                @Suppress("DEPRECATION")
                CastContext.getSharedInstance(context.applicationContext)
            } catch (e: Exception) {
                ArcLog.Android.info("casting: unavailable on this device (${e.javaClass.simpleName})")
                null
            } catch (e: LinkageError) {
                null
            }
        }
        return shared
    }
}

/** A Chromecast on this network, for the picker. */
data class CastDevice(val id: String, val name: String, val description: String?)

/**
 * The Chromecasts on this network, looked for while the player is open (as Plex's cast button),
 * and whether one is connected. Picking one connects it; the player then plays there.
 */
@Stable
internal class CastDevices(context: Context, val castContext: CastContext) {
    private val router = MediaRouter.getInstance(context)
    private val selector = MediaRouteSelector.Builder()
        .addControlCategory(CastMediaControlIntent.categoryForCast(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
        .build()
    private var routes: List<MediaRouter.RouteInfo> = emptyList()
    var devices by mutableStateOf<List<CastDevice>>(emptyList())
        private set
    var connected by mutableStateOf(castContext.sessionManager.currentCastSession?.isConnected == true)
        private set
    /** Called when a Chromecast connects (picked here, or from elsewhere). */
    var onConnected: (() -> Unit)? = null
    /** Called when the Chromecast disconnects. */
    var onDisconnected: (() -> Unit)? = null

    private val routerCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refresh()
    }

    private val sessions = object : SessionManagerListener<CastSession> {
        override fun onSessionStarted(session: CastSession, sessionId: String) = up()
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = up()
        override fun onSessionEnded(session: CastSession, error: Int) = down()
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            ArcLog.Android.warn("casting: couldn't connect to the Chromecast ($error)")
            connected = false
        }
        override fun onSessionResumeFailed(session: CastSession, error: Int) { connected = false }
        override fun onSessionSuspended(session: CastSession, reason: Int) {}
        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
    }

    private fun up() {
        connected = true
        onConnected?.invoke()
    }

    private fun down() {
        if (!connected) return
        connected = false
        onDisconnected?.invoke()
    }

    private fun refresh() {
        routes = router.routes.filter { it.isEnabled && !it.isDefaultOrBluetooth && it.matchesSelector(selector) }
        devices = routes.map { CastDevice(it.id, it.name, it.description?.takeIf(String::isNotBlank)) }
    }

    fun start() {
        router.addCallback(selector, routerCallback, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY)
        castContext.sessionManager.addSessionManagerListener(sessions, CastSession::class.java)
        connected = castContext.sessionManager.currentCastSession?.isConnected == true
        refresh()
    }

    fun stop() {
        router.removeCallback(routerCallback)
        castContext.sessionManager.removeSessionManagerListener(sessions, CastSession::class.java)
    }

    /** Connects to [device]; casting starts once it has (onConnected). */
    fun pick(device: CastDevice) {
        val route = routes.firstOrNull { it.id == device.id } ?: return
        ArcLog.Android.info("casting: connecting to a Chromecast")
        router.selectRoute(route)
    }
}

/** The Chromecasts, while [enabled] (not in Watch Together, not a download); null without the Cast SDK. */
@Composable
internal fun rememberCastDevices(enabled: Boolean): CastDevices? {
    if (LocalInspectionMode.current) return null
    val context = LocalContext.current
    val devices = remember { ArcCast.context(context)?.let { runCatching { CastDevices(context.applicationContext, it) }.getOrNull() } }
    DisposableEffect(devices, enabled) {
        if (devices != null && enabled) devices.start()
        onDispose { if (devices != null && enabled) devices.stop() }
    }
    return devices?.takeIf { enabled }
}

/** Something that stopped the Chromecast playing. */
sealed interface CastProblem {
    /** Arc only listens on its own computer, so the device can't reach it. */
    data object LocalOnly : CastProblem
    data object Lost : CastProblem
    /** The device refused what it was sent. */
    data class Refused(val code: Int) : CastProblem
    data class Failed(val error: UiError) : CastProblem
}

data class CastUiState(
    val device: String? = null,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val paused: Boolean = false,
    val busy: Boolean = true,
    val problem: CastProblem? = null,
    /** The device couldn't play the original, so Arc converts for it. */
    val fellBack: Boolean = false,
)

/**
 * Plays a title on the connected Chromecast, as the web's Cast.tsx: Arc's playback decision for
 * what Chromecasts play, a cast link for the stream (and a WebVTT subtitle file the device shows
 * itself), progress saved every 10 seconds, a converted stream started again to seek. The original
 * is tried first; a device that refuses it gets what every Chromecast plays (H.264 or VP9, up to
 * 1080p), and that's remembered for it. All on the main thread, as the Cast SDK wants.
 */
internal class CastSender(
    private val api: ArcApi,
    private val castContext: CastContext,
    private val memory: SharedPreferences,
    private val scope: CoroutineScope,
    private val appScope: CoroutineScope,
    private val start: CastStart,
    private val title: String,
    private val subtitle: String?,
    /** Casting ended (Stop Casting, or the device went away): play here again from there. */
    private val onEnd: (Long) -> Unit,
) {
    private val log = ArcLog.Android
    private val _state = MutableStateFlow(CastUiState(positionMs = start.atMs, durationMs = start.durationMs))
    val state: StateFlow<CastUiState> = _state

    private var generation = 0
    private var job: Job? = null
    private var ticker: Job? = null
    private var session: String? = null
    private var offset = 0L
    private var direct = false
    private var quality = CastPlan.Quality.Original
    private var startedAt: Long? = null
    private var played = false
    private var ended = false
    private var client: RemoteMediaClient? = null
    private var pos = start.atMs

    private val progress = RemoteMediaClient.ProgressListener { progressMs, _ -> onProgress(progressMs) }
    private val status = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() = onStatus()
    }

    private fun deviceName(): String = castContext.sessionManager.currentCastSession?.castDevice?.friendlyName ?: "Chromecast"
    private fun remembered(name: String): CastPlan.Quality? = memory.getString(KEY + name, null)?.let { v -> CastPlan.Quality.entries.firstOrNull { it.name == v } }
    private fun remember(name: String, q: CastPlan.Quality) = memory.edit().putString(KEY + name, q.name).apply()

    fun begin() {
        startAt(start.atMs)
        ticker = scope.launch {
            while (true) {
                delay(REPORT_EVERY_MS)
                val s = _state.value
                if (ended) break
                if (s.durationMs > 0 && !s.busy) {
                    val report = ProgressReport(pos.coerceIn(0, s.durationMs), s.durationMs, if (s.paused) "paused" else "playing")
                    runCatching { api.reportProgress(start.itemId, report) }.onFailure { log.debug("casting: saving progress failed: ${it.javaClass.simpleName}") }
                }
                session?.let { sid -> runCatching { api.pingTranscode(sid) } }
            }
        }
    }

    /** Starts (or starts again, to seek in a converted stream, or at [fallback] quality) on the device. */
    fun startAt(atMs: Long, fallback: Boolean = false) {
        val run = ++generation
        job?.cancel()
        job = scope.launch {
            _state.update { it.copy(busy = true, problem = null) }
            var owned: String? = null
            try {
                session?.let { old -> session = null; runCatching { api.stopTranscode(old) } }
                if (run != generation) return@launch
                val name = deviceName()
                quality = if (fallback) CastPlan.Quality.Basic else remembered(name) ?: CastPlan.Quality.Original
                startedAt = null
                played = false
                val plan = api.startPlayback(
                    start.itemId,
                    PlaybackRequest(CastPlan.caps(quality), startMs = atMs, fileId = start.fileId, audioStream = start.audioStream, burnSubtitle = start.burnSubtitle),
                )
                owned = plan.sessionId
                if (run != generation) { release(owned); return@launch }
                val link = api.castLink(plan.url)
                // The device shows text subtitles itself, timed to the stream it plays.
                val vtt = start.text?.let { api.castLink(CastPlan.subtitlePath(start.itemId, it.id, plan, start.textShiftMs)).url }
                if (run != generation) { release(owned); return@launch }
                if (link.localOnly) throw Problem(CastProblem.LocalOnly)
                offset = CastPlan.offsetMs(plan)
                direct = !plan.hls
                session = plan.sessionId
                _state.update { it.copy(durationMs = plan.durationMs, device = name) }
                val cast = castContext.sessionManager.currentCastSession ?: throw Problem(CastProblem.Lost)
                val remote = cast.remoteMediaClient ?: throw Problem(CastProblem.Lost)
                follow(remote)
                val info = MediaInfo.Builder(link.url)
                    .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                    .setContentType(CastPlan.contentType(plan))
                    .setMetadata(MediaMetadata(MediaMetadata.MEDIA_TYPE_GENERIC).apply {
                        putString(MediaMetadata.KEY_TITLE, title)
                        subtitle?.let { putString(MediaMetadata.KEY_SUBTITLE, it) }
                    })
                    .apply {
                        if (plan.hls) {
                            setHlsSegmentFormat(HlsSegmentFormat.FMP4)
                            setHlsVideoSegmentFormat(HlsVideoSegmentFormat.FMP4)
                        }
                        val text = start.text
                        if (vtt != null && text != null) {
                            setMediaTracks(listOf(
                                MediaTrack.Builder(1, MediaTrack.TYPE_TEXT)
                                    .setContentId(vtt)
                                    .setContentType("text/vtt")
                                    .setSubtype(MediaTrack.SUBTYPE_SUBTITLES)
                                    .setName(text.title ?: text.language ?: "")
                                    .apply { text.language?.let { setLanguage(it) } }
                                    .build(),
                            ))
                            setTextTrackStyle(TextTrackStyle().apply {
                                foregroundColor = 0xFFFFFFFF.toInt()
                                backgroundColor = 0x00000000
                                edgeType = TextTrackStyle.EDGE_TYPE_DROP_SHADOW
                                edgeColor = 0xCC000000.toInt()
                            })
                        }
                    }
                    .build()
                val request = MediaLoadRequestData.Builder()
                    .setMediaInfo(info)
                    .setAutoplay(true)
                    .setCurrentTime(CastPlan.startMs(plan, atMs))
                    .apply { if (vtt != null) setActiveTrackIds(longArrayOf(1)) }
                    .build()
                val result = suspendCancellableCoroutine { cont ->
                    remote.load(request).setResultCallback { cont.resume(it) }
                }
                if (run != generation) return@launch
                if (!result.status.isSuccess) throw Problem(CastProblem.Refused(result.status.statusCode), loadFailed = true)
                log.info("casting: playing on the Chromecast (${if (plan.method == "direct") "directly" else plan.method}, ${quality.name.lowercase()})")
                _state.update { it.copy(busy = false) }
            } catch (e: CancellationException) {
                owned?.let { sid -> appScope.launch { runCatching { api.stopTranscode(sid) } } }
                throw e
            } catch (e: Exception) {
                release(owned)
                if (session == owned) session = null
                if (run != generation) return@launch
                // The device refused the original: try what every Chromecast plays.
                if (e is Problem && e.loadFailed && quality == CastPlan.Quality.Original) {
                    fallBack(atMs)
                    return@launch
                }
                val problem = (e as? Problem)?.problem ?: CastProblem.Failed(e.toUiError())
                log.warn("casting: couldn't play on the Chromecast (${when (problem) {
                    is CastProblem.Refused -> "refused ${problem.code}"
                    is CastProblem.Failed -> e.javaClass.simpleName
                    else -> problem.javaClass.simpleName
                }})")
                _state.update { it.copy(busy = false, problem = problem) }
            }
        }
    }

    private suspend fun release(sid: String?) {
        if (sid != null) runCatching { api.stopTranscode(sid) }
    }

    private fun fallBack(atMs: Long) {
        val name = deviceName()
        log.info("casting: the Chromecast couldn't play the original; Arc converts for it")
        remember(name, CastPlan.Quality.Basic)
        _state.update { it.copy(fellBack = true) }
        startAt(atMs, fallback = true)
    }

    private fun follow(remote: RemoteMediaClient) {
        if (client === remote) return
        client?.let { it.removeProgressListener(progress); it.unregisterCallback(status) }
        client = remote
        remote.addProgressListener(progress, 1_000)
        remote.registerCallback(status)
    }

    private fun onProgress(deviceMs: Long) {
        val remote = client ?: return
        if (!remote.hasMediaSession() || _state.value.busy) return
        pos = offset + deviceMs.coerceAtLeast(0)
        _state.update { it.copy(positionMs = pos) }
        // A few seconds played at the original quality: the device handles it.
        val began = startedAt ?: deviceMs.also { startedAt = it }
        if (deviceMs - began >= 1_000) played = true
        if (quality == CastPlan.Quality.Original && deviceMs - began >= CastPlan.PROVEN_MS) {
            val name = deviceName()
            if (remembered(name) != CastPlan.Quality.Original) remember(name, CastPlan.Quality.Original)
        }
    }

    private fun onStatus() {
        val remote = client ?: return
        _state.update { it.copy(paused = remote.isPaused) }
        // Stopped with an error before playing at the original quality: it can't decode it.
        val media = remote.mediaStatus ?: return
        if (quality == CastPlan.Quality.Original && !played && !_state.value.busy &&
            media.playerState == MediaStatus.PLAYER_STATE_IDLE && media.idleReason == MediaStatus.IDLE_REASON_ERROR
        ) {
            ++generation
            fallBack(pos)
        }
    }

    fun togglePlay() {
        client?.togglePlayback()
    }

    fun seekTo(ms: Long) {
        val at = CastPlan.clampSeek(ms, _state.value.durationMs)
        pos = at
        _state.update { it.copy(positionMs = at) }
        val remote = client
        if (direct && remote != null && remote.hasMediaSession() && !_state.value.busy) {
            remote.seek(MediaSeekOptions.Builder().setPosition(at).build())
        } else {
            startAt(at) // a converted stream starts again from there
        }
    }

    fun seekBy(deltaMs: Long) = seekTo(pos + deltaMs)

    fun retry() = startAt(pos)

    /** Stop Casting: the device stops, and the title carries on here from where it got to. */
    fun stop() {
        if (ended) return
        finish()
        _state.update { it.copy(busy = true) }
        val owned = session
        session = null
        castContext.sessionManager.endCurrentSession(true)
        val at = pos
        val duration = _state.value.durationMs
        log.info("casting: stopped casting")
        scope.launch {
            // Let the device's stream go before this phone asks for one of its own.
            release(owned)
            if (duration > 0) runCatching { api.reportProgress(start.itemId, ProgressReport(at.coerceIn(0, duration), duration, "paused")) }
            onEnd(at)
        }
    }

    /** The Chromecast went away (switched off, or disconnected elsewhere). */
    fun disconnected() {
        if (ended) return
        finish()
        val owned = session
        session = null
        val at = pos
        log.info("casting: the Chromecast disconnected")
        scope.launch {
            release(owned)
            onEnd(at)
        }
    }

    /** The player closed while casting: casting stops too, as the web's. */
    fun close() {
        if (ended) return
        finish()
        val owned = session
        session = null
        val at = pos
        val duration = _state.value.durationMs
        appScope.launch {
            release(owned)
            if (duration > 0) runCatching { api.reportProgress(start.itemId, ProgressReport(at.coerceIn(0, duration), duration, "stopped")) }
        }
        runCatching { castContext.sessionManager.endCurrentSession(true) }
        log.info("casting: closed the player, so casting stopped")
    }

    private fun finish() {
        ended = true
        ++generation
        job?.cancel()
        ticker?.cancel()
        client?.let { it.removeProgressListener(progress); it.unregisterCallback(status) }
        client = null
    }

    private class Problem(val problem: CastProblem, val loadFailed: Boolean = false) : Exception()

    companion object {
        private const val KEY = "quality:"
        private const val REPORT_EVERY_MS = 10_000L

        fun memory(context: Context): SharedPreferences = context.getSharedPreferences("arc-cast", Context.MODE_PRIVATE)
    }
}
