package org.arcmediaserver.android.data

import java.net.URLEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FriendAppHandoffTest {
    private val code = "A".repeat(43)
    private val origin = "https://media.example:8443"
    private fun link(url: String = origin) =
        "arc://friend-handoff?server=" + URLEncoder.encode(url, Charsets.UTF_8.name()) + "&code=" + code

    @Test fun acceptsOnlyAnHttpsOriginAndKeepsTheCodeOutOfTheBrowserUrl() {
        val handoff = requireNotNull(FriendAppHandoff.parse(link()))
        assertEquals("$origin/", handoff.server.toString())
        assertEquals("$origin/?welcome=friend", handoff.browserUrl.toString())
        assertEquals(code, handoff.code)
    }

    @Test fun rejectsOtherSchemesAndExtraData() {
        for (value in listOf(
            link().replace("arc:", "https:"),
            link().replace("friend-handoff", "play"),
            link().replace("?server=", "/other?server="),
            link(origin.replace("https:", "http:")),
            link(origin + "/other"),
            link(origin + "?extra=1"),
            link(origin + "#fragment"),
            link(origin.replace("media.example", "user@media.example")),
            link().dropLast(1),
            link() + "&extra=1",
            "arc://friend-handoff?server=%GG&code=$code",
        )) assertNull(FriendAppHandoff.parse(value))
    }
}
