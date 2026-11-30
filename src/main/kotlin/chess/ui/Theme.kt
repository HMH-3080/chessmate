package chess.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/**
 * A dark, club-room palette: near-black greenery, bone and sage board, amber accents.
 */
object Palette {
    val PageTop = Color(0xFF121814)
    val PageBottom = Color(0xFF090C0A)

    val Panel = Color(0xFF161C18)
    val PanelRaised = Color(0xFF1E2620)
    val Hairline = Color(0xFF2C362E)

    val BoardLight = Color(0xFFE8E0CB)
    val BoardDark = Color(0xFF6E8A76)
    val Frame = Color(0xFF1B221D)

    val Accent = Color(0xFFD9A05B)
    val Danger = Color(0xFFE0604F)

    val TextPrimary = Color(0xFFEDE9DF)
    val TextSecondary = Color(0xFF9AA398)
    val TextMuted = Color(0xFF6A736A)

    val InkOnLight = Color(0xFF4A4335)
    val InkOnDark = Color(0xFFE9E3D2)

    val WhitePiece = Color(0xFFF7F2E4)
    val BlackPiece = Color(0xFF20231E)
}

// Generic families resolve through the platform font manager (DejaVu / Adwaita on Linux).
/** Board palettes. Light squares stay light and dark squares mid-tone in every theme, so the
 *  shared [Palette.InkOnLight] / [Palette.InkOnDark] ink colours remain readable. */
enum class BoardTheme(val label: String, val light: Color, val dark: Color) {
    SAGE("Sage", Color(0xFFE8E0CB), Color(0xFF6E8A76)),
    WALNUT("Walnut", Color(0xFFF0D9B5), Color(0xFFB58863)),
    SLATE("Slate", Color(0xFFDDE4E7), Color(0xFF5C7183)),
}

val DisplayFamily = FontFamily.Serif
val BodyFamily = FontFamily.SansSerif
val MonoFamily = FontFamily.Monospace

@Composable
fun ChessTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Accent,
            background = Palette.PageBottom,
            surface = Palette.Panel,
            onBackground = Palette.TextPrimary,
            onSurface = Palette.TextPrimary,
        ),
        content = content,
    )
}

object AppType {
    val title = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 25.sp,
        letterSpacing = 4.sp,
        color = Palette.TextPrimary,
    )
    val overline = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 2.sp,
        color = Palette.TextMuted,
    )
    val sectionLabel = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 1.6.sp,
        color = Palette.TextMuted,
    )
    val headline = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = Palette.TextPrimary,
    )
    val body = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        color = Palette.TextSecondary,
    )
    val san = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        color = Palette.TextPrimary,
    )
    val fen = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 9.5.sp,
        color = Palette.TextMuted,
    )
}
