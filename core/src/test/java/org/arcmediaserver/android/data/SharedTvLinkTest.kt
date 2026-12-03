package org.arcmediaserver.android.data

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec

class SharedTvLinkTest {
    @Test
    fun `fingerprint matches Arc for the SEC1 generator point`() {
        val public = (
            "046b17d1f2e12c4247f8bce6e563a440f277037d812deb33a0f4a13945d898c296" +
                "4fe342e2fe1a7f9b8ee7eb4a7c0f9e162bce33576b315ececbb6406837bf51f5"
            ).bytes()
        assertEquals("B8381D2EF6CE", sharedTvVerification(public))
        assertEquals("47296462", sharedTvNumericCode(public))
    }

    @Test
    fun `only canonical HTTPS server origins are accepted`() {
        assertEquals("https://arc.example.test:8443/", sharedTvServer("https://arc.example.test:8443").toString())
        listOf(
            "http://arc.example.test", "https://10.0.0.2", "https://localhost",
            "https://user@arc.example.test", "https://arc.example.test/path", "https://arc.example.test?x=y",
            "https://arc.example.test#x", "https://ARC.example.test", "https://arc.example.test:443",
        ).forEach { assertNull(it, sharedTvServer(it)) }
    }

    @Test
    fun `TV proof is DER signed for the approved server and never goes to the broker`() = runTest {
        val destination = "https://arc.example.test"
        val broker = "https://link.example.test"
        val requestId = "1".repeat(64)
        val pollSecret = "2".repeat(64)
        val offerId = "3".repeat(64)
        val challenge = "4".repeat(64)
        val seen = mutableListOf<String>()
        var publicKey = ""
        var signature = ""
        var device = ""
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val target = "${req.url.scheme}://${req.url.host}${req.url.encodedPath}"
            seen += target
            val bytes = Buffer()
            req.body?.writeTo(bytes)
            val body = Json.parseToJsonElement(bytes.readUtf8()).jsonObject
            fun field(name: String) = body.getValue(name).jsonPrimitive.content
            val (code, payload) = when (target) {
                "$broker/v1/pairings/start" -> {
                    publicKey = field("public_key")
                    device = field("device")
                    assertEquals("numeric", field("format"))
                    val code = sharedTvNumericCode(publicKey.bytes())
                    201 to """{"code":"$code","request_id":"$requestId","poll_secret":"$pollSecret","expires_in":300,"interval":5}"""
                }
                "$broker/v1/pairings/poll" -> 200 to """{"origin":"$destination","offer_id":"$offerId"}"""
                "$destination/api/v1/auth/link/shared/challenge" -> 200 to """{"challenge":"$challenge"}"""
                "$destination/api/v1/auth/link/shared/claim" -> {
                    signature = field("signature")
                    200 to """{"token":"fixture-token"}"""
                }
                else -> 404 to "{}"
            }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("Fixture")
                .body(payload.toResponseBody("application/json".toMediaType())).build()
        }.build()
        val link = SharedTvLink(broker.toHttpUrl(), client)
        val attempt = link.start("Living Room Chromecast")
        val offer = link.poll(attempt) as SharedTvPoll.Offered
        assertEquals("fixture-token", link.claim(attempt, offer).token)
        assertEquals("Living Room Chromecast", device)
        assertEquals(listOf(
            "$broker/v1/pairings/start", "$broker/v1/pairings/poll",
            "$destination/api/v1/auth/link/shared/challenge", "$destination/api/v1/auth/link/shared/claim",
        ), seen)

        val sec1 = publicKey.bytes()
        assertEquals(65, sec1.size)
        assertEquals(4, sec1.first().toInt())
        val curve = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
            .getParameterSpec(ECParameterSpec::class.java)
        val point = ECPoint(BigInteger(1, sec1.copyOfRange(1, 33)), BigInteger(1, sec1.copyOfRange(33, 65)))
        val public = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, curve))
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(public)
        verifier.update("arc-device-claim-v1\n$destination\n$requestId\n$offerId\n$challenge".encodeToByteArray())
        assertTrue(verifier.verify(signature.bytes()))
    }

    private fun String.bytes() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
