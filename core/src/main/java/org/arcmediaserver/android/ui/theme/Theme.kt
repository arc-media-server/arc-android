package org.arcmediaserver.android.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/**
 * Arc's colours: the web app's dark tokens (web/src/index.css). Arc is dark only, as the owner
 * chose. The UI has no accent colour (white on black); the logo's teal is defined here and nowhere
 * else in code (the logo drawables and TV banner carry the same teal).
 */
object ArcColors {
    val Background = Color(0xFF0B0B10)
    /**
     * The pages' soft grey blend (top left, top right, bottom left, bottom right; [PageWash]), the
     * Apple app's: every page's background, and a title's until its artwork's colours arrive.
     */
    val Wash = listOf(Color(0xFF25282D), Color(0xFF222429), Color(0xFF1B1B1D), Color(0xFF1E1F1E))
    val Surface = Color(0xFF15151C)
    val Surface2 = Color(0xFF1F1F28)
    val Surface3 = Color(0xFF2A2A35)
    val Foreground = Color(0xFFF5F5F7)
    val Muted = Color(0xFFA1A1AD)
    // The faintest text (hints, placeholders): at least 4.5:1 on every surface, as Google's TV guidance asks.
    val Subtle = Color(0xFF92929F)
    /** A placeholder in a focused (white) field: 4.8:1 on Foreground. */
    val SubtleOnLight = Color(0xFF6B6B78)
    // Owner-confirmed TV controls (server #499).
    val Pill = Color.White.copy(alpha = 0.10f)
    val SelectedPill = Color.White.copy(alpha = 0.18f)
    // No UI colour (owner, 1 November): Accent (focus rings, highlights, progress) and
    // AccentStrong (filled badges and buttons, with OnAccent text) are white; Arc's teal is the
    // logo's alone (LogoLight → LogoStrong, the drawables and TV banner).
    val Accent = Color(0xFFF5F5F7)
    val AccentStrong = Color(0xFFF5F5F7)
    val OnAccent = Color(0xFF0B0B10)
    val LogoLight = Color(0xFF7FDCCD)
    val LogoStrong = Color(0xFF0B7D72)
    val AccentLight = Color(0xFFF5F5F7)
    val Warning = Color(0xFFFFB547)
    val Error = Color(0xFFFF6B6B)

    /** The logo's teal gradient: for Arc's wordmark and mark only. */
    val AccentGradient = Brush.linearGradient(listOf(LogoLight, LogoStrong))

    /** A profile's colour (web/src/components/Avatar.tsx), as a gradient's two ends. */
    fun profile(color: String): List<Color> = when (color) {
        "blue" -> listOf(Color(0xFF38BDF8), Color(0xFF2563EB))
        "teal" -> listOf(Color(0xFF5EEAD4), Color(0xFF0891B2))
        "green" -> listOf(Color(0xFF34D399), Color(0xFF15803D))
        "amber" -> listOf(Color(0xFFFCD34D), Color(0xFFCA8A04))
        "orange" -> listOf(Color(0xFFFB923C), Color(0xFFDC2626))
        "rose" -> listOf(Color(0xFFF472B6), Color(0xFFE11D48))
        "slate" -> listOf(Color(0xFF94A3B8), Color(0xFF334155))
        else -> listOf(Color(0xFFA78BFA), Color(0xFF4F46E5))
    }
}

private val scheme = darkColorScheme(
    primary = ArcColors.Accent,
    onPrimary = ArcColors.OnAccent,
    primaryContainer = ArcColors.AccentStrong,
    onPrimaryContainer = ArcColors.OnAccent,
    secondary = ArcColors.AccentLight,
    background = ArcColors.Background,
    onBackground = ArcColors.Foreground,
    surface = ArcColors.Surface,
    onSurface = ArcColors.Foreground,
    surfaceVariant = ArcColors.Surface2,
    onSurfaceVariant = ArcColors.Muted,
    inverseSurface = ArcColors.Foreground,
    inverseOnSurface = ArcColors.Background,
    border = ArcColors.Surface3,
    error = ArcColors.Error,
)

// Sizes for a 10-foot screen (the TV's 960x540dp canvas).
private val typography = Typography(
    displayMedium = TextStyle(fontSize = 44.sp, lineHeight = 52.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.5).sp),
    displaySmall = TextStyle(fontSize = 36.sp, lineHeight = 44.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold),
    headlineSmall = TextStyle(fontSize = 22.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
    // Material's default is 11sp; nothing on a TV goes below 12sp (Google's TV typography).
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun ArcTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography) {
        // Text outside a Surface takes the page's colour rather than black.
        CompositionLocalProvider(LocalContentColor provides ArcColors.Foreground, content = content)
    }
}

/**
 * The phone and tablet interface's Material 3 colours: Arc's dark tokens, with white as the only
 * emphasis (filled buttons white with black text, the navigation bar's chosen item on Surface3),
 * so Material's own components keep Arc's look with no UI colour.
 */
private val mobileScheme = androidx.compose.material3.darkColorScheme(
    primary = ArcColors.AccentStrong,
    onPrimary = ArcColors.OnAccent,
    primaryContainer = ArcColors.Surface3,
    onPrimaryContainer = ArcColors.Foreground,
    inversePrimary = ArcColors.OnAccent,
    secondary = ArcColors.Foreground,
    onSecondary = ArcColors.OnAccent,
    secondaryContainer = ArcColors.Surface3,
    onSecondaryContainer = ArcColors.Foreground,
    tertiary = ArcColors.Foreground,
    onTertiary = ArcColors.OnAccent,
    background = ArcColors.Background,
    onBackground = ArcColors.Foreground,
    surface = ArcColors.Background,
    onSurface = ArcColors.Foreground,
    surfaceVariant = ArcColors.Surface2,
    onSurfaceVariant = ArcColors.Muted,
    surfaceTint = Color.Transparent,
    surfaceContainerLowest = ArcColors.Background,
    surfaceContainerLow = ArcColors.Surface,
    surfaceContainer = ArcColors.Surface,
    surfaceContainerHigh = ArcColors.Surface2,
    surfaceContainerHighest = ArcColors.Surface3,
    inverseSurface = ArcColors.Foreground,
    inverseOnSurface = ArcColors.Background,
    outline = ArcColors.Subtle,
    outlineVariant = ArcColors.Surface3,
    error = ArcColors.Error,
    onError = ArcColors.OnAccent,
    scrim = Color.Black,
)

/**
 * The phone and tablet interface's theme: Material 3 with its standard phone type scale, in Arc's
 * colours. The TV theme sits underneath so the components both interfaces share (artwork and its
 * placeholders, watched badges) read the same tokens.
 */
@Composable
fun ArcMobileTheme(content: @Composable () -> Unit) {
    ArcTheme {
        androidx.compose.material3.MaterialTheme(colorScheme = mobileScheme) {
            CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ArcColors.Foreground, content = content)
        }
    }
}
