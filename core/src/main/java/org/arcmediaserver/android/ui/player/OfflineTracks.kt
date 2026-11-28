package org.arcmediaserver.android.ui.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import org.arcmediaserver.android.data.AudioTrack
import org.arcmediaserver.android.data.SubtitleTrack
import org.arcmediaserver.android.downloads.LocalAsset
import org.arcmediaserver.android.downloads.LocalDownload
import java.io.File

/**
 * A download's audio and subtitles, as the player's menus list them: the tracks inside the file
 * (read by the player, since there's no Arc to ask) and the caption files that came with it.
 */
@OptIn(UnstableApi::class)
object OfflineTracks {
    /** Ids of subtitle tracks inside a download's file. */
    const val EMBEDDED = "embedded:"
    /** Ids of a download's caption files. */
    const val CAPTION = "caption:"

    data class Read(
        val audio: List<AudioTrack>,
        val selectedAudio: Int?,
        val subtitles: List<SubtitleTrack>,
        /** The player's track group for each embedded subtitle id. */
        val groups: Map<String, TrackGroup>,
    )

    /** The caption files that came with [d] (SubRip or WebVTT). */
    fun captions(d: LocalDownload): List<SubtitleTrack> = d.assets.filter { it.role == LocalDownload.SUBTITLE && it.done }.map { a ->
        SubtitleTrack(
            id = CAPTION + a.id,
            language = a.language,
            codec = if (a.mediaType.contains("subrip") || a.file.endsWith(".srt")) "srt" else "vtt",
            forced = a.forced,
            hearingImpaired = a.hearingImpaired,
            external = true,
        )
    }

    /** The file [track] is, when it's one of [d]'s caption files. */
    fun captionFile(d: LocalDownload, track: SubtitleTrack, fileOf: (LocalAsset) -> File): File? {
        if (!track.id.startsWith(CAPTION)) return null
        val id = track.id.removePrefix(CAPTION)
        return d.assets.firstOrNull { it.id == id && it.done }?.let(fileOf)?.takeIf { it.exists() }
    }

    /** The file's own audio tracks (numbered by the player's groups) and its text subtitles. */
    fun read(tracks: Tracks): Read {
        val audio = ArrayList<AudioTrack>()
        val subtitles = ArrayList<SubtitleTrack>()
        val groups = HashMap<String, TrackGroup>()
        var selected: Int? = null
        tracks.groups.forEachIndexed { i, g ->
            if (g.length == 0) return@forEachIndexed
            val f = g.getTrackFormat(0)
            when (g.type) {
                C.TRACK_TYPE_AUDIO -> {
                    audio += AudioTrack(
                        index = i,
                        language = f.language?.takeUnless { it == C.LANGUAGE_UNDETERMINED },
                        title = f.label,
                        codec = codecOf(f.sampleMimeType),
                        channels = f.channelCount.takeIf { it > 0 } ?: 0,
                        default = f.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0,
                    )
                    if (g.isSelected) selected = i
                }
                C.TRACK_TYPE_TEXT -> {
                    val id = EMBEDDED + i
                    groups[id] = g.mediaTrackGroup
                    subtitles += SubtitleTrack(
                        id = id,
                        language = f.language?.takeUnless { it == C.LANGUAGE_UNDETERMINED },
                        title = f.label,
                        codec = codecOf(f.sampleMimeType ?: f.codecs),
                        forced = f.selectionFlags and C.SELECTION_FLAG_FORCED != 0,
                        default = f.selectionFlags and C.SELECTION_FLAG_DEFAULT != 0,
                        hearingImpaired = f.roleFlags and C.ROLE_FLAG_DESCRIBES_MUSIC_AND_SOUND != 0,
                    )
                }
            }
        }
        return Read(audio, selected, subtitles, groups)
    }

    /** The audio group the menus call [index]. */
    fun audioGroup(tracks: Tracks, index: Int): TrackGroup? =
        tracks.groups.getOrNull(index)?.takeIf { it.type == C.TRACK_TYPE_AUDIO }?.mediaTrackGroup

    /** ffprobe's name for a format (as Arc's track lists use), so the menus describe it the same way. */
    fun codecOf(mime: String?): String = when (mime) {
        MimeTypes.AUDIO_AAC -> "aac"
        MimeTypes.AUDIO_AC3 -> "ac3"
        MimeTypes.AUDIO_E_AC3, MimeTypes.AUDIO_E_AC3_JOC -> "eac3"
        MimeTypes.AUDIO_TRUEHD -> "truehd"
        MimeTypes.AUDIO_DTS, MimeTypes.AUDIO_DTS_HD, MimeTypes.AUDIO_DTS_EXPRESS -> "dts"
        MimeTypes.AUDIO_FLAC -> "flac"
        MimeTypes.AUDIO_OPUS -> "opus"
        MimeTypes.AUDIO_VORBIS -> "vorbis"
        MimeTypes.AUDIO_MPEG -> "mp3"
        MimeTypes.APPLICATION_SUBRIP -> "subrip"
        MimeTypes.TEXT_SSA -> "ass"
        MimeTypes.TEXT_VTT -> "webvtt"
        MimeTypes.APPLICATION_PGS -> "hdmv_pgs_subtitle"
        MimeTypes.APPLICATION_VOBSUB -> "dvd_subtitle"
        MimeTypes.APPLICATION_TX3G -> "mov_text"
        else -> mime?.substringAfter('/')?.removePrefix("x-") ?: ""
    }
}
