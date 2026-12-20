package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.util.Locale

/**
 * ULTRON ships two HUD skins:
 *  - MONO (default): black, white and grey with a single Nothing-style red signal.
 *  - CRIMSON: the classic Ultron crimson/cyan palette.
 */
@Immutable
data class HudPalette(
    val background: Color,
    val panel: Color,
    val panelHi: Color,
    val line: Color,
    val text: Color,
    val muted: Color,
    val dim: Color,
    val accent: Color,
    val onAccent: Color,
    val signal: Color,
    val isMono: Boolean,
)

val MonoPalette = HudPalette(
    background = Color(0xFF000000),
    panel = Color(0xFF090909),
    panelHi = Color(0xFF141414),
    line = Color(0xFF242424),
    text = Color(0xFFF2F2F2),
    muted = Color(0xFF9A9A9A),
    dim = Color(0xFF5C5C5C),
    accent = Color(0xFFFFFFFF),
    onAccent = Color(0xFF000000),
    signal = Color(0xFFD71921),
    isMono = true,
)

val CrimsonPalette = HudPalette(
    background = Color(0xFF05060A),
    panel = Color(0xFF0C1018),
    panelHi = Color(0xFF131926),
    line = Color(0xFF223047),
    text = Color(0xFFF2F4F8),
    muted = Color(0xFF93A0B4),
    dim = Color(0xFF5A6678),
    accent = Color(0xFFFF2D3A),
    onAccent = Color(0xFF1A0306),
    signal = Color(0xFF22D3EE),
    isMono = false,
)

val AmberPalette = HudPalette(
    background = Color(0xFF050403),
    panel = Color(0xFF0D0A06),
    panelHi = Color(0xFF19130A),
    line = Color(0xFF3A2C15),
    text = Color(0xFFF6EEDC),
    muted = Color(0xFFB3A27F),
    dim = Color(0xFF6E6048),
    accent = Color(0xFFFFB020),
    onAccent = Color(0xFF1A1000),
    signal = Color(0xFFFF6A1A),
    isMono = false,
)

val EmeraldPalette = HudPalette(
    background = Color(0xFF020504),
    panel = Color(0xFF06100C),
    panelHi = Color(0xFF0C1D16),
    line = Color(0xFF1B3A2C),
    text = Color(0xFFEAF6EF),
    muted = Color(0xFF8BAF9D),
    dim = Color(0xFF557263),
    accent = Color(0xFF34D399),
    onAccent = Color(0xFF03150D),
    signal = Color(0xFFFF5C5C),
    isMono = false,
)

val LocalHud = staticCompositionLocalOf { MonoPalette }
val LocalHaptics = staticCompositionLocalOf { true }

val Doto = FontFamily(
    Font(R.font.doto_regular, FontWeight.Normal),
    Font(R.font.doto_medium, FontWeight.Medium),
    Font(R.font.doto_bold, FontWeight.Bold),
    Font(R.font.doto_black, FontWeight.Black),
)

val JetBrains = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)

val UltronTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = Doto, fontWeight = FontWeight.Black, fontSize = 42.sp,
        letterSpacing = 2.sp, lineHeight = 46.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = Doto, fontWeight = FontWeight.Black, fontSize = 30.sp,
        letterSpacing = 2.4.sp, lineHeight = 34.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Doto, fontWeight = FontWeight.Bold, fontSize = 20.sp,
        letterSpacing = 1.8.sp, lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = Doto, fontWeight = FontWeight.Bold, fontSize = 15.sp,
        letterSpacing = 1.2.sp, lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = JetBrains, fontWeight = FontWeight.Normal, fontSize = 15.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = JetBrains, fontWeight = FontWeight.Normal, fontSize = 13.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = JetBrains, fontWeight = FontWeight.Normal, fontSize = 12.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = Doto, fontWeight = FontWeight.Bold, fontSize = 12.sp,
        letterSpacing = 1.6.sp, lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Doto, fontWeight = FontWeight.Medium, fontSize = 11.sp,
        letterSpacing = 1.4.sp, lineHeight = 15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrains, fontWeight = FontWeight.Medium, fontSize = 10.sp,
        letterSpacing = 0.6.sp, lineHeight = 14.sp,
    ),
)

/** The accent colour for a HUD mode, resolved against the active skin. */
@Composable
fun modeColor(mode: String): Color {
    val h = LocalHud.current
    val m = mode.uppercase(Locale.ROOT)
    if (!h.isMono) {
        return when (m) {
            "LISTENING" -> Color(0xFF22D3EE)
            "THINKING" -> Color(0xFFFFB020)
            "SPEAKING" -> Color(0xFFFF2D3A)
            "CODE" -> Color(0xFFFF2D3A)
            "SEARCH" -> Color(0xFF22D3EE)
            "PURGE" -> Color(0xFFFF7A18)
            "GHOST" -> Color(0xFFA78BFA)
            "SENTRY" -> Color(0xFFFF2D3A)
            "MATRIX" -> Color(0xFF34D399)
            "SONIC" -> Color(0xFFF472B6)
            "COGNITION" -> Color(0xFF38BDF8)
            else -> Color(0xFFFF2D3A)
        }
    }
    return when (m) {
        "LISTENING", "SPEAKING", "PURGE" -> h.signal
        "THINKING", "SEARCH", "COGNITION", "SENTRY", "MATRIX" -> h.text
        "GHOST", "SONIC" -> h.muted
        else -> h.muted
    }
}

/** Human-readable mode names used in the UI (the internal names stay short). */
fun modeLabel(mode: String): String = when (mode.uppercase(Locale.ROOT)) {
    "IDLE" -> "STANDBY"
    "LISTENING" -> "LISTENING"
    "THINKING" -> "PROCESSING"
    "SPEAKING" -> "SPEAKING"
    "SENTRY" -> "TELEMETRY"
    "MATRIX" -> "CONTROL"
    "GHOST" -> "APPS"
    "SEARCH" -> "RECON"
    "SONIC" -> "MEDIA"
    "COGNITION" -> "MEMORY"
    "PURGE" -> "PURGE"
    "CODE" -> "CODE"
    else -> mode.uppercase(Locale.ROOT)
}

private fun scheme(h: HudPalette) = darkColorScheme(
    primary = h.accent,
    onPrimary = h.onAccent,
    primaryContainer = h.panelHi,
    onPrimaryContainer = h.text,
    secondary = h.text,
    onSecondary = h.background,
    secondaryContainer = h.panelHi,
    onSecondaryContainer = h.text,
    tertiary = h.signal,
    onTertiary = h.onAccent,
    background = h.background,
    onBackground = h.text,
    surface = h.panel,
    onSurface = h.text,
    surfaceVariant = h.panelHi,
    onSurfaceVariant = h.muted,
    outline = h.line,
    outlineVariant = h.line,
    error = h.signal,
    onError = h.onAccent,
    errorContainer = h.panelHi,
    onErrorContainer = h.text,
    scrim = Color(0xCC000000),
)

@Composable
fun UltronTheme(theme: String = "mono", content: @Composable () -> Unit) {
    val palette = when (theme.lowercase(Locale.ROOT)) {
        "crimson" -> CrimsonPalette
        "amber" -> AmberPalette
        "emerald" -> EmeraldPalette
        else -> MonoPalette
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalHud provides palette) {
        MaterialTheme(
            colorScheme = scheme(palette),
            typography = UltronTypography,
            content = content,
        )
    }
}
