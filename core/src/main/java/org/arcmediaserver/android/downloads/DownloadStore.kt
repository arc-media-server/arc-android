package org.arcmediaserver.android.downloads

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import org.arcmediaserver.android.data.ArcJson
import org.arcmediaserver.android.data.ArcLog
import org.arcmediaserver.android.data.Item
import java.io.File

/** Where a download is, as this device tracks it (Arc only knows preparing, ready or failed). */
@Serializable
enum class DownloadState {
    /** Waiting its turn (one download is fetched at a time). */
    @SerialName("queued") Queued,
    /** Arc is preparing it (making a smaller copy, or checking the original). */
    @SerialName("preparing") Preparing,
    @SerialName("downloading") Downloading,
    /** Checking every byte arrived as Arc sent it. */
    @SerialName("verifying") Verifying,
    /** On this device, ready to play without Arc. */
    @SerialName("available") Available,
    @SerialName("failed") Failed,
}

/** One file of a download on this device: [file] in the download's folder once it's checked. */
@Serializable
data class LocalAsset(
    val id: String,
    val role: String,
    val url: String,
    @SerialName("media_type") val mediaType: String = "",
    val size: Long = 0,
    val sha256: String = "",
    val language: String? = null,
    val forced: Boolean = false,
    @SerialName("hearing_impaired") val hearingImpaired: Boolean = false,
    val file: String,
    val done: Boolean = false,
)

/**
 * A download this device keeps: what it is (enough to list and play it with no server), where it
 * is up to, and its own resume point. [key] is this device's id for it, and the idempotency key
 * Arc is asked with, so asking again never makes a second one.
 */
@Serializable
data class LocalDownload(
    val key: String,
    /** The server (its address) and profile it was downloaded for: shown only to them. */
    val server: String,
    @SerialName("profile_id") val profileId: String,
    @SerialName("item_id") val itemId: String,
    @SerialName("file_id") val fileId: Long,
    /** Null for the original; else Arc's preset ("720p"). */
    val quality: String? = null,
    val kind: String = "movie",
    val title: String = "",
    val year: Int? = null,
    val overview: String? = null,
    @SerialName("series_id") val seriesId: String? = null,
    @SerialName("series_title") val seriesTitle: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    @SerialName("duration_ms") val durationMs: Long = 0,
    /** Arc's picture of it, shown until its own copy is here. */
    val poster: String? = null,
    val state: DownloadState = DownloadState.Queued,
    /** Stopped by the person (Pause); carries on with Resume. */
    val paused: Boolean = false,
    /** How many times it has been asked for afresh (Retry, or Arc no longer having it). */
    val attempt: Int = 0,
    /** Arc's download id, once it has been asked. */
    @SerialName("download_id") val downloadId: String? = null,
    val revision: String? = null,
    /** How far Arc is making a smaller copy, when it says. */
    @SerialName("prepare_percent") val preparePercent: Int? = null,
    @SerialName("bytes_done") val bytesDone: Long = 0,
    @SerialName("bytes_total") val bytesTotal: Long = 0,
    val assets: List<LocalAsset> = emptyList(),
    /** Why it failed: Arc's reason code, or this device's (no_space, not_downloadable, digest_mismatch, gone). */
    val problem: String? = null,
    /** Waiting for the connection to come back (it carries on by itself). */
    val waiting: Boolean = false,
    /** Watched on this device: where it was stopped, and whether it was finished. */
    @SerialName("position_ms") val positionMs: Long = 0,
    val played: Boolean = false,
    @SerialName("created_at") val createdAt: Long = 0,
) {
    val isEpisode: Boolean get() = kind == "episode"
    val media: LocalAsset? get() = assets.firstOrNull { it.role == MEDIA }
    /** The idempotency key for this attempt: asking again for the same attempt is the same request. */
    val requestKey: String get() = if (attempt == 0) key else "$key-$attempt"
    val active: Boolean get() = state != DownloadState.Available && state != DownloadState.Failed

    fun inScope(server: String?, profileId: String?) = server != null && profileId != null && this.server == server && this.profileId == profileId

    /** The title as the app's screens show it, from what was saved (nothing asks Arc). */
    fun asItem(artwork: (String) -> String?): Item = Item(
        id = itemId,
        kind = kind,
        parentId = seriesId,
        title = title,
        year = year,
        overview = overview,
        seriesTitle = seriesTitle,
        seasonNumber = season,
        episodeNumber = episode,
        runtimeMin = (durationMs / 60_000).toInt().takeIf { it > 0 },
        userData = org.arcmediaserver.android.data.UserData(positionMs = if (played) 0 else positionMs, played = played),
        images = org.arcmediaserver.android.data.Images(
            primary = artwork(POSTER),
            backdrop = artwork(BACKDROP),
            logo = artwork(LOGO),
        ),
    )

    companion object {
        const val MEDIA = "media"
        const val POSTER = "poster"
        const val BACKDROP = "backdrop"
        const val LOGO = "logo"
        const val SUBTITLE = "subtitle"
    }
}

/**
 * The downloads this device keeps, saved as one small index beside their folders
 * (`downloads/index.json`, then `downloads/<key>/`). Written whole to a temporary file and
 * renamed over the old one, so a crash never leaves half an index.
 */
class DownloadStore(val root: File, private val log: ArcLog = ArcLog.Android) {
    private val index = File(root, "index.json")
    private val _all = MutableStateFlow(load())
    val all: StateFlow<List<LocalDownload>> = _all

    private fun load(): List<LocalDownload> {
        if (!index.exists()) return emptyList()
        return try {
            ArcJson.decodeFromString(ListSerializer(LocalDownload.serializer()), index.readText())
        } catch (e: Exception) {
            log.warn("downloads: the list couldn't be read (${e.javaClass.simpleName}); starting again")
            emptyList()
        }
    }

    fun get(key: String): LocalDownload? = _all.value.firstOrNull { it.key == key }

    /** The folder a download's files go in. */
    fun folder(key: String): File = File(root, key)

    fun file(d: LocalDownload, asset: LocalAsset): File = File(folder(d.key), asset.file)

    @Synchronized
    fun add(d: LocalDownload) {
        _all.value = _all.value + d
        save()
    }

    /** Changes [key]'s record; [persist] false keeps it in memory only (progress, many times a second). */
    @Synchronized
    fun update(key: String, persist: Boolean = true, change: (LocalDownload) -> LocalDownload): LocalDownload? {
        var out: LocalDownload? = null
        _all.value = _all.value.map { if (it.key == key) change(it).also { c -> out = c } else it }
        if (persist && out != null) save()
        return out
    }

    @Synchronized
    fun remove(key: String) {
        _all.value = _all.value.filterNot { it.key == key }
        save()
        folder(key).deleteRecursively()
    }

    @Synchronized
    fun save() {
        root.mkdirs()
        val tmp = File(root, "index.json.tmp")
        tmp.writeText(ArcJson.encodeToString(ListSerializer(LocalDownload.serializer()), _all.value))
        if (!tmp.renameTo(index)) {
            index.delete()
            tmp.renameTo(index)
        }
    }
}
