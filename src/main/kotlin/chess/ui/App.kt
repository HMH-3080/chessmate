package chess.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import chess.ai.Engine
import chess.engine.P
import chess.engine.PieceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun App(session: ChessSession = remember { ChessSession() }) {
    val ui = session.ui

    // Computer opponent: scheduled whenever it is the engine's turn.
    LaunchedEffect(ui.ply, ui.mode, ui.side, ui.status) {
        if (session.computerToMove) {
            session.setThinking(true)
            try {
                delay(340)
                val reply = withContext(Dispatchers.Default) {
                    Engine.bestMove(session.currentPosition(), timeMs = 1100)
                }
                session.applyComputerMove(reply)
            } finally {
                session.setThinking(false)
            }
        }
    }

    LaunchedEffect(ui.notice) {
        if (ui.notice != null) {
            delay(1900)
            session.clearNotice()
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Palette.PageTop, Palette.PageBottom)))
            .drawBehind {
                val radius = size.width * 0.6f
                val center = Offset(size.width * 0.16f, -radius * 0.25f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Palette.Accent.copy(alpha = 0.06f), Color.Transparent),
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    event.isCtrlPressed && event.key == Key.Z -> {
                        session.undo(); true
                    }
                    event.isCtrlPressed && event.key == Key.N -> {
                        session.newGame(); true
                    }
                    event.isCtrlPressed && event.key == Key.C -> {
                        session.copyFen(); true
                    }
                    !event.isCtrlPressed && event.key == Key.F -> {
                        session.toggleFlip(); true
                    }
                    else -> false
                }
            }
            .padding(22.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Header(ui, session)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier.weight(1f).fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    BoardView(ui, session::tapSquare, Modifier.fillMaxSize())
                }
                Spacer(Modifier.width(20.dp))
                SidePanel(ui, session, Modifier.width(360.dp).fillMaxSize())
            }
        }

        val pending = ui.promotion
        if (pending != null) {
            PromotionOverlay(
                choice = pending,
                onPick = session::choosePromotion,
                onDismiss = session::dismissPromotion,
            )
        }
    }
}

@Composable
private fun Header(ui: BoardUi, session: ChessSession) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text("CHESSMATE", style = AppType.title)
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(26.dp)
                        .height(2.dp)
                        .background(Palette.Accent),
                )
                Spacer(Modifier.width(10.dp))
                Text("COMPOSE MULTIPLATFORM · DESKTOP", style = AppType.overline)
            }
        }
        Spacer(Modifier.weight(1f))
        ModeChips(ui.mode, session::setMode)
    }
}

@Composable
private fun ModeChips(current: PlayMode, onSelect: (PlayMode) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Palette.Panel)
            .border(1.dp, Palette.Hairline, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PlayMode.entries.forEach { mode ->
            val selected = mode == current
            val interaction = remember(mode) { MutableInteractionSource() }
            Box(
                Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) Palette.Accent else Color.Transparent)
                    .clickable(indication = null, interactionSource = interaction) { onSelect(mode) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = mode.label,
                    style = AppType.body.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) Color(0xFF191B14) else Palette.TextSecondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PromotionOverlay(
    choice: PromotionChoice,
    onPick: (PieceType) -> Unit,
    onDismiss: () -> Unit,
) {
    val scrimInteraction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99080B09))
            .clickable(indication = null, interactionSource = scrimInteraction) { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        val cardInteraction = remember { MutableInteractionSource() }
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Palette.Panel)
                .border(1.dp, Palette.Hairline, RoundedCornerShape(18.dp))
                .clickable(indication = null, interactionSource = cardInteraction) { }
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("PROMOTE TO", style = AppType.sectionLabel)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT).forEach { type ->
                    val interaction = remember(type) { MutableInteractionSource() }
                    Box(
                        Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Palette.PanelRaised)
                            .border(1.dp, Palette.Hairline, RoundedCornerShape(12.dp))
                            .clickable(indication = null, interactionSource = interaction) { onPick(type) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = PieceArt.image(P.code(choice.side, type)),
                            contentDescription = type.name.lowercase(),
                            modifier = Modifier.size(46.dp),
                        )
                    }
                }
            }
        }
    }
}
