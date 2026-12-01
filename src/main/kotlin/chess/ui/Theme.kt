package chess.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Board palettes. [GLASS] is translucent: the squares let the page gradient through, so the board
 * reads as a pane of frosted glass. Light squares stay lighter than dark ones in every theme, so
 * pieces keep their contrast.
 */
enum class BoardTheme(
    val label: String,
    val light: Color,
    val dark: Color,
    val inkLight: Color,
    val inkDark: Color,
    val glass: Boolean = false,
) {
    SAGE("Sage", Color(0xFFE8E0CB), Color(0xFF6E8A76), Color(0xFF4A4335), Color(0xFFE9E3D2)),
    WALNUT("Walnut", Color(0xFFF0D9B5), Color(0xFFB58863), Color(0xFF4A3A28), Color(0xFFF3E7D3)),
    SLATE("Slate", Color(0xFFDDE4E7), Color(0xFF5C7183), Color(0xFF2F3A42), Color(0xFFE6EDF0)),
    GLASS("Glass", Color(0x3AFFFFFF), Color(0x08FFFFFF), Color(0xE8F5F8FF), Color(0xE8F5F8FF), glass = true),
}

/** Chrome colours for the surrounding UI. Translucent values only make sense over the page gradient. */
@Immutable
data class Chrome(
    val pageTop: Color,
    val pageBottom: Color,
    val panel: Color,
    val panelRaised: Color,
    val hairline: Color,
    val frame: Color,
    val accent: Color,
    val onAccent: Color,
    val danger: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val modal: Color,
    val scrim: Color,
    val glass: Boolean = false,
    val blobA: Color = Color.Transparent,
    val blobB: Color = Color.Transparent,
    val blobC: Color = Color.Transparent,
)

private val ClassicChrome = Chrome(
    pageTop = Color(0xFF121814),
    pageBottom = Color(0xFF090C0A),
    panel = Color(0xFF161C18),
    panelRaised = Color(0xFF1E2620),
    hairline = Color(0xFF2C362E),
    frame = Color(0xFF1B221D),
    accent = Color(0xFFD9A05B),
    onAccent = Color(0xFF191B14),
    danger = Color(0xFFE0604F),
    textPrimary = Color(0xFFEDE9DF),
    textSecondary = Color(0xFF9AA398),
    textMuted = Color(0xFF6A736A),
    modal = Color(0xFF161C18),
    scrim = Color(0x99080B09),
    blobA = Color(0x0FD9A05B),
)

private val GlassChrome = Chrome(
    pageTop = Color(0xFF2B1B57),
    pageBottom = Color(0xFF090A17),
    panel = Color(0x14FFFFFF),
    panelRaised = Color(0x1FFFFFFF),
    hairline = Color(0x2EFFFFFF),
    frame = Color(0x1AFFFFFF),
    accent = Color(0xFF6EE7F9),
    onAccent = Color(0xFF07101C),
    danger = Color(0xFFFF7A90),
    textPrimary = Color(0xFFF4F6FF),
    textSecondary = Color(0xFFC3C9E6),
    textMuted = Color(0xFF8E96BC),
    modal = Color(0xE00C1024),
    scrim = Color(0x8C07091A),
    glass = true,
    blobA = Color(0x707C3AED),
    blobB = Color(0x5A22D3EE),
    blobC = Color(0x44F472B6),
)

fun chromeFor(theme: BoardTheme): Chrome = if (theme.glass) GlassChrome else ClassicChrome

val LocalChrome = staticCompositionLocalOf { ClassicChrome }

@Composable
fun chrome(): Chrome = LocalChrome.current

@Composable
fun ChessTheme(theme: BoardTheme = BoardTheme.SAGE, content: @Composable () -> Unit) {
    val current = chromeFor(theme)
    CompositionLocalProvider(LocalChrome provides current) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = current.accent,
                background = current.pageBottom,
                surface = current.panel,
                onBackground = current.textPrimary,
                onSurface = current.textPrimary,
            ),
            content = content,
        )
    }
}

// Universal families resolve through the platform font manager (DejaVu / Adwaita on Linux).
val DisplayFamily = FontFamily.Serif
val BodyFamily = FontFamily.SansSerif
val MonoFamily = FontFamily.Monospace

/**
 * Type styles. Colours are neutral mid-tones that read on both the dark-green and the glass
 * backgrounds; call sites that need emphasis pass an explicit colour from [Chrome].
 */
object AppType {
    val title = TextStyle(
        fontFamily = DisplayFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 25.sp,
        letterSpacing = 4.sp,
        color = Color(0xFFEDE9DF),
    )
    val overline = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        letterSpacing = 2.sp,
        color = Color(0xFF8A93A0),
    )
    val sectionLabel = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        letterSpacing = 1.6.sp,
        color = Color(0xFF8A93A0),
    )
    val headline = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        color = Color(0xFFEDE9DF),
    )
    val body = TextStyle(
        fontFamily = BodyFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        color = Color(0xFF9AA3AE),
    )
    val san = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        color = Color(0xFFEDE9DF),
    )
    val fen = TextStyle(
        fontFamily = MonoFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 9.5.sp,
        color = Color(0xFF7C8592),
    )
}
