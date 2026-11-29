package org.arcmediaserver.android.playback

import org.arcmediaserver.android.data.PlaybackPlan
import org.arcmediaserver.android.data.PlayerCaps

/**
 * The rules for playing on a Chromecast, as the web's (web/src/components/Cast.tsx): what to ask
 * Arc for, where the device's clock sits in the file, and the subtitle file it shows itself.
 */
object CastPlan {
    /** Original first; [Basic] (what every Chromecast plays) once a device has refused it. */
    enum class Quality { Original, Basic }

    fun caps(quality: Quality): PlayerCaps = when (quality) {
        Quality.Original -> PlayerCaps(
            containers = listOf("mp4", "webm"),
            video = listOf("h264", "hevc", "vp9", "av1"),
            audio = listOf("aac", "mp3", "opus", "vorbis", "flac", "ac3", "eac3"),
            maxHeight = 0,
        )
        Quality.Basic -> PlayerCaps(
            containers = listOf("mp4", "webm"),
            video = listOf("h264", "vp9"),
            audio = listOf("aac", "mp3", "opus", "vorbis", "flac"),
            maxHeight = 1080,
        )
    }

    /** Where in the file the device's clock starts: a converted stream begins at its offset. */
    fun offsetMs(plan: PlaybackPlan): Long = if (plan.hls) plan.offsetMs else 0

    /** Where the device should start playing [atMs] (a point in the file), in its own time. */
    fun startMs(plan: PlaybackPlan, atMs: Long): Long = (atMs - offsetMs(plan)).coerceAtLeast(0)

    /** The point in the file the device is at, from its own clock. */
    fun filePositionMs(plan: PlaybackPlan, deviceMs: Long): Long = offsetMs(plan) + deviceMs.coerceAtLeast(0)

    /** Where a seek may go: not before the start, and not into the last second. */
    fun clampSeek(ms: Long, durationMs: Long): Long =
        (if (durationMs > 0) ms.coerceAtMost(durationMs - 1000) else ms).coerceAtLeast(0)

    fun contentType(plan: PlaybackPlan): String = if (plan.hls) "application/x-mpegurl" else "video/mp4"

    /**
     * The WebVTT file for [trackId], timed to the stream the device plays, with the viewer's
     * timing adjustment ([shiftMs], positive is later). Arc's own path, for a cast link.
     */
    fun subtitlePath(itemId: String, trackId: String, plan: PlaybackPlan, shiftMs: Long): String =
        "/api/items/${enc(itemId)}/subtitles/${enc(trackId)}/vtt?file=${plan.fileId}&shift_ms=${shiftMs - offsetMs(plan)}"

    /** After this much played at [Quality.Original], the device is remembered as able to. */
    const val PROVEN_MS = 5_000L

    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
