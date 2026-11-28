package org.arcmediaserver.android.ui.player

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import io.github.peerless2012.ass.media.kt.withAssSupport
import java.util.Locale
import org.arcmediaserver.android.R
import org.arcmediaserver.android.data.AudioTrack
import org.arcmediaserver.android.data.Chapter
import org.arcmediaserver.android.data.Marker
import org.arcmediaserver.android.data.PlaybackPlan
import org.arcmediaserver.android.data.SubtitleTrack
import org.arcmediaserver.android.data.Version
import org.arcmediaserver.android.playback.PlayerOsd
import org.arcmediaserver.android.playback.sameLanguage
import org.arcmediaserver.android.ui.details.clock

/** The player's menus, as the web player's: each opens as a panel at the right. */
enum class PlayerMenu { None, Playback, Audio, Subtitles, SubtitleTiming, Version, Quality, Chapters, Speed, Info, Together }

/** "+0.5", "-1.5" or "0.0": a subtitle offset in seconds, signed, one decimal (the web's). */
/**
 * A subtitle timing offset in seconds, signed as every Arc app writes it (arc-media-server#479):
 * "+1.5", "\u22120.5" (a true minus sign, U+2212) and "0.0". The strings add the "s" with no space.
 */
fun timingSeconds(offsetMs: Long): String {
    val sign = when {
        offsetMs > 0 -> "+"
        offsetMs < 0 -> "\u2212"
        else -> ""
    }
    return sign + String.format(java.util.Locale.ROOT, "%.1f", kotlin.math.abs(offsetMs) / 1000.0)
}

/** Quality limits the player offers (kbit/s), as web/src/lib/playback.ts `qualities`. */
val qualities = listOf(20000, 12000, 8000, 4000, 3000, 2000, 1500, 720)

val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/** e.g. "4 Mbps 720p" or "720 kbps 360p" (web qualityName). */
fun qualityName(kbps: Int): String {
    val height = when {
        kbps >= 8000 -> 1080
        kbps >= 2000 -> 720
        kbps >= 1500 -> 480
        else -> 360
    }
    val rate = if (kbps >= 1000) "${if (kbps % 1000 == 0) (kbps / 1000).toString() else (kbps / 1000.0).toString()} Mbps" else "$kbps kbps"
    return "$rate ${height}p"
}

/**
 * The video, with the profile's subtitle style and libass for ASS/SSA, and the text subtitles the
 * app loads itself on a view of their own (so the player never clears them). Shared by the TV's
 * player and the phone's.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoSurface(vm: PlayerViewModel, state: PlayerUiState, frameRate: org.arcmediaserver.android.playback.FrameRateMatcher? = null) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                isFocusable = false
                keepScreenOn = true
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.BLACK)
                player = vm.player
                frameRate?.attach(videoSurfaceView as? android.view.SurfaceView)
                // libass draws ASS/SSA subtitles over the player's own subtitle view.
                subtitleView?.withAssSupport(vm.ass)
            }
        },
        // Text subtitles in the profile's style, not Android's caption settings (a black box).
        update = { view ->
            // Zoom Mode (Playback menu): fill the screen, cropping the edges, or fit the picture.
            view.resizeMode = if (state.zoom) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
            view.subtitleView?.apply {
                setStyle(org.arcmediaserver.android.playback.captionStyle(state.subtitleStyle))
                setFractionalTextSize(org.arcmediaserver.android.playback.subtitleTextFraction(state.subtitleStyle))
            }
        },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize(),
    )
    // Text subtitles the app loads itself, on their own view so the player never clears them.
    val cues by vm.cues.collectAsStateWithLifecycle()
    AndroidView(
        factory = { ctx -> androidx.media3.ui.SubtitleView(ctx) },
        update = { view ->
            view.setStyle(org.arcmediaserver.android.playback.captionStyle(state.subtitleStyle))
            view.setFractionalTextSize(org.arcmediaserver.android.playback.subtitleTextFraction(state.subtitleStyle))
            view.setCues(cues)
        },
        modifier = Modifier.fillMaxSize(),
    )
}

/** The skip offered now: an intro or recap while it plays, or the credits (web Player.tsx). */
fun skippable(markers: List<Marker>, positionMs: Long): Marker? =
    markers.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs - 1_500 }

private fun languageName(code: String?): String? = org.arcmediaserver.android.playback.languageName(code)

@Composable
fun audioName(t: AudioTrack, i: Int): String = languageName(t.language) ?: stringResource(R.string.player_track, i + 1)

