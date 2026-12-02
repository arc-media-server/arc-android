package org.arcmediaserver.android.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.concurrent.TimeUnit

/** A TV's temporary key, manual code and QR fingerprint. Never persisted or logged. */
class SharedTvLinkAttempt internal constructor(
    internal val keys: KeyPair,
    val pairing: SharedTvPairing,
) {
    val verification: String = sharedTvVerification(sharedTvPublicKey(keys.public as ECPublicKey))
}

@Serializable
data class SharedTvPairing(
    val code: String,
    @SerialName("request_id") val requestId: String,
    @SerialName("poll_secret") val pollSecret: String,
    @SerialName("expires_in") val expiresIn: Int,
    val interval: Int,
)

@Serializable
data class SharedTvClaim(
    val token: String,
    @SerialName("server_id") val serverId: String = "",
    @SerialName("local_proxy_ip") val localProxyIp: String? = null,
    @SerialName("lan_tls_pin") val directPin: String? = null,
    @SerialName("lan_tls_port") val directPort: Int = 0,
)

sealed interface SharedTvPoll {
    data object Waiting : SharedTvPoll
    data object SlowDown : SharedTvPoll
    data object Expired : SharedTvPoll
    class Offered internal constructor(val server: HttpUrl, internal val origin: String, internal val id: String) : SharedTvPoll
}

@Serializable
private data class BrokerOffer(val origin: String, @SerialName("offer_id") val id: String)

@Serializable
private data class LinkChallenge(val challenge: String)

/** Public broker for the pilot. Claims and issued credentials travel directly to the Arc server. */
class SharedTvLink(
    private val broker: HttpUrl,
    client: OkHttpClient = OkHttpClient(),
) {
    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun start(deviceName: String): SharedTvLinkAttempt {
        require(broker.isHttps)
        val generator = KeyPairGenerator.getInstance("EC")
        generator.initialize(ECGenParameterSpec("secp256r1"))
        val label = deviceName.trim().takeIf { it.isNotEmpty() && it.encodeToByteArray().size <= 80 &&
            it.none { ch -> ch.isISOControl() } } ?: "Android TV"
        repeat(3) {
            val keys = generator.generateKeyPair()
            val publicKey = sharedTvPublicKey(keys.public as ECPublicKey)
            val (status, body) = post(broker, "v1/pairings/start",
                "device" to label, "public_key" to publicKey.linkHex(), "format" to "numeric")
            if (status == 409) return@repeat
            if (status != 201) throw ApiException(status, "Shared linking could not start")
            val pairing = ArcJson.decodeFromString(SharedTvPairing.serializer(), body)
            if (pairing.code != sharedTvNumericCode(publicKey) || !identifier.matches(pairing.requestId) ||
                !identifier.matches(pairing.pollSecret) || pairing.expiresIn !in 1..300 || pairing.interval !in 1..60
            ) throw IOException("Invalid shared pairing")
            return SharedTvLinkAttempt(keys, pairing)
        }
        throw IOException("Could not create a unique pairing code")
    }

    suspend fun poll(attempt: SharedTvLinkAttempt): SharedTvPoll {
        val (status, body) = post(broker, "v1/pairings/poll",
            "request_id" to attempt.pairing.requestId, "poll_secret" to attempt.pairing.pollSecret)
        return when (status) {
            202 -> SharedTvPoll.Waiting
            404 -> SharedTvPoll.Expired
            429, 503 -> SharedTvPoll.SlowDown
            200 -> {
                val result = ArcJson.decodeFromString(BrokerOffer.serializer(), body)
                val server = sharedTvServer(result.origin)
                if (server == null || !identifier.matches(result.id)) throw IOException("Invalid server offer")
                SharedTvPoll.Offered(server, result.origin, result.id)
            }
            else -> throw ApiException(status, "Shared linking could not continue")
        }
    }

    suspend fun claim(attempt: SharedTvLinkAttempt, offer: SharedTvPoll.Offered): SharedTvClaim {
        val (status, body) = post(offer.server, "api/v1/auth/link/shared/challenge", "offer_id" to offer.id)
        if (status != 200) throw ApiException(status, "The Arc server could not issue a challenge")
        val challenge = ArcJson.decodeFromString(LinkChallenge.serializer(), body).challenge
        if (!identifier.matches(challenge)) throw IOException("Invalid shared linking challenge")
        val message = sharedTvClaimMessage(offer.origin, attempt.pairing.requestId, offer.id, challenge)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(attempt.keys.private)
        signer.update(message)
        val (claimStatus, claimBody) = post(offer.server, "api/v1/auth/link/shared/claim",
            "offer_id" to offer.id, "signature" to signer.sign().linkHex())
        if (claimStatus != 200) throw ApiException(claimStatus, "The Arc server could not claim this link")
        val claim = ArcJson.decodeFromString(SharedTvClaim.serializer(), claimBody)
        if (claim.token.isBlank()) throw IOException("Missing Arc device session")
        return claim
    }

    /** Check the issued session over the same non-redirecting client before changing app settings. */
    fun directApi(server: HttpUrl, token: String): ArcApi = ArcApi(server, http, token = { token })

    private suspend fun post(server: HttpUrl, path: String, vararg values: Pair<String, String>): Pair<Int, String> {
        val url = server.newBuilder().addPathSegments(path).build()
        val payload = buildJsonObject { values.forEach { (key, value) -> put(key, value) } }
        val req = Request.Builder().url(url).post(payload.toString().toRequestBody(json)).build()
        return http.newCall(req).awaitText(8192)
    }

    private companion object {
        val json = "application/json".toMediaType()
        val identifier = Regex("[a-f0-9]{64}")
    }
}

internal fun sharedTvServer(origin: String): HttpUrl? {
    val url = origin.toHttpUrlOrNull() ?: return null
    val hostname = Regex("[a-z0-9.-]+\\.[a-z][a-z0-9-]*")
    return url.takeIf {
        it.isHttps && hostname.matches(it.host) && it.username.isEmpty() && it.password.isEmpty() &&
            it.encodedPath == "/" && it.query == null && it.fragment == null &&
            it.toString().removeSuffix("/") == origin
    }
}

private fun BigInteger.coordinate(): ByteArray {
    val bytes = toByteArray()
    return if (bytes.size > 32) bytes.takeLast(32).toByteArray() else ByteArray(32 - bytes.size) + bytes
}

internal fun sharedTvPublicKey(key: ECPublicKey): ByteArray =
    byteArrayOf(4) + key.w.affineX.coordinate() + key.w.affineY.coordinate()

internal fun sharedTvVerification(publicKey: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest("arc-device-verification-v1\n".encodeToByteArray() + publicKey)
        .copyOf(6).linkHex().uppercase()

internal fun sharedTvNumericCode(publicKey: ByteArray): String =
    (sharedTvVerification(publicKey).toLong(16) % 100_000_000).toString().padStart(8, '0')

internal fun sharedTvClaimMessage(origin: String, requestId: String, offerId: String, challenge: String): ByteArray =
    listOf("arc-device-claim-v1", origin, requestId, offerId, challenge).joinToString("\n").encodeToByteArray()

private fun ByteArray.linkHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xff) }
