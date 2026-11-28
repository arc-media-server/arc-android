package org.arcmediaserver.android.downloads

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** How fetching one file of a download ended. */
sealed interface TransferResult {
    /** Fetched, checked and in place. */
    data object Done : TransferResult
    /** Try again after [afterMs] (Arc is busy, or the connection dropped). */
    data class Retry(val afterMs: Long) : TransferResult
    /** Arc no longer has this version (409, 404): it has to be prepared again. */
    data object Stale : TransferResult
    /** This profile or device may not download it any more (401, 403). */
    data class Refused(val status: Int) : TransferResult
    /** The bytes don't match what Arc said it sent; the partial file is gone. */
    data object Mismatch : TransferResult
    /** The phone ran out of space. */
    data object NoSpace : TransferResult
}

/**
 * Fetches one file of a download into `<file>.part`, carrying on from where an earlier try
 * stopped (a Range request), then checks its whole size and SHA-256 before renaming it into
 * place, so a file under its own name is always complete (docs/DOWNLOADS-OFFLINE-API.md,
 * "Transfer and resume"). A full answer (200) to a resumed request replaces the partial file;
 * it is never appended.
 */
class AssetTransfer(
    private val open: suspend (url: String, from: Long) -> Response,
    /** Bytes of this file on the device so far, as they arrive. */
    private val onBytes: (Long) -> Unit = {},
    /** Called once every byte is here, before the (slow, for a film) check. */
    private val onVerifying: () -> Unit = {},
) {
    suspend fun fetch(asset: LocalAsset, target: File): TransferResult {
        if (target.exists() && target.length() == asset.size) return TransferResult.Done
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        var have = if (part.exists()) part.length() else 0L
        if (have > asset.size) {
            part.delete()
            have = 0
        }
        if (have < asset.size || asset.size == 0L) {
            when (val got = receive(asset, part, have)) {
                null -> Unit
                else -> return got
            }
        }
        onVerifying()
        if (part.length() != asset.size || !digestMatches(part, asset.sha256)) {
            part.delete()
            return TransferResult.Mismatch
        }
        return try {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            TransferResult.Done
        } catch (e: IOException) {
            if (part.renameTo(target)) TransferResult.Done else TransferResult.Retry(RETRY_MS)
        }
    }

    /** Fetches from byte [from]; null when the part file now holds the whole file. */
    private suspend fun receive(asset: LocalAsset, part: File, from: Long): TransferResult? {
        val response = open(asset.url, from)
        response.use { r ->
            val append = when (r.code) {
                206 -> {
                    // Only the exact continuation is appended; anything else starts again.
                    val start = r.header("Content-Range")?.let { CONTENT_RANGE.find(it)?.groupValues?.get(1)?.toLongOrNull() }
                    if (start != from) {
                        part.delete()
                        return TransferResult.Retry(0)
                    }
                    true
                }
                200 -> false
                416 -> {
                    // Asked past the end: whole when the part is exactly the file's size.
                    val size = r.header("Content-Range")?.substringAfter("*/")?.trim()?.toLongOrNull()
                    if (size != null && size == asset.size && part.length() == size) return null
                    part.delete()
                    return TransferResult.Retry(0)
                }
                429, 503 -> return TransferResult.Retry(retryAfter(r))
                404, 409 -> return TransferResult.Stale
                401, 403 -> return TransferResult.Refused(r.code)
                else -> return TransferResult.Retry(RETRY_MS)
            }
            val body = r.body
            try {
                FileOutputStream(part, append).use { out ->
                    var total = if (append) from else 0L
                    val buf = ByteArray(BUFFER)
                    val input = body.byteStream()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        total += n
                        onBytes(total)
                    }
                }
            } catch (e: IOException) {
                if (outOfSpace(e)) return TransferResult.NoSpace
                throw e
            }
        }
        // A short answer (the connection closed early) carries on from where it stopped.
        if (part.length() < asset.size) return TransferResult.Retry(0)
        return null
    }

    companion object {
        const val RETRY_MS = 3_000L
        private const val BUFFER = 64 * 1024
        private val CONTENT_RANGE = Regex("""bytes\s+(\d+)-""")

        fun retryAfter(r: Response): Long = r.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(1, 60)?.times(1000) ?: RETRY_MS

        fun outOfSpace(e: IOException): Boolean = e.message?.let { "ENOSPC" in it || "No space left" in it } == true

        /** Whether [file]'s SHA-256 is [expected] (hex, any case). */
        suspend fun digestMatches(file: File, expected: String): Boolean {
            if (expected.isBlank()) return false
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(BUFFER)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            return hex.equals(expected.trim(), ignoreCase = true)
        }
    }
}