@Composable
fun audioDetail(t: AudioTrack): String = listOfNotNull(
    org.arcmediaserver.android.ui.components.codecName(t.codec),
    when (t.channels) {
        0 -> null
        1 -> stringResource(R.string.player_mono)
        2 -> stringResource(R.string.player_stereo)
        6 -> "5.1"
        8 -> "7.1"
        else -> stringResource(R.string.player_channels, t.channels)
    },
    t.title,
).joinToString(" · ")

@Composable
fun subtitleName(t: SubtitleTrack, i: Int): String = languageName(t.language) ?: t.title ?: stringResource(R.string.player_track, i + 1)

@Composable
fun subtitleDetail(t: SubtitleTrack): String? = listOfNotNull(
    if (t.forced) stringResource(R.string.player_forced) else null,
    if (t.hearingImpaired) "SDH" else null,
    t.title?.takeIf { title -> !sameLanguage(title, t.language) && !title.equals("forced", true) && !title.equals("sdh", true) },
    // Picture subtitles by their format ("PGS", "VobSub"): Arc burns these into the video.
    if (t.image) org.arcmediaserver.android.ui.components.codecName(t.codec) else null,
).joinToString(" · ").ifBlank { null }

@Composable
private fun versionName(v: Version): Pair<String, String> {
    val res = when {
        v.height >= 2000 -> "4K"
        v.height > 0 -> "${v.height}p"
        else -> ""
    }
    val rest = listOfNotNull(v.hdr, org.arcmediaserver.android.ui.components.codecName(v.videoCodec), if (v.size > 0) "%.1f GB".format(v.size / 1e9) else null)
    return if (!v.edition.isNullOrBlank()) v.edition to (listOf(res) + rest).filter { it.isNotBlank() }.joinToString(" · ")
    else res.ifBlank { stringResource(R.string.player_version) } to rest.joinToString(" · ")
}

/** One choice in a player menu, as both the TV's floating list and the phone's sheet draw it. */
data class PlayerOption(val name: String, val detail: String?, val selected: Boolean, val onClick: () -> Unit)

/** A player menu: its heading, the line under it (if any) and its choices. */
data class PlayerMenuContent(val title: String, val body: String?, val options: List<PlayerOption>)

