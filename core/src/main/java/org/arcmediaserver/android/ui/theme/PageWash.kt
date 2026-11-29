package org.arcmediaserver.android.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Rect
import org.arcmediaserver.android.data.ArtworkPalette

/**
 * The page's background, as the Apple app's: four colours blended corner to corner (top left, top
 * right, bottom left, bottom right). A title's page passes its artwork's colours from the server
 * ([ArtworkWash.colors]); without them, and on every other page, it's Arc's soft grey blend
 * ([ArcColors.Wash]). New colours fade in over 0.8 s.
 */
@Composable
fun PageWash(colors: List<Color>? = null, modifier: Modifier = Modifier, paint: () -> Boolean = { true }) {
    val c = colors?.takeIf { it.size == 4 } ?: ArcColors.Wash
    val spec = tween<Color>(800)
    val tl = animateColorAsState(c[0], spec, label = "wash-tl")
    val tr = animateColorAsState(c[1], spec, label = "wash-tr")
    val bl = animateColorAsState(c[2], spec, label = "wash-bl")
    val br = animateColorAsState(c[3], spec, label = "wash-br")
    Box(modifier.fillMaxSize().drawBehind { if (paint()) drawWash(tl.value, tr.value, bl.value, br.value) })
}

/**
 * Four corners blended across the area: the top edge's colours left to right, then the bottom
 * edge's over them, fading in from the top (the same blend as Apple's 2×2 mesh gradient).
 */
fun DrawScope.drawWash(topLeft: Color, topRight: Color, bottomLeft: Color, bottomRight: Color) {
    drawRect(Brush.horizontalGradient(listOf(topLeft, topRight)))
    drawIntoCanvas { canvas ->
        canvas.saveLayer(Rect(0f, 0f, size.width, size.height), Paint())
        drawRect(Brush.horizontalGradient(listOf(bottomLeft, bottomRight)))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)), blendMode = BlendMode.DstIn)
        canvas.restore()
    }
}

/** A title's artwork colours, toned for a page background. */
object ArtworkWash {
    /**
     * The palette's four colours (top left, top right, bottom left, bottom right), each toned so
     * white text stays readable on it; null when the server has none or one doesn't read.
     */
    fun colors(palette: ArtworkPalette?): List<Color>? {
        val c = palette?.takeIf { it.available }?.colors ?: return null
        val all = listOf(c.topLeft, c.topRight, c.bottomLeft, c.bottomRight).mapNotNull(::toned)
        return all.takeIf { it.size == 4 }
    }

    /**
     * "#rrggbb", calmer and darker (the Apple app's toning, ArcKit's RGB.toned): the hue is
     * kept, the saturation is at most 0.55 and the brightness sits between 0.12 and 0.30.
     */
    fun toned(hex: String): Color? {
        val rgb = parse(hex) ?: return null
        val (r, g, b) = rgb
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val delta = max - min
        var hue = 0.0
        if (delta > 0) {
            hue = when (max) {
                r -> ((g - b) / delta).rem(6.0)
                g -> (b - r) / delta + 2
                else -> (r - g) / delta + 4
            } / 6
            if (hue < 0) hue += 1
        }
        val saturation = if (max == 0.0) 0.0 else minOf(delta / max * 0.8, 0.55)
        val brightness = (max * 0.6).coerceIn(0.12, 0.30)
        return hsv(hue, saturation, brightness)
    }

    private fun parse(hex: String): Triple<Double, Double, Double>? {
        val digits = hex.removePrefix("#")
        if (digits.length != 6) return null
        val value = digits.toIntOrNull(16) ?: return null
        return Triple(((value shr 16) and 0xFF) / 255.0, ((value shr 8) and 0xFF) / 255.0, (value and 0xFF) / 255.0)
    }

    private fun hsv(hue: Double, s: Double, v: Double): Color {
        val h = hue * 6
        val i = h.toInt() % 6
        val f = h - h.toInt()
        val p = v * (1 - s)
        val q = v * (1 - s * f)
        val t = v * (1 - s * (1 - f))
        val (r, g, b) = when (i) {
            0 -> Triple(v, t, p)
            1 -> Triple(q, v, p)
            2 -> Triple(p, v, t)
            3 -> Triple(p, q, v)
            4 -> Triple(t, p, v)
            else -> Triple(v, p, q)
        }
        return Color(r.toFloat(), g.toFloat(), b.toFloat())
    }
}
