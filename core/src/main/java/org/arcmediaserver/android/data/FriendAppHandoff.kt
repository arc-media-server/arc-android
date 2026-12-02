package org.arcmediaserver.android.data

import java.net.URLDecoder
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** A one-use code from the friend’s browser. Keep it out of logs and saved state. */
class FriendAppHandoff private constructor(val server: HttpUrl, val code: String) {
    val browserUrl: HttpUrl
        get() = server.newBuilder().addQueryParameter("welcome", "friend").build()

    companion object {
        private val pattern = Regex("""arc://friend-handoff\?server=([^&#]+)&code=([A-Za-z0-9_-]{43})""")

        fun parse(link: String?): FriendAppHandoff? {
            val match = link?.takeIf { it.length <= 4096 }?.let(pattern::matchEntire) ?: return null
            val origin = try {
                URLDecoder.decode(match.groupValues[1], Charsets.UTF_8.name())
            } catch (_: IllegalArgumentException) {
                return null
            }
            val server = origin.toHttpUrlOrNull() ?: return null
            if (!server.isHttps || server.username.isNotEmpty() || server.password.isNotEmpty() ||
                server.encodedPath != "/" || server.encodedQuery != null || server.fragment != null) return null
            return FriendAppHandoff(server, match.groupValues[2])
        }
    }
}