/** Each menu's choices, from the same rules the web player's menus follow. */
@Composable
fun playerMenuContent(
    menu: PlayerMenu,
    state: PlayerUiState,
    plan: PlaybackPlan,
    onAudio: (Int) -> Unit,
    onSubtitle: (SubtitleTrack?) -> Unit,
    onVersion: (Long) -> Unit,
    onQuality: (Int) -> Unit,
    onChapter: (Long) -> Unit,
    onSpeed: (Float) -> Unit,
    /** Playback's rows: Zoom Mode and Speed change in place; the others open their own list. */
    onZoom: () -> Unit = {},
    /** The phone's Playback sheet opens Speed's list instead of stepping it on (no remote to press again). */
    speedAsList: Boolean = false,
    onOpen: (PlayerMenu) -> Unit = {},
    /** Subtitle timing: a nudge in ms (negative earlier), or null to reset. */
    onShiftSubtitles: (Long?) -> Unit = {},
    /** Watch Together's menu: leave, end for everyone (host), a new code (host). */
    onLeaveRoom: () -> Unit = {},
    onEndRoom: () -> Unit = {},
    onNewCode: (() -> Unit)? = null,
    /** Invite People… (host). */
    onInvite: (() -> Unit)? = null,
    /** The code to share, for the room this TV hosts. */
    roomCode: String? = null,
): PlayerMenuContent {
    val title: String
    var body: String? = null
    val options: List<PlayerOption>
    when (menu) {
        PlayerMenu.Playback -> {
            // The Apple TV app's Playback menu: Zoom Mode, Playback Speed, Quality, Version, and
            // the playback information (stats for nerds).
            title = stringResource(R.string.player_playback)
            val speedName = if (state.speed == 1f) stringResource(R.string.player_normal) else "${state.speed.toString().removeSuffix(".0")}×"
            val qualityNow = when {
                state.quality == -1 -> stringResource(R.string.player_automatic)
                state.quality > 0 -> qualityName(state.quality)
                else -> stringResource(R.string.player_original)
            }
            options = buildList {
                // In a room, the room is first; speed is the room's (everyone plays at 1×).
                state.room?.let { room ->
                    add(PlayerOption(stringResource(R.string.together_title), pluralStringResource(R.plurals.together_in_room, room.participants.size, room.participants.size), false) { onOpen(PlayerMenu.Together) })
                }
                add(PlayerOption(stringResource(R.string.player_zoom), stringResource(if (state.zoom) R.string.player_zoom_fill else R.string.player_normal), false, onZoom))
                if (state.room == null) add(PlayerOption(stringResource(R.string.player_speed), speedName, false) { if (speedAsList) onOpen(PlayerMenu.Speed) else onSpeed(org.arcmediaserver.android.playback.PlayerOsd.nextSpeed(speeds, state.speed)) })
                // A download plays as it was downloaded.
                if (!state.offline) add(PlayerOption(stringResource(R.string.player_quality), qualityNow, false) { onOpen(PlayerMenu.Quality) })
                if (plan.versions.size > 1) {
                    val current = plan.versions.firstOrNull { it.fileId == plan.fileId }?.let { versionName(it).first }
                    add(PlayerOption(stringResource(R.string.player_version), current, false) { onOpen(PlayerMenu.Version) })
                }
                add(PlayerOption(stringResource(R.string.player_info), null, false) { onOpen(PlayerMenu.Info) })
            }
        }
        PlayerMenu.Together -> {
            // Who's here and how they're doing, then Leave, and the host's End for everyone.
            title = stringResource(R.string.together_title)
            val room = state.room
            options = if (room == null) emptyList() else buildList {
                room.participants.forEach { p ->
                    val name = if (p.id == room.selfId) stringResource(R.string.together_you, p.name) else p.name
                    val status = org.arcmediaserver.android.ui.together.statusOf(p)
                    add(PlayerOption(name, if (p.id == room.hostId) stringResource(R.string.together_host) + " · " + status else status, false) {})
                }
                if (room.hosting && roomCode != null) add(PlayerOption(stringResource(R.string.together_code), org.arcmediaserver.android.data.WatchCode.format(roomCode), false) {})
                if (room.hosting && onInvite != null) add(PlayerOption(stringResource(R.string.together_invite_people), null, false, onInvite))
                if (room.hosting && onNewCode != null) add(PlayerOption(stringResource(R.string.together_new_code), null, false, onNewCode))
                add(PlayerOption(stringResource(R.string.together_leave), null, false, onLeaveRoom))
                if (room.hosting) add(PlayerOption(stringResource(R.string.together_end_for_everyone), null, false, onEndRoom))
            }
        }
        PlayerMenu.Audio -> {
            title = stringResource(R.string.player_audio)
            options = plan.audioTracks.mapIndexed { i, t -> PlayerOption(audioName(t, i), audioDetail(t), t.index == plan.audioStream) { onAudio(t.index) } }
        }
        PlayerMenu.Subtitles -> {
            title = stringResource(R.string.player_subtitles)
            val offset = org.arcmediaserver.android.playback.SubtitleTiming.offsetFor(state.subtitleOffsets, plan.fileId, state.subtitle)
            options = listOf(PlayerOption(stringResource(R.string.player_subtitles_off), null, state.subtitle == null) { onSubtitle(null) }) +
                // Picture tracks too (PGS, VobSub): choosing one restarts the film with it burned in.
                plan.subtitleTracks.mapIndexedNotNull { i, t ->
                    if (t !in org.arcmediaserver.android.playback.BurnIn.offered(plan.subtitleTracks)) null
                    else PlayerOption(subtitleName(t, i), subtitleDetail(t), state.subtitle?.id == t.id) { onSubtitle(t) }
                } +
                // Timing, as the web player's, for the text subtitles shown now.
                if (org.arcmediaserver.android.playback.SubtitleTiming.adjustable(state.subtitle)) {
                    listOf(PlayerOption(stringResource(R.string.player_subtitle_timing), stringResource(R.string.player_timing_seconds, timingSeconds(offset)), false) { onOpen(PlayerMenu.SubtitleTiming) })
                } else emptyList()
            if (state.subtitle != null && !org.arcmediaserver.android.playback.SubtitleTiming.adjustable(state.subtitle)) {
                body = stringResource(if (state.subtitle.image) R.string.player_timing_picture else R.string.player_timing_text_only)
            }
        }
        PlayerMenu.SubtitleTiming -> {
            // Nudges apply at once and the menu stays open, so the line can be matched by eye.
            title = stringResource(R.string.player_subtitle_timing)
            val offset = org.arcmediaserver.android.playback.SubtitleTiming.offsetFor(state.subtitleOffsets, plan.fileId, state.subtitle)
            val max = org.arcmediaserver.android.playback.SubtitleTiming.MAX_MS
            val step = org.arcmediaserver.android.playback.SubtitleTiming.STEP_MS
            body = when {
                offset > 0 -> stringResource(R.string.player_timing_later, timingSeconds(offset))
                offset < 0 -> stringResource(R.string.player_timing_earlier, timingSeconds(offset))
                else -> stringResource(R.string.player_timing_zero)
            }
            // The choices stay put (the focus mustn't lose its row); at ±10 s a nudge does nothing.
            options = listOf(
                PlayerOption(stringResource(R.string.player_timing_show_earlier), null, false) { if (offset > -max) onShiftSubtitles(-step) },
                PlayerOption(stringResource(R.string.player_timing_show_later), null, false) { if (offset < max) onShiftSubtitles(step) },
                PlayerOption(stringResource(R.string.player_timing_reset), null, false) { onShiftSubtitles(null) },
            )
        }
        PlayerMenu.Version -> {
            title = stringResource(R.string.player_version)
            options = plan.versions.map { v -> versionName(v).let { (n, d) -> PlayerOption(n, d.ifBlank { null }, v.fileId == plan.fileId) { onVersion(v.fileId) } } }
        }
        PlayerMenu.Quality -> {
            title = stringResource(R.string.player_quality)
            val cap = plan.serverLimitKbps
            val choices = listOf(-1, 0) + qualities.filter { (plan.sourceKbps == 0 || it < plan.sourceKbps) && (cap == 0 || it < cap) }
            options = choices.map { q ->
                val name = when {
                    q == -1 -> stringResource(R.string.player_automatic)
                    q > 0 -> qualityName(q)
                    cap > 0 -> stringResource(R.string.player_maximum_capped, qualityName(cap))
                    else -> stringResource(R.string.player_original)
                }
                // Automatic shows what it's playing at now, once it has stepped down.
                val detail = if (q == -1 && state.quality == -1 && state.automaticKbps > 0) stringResource(R.string.player_automatic_now, qualityName(state.automaticKbps)) else null
                PlayerOption(name, detail, q == state.quality) { onQuality(q) }
            }
            body = listOfNotNull(
                stringResource(R.string.player_automatic_hint).takeIf { state.quality == -1 },
                stringResource(R.string.player_away_limit, qualityName(cap)).takeIf { cap > 0 },
            ).joinToString(" ").ifBlank { null }
        }
        PlayerMenu.Chapters -> {
            title = stringResource(R.string.player_chapters)
            val at = chapterAt(plan.chapters, state.positionMs)
            options = plan.chapters.mapIndexed { i, c ->
                PlayerOption(c.title?.takeIf { it.isNotBlank() } ?: stringResource(R.string.player_chapter_number, i + 1), clock(c.startMs), i == at) { onChapter(c.startMs) }
            }
        }
        PlayerMenu.Speed -> {
            title = stringResource(R.string.player_speed)
            options = speeds.map { s -> PlayerOption(if (s == 1f) stringResource(R.string.player_normal) else "${s.toString().removeSuffix(".0")}×", null, s == state.speed) { onSpeed(s) } }
        }
        PlayerMenu.Info, PlayerMenu.None -> {
            val (t, d) = methodLabel(plan)
            title = t
            body = d
            options = emptyList()
        }
    }
    return PlayerMenuContent(title, body, options)
}

