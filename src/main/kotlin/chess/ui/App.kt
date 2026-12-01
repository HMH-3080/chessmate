package chess.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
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
    var showSettings by remember { mutableStateOf(false) }

    // Computer opponent: scheduled whenever it is the engine's turn.
    LaunchedEffect(ui.ply, ui.mode, ui.side, ui.status, ui.settings.difficulty) {
        if (session.computerToMove) {
            session.setThinking(true)
            try {
                delay(300)
                val reply = withContext(Dispatchers.Default) {
                    Engine.bestMove(session.currentPosition(), session.difficulty)
                }
                session.applyComputerMove(reply)
            } finally {
                session.setThinking(false)
            }
        }
    }

    // Hint requests run off the UI thread.
    LaunchedEffect(ui.hintLoading, ui.ply) {
        if (ui.hintLoading) {
            val move = withContext(Dispatchers.Default) {
                Engine.bestMove(session.currentPosition(), timeMs = 1200, maxDepth = 6)
            }
            session.showHint(move)
        }
    }

    // Sound effects are driven by a cue stamped with a sequence number.
    LaunchedEffect(ui.soundCue) {
        val cue = ui.soundCue
        if (cue != null) Sounds.play(cue.event, enabled = ui.settings.sound)
    }

    LaunchedEffect(ui.notice) {
        if (ui.notice != null) {
            delay(1900)
            session.clearNotice()
        }
    }

    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    val colors = chrome()

    fun DrawScope.bloom(color: Color, cx: Float, cy: Float, r: Float) {
        val center = Offset(size.width * cx, size.height * cy)
        val radius = size.width * r
        if (color.alpha == 0f) return
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color, color.copy(alpha = 0f)),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.pageTop, colors.pageBottom)))
            .drawBehind {
                if (colors.glass) {
                    // Soft out-of-focus light behind the frosted panels.
                    bloom(colors.blobA, 0.16f, 0.06f, 0.62f)
                    bloom(colors.blobB, 0.92f, 0.18f, 0.55f)
                    bloom(colors.blobC, 0.35f, 1.02f, 0.60f)
                } else {
                    bloom(colors.accent.copy(alpha = 0.06f), 0.16f, -0.08f, 0.60f)
                }
            }
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    event.key == Key.Escape -> {
                        when {
                            showSettings -> showSettings = false
                            session.ui.reviewing -> session.exitReview()
                            else -> return@onPreviewKeyEvent false
                        }
                        true
                    }
                    event.isCtrlPressed && event.isShiftPressed && event.key == Key.C -> {
                        session.copyPgn(); true
                    }
                    event.isCtrlPressed && event.key == Key.Z -> {
                        session.undo(); true
                    }
                    event.isCtrlPressed && event.key == Key.N -> {
                        session.newGame(); true
                    }
                    event.isCtrlPressed && event.key == Key.C -> {
                        session.copyFen(); true
                    }
                    event.isCtrlPressed -> false
                    event.key == Key.DirectionLeft -> {
                        session.stepBack(); true
                    }
                    event.key == Key.DirectionRight -> {
                        session.stepForward(); true
                    }
                    event.key == Key.MoveHome -> {
                        session.reviewStart(); true
                    }
                    event.key == Key.MoveEnd -> {
                        session.exitReview(); true
                    }
                    event.key == Key.H -> {
                        session.requestHint(); true
                    }
                    event.key == Key.F -> {
                        session.toggleFlip(); true
                    }
                    event.key == Key.S -> {
                        showSettings = !showSettings; true
                    }
                    else -> false
                }
            }
            .padding(22.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Header(ui, session, onOpenSettings = { showSettings = true })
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

        if (showSettings) {
            SettingsOverlay(session, onClose = { showSettings = false })
        }
    }
}

@Composable
private fun Header(ui: BoardUi, session: ChessSession, onOpenSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column {
            Text("CHESSMATE", style = AppType.title)
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(26.dp)
                        .height(2.dp)
                        .background(chrome().accent),
                )
                Spacer(Modifier.width(10.dp))
                Text("COMPOSE MULTIPLATFORM · DESKTOP", style = AppType.overline)
            }
        }
        Spacer(Modifier.weight(1f))
        ModeChips(ui.mode, session::setMode)
        Spacer(Modifier.width(10.dp))
        GhostButton("Settings", onOpenSettings)
    }
}

@Composable
private fun ModeChips(current: PlayMode, onSelect: (PlayMode) -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(chrome().panel)
            .border(1.dp, chrome().hairline, RoundedCornerShape(12.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PlayMode.entries.forEach { mode ->
            val selected = mode == current
            val interaction = remember(mode) { MutableInteractionSource() }
            Box(
                Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) chrome().accent else Color.Transparent)
                    .clickable(indication = null, interactionSource = interaction) { onSelect(mode) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = mode.label,
                    style = AppType.body.copy(
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) chrome().onAccent else chrome().textSecondary,
                    ),
                )
            }
        }
    }
}

