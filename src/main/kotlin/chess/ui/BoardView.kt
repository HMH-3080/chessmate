package chess.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import chess.engine.fileChar
import kotlin.math.roundToInt

@Composable
fun BoardView(
    ui: BoardUi,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val pulse = remember { Animatable(1f) }

    LaunchedEffect(ui.lastTo) {
        if (ui.lastTo >= 0) {
            pulse.snapTo(1.055f)
            pulse.animateTo(1f, tween(durationMillis = 170, easing = FastOutSlowInEasing))
        }
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Box(
            Modifier
                .size(side)
                .shadow(34.dp, RoundedCornerShape(20.dp), clip = false)
                .background(Palette.Frame, RoundedCornerShape(20.dp))
                .padding(11.dp),
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
                    .pointerInput(ui.flipped) {
                        detectTapGestures { offset ->
                            val cell = size.width / 8f
                            val col = (offset.x / cell).toInt().coerceIn(0, 7)
                            val row = (offset.y / cell).toInt().coerceIn(0, 7)
                            val square = if (ui.flipped) row * 8 + (7 - col) else (7 - row) * 8 + col
                            onSquareTap(square)
                        }
                    },
            ) {
                drawBoard(ui, measurer, pulse.value)
            }
        }
    }
}

private fun DrawScope.drawBoard(ui: BoardUi, measurer: TextMeasurer, pulse: Float) {
    val cell = size.width / 8f
    val flipped = ui.flipped

    fun topLeftOf(square: Int): Offset {
        val file = square and 7
        val rank = square shr 3
        val x = if (flipped) 7 - file else file
        val y = if (flipped) rank else 7 - rank
        return Offset(x * cell, y * cell)
    }

    fun centerOf(square: Int): Offset = topLeftOf(square) + Offset(cell / 2f, cell / 2f)

    fun isLight(square: Int): Boolean = (((square shr 3) + (square and 7)) and 1) == 1

    // Squares.
    for (row in 0..7) {
        for (col in 0..7) {
            val square = if (flipped) row * 8 + (7 - col) else (7 - row) * 8 + col
            drawRect(
                color = if (isLight(square)) Palette.BoardLight else Palette.BoardDark,
                topLeft = Offset(col * cell, row * cell),
                size = Size(cell, cell),
            )
        }
    }

    // Last-move trail.
    for (square in intArrayOf(ui.lastFrom, ui.lastTo)) {
        if (square < 0) continue
        drawRect(
            color = Palette.Accent.copy(alpha = 0.22f),
            topLeft = topLeftOf(square),
            size = Size(cell, cell),
        )
    }

    // Check glow under the king.
    if (ui.checkSquare >= 0) {
        val center = centerOf(ui.checkSquare)
        drawRect(
            color = Palette.Danger.copy(alpha = 0.20f),
            topLeft = topLeftOf(ui.checkSquare),
            size = Size(cell, cell),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Palette.Danger.copy(alpha = 0.80f), Palette.Danger.copy(alpha = 0f)),
                center = center,
                radius = cell * 0.72f,
            ),
            radius = cell * 0.72f,
            center = center,
        )
    }

    // Selected square.
    if (ui.selected >= 0) {
        val corner = topLeftOf(ui.selected)
        drawRect(Palette.Accent.copy(alpha = 0.24f), corner, Size(cell, cell))
        val inset = cell * 0.04f
        drawRoundRect(
            color = Palette.Accent,
            topLeft = corner + Offset(inset, inset),
            size = Size(cell - inset * 2, cell - inset * 2),
            cornerRadius = CornerRadius(cell * 0.06f),
            style = Stroke(width = cell * 0.032f),
        )
    }

    // Pieces.
    for (square in 0..63) {
        val piece = ui.cells[square]
        if (piece == 0) continue
        val image = PieceArt.image(piece)
        val corner = topLeftOf(square)
        if (square == ui.lastTo && pulse > 1f) {
            val grown = cell * pulse
            val inset = (grown - cell) / 2f
            drawImage(
                image = image,
                dstOffset = IntOffset((corner.x - inset).roundToInt(), (corner.y - inset).roundToInt()),
                dstSize = IntSize(grown.roundToInt(), grown.roundToInt()),
            )
        } else {
            drawImage(
                image = image,
                dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()),
                dstSize = IntSize(cell.roundToInt(), cell.roundToInt()),
            )
        }
    }

    // Legal-move hints.
    for (square in ui.targetSquares) {
        val center = centerOf(square)
        val ink = if (isLight(square)) Palette.InkOnLight else Palette.InkOnDark
        if (ui.cells[square] == 0) {
            drawCircle(color = ink.copy(alpha = 0.28f), radius = cell * 0.115f, center = center)
        } else {
            drawCircle(
                color = ink.copy(alpha = 0.40f),
                radius = cell * 0.41f,
                center = center,
                style = Stroke(width = cell * 0.045f),
            )
        }
    }

    // Coordinates inside the edge squares.
    if (cell >= 34f) {
        val labelStyle = TextStyle(
            fontFamily = BodyFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = (cell * 0.145f).toSp(),
        )
        for (col in 0..7) {
            val square = if (flipped) 7 * 8 + (7 - col) else col
            drawText(
                textMeasurer = measurer,
                text = fileChar(square).uppercaseChar().toString(),
                topLeft = Offset(col * cell + cell * 0.06f, 7 * cell + cell * 0.72f),
                style = labelStyle.copy(
                    color = if (isLight(square)) Palette.InkOnLight.copy(alpha = 0.65f)
                    else Palette.InkOnDark.copy(alpha = 0.70f),
                ),
            )
        }
        for (row in 0..7) {
            val square = if (flipped) row * 8 + 7 else (7 - row) * 8
            drawText(
                textMeasurer = measurer,
                text = ((square shr 3) + 1).toString(),
                topLeft = Offset(cell * 0.05f, row * cell + cell * 0.045f),
                style = labelStyle.copy(
                    color = if (isLight(square)) Palette.InkOnLight.copy(alpha = 0.65f)
                    else Palette.InkOnDark.copy(alpha = 0.70f),
                ),
            )
        }
    }
}
