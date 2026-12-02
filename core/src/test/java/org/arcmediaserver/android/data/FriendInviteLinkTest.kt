package org.arcmediaserver.android.data

import java.net.URLEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FriendInviteLinkTest {
    private val token = "A".repeat(43)
    private val target = "https://media.example:8443/invite/$token"
    private fun link(url: String = target) =
        "https://app.arcmediaserver.org/invite#" + URLEncoder.encode(url, Charsets.UTF_8.name())

    @Test fun opensTheOriginalHttpsServer() {
        val invite = requireNotNull(FriendInviteLink.parse(link()))
        assertEquals(target, invite.browserUrl.toString())
        assertEquals("https://media.example:8443/", invite.server.toString())
        assertEquals(token, invite.token)
    }

    @Test fun rejectsUnexpectedLaunchersOrDestinations() {
        for (value in listOf(
            link().replace("app.arcmediaserver.org", "other.example"),
            link().replace("/invite#", "/other#"),
            link().replace("/invite#", "/invite?token=x#"),
            link(target.replace("https:", "http:")),
            link(target + "?token=x"),
            link(target + "#nested"),
            link(target.replace("media.example", "user@media.example")),
            link(target.replace("media.example", "app.arcmediaserver.org")),
            link(target.dropLast(1)),
        )) assertNull(FriendInviteLink.parse(value))
    }
}
