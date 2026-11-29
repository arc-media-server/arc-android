package org.arcmediaserver.android.ui.theme

import org.arcmediaserver.android.data.ArtworkPalette
import org.arcmediaserver.android.data.PaletteColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The same cases as the Apple app's (ArcKit PaletteTests), so both apps tone a title's colours alike. */
class ArtworkWashTest {
    // Compose keeps an sRGB colour as 8 bits a channel.
    private val eps = 1f / 255

    @Test
    fun `the server's corners become a dark calm background`() {
        val bg = ArtworkWash.colors(ArtworkPalette(true, PaletteColors("#ff0000", "#2040c0", "#ffffff", "#000000")))
        assertNotNull(bg)
        bg!!
        assertEquals(4, bg.size)
        for (c in bg) {
            val max = maxOf(c.red, c.green, c.blue)
            assertTrue(max <= 0.30f + eps && max >= 0.12f - eps)
        }
        // Red stays red, only darker and calmer: exactly the Apple app's (0.30, 0.135, 0.135).
        assertEquals(0.30f, bg[0].red, eps)
        assertEquals(0.135f, bg[0].green, eps)
        assertEquals(bg[0].green, bg[0].blue, eps)
        // Blue stays blue.
        assertTrue(bg[1].blue > bg[1].red)
        // White and black become greys.
        assertEquals(bg[2].red, bg[2].blue, eps)
        assertEquals(0.12f, bg[3].red, eps)
    }

    @Test
    fun `no wash when the server has none or a colour doesn't read`() {
        assertNull(ArtworkWash.colors(null))
        assertNull(ArtworkWash.colors(ArtworkPalette(available = false)))
        assertNull(ArtworkWash.colors(ArtworkPalette(true, PaletteColors("#zzz", "#000000", "#000000", "#000000"))))
    }
}
