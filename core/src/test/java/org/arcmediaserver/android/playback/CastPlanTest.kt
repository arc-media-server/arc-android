package org.arcmediaserver.android.playback

import org.arcmediaserver.android.data.PlaybackPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CastPlanTest {
    private val direct = PlaybackPlan(method = "direct", url = "/api/items/m1/stream?file=7", fileId = 7, durationMs = 5_400_000)
    private val converted = PlaybackPlan(method = "transcode", url = "/api/transcode/s1/index.m3u8", hls = true, sessionId = "s1", offsetMs = 120_000, fileId = 7, durationMs = 5_400_000)

    @Test
    fun `original first, then what every Chromecast plays`() {
        val original = CastPlan.caps(CastPlan.Quality.Original)
        assertEquals(0, original.maxHeight)
        assertTrue("hevc" in original.video && "eac3" in original.audio)
        val basic = CastPlan.caps(CastPlan.Quality.Basic)
        assertEquals(1080, basic.maxHeight)
        assertEquals(listOf("h264", "vp9"), basic.video)
        assertTrue("ac3" !in basic.audio)
    }

    @Test
    fun `a converted stream's clock starts at its offset`() {
        assertEquals(30_000L, CastPlan.startMs(converted, 150_000))
        assertEquals(0L, CastPlan.startMs(converted, 100_000)) // a keyframe before the point asked for
        assertEquals(150_000L, CastPlan.filePositionMs(converted, 30_000))
        assertEquals(150_000L, CastPlan.startMs(direct, 150_000))
        assertEquals(150_000L, CastPlan.filePositionMs(direct, 150_000))
        assertEquals("application/x-mpegurl", CastPlan.contentType(converted))
        assertEquals("video/mp4", CastPlan.contentType(direct))
    }

    @Test
    fun `the subtitle file is timed to the stream, with the viewer's adjustment`() {
        assertEquals("/api/items/ep%3A1/subtitles/s%3A3/vtt?file=7&shift_ms=-118500", CastPlan.subtitlePath("ep:1", "s:3", converted, 1_500))
        assertEquals("/api/items/m1/subtitles/s%3A3/vtt?file=7&shift_ms=-500", CastPlan.subtitlePath("m1", "s:3", direct, -500))
    }

    @Test
    fun `seeking stays inside the title`() {
        assertEquals(0L, CastPlan.clampSeek(-10_000, 5_400_000))
        assertEquals(5_399_000L, CastPlan.clampSeek(5_500_000, 5_400_000))
        assertEquals(70_000L, CastPlan.clampSeek(70_000, 0))
    }
}
