package org.arcmediaserver.android.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** The token travels only in the launcher URL fragment. Keep it out of logs and saved state. */
class FriendInviteLink private constructor(val browserUrl: HttpUrl, val server: HttpUrl, val token: String) {
    companion object {
        private const val launcherHost = "app.arcmediaserver.org"
        private val invitePath = Regex("/invite/([A-Za-z0-9_-]{43})/?")

        fun parse(link: String?): FriendInviteLink? {
            val launcher = link?.takeIf { it.length <= 4096 }?.toHttpUrlOrNull() ?: return null
            if (!launcher.isHttps || launcher.host != launcherHost || launcher.port != 443 ||
                launcher.username.isNotEmpty() || launcher.password.isNotEmpty() ||
                launcher.encodedQuery != null || launcher.encodedPath !in setOf("/invite", "/invite/")) return null

            val target = launcher.fragment?.toHttpUrlOrNull() ?: return null
            if (!target.isHttps || target.host == launcherHost || target.username.isNotEmpty() ||
                target.password.isNotEmpty() || target.encodedQuery != null || target.fragment != null) return null
            val path = invitePath.matchEntire(target.encodedPath) ?: return null
            val server = target.newBuilder().encodedPath("/").build()
            return FriendInviteLink(target, server, path.groupValues[1])
        }
    }
}

@Serializable
data class FriendInvite(
    val name: String,
    @SerialName("server_name") val serverName: String = "",
    @SerialName("app_accept") val appAccept: Boolean = false,
)