/** How the file is being sent (web/src/lib/playback.ts methodLabel), for Playback info. */
@Composable
fun methodLabel(p: PlaybackPlan): Pair<String, String> {
    val reasons = p.reasons.joinToString(", ")
    val device = org.arcmediaserver.android.ui.components.thisDevice()
    return when (p.method) {
        "direct" -> stringResource(R.string.method_direct_title) to stringResource(R.string.method_direct)
        "remux" -> stringResource(R.string.method_remux_title) to stringResource(R.string.method_remux, reasons, device)
        else -> stringResource(R.string.method_converting_title) to when {
            !p.encoder.isNullOrBlank() && p.toneMapped -> stringResource(R.string.method_hardware_hdr, reasons, p.encoder, device)
            !p.encoder.isNullOrBlank() -> stringResource(R.string.method_hardware, reasons, p.encoder, device)
            p.toneMapped -> stringResource(R.string.method_software_hdr, reasons, device)
            else -> stringResource(R.string.method_software, reasons, device)
        }
    }
}

@Composable
fun statsRows(
    state: PlayerUiState,
    plan: PlaybackPlan,
    stats: org.arcmediaserver.android.playback.PlaybackStats,
    caps: org.arcmediaserver.android.data.PlayerCaps?,
): List<Pair<String, String>> = buildList {
    val videoFormat = when (stats.videoMime) {
        null -> null
        androidx.media3.common.MimeTypes.VIDEO_DOLBY_VISION -> "Dolby Vision"
        androidx.media3.common.MimeTypes.VIDEO_H265 -> "HEVC"
        androidx.media3.common.MimeTypes.VIDEO_H264 -> "H.264"
        androidx.media3.common.MimeTypes.VIDEO_AV1 -> "AV1"
        androidx.media3.common.MimeTypes.VIDEO_VP9 -> "VP9"
        else -> stats.videoMime.substringAfter('/')
    }
    val video = listOfNotNull(
        listOfNotNull(videoFormat, stats.videoCodecs?.let { "($it)" }).joinToString(" ").ifBlank { null },
        if (stats.width > 0) "${stats.width}×${stats.height}" else null,
        if (stats.frameRate > 0) String.format(java.util.Locale.ROOT, "%.3f fps", stats.frameRate).replace(".000", "") else null,
    ).joinToString(" · ")
    if (video.isNotBlank()) add(stringResource(R.string.stats_video) to video)
    add(stringResource(R.string.stats_dynamic_range) to stats.dynamicRange)
    stats.videoDecoder?.let { add(stringResource(R.string.stats_video_decoder) to it) }
    val source = plan.audioTracks.firstOrNull { it.index == plan.audioStream }
    val sourceAudio = source?.let { listOfNotNull(org.arcmediaserver.android.ui.components.codecName(it.codec), org.arcmediaserver.android.ui.components.channelsName(it.channels)).joinToString(" ") }
    val sent = plan.audioOutput?.takeIf { it.converted }?.let {
        listOfNotNull(org.arcmediaserver.android.ui.components.codecName(it.codec), org.arcmediaserver.android.ui.components.channelsName(it.channels)).joinToString(" ")
    }
    if (sourceAudio != null) add(stringResource(R.string.stats_audio) to (if (sent != null) "$sourceAudio → $sent" else sourceAudio))
    val output = stats.audioDecoder ?: if (stats.audioMime != null) stringResource(R.string.stats_passthrough) else null
    output?.let { add(stringResource(R.string.stats_audio_output) to it) }
    // A picture subtitle Arc paints into the converted video.
    plan.subtitleTracks.firstOrNull { plan.burnSubtitle != null && it.id == plan.burnSubtitle }?.let { t ->
        add(stringResource(R.string.stats_subtitles) to stringResource(R.string.stats_burned_in, org.arcmediaserver.android.ui.components.codecName(t.codec) ?: t.codec))
    }
    if (plan.sourceKbps > 0) add(stringResource(R.string.stats_bitrate) to String.format(java.util.Locale.ROOT, "%.1f Mbps", plan.sourceKbps / 1000.0))
    // How fast it arrives, to set against the bitrate: slower than the file means waiting.
    if (stats.downloadKbps > 0) add(stringResource(R.string.stats_download) to String.format(java.util.Locale.ROOT, "%.1f Mbps", stats.downloadKbps / 1000.0))
    if (stats.waits > 0) add(stringResource(R.string.stats_waits) to pluralStringResource(R.plurals.stats_waits_value, stats.waits, stats.waits, stats.longestWaitMs / 1000.0))
    add(stringResource(R.string.stats_buffer) to String.format(java.util.Locale.ROOT, "%.1f s", (state.bufferedMs - state.positionMs).coerceAtLeast(0) / 1000.0))
    add(stringResource(R.string.stats_dropped) to stats.droppedFrames.toString())
    if (caps != null) {
        val tv = listOfNotNull(
            caps.hdrFormats?.joinToString(", ") ?: stringResource(R.string.stats_hdr_unknown),
            caps.dolbyVisionProfiles?.let { p -> "DV " + p.joinToString("/") { "P$it" } },
            caps.audioPassthrough.takeIf { it.isNotEmpty() }?.let { a -> stringResource(R.string.stats_passthrough_list, a.joinToString(", ")) },
        ).joinToString(" · ")
        add(stringResource(if (org.arcmediaserver.android.ui.components.onTv()) R.string.stats_this_tv else R.string.stats_this_device) to tv)
    }
}

/** The activity behind a Compose context (Match Frame Rate needs its window). */
tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** The chapter at a point, by index. */
fun chapterAt(chapters: List<Chapter>, ms: Long): Int = chapters.indexOfLast { it.startMs <= ms }
