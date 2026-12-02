package org.arcmediaserver.android.data

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts the device token at rest. */
interface SecretBox {
    fun seal(plain: String): String
    fun open(sealed: String): String?
}

/**
 * The server this TV uses and its device token. The token is encrypted with a key kept in the
 * Android Keystore (it never leaves the secure hardware where there is some), so a copy of the
 * app's files is no use without the device.
 */
class SessionStore(private val prefs: SharedPreferences, private val box: SecretBox) {
    var server: HttpUrl?
        get() = prefs.getString(KEY_SERVER, null)?.toHttpUrlOrNull()
        set(value) {
            val changed = value?.toString() != prefs.getString(KEY_SERVER, null)
            prefs.edit().apply {
                if (value == null) remove(KEY_SERVER) else putString(KEY_SERVER, value.toString())
                // A token belongs to the server that gave it.
                if (changed) remove(KEY_TOKEN).remove(KEY_NAME).remove(KEY_AUTO_PROFILE).remove(KEY_PROFILE)
                    .remove(KEY_LINKED_ID).remove(KEY_LINKED_PROXY).remove(KEY_DIRECT_PIN).remove(KEY_DIRECT_PORT)
            }.apply()
            if (changed) {
                cached = null
                loaded = true
            }
        }

    internal fun sharedLanRoute(): SharedLanRoute? {
        val origin = server?.takeIf { it.isHttps } ?: return null
        val id = prefs.getString(KEY_LINKED_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val pin = prefs.getString(KEY_DIRECT_PIN, null)?.takeIf { it.matches(directPinPattern) }
        val port = prefs.getInt(KEY_DIRECT_PORT, 0).takeIf { it in 1..65535 }
        return SharedLanRoute(origin, id, prefs.getString(KEY_LINKED_PROXY, null), pin, port)
    }

    fun rememberSharedLanRoute(claim: SharedTvClaim) {
        prefs.edit().apply {
            putString(KEY_LINKED_ID, claim.serverId)
            putString(KEY_LINKED_PROXY, claim.localProxyIp)
            putString(KEY_DIRECT_PIN, claim.directPin)
            putInt(KEY_DIRECT_PORT, claim.directPort)
        }.apply()
    }

    // Decrypted once and kept in memory: every request and every picture needs it.
    @Volatile private var cached: String? = null
    @Volatile private var loaded = false

    var token: String?
        get() {
            if (!loaded) {
                cached = prefs.getString(KEY_TOKEN, null)?.let { box.open(it) }
                loaded = true
            }
            return cached
        }
        set(value) {
            cached = value
            loaded = true
            prefs.edit().apply {
                if (value == null) {
                remove(KEY_TOKEN).remove(KEY_AUTO_PROFILE).remove(KEY_PROFILE)
                    .remove(KEY_LINKED_ID).remove(KEY_LINKED_PROXY).remove(KEY_DIRECT_PIN).remove(KEY_DIRECT_PORT)
            } else {
                putString(KEY_TOKEN, box.seal(value))
            }
            }.apply()
        }

    /** A local device preference. Only the device token goes through the Keystore. */
    var automaticProfileId: String?
        get() = prefs.getString(KEY_AUTO_PROFILE, null)
        set(value) = prefs.edit().apply {
            if (value == null) remove(KEY_AUTO_PROFILE) else putString(KEY_AUTO_PROFILE, value)
        }.apply()

    /**
     * The profile signed in last (its id), so downloads show for it even when Arc can't be
     * reached. Cleared on signing out and at Who's watching.
     */
    var profileId: String?
        get() = prefs.getString(KEY_PROFILE, null)
        set(value) = prefs.edit().apply { if (value == null) remove(KEY_PROFILE) else putString(KEY_PROFILE, value) }.apply()

    /**
     * Download Quality (Settings): "original", or one of Arc's presets ("1080p", "720p", "480p")
     * used when the server can make smaller copies. Original by default, as Plex.
     */
    var downloadQuality: String
        get() = prefs.getString(KEY_DOWNLOAD_QUALITY, null) ?: ORIGINAL
        set(value) = prefs.edit().putString(KEY_DOWNLOAD_QUALITY, value).apply()

    /** The server's own name (as set in Arc), remembered for the screens before a profile is chosen. */
    var serverName: String?
        get() = prefs.getString(KEY_NAME, null)
        set(value) = prefs.edit().apply { if (value.isNullOrBlank()) remove(KEY_NAME) else putString(KEY_NAME, value) }.apply()

    /**
     * Match Frame Rate (This TV): ask the TV to show films at their own frame rate, so 24p doesn't
     * judder on a TV set to 60 Hz. On by default, as Plex for Android TV. A device preference that
     * stays when the server changes.
     */
    var matchFrameRate: Boolean
        get() = prefs.getBoolean(KEY_FRAME_RATE, true)
        set(value) = prefs.edit().putBoolean(KEY_FRAME_RATE, value).apply()

    /**
     * Audio Passthrough (This TV): Auto sends Dolby and DTS on to the TV or receiver as they are when
     * it takes them; Off has the TV decode everything (Arc converts what it can't). Auto by default.
     */
    var audioPassthrough: Boolean
        get() = prefs.getBoolean(KEY_PASSTHROUGH, true)
        set(value) = prefs.edit().putBoolean(KEY_PASSTHROUGH, value).apply()

    companion object {
        const val ORIGINAL = "original"
        private const val KEY_PROFILE = "profile_id"
        private const val KEY_DOWNLOAD_QUALITY = "download_quality"
        private const val KEY_FRAME_RATE = "match_frame_rate"
        private const val KEY_PASSTHROUGH = "audio_passthrough"
        private const val KEY_NAME = "server_name"
        private const val KEY_SERVER = "server"
        private const val KEY_LINKED_ID = "shared_lan_id"
        private const val KEY_LINKED_PROXY = "shared_lan_proxy"
        private const val KEY_DIRECT_PIN = "shared_lan_pin"
        private const val KEY_DIRECT_PORT = "shared_lan_port"
        private val directPinPattern = Regex("[a-f0-9]{64}")
        private const val KEY_AUTO_PROFILE = "auto_profile_id"
        private const val KEY_TOKEN = "token"
    }
}

/** AES-GCM with a non-exportable Keystore key. */
class KeystoreSecretBox : SecretBox {
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    override fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val out = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    override fun open(sealed: String): String? = try {
        val bytes = Base64.decode(sealed, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
        String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
    } catch (e: Exception) {
        // The key went (e.g. the device's lock screen was reset): sign in again.
        ArcLog.Android.warn("stored sign-in can't be read; signing in again (${e.javaClass.simpleName})")
        null
    }

    private companion object {
        const val ALIAS = "arc-device-token"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}

fun sessionStore(context: Context): SessionStore =
    SessionStore(context.getSharedPreferences("arc", Context.MODE_PRIVATE), KeystoreSecretBox())