@Composable
private fun GhostButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (hovered) chrome().panelRaised else chrome().panel)
            .border(1.dp, chrome().hairline, RoundedCornerShape(10.dp))
            .hoverable(interaction)
            .clickable(indication = null, interactionSource = interaction) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            style = AppType.body.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = chrome().textSecondary),
        )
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
            .background(chrome().scrim)
            .clickable(indication = null, interactionSource = scrimInteraction) { onDismiss() },
        contentAlignment = Alignment.Center,
    ) {
        val cardInteraction = remember { MutableInteractionSource() }
        Column(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(chrome().modal)
                .border(1.dp, chrome().hairline, RoundedCornerShape(18.dp))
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
                            .background(chrome().panelRaised)
                            .border(1.dp, chrome().hairline, RoundedCornerShape(12.dp))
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

@Composable
internal fun SettingsOverlay(session: ChessSession, onClose: () -> Unit) {
    val settings = session.ui.settings
    val scrimInteraction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .fillMaxSize()
            .background(chrome().scrim)
            .clickable(indication = null, interactionSource = scrimInteraction) { onClose() },
        contentAlignment = Alignment.Center,
    ) {
        val cardInteraction = remember { MutableInteractionSource() }
        Column(
            Modifier
                .width(440.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(chrome().modal)
                .border(1.dp, chrome().hairline, RoundedCornerShape(18.dp))
                .clickable(indication = null, interactionSource = cardInteraction) { }
                .padding(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("SETTINGS", style = AppType.sectionLabel)
                Spacer(Modifier.weight(1f))
                GhostButton("Close", onClose)
            }

            Spacer(Modifier.height(20.dp))
            Text("BOARD", style = AppType.sectionLabel)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BoardTheme.entries.forEach { theme ->
                    ThemeSwatch(
                        theme = theme,
                        selected = theme == settings.theme,
                        onClick = { session.updateSettings { it.copy(theme = theme) } },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("COMPUTER STRENGTH", style = AppType.sectionLabel)
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Engine.Difficulty.entries.forEach { level ->
                    SettingChip(
                        label = level.label,
                        selected = level == settings.difficulty,
                        onClick = { session.updateSettings { it.copy(difficulty = level) } },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("DISPLAY", style = AppType.sectionLabel)
            Spacer(Modifier.height(6.dp))
            ToggleRow("Coordinates", settings.coordinates) { value ->
                session.updateSettings { it.copy(coordinates = value) }
            }
            ToggleRow("Legal move hints", settings.moveHints) { value ->
                session.updateSettings { it.copy(moveHints = value) }
            }
            ToggleRow("Last move highlight", settings.lastMoveHighlight) { value ->
                session.updateSettings { it.copy(lastMoveHighlight = value) }
            }
            var soundProblem by remember { mutableStateOf<String?>(null) }
            ToggleRow(
                label = "Sound effects",
                checked = settings.sound,
                onChange = { value -> session.updateSettings { it.copy(sound = value) } },
                action = {
                    GhostButton("Test") {
                        val played = Sounds.playNow(SoundEvent.CAPTURE)
                        soundProblem = if (played) null else Sounds.lastError ?: "No audio device"
                    }
                },
            )
            if (!settings.sound) {
                Text(
                    "Sound is switched off.",
                    style = AppType.body.copy(fontSize = 10.5.sp, color = chrome().textMuted),
                )
            }
            soundProblem?.let { problem ->
                Text(
                    "Audio unavailable — $problem",
                    style = AppType.body.copy(fontSize = 10.5.sp, color = chrome().danger),
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                "Shortcuts: ← → review · H hint · F flip · Ctrl+Z undo · Ctrl+N new game",
                style = AppType.body.copy(fontSize = 10.5.sp, color = chrome().textMuted),
            )
        }
    }
}

@Composable
private fun ThemeSwatch(theme: BoardTheme, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember(theme) { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(width = 84.dp, height = 56.dp)
                .clip(RoundedCornerShape(10.dp))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) chrome().accent else if (hovered) chrome().textMuted else chrome().hairline,
                    shape = RoundedCornerShape(10.dp),
                )
                .hoverable(interaction)
                .clickable(indication = null, interactionSource = interaction) { onClick() },
        ) {
            val squareLight = if (theme.glass) Color(0x5CFFFFFF) else theme.light
            val squareDark = if (theme.glass) Color(0x1AFFFFFF) else theme.dark
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (theme.glass) {
                            Modifier.background(
                                Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFF22D3EE))),
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        Box(Modifier.weight(1f).fillMaxSize().background(squareLight))
                        Box(Modifier.weight(1f).fillMaxSize().background(squareDark))
                    }
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        Box(Modifier.weight(1f).fillMaxSize().background(squareDark))
                        Box(Modifier.weight(1f).fillMaxSize().background(squareLight))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = theme.label,
            style = AppType.body.copy(
                fontSize = 10.5.sp,
                color = if (selected) chrome().accent else chrome().textMuted,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

@Composable
private fun SettingChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val interaction = remember(label) { MutableInteractionSource() }
    Box(
        Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) chrome().accent else chrome().panelRaised)
            .border(1.dp, if (selected) Color.Transparent else chrome().hairline, RoundedCornerShape(9.dp))
            .clickable(indication = null, interactionSource = interaction) { onClick() }
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            style = AppType.body.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) chrome().onAccent else chrome().textSecondary,
            ),
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    action: (@Composable () -> Unit)? = null,
    onChange: (Boolean) -> Unit,
) {
    val knob by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(140),
        label = "toggle",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) {
                onChange(!checked)
            }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = AppType.body.copy(fontSize = 12.sp, color = chrome().textPrimary),
        )
        Spacer(Modifier.weight(1f))
        if (action != null) {
            action()
            Spacer(Modifier.width(12.dp))
        }
        Box(
            Modifier
                .width(38.dp)
                .height(21.dp)
                .clip(CircleShape)
                .background(if (checked) chrome().accent else chrome().panelRaised)
                .border(1.dp, if (checked) Color.Transparent else chrome().hairline, CircleShape),
        ) {
            Box(
                Modifier
                    .offset(x = (3f + knob * 17f).dp, y = 3.dp)
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(if (checked) chrome().onAccent else chrome().textMuted),
            )
        }
    }
}
