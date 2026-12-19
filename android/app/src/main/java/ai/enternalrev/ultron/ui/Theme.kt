package ai.enternalrev.ultron.ui

import ai.enternalrev.ultron.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ── ULTRON HUD palette ──────────────────────────────────────────────────────
val Void = Color(0xFF05060A)
val Panel = Color(0xFF0C1018)
val PanelHi = Color(0xFF131926)
val Crimson = Color(0xFFFF2D3A)
val CrimsonDeep = Color(0xFFB3121F)
val Cyan = Color(0xFF22D3EE)
val Amber = Color(0xFFFFB020)
val Violet = Color(0xFFA78BFA)
val Green = Color(0xFF34D399)
val Pink = Color(0xFFF472B6)
val Sky = Color(0xFF38BDF8)
val Orange = Color(0xFFFF7A18)
val TextPrimary = Color(0xFFF2F4F8)
val TextMuted = Color(0xFF93A0B4)
val OutlineDark = Color(0xFF223047)
val OnCrimson = Color(0xFF1A0306)

val Orbitron = FontFamily(
    Font(R.font.orbitron, FontWeight.Normal),
    Font(R.font.orbitron, FontWeight.Bold),
    Font(R.font.orbitron, FontWeight.Black),
)

val JetBrains = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.Bold),
)

val UltronTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = Orbitron, fontWeight = FontWeight.Black, fontSize = 34.sp,
        letterSpacing = 2.sp, lineHeight = 40.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = Orbitron, fontWeight = FontWeight.Black, fontSize = 24.sp,
        letterSpacing = 2.sp, lineHeight = 30.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Orbitron, fontWeight = FontWeight.Bold, fontSize = 18.sp,
        letterSpacing = 1.4.sp, lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = Orbitron, fontWeight = FontWeight.Bold, fontSize = 14.sp,
        letterSpacing = 1.sp, lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = JetBrains, fontWeight = FontWeight.Normal, fontSize = 15.sp,
        lineHeight = 23.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = JetBrains, fontWeight = FontWeight.Normal, fontSize = 13.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = JetBrains, fontWeight = FontWeight.Normal, fontSize = 12.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = Orbitron, fontWeight = FontWeight.Bold, fontSize = 12.sp,
        letterSpacing = 1.2.sp, lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Orbitron, fontWeight = FontWeight.Bold, fontSize = 11.sp,
        letterSpacing = 1.sp, lineHeight = 15.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = JetBrains, fontWeight = FontWeight.Medium, fontSize = 10.sp,
        letterSpacing = 0.8.sp, lineHeight = 14.sp,
    ),
)

private val UltronColors = darkColorScheme(
    primary = Crimson,
    onPrimary = OnCrimson,
    primaryContainer = Color(0xFF3A0A10),
    onPrimaryContainer = Color(0xFFFFD9DC),
    secondary = Cyan,
    onSecondary = Color(0xFF00222A),
    secondaryContainer = Color(0xFF0B3A44),
    onSecondaryContainer = Color(0xFFC8F7FF),
    tertiary = Amber,
    onTertiary = Color(0xFF2A1A00),
    background = Void,
    onBackground = TextPrimary,
    surface = Panel,
    onSurface = TextPrimary,
    surfaceVariant = PanelHi,
    onSurfaceVariant = TextMuted,
    outline = OutlineDark,
    outlineVariant = Color(0xFF182233),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF1A0306),
    errorContainer = Color(0xFF4A1016),
    onErrorContainer = Color(0xFFFFDADB),
    scrim = Color(0xCC000000),
)

/** HUD accent colour per operating mode. */
fun modeColor(mode: String): Color = when (mode.uppercase()) {
    "LISTENING" -> Cyan
    "THINKING" -> Amber
    "SPEAKING" -> Crimson
    "CODE" -> Crimson
    "SEARCH" -> Cyan
    "PURGE" -> Orange
    "GHOST" -> Violet
    "SENTRY" -> Crimson
    "MATRIX" -> Green
    "SONIC" -> Pink
    "COGNITION" -> Sky
    else -> Crimson.copy(alpha = 0.85f)
}

@Composable
fun UltronTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = UltronColors,
        typography = UltronTypography,
        content = content,
    )
}
