package chess.ui

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import chess.engine.Color as Side
import chess.engine.P
import chess.engine.PieceType
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Typeface

/**
 * Pieces are Skia-rendered Unicode glyphs drawn once into bitmaps: a blurred contact shadow,
 * a dark rim (cream pieces) or light rim (charcoal pieces), then the solid fill. Drawing 32
 * bitmaps per frame is far cheaper than shaping text on every redraw.
 */
object PieceArt {

    const val RESOLUTION = 256

    private val cache = HashMap<Int, ImageBitmap>(16)

    fun image(code: Int): ImageBitmap = cache.getOrPut(code) { render(code) }

    /** All twelve piece images, used to warm the cache before the board is first drawn. */
    fun preload() {
        for (code in 1..12) image(code)
    }

    private fun render(code: Int): ImageBitmap {
        val type = P.type(code)
        val white = P.color(code) == Side.WHITE

        val bitmap = ImageBitmap(RESOLUTION, RESOLUTION)
        val canvas = Canvas(bitmap).nativeCanvas
        canvas.clear(0x00000000)

        val typeface: Typeface = FontMgr.default.matchFamilyStyle("DejaVu Sans", FontStyle.NORMAL)
            ?: FontMgr.default.matchFamilyStyle("sans-serif", FontStyle.NORMAL)
            ?: Typeface.makeEmpty()
        val font = Font(typeface, RESOLUTION * 0.74f)
        val glyph = type.glyph.toString()

        val width = font.measureTextWidth(glyph)
        val metrics = font.metrics
        val x = (RESOLUTION - width) / 2f
        val y = RESOLUTION / 2f - (metrics.ascent + metrics.descent) / 2f

        val shadow = Paint().apply {
            isAntiAlias = true
            color = if (white) 0x4A14160F else 0x8014160F.toInt()
            maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, RESOLUTION * 0.015f)
        }
        canvas.drawString(glyph, x + RESOLUTION * 0.004f, y + RESOLUTION * 0.022f, font, shadow)

        val rim = Paint().apply {
            isAntiAlias = true
            mode = PaintMode.STROKE
            strokeWidth = RESOLUTION * 0.028f
            color = if (white) 0xFF2B2D26.toInt() else 0x66F2F6EC
        }
        canvas.drawString(glyph, x, y, font, rim)

        val fill = Paint().apply {
            isAntiAlias = true
            mode = PaintMode.FILL
            color = if (white) 0xFFF8F3E6.toInt() else 0xFF21241F.toInt()
        }
        canvas.drawString(glyph, x, y, font, fill)

        return bitmap
    }

    /** Convenience for panels: the piece code for a type and side. */
    fun code(type: PieceType, side: Side): Int = P.code(side, type)
}
