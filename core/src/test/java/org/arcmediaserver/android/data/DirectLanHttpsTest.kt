package org.arcmediaserver.android.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DirectLanHttpsTest {
    @Test
    fun `preserve path and query while isolating different Arc keys in the connection pool`() {
        val public = "https://arc.example.test/api/v1/stream?id=2".toHttpUrl()
        val home = directLanUrl(public, "10.6.10.3", 8099, "a".repeat(64))
        val another = directLanUrl(public, "10.6.10.3", 8099, "b".repeat(64))

        assertEquals("https", home.scheme)
        assertEquals(8099, home.port)
        assertEquals(public.encodedPath, home.encodedPath)
        assertEquals(public.encodedQuery, home.encodedQuery)
        assertNotEquals(home.host, another.host)
    }
}
