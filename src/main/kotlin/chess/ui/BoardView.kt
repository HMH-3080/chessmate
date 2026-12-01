package chess.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.util.lerp
import chess.engine.fileChar
import kotlin.math.hypot
import kotlin.math.roundToInt

@Composable
fun BoardView(
    ui: BoardUi,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = chrome()
    val measurer = rememberTextMeasurer()
    val slide = remember { Animatable(1f) }
    var previousPly by remember { mutableIntStateOf(ui.ply) }

    LaunchedEffect(ui.ply, ui.reviewPly) {
        val newMove = ui.ply > previousPly
        previousPly = ui.ply
        if (newMove && ui.reviewPly < 0 && ui.lastFrom >= 0 && ui.lastTo >= 0) {
            slide.snapTo(0f)
            slide.animateTo(1f, tween(durationMillis = 190, easing = FastOutSlowInEasing))
        } else {
            slide.snapTo(1f)
        }
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight)
        Box(
            Modifier
                .size(side)
                .shadow(34.dp, RoundedCornerShape(20.dp), clip = false)
                .background(colors.frame, RoundedCornerShape(20.dp))
                .then(
                    if (colors.glass) {
                        Modifier.border(1.dp, colors.hairline, RoundedCornerShape(20.dp))
                    } else {
                        Modifier
                    },
                )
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
                drawBoard(ui, measurer, slide.value, colors)
            }
        }
    }
}

private fun DrawScope.drawBoard(ui: BoardUi, measurer: TextMeasurer, progress: Float, chrome: Chrome) {
    val cell = size.width / 8f
    val flipped = ui.flipped
    val lightColor = ui.settings.theme.light
    val darkColor = ui.settings.theme.dark
    val inkLight = ui.settings.theme.inkLight
    val inkDark = ui.settings.theme.inkDark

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
                color = if (isLight(square)) lightColor else darkColor,
                topLeft = Offset(col * cell, row * cell),
                size = Size(cell, cell),
            )
        }
    }

    // Frosted glass catches the light across the pane.
    if (ui.settings.theme.glass) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0x1FFFFFFF), Color(0x00FFFFFF), Color(0x14FFFFFF)),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
            ),
        )
    }

    // Last-move trail.
    if (ui.settings.lastMoveHighlight) {
        for (square in intArrayOf(ui.lastFrom, ui.lastTo)) {
            if (square < 0) continue
            drawRect(
                color = chrome.accent.copy(alpha = 0.22f),
                topLeft = topLeftOf(square),
                size = Size(cell, cell),
            )
        }
    }

    // Check glow under the king.
    if (ui.checkSquare >= 0) {
        val center = centerOf(ui.checkSquare)
        drawRect(
            color = chrome.danger.copy(alpha = 0.18f),
            topLeft = topLeftOf(ui.checkSquare),
            size = Size(cell, cell),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(chrome.danger.copy(alpha = 0.80f), chrome.danger.copy(alpha = 0f)),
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
        drawRect(chrome.accent.copy(alpha = 0.24f), corner, Size(cell, cell))
        val inset = cell * 0.04f
        drawRoundRect(
            color = chrome.accent,
            topLeft = corner + Offset(inset, inset),
            size = Size(cell - inset * 2, cell - inset * 2),
            cornerRadius = CornerRadius(cell * 0.06f),
            style = Stroke(width = cell * 0.032f),
        )
    }

    // Piece animation: the moved piece (and the rook when castling) travels between squares.
    val animating = progress < 1f && ui.reviewPly < 0 && ui.lastFrom >= 0 && ui.lastTo >= 0
    val castleRookFrom = if (animating && ui.lastIsCastle) {
        if (ui.lastTo > ui.lastFrom) ui.lastFrom + 3 else ui.lastFrom - 4
    } else {
        -1
    }
    val castleRookTo = if (castleRookFrom >= 0) (ui.lastFrom + ui.lastTo) / 2 else -1
    val hiddenA = if (animating) ui.lastTo else -1
    val hiddenB = if (animating) castleRookTo else -1

    // Pieces.
    for (square in 0..63) {
        if (square == hiddenA || square == hiddenB) continue
        val piece = ui.cells[square]
        if (piece == 0) continue
        val corner = topLeftOf(square)
        drawImage(
            image = PieceArt.image(piece),
            dstOffset = IntOffset(corner.x.roundToInt(), corner.y.roundToInt()),
            dstSize = IntSize(cell.roundToInt(), cell.roundToInt()),
        )
    }

    if (animating) {
        fun travelling(piece: Int, from: Int, to: Int) {
            if (piece == 0 || from < 0 || to < 0) return
            val start = topLeftOf(from)
            val end = topLeftOf(to)
            val x = lerp(start.x, end.x, progress)
            val y = lerp(start.y, end.y, progress)
            drawImage(
                image = PieceArt.image(piece),
                dstOffset = IntOffset(x.roundToInt(), y.roundToInt()),
                dstSize = IntSize(cell.roundToInt(), cell.roundToInt()),
            )
        }
        travelling(ui.cells[ui.lastTo], ui.lastFrom, ui.lastTo)
        if (castleRookTo >= 0) travelling(ui.cells[castleRookTo], castleRookFrom, castleRookTo)
    }

    // Legal-move hints.
    if (ui.settings.moveHints) {
        for (square in ui.targetSquares) {
            val center = centerOf(square)
            val ink = if (isLight(square)) inkLight else inkDark
            if (ui.cells[square] == 0) {
                drawCircle(color = ink.copy(alpha = 0.34f), radius = cell * 0.118f, center = center)
            } else {
                drawCircle(
                    color = ink.copy(alpha = 0.50f),
                    radius = cell * 0.41f,
                    center = center,
                    style = Stroke(width = cell * 0.045f),
                )
            }
        }
    }

    // Engine suggestion.
    ui.hint?.let { move ->
        drawArrow(centerOf(move.from), centerOf(move.to), chrome.accent.copy(alpha = 0.85f), cell)
    }

    // Coordinates inside the edge squares.
    if (ui.settings.coordinates && cell >= 34f) {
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
                    color = if (isLight(square)) inkLight.copy(alpha = 0.65f)
                    else inkDark.copy(alpha = 0.70f),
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
                    color = if (isLight(square)) inkLight.copy(alpha = 0.65f)
                    else inkDark.copy(alpha = 0.70f),
                ),
            )
        }
    }
}

private fun DrawScope.drawArrow(from: Offset, to: Offset, color: Color, cell: Float) {
    val dx = to.x - from.x
    val dy = to.y - from.y
    val length = hypot(dx, dy)
    if (length < cell * 0.2f) return

    val ux = dx / length
    val uy = dy / length
    val head = cell * 0.30f
    val start = Offset(from.x + ux * cell * 0.10f, from.y + uy * cell * 0.10f)
    val tip = Offset(to.x - ux * cell * 0.12f, to.y - uy * cell * 0.12f)
    val shaftEnd = Offset(tip.x - ux * head * 0.85f, tip.y - uy * head * 0.85f)

    drawLine(color, start, shaftEnd, strokeWidth = cell * 0.085f, cap = StrokeCap.Round)

    val base = Offset(tip.x - ux * head, tip.y - uy * head)
    val perpX = -uy * head * 0.52f
    val perpY = ux * head * 0.52f
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(base.x + perpX, base.y + perpY)
        lineTo(base.x - perpX, base.y - perpY)
        close()
    }
    drawPath(path, color)
}
