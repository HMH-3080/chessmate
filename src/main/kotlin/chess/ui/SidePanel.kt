package chess.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import chess.engine.Color as Side
import chess.engine.P
import chess.engine.PieceType
import chess.game.GameStatus
import java.util.Locale

@Composable
fun SidePanel(ui: BoardUi, session: ChessSession, modifier: Modifier = Modifier) {
    Column(modifier) {
        StatusCard(ui, session::exitReview)
        Spacer(Modifier.height(14.dp))
        MaterialCard(ui)
        Spacer(Modifier.height(14.dp))
        MoveListCard(ui, session, Modifier.weight(1f))
        Spacer(Modifier.height(14.dp))
        Controls(ui, session)
        if (ui.notice != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = ui.notice,
                style = AppType.body.copy(color = chrome().accent, fontSize = 11.5.sp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ----------------------------------------------------------------- status

@Composable
private fun StatusCard(ui: BoardUi, onExitReview: () -> Unit) {
    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TurnBadge(ui.side)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = primaryLine(ui),
                    style = AppType.headline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(text = secondaryLine(ui), style = AppType.body.copy(fontSize = 11.5.sp))
            }
            if (ui.reviewing) BackToLiveButton(onExitReview) else StatusChip(ui)
        }
    }
}

@Composable
private fun TurnBadge(side: Side) {
    Box(
        Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(if (chrome().glass) Color(0x33000A18) else chrome().panelRaised)
            .border(1.dp, chrome().hairline, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = PieceArt.image(P.code(side, PieceType.KING)),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
private fun StatusChip(ui: BoardUi) {
    val (label, tint) = when (ui.status) {
        is GameStatus.Checkmate -> "MATE" to chrome().accent
        is GameStatus.Check -> "CHECK" to chrome().danger
        is GameStatus.Draw -> "DRAW" to chrome().textSecondary
        GameStatus.Stalemate -> "DRAW" to chrome().textSecondary
        GameStatus.InProgress -> return
    }
    Box(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = AppType.sectionLabel.copy(color = tint, fontSize = 9.sp, letterSpacing = 1.2.sp),
        )
    }
}

@Composable
private fun BackToLiveButton(onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (hovered) chrome().accent.copy(alpha = 0.22f) else Color.Transparent)
            .border(1.dp, chrome().accent.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
            .hoverable(interaction)
            .clickable(indication = null, interactionSource = interaction) { onClick() }
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text = "BACK TO LIVE",
            style = AppType.sectionLabel.copy(color = chrome().accent, fontSize = 8.5.sp, letterSpacing = 1.1.sp),
        )
    }
}

private fun primaryLine(ui: BoardUi): String = when {
    ui.reviewing -> if (ui.reviewPly == 0) {
        "Starting position"
    } else {
        "Reviewing · move ${(ui.reviewPly + 1) / 2}"
    }
    else -> when (val status = ui.status) {
        is GameStatus.Checkmate -> "${status.winner.label} wins by checkmate"
        is GameStatus.Stalemate -> "Draw by stalemate"
        is GameStatus.Draw -> "Draw · ${status.reason.label}"
        is GameStatus.Check -> "${ui.side.label} to move"
        GameStatus.InProgress -> "${ui.side.label} to move"
    }
}

private fun secondaryLine(ui: BoardUi): String = when {
    ui.reviewing -> "← → to step · Esc resumes"
    ui.gameOver -> "Start a new game to play again"
    ui.thinking -> "Computer is thinking…"
    ui.hintLoading -> "Engine is thinking…"
    ui.status is GameStatus.Check -> "King is in check"
    ui.mode == PlayMode.TWO_PLAYERS -> "Move ${ui.ply / 2 + 1}"
    ui.mode.computerSide == ui.side -> "Computer to move"
    else -> "Your move"
}

// --------------------------------------------------------------- material

@Composable
private fun MaterialCard(ui: BoardUi) {
    PanelCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MATERIAL", style = AppType.sectionLabel)
            Spacer(Modifier.weight(1f))
            if (ui.materialDiff != 0) {
                Text(
                    text = if (ui.materialDiff > 0) "White ahead" else "Black ahead",
                    style = AppType.body.copy(fontSize = 10.5.sp, color = chrome().textMuted),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        CapturedRow(
            label = "White",
            pieces = ui.capturedByWhite,
            pieceSide = Side.BLACK,
            bonus = if (ui.materialDiff > 0) ui.materialDiff / 100.0 else 0.0,
        )
        Spacer(Modifier.height(6.dp))
        CapturedRow(
            label = "Black",
            pieces = ui.capturedByBlack,
            pieceSide = Side.WHITE,
            bonus = if (ui.materialDiff < 0) -ui.materialDiff / 100.0 else 0.0,
        )
    }
}

@Composable
private fun CapturedRow(label: String, pieces: List<PieceType>, pieceSide: Side, bonus: Double) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = AppType.body.copy(fontSize = 11.sp, color = chrome().textMuted),
            modifier = Modifier.width(42.dp),
        )
        if (pieces.isEmpty()) {
            Text("—", style = AppType.body.copy(fontSize = 11.sp, color = chrome().textMuted))
        } else {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pieces.take(14).forEach { type ->
                    Image(
                        bitmap = PieceArt.image(P.code(pieceSide, type)),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        if (bonus > 0) {
            Text(
                text = "+${formatPawns(bonus)}",
                style = AppType.body.copy(fontSize = 11.sp, color = chrome().accent, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

private fun formatPawns(value: Double): String {
    val text = String.format(Locale.US, "%.1f", value)
    return if (text.endsWith(".0")) text.dropLast(2) else text
}

// --------------------------------------------------------------- moves

@Composable
private fun MoveListCard(ui: BoardUi, session: ChessSession, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()

    LaunchedEffect(ui.ply) {
        if (ui.rows.isNotEmpty() && !ui.reviewing) listState.animateScrollToItem(ui.rows.lastIndex)
    }

    PanelCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("MOVES", style = AppType.sectionLabel)
            Spacer(Modifier.weight(1f))
            Text(
                text = if (ui.rows.isEmpty()) "—" else "${ui.ply} ${if (ui.ply == 1) "ply" else "plies"}",
                style = AppType.body.copy(fontSize = 10.5.sp, color = chrome().textMuted),
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (ui.rows.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "No moves yet",
                        style = AppType.body.copy(fontSize = 11.5.sp, color = chrome().textMuted),
                    )
                }
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(ui.rows, key = { it.number }) { row ->
                        MoveRowItem(
                            row = row,
                            livePly = if (ui.reviewing) -1 else ui.ply,
                            cursorPly = ui.reviewPly,
                            onSelect = session::reviewTo,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = ui.fen,
            style = AppType.fen,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MoveRowItem(row: MoveRow, livePly: Int, cursorPly: Int, onSelect: (Int) -> Unit) {
    val rowHasCursor = cursorPly == row.whitePly || cursorPly == row.blackPly
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (rowHasCursor) chrome().panelRaised else Color.Transparent)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${row.number}.",
            style = AppType.body.copy(fontFamily = MonoFamily, fontSize = 11.sp, color = chrome().textMuted),
            modifier = Modifier.width(28.dp),
        )
        MoveCell(
            san = row.white,
            ply = row.whitePly,
            isLive = row.whitePly == livePly,
            isCursor = row.whitePly == cursorPly,
            onSelect = onSelect,
            modifier = Modifier.width(74.dp),
        )
        MoveCell(
            san = row.black,
            ply = row.blackPly,
            isLive = row.blackPly == livePly,
            isCursor = row.blackPly == cursorPly,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun MoveCell(
    san: String?,
    ply: Int,
    isLive: Boolean,
    isCursor: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (san == null || ply <= 0) {
        Spacer(modifier)
        return
    }
    val interaction = remember(ply) { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val color = when {
        isCursor -> chrome().accent
        isLive -> chrome().accent
        hovered -> chrome().textPrimary
        else -> chrome().textPrimary
    }
    Text(
        text = san,
        style = AppType.san.copy(color = color, fontWeight = if (isCursor) FontWeight.Bold else FontWeight.Medium),
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .hoverable(interaction)
            .clickable(indication = null, interactionSource = interaction) { onSelect(ply) }
            .padding(vertical = 2.dp),
    )
}

// --------------------------------------------------------------- controls

@Composable
private fun Controls(ui: BoardUi, session: ChessSession) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelButton(
            label = "New game",
            onClick = session::newGame,
            primary = true,
            modifier = Modifier.weight(1.5f),
        )
        PanelButton(
            label = "Undo",
            onClick = session::undo,
            enabled = ui.canUndo,
            modifier = Modifier.weight(1f),
        )
        PanelButton(
            label = "Flip",
            onClick = session::toggleFlip,
            modifier = Modifier.weight(0.9f),
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PanelButton(
            label = if (ui.hintLoading) "Thinking…" else "Hint",
            onClick = session::requestHint,
            enabled = ui.canHint,
            height = 32.dp,
            modifier = Modifier.weight(1f),
        )
        PanelButton(
            label = "FEN",
            onClick = session::copyFen,
            height = 32.dp,
            modifier = Modifier.weight(0.8f),
        )
        PanelButton(
            label = "PGN",
            onClick = session::copyPgn,
            enabled = ui.ply > 0,
            height = 32.dp,
            modifier = Modifier.weight(0.8f),
        )
    }
}

@Composable
fun PanelCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = chrome()
    val shape = RoundedCornerShape(16.dp)
    val fill: Brush = if (c.glass) {
        // A thin top highlight over a barely-there wash is what reads as "frosted".
        Brush.verticalGradient(listOf(Color(0x22FFFFFF), Color(0x0AFFFFFF)))
    } else {
        SolidColor(c.panel)
    }
    Column(
        modifier
            .clip(shape)
            .background(fill)
            .border(1.dp, c.hairline, shape)
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun PanelButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    height: Dp = 40.dp,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val background = when {
        !enabled -> chrome().panelRaised.copy(alpha = 0.3f)
        primary -> if (hovered) chrome().accent.copy(alpha = 0.85f) else chrome().accent
        hovered -> chrome().panelRaised
        else -> Color.Transparent
    }
    val borderColor = when {
        primary -> Color.Transparent
        enabled -> chrome().hairline
        else -> chrome().hairline.copy(alpha = 0.45f)
    }
    val textColor = when {
        !enabled -> chrome().textMuted
        primary -> chrome().onAccent
        else -> chrome().textPrimary
    }

    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .hoverable(interaction, enabled)
            .clickable(indication = null, interactionSource = interaction, enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AppType.body.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
            ),
        )
    }
}
