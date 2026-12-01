package chess.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import chess.ai.Engine
import chess.engine.Color
import chess.engine.Move
import chess.engine.P
import chess.engine.PieceType
import chess.engine.Position
import chess.game.Game
import chess.game.GameStatus
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.util.prefs.Preferences

enum class PlayMode(val label: String, val computerSide: Color?) {
    TWO_PLAYERS("Pass & play", null),
    VS_COMPUTER_BLACK("You: White", Color.BLACK),
    VS_COMPUTER_WHITE("You: Black", Color.WHITE),
}

data class MoveRow(
    val number: Int,
    val white: String?,
    val black: String?,
    val whitePly: Int,
    val blackPly: Int,
)

data class PromotionChoice(val from: Int, val to: Int, val side: Color)

/** A sound to play, tagged with a sequence number so identical events retrigger. */
data class SoundCue(val event: SoundEvent, val id: Int)

/** User preferences, persisted between sessions where the platform allows it. */
data class Settings(
    val theme: BoardTheme = BoardTheme.SAGE,
    val coordinates: Boolean = true,
    val moveHints: Boolean = true,
    val lastMoveHighlight: Boolean = true,
    val difficulty: Engine.Difficulty = Engine.Difficulty.NORMAL,
    val sound: Boolean = true,
)

/** Immutable snapshot the UI renders from. */
data class BoardUi(
    val cells: List<Int>,
    val side: Color,
    val selected: Int,
    val targets: List<Move>,
    val lastFrom: Int,
    val lastTo: Int,
    val lastIsCastle: Boolean,
    val checkSquare: Int,
    val status: GameStatus,
    val mode: PlayMode,
    val flipped: Boolean,
    val thinking: Boolean,
    val notice: String?,
    val promotion: PromotionChoice?,
    val rows: List<MoveRow>,
    val capturedByWhite: List<PieceType>,
    val capturedByBlack: List<PieceType>,
    val materialDiff: Int,
    val fen: String,
    val ply: Int,
    val reviewPly: Int,
    val hint: Move?,
    val hintLoading: Boolean,
    val settings: Settings,
    val soundCue: SoundCue?,
) {
    val targetSquares: Set<Int> = targets.mapTo(LinkedHashSet()) { it.to }
    val humanSide: Color? = mode.computerSide?.opponent
    val gameOver: Boolean = status.isOver
    val materialPawns: Double = materialDiff / 100.0
    val reviewing: Boolean get() = reviewPly >= 0
    val canUndo: Boolean get() = ply > 0
    val canHint: Boolean
        get() = !gameOver && !thinking && promotion == null && !reviewing &&
            (mode.computerSide == null || mode.computerSide != side)
    val displayMoveNumber: Int get() = (reviewPly.takeIf { it >= 0 } ?: ply) / 2 + 1
}

/**
 * Owns the game, selection, review cursor and AI scheduling state. Every mutation rebuilds an
 * immutable [BoardUi] so Compose only ever draws a consistent snapshot.
 */
class ChessSession(private val startFen: String = Position.START_FEN) {

    private var game = Game(startFen)
    private var lastMove: Move? = null
    private var selection: Int = -1
    private var candidates: List<Move> = emptyList()
    private var promotion: PromotionChoice? = null
    private var flipped = false
    private var mode = PlayMode.TWO_PLAYERS
    private var thinking = false
    private var notice: String? = null
    private var review: Int? = null
    private var hint: Move? = null
    private var hintLoading = false
    private var settings = SettingsStore.load()
    private var soundCue: SoundCue? = null
    private var soundSequence = 0

    var ui by mutableStateOf(snapshot())
        private set

    val computerToMove: Boolean
        get() {
            val cpu = mode.computerSide ?: return false
            return !game.status.isOver && game.position.side == cpu
        }

    val difficulty: Engine.Difficulty get() = settings.difficulty

    fun currentPosition(): Position = game.position.copy()

    // ------------------------------------------------------------- interaction

    fun tapSquare(sq: Int) {
        if (game.status.isOver || promotion != null || thinking || review != null) return
        val sideToMove = game.position.side
        if (mode.computerSide == sideToMove) return

        if (selection >= 0) {
            val matches = candidates.filter { it.to == sq }
            if (matches.isNotEmpty()) {
                if (matches.size > 1) {
                    promotion = PromotionChoice(selection, sq, sideToMove)
                    refresh()
                } else {
                    apply(matches.first())
                }
                return
            }
        }

        val piece = game.position.board[sq]
        if (piece != 0 && P.color(piece) == sideToMove) {
            selection = sq
            candidates = game.legalMovesFrom(sq)
        } else {
            selection = -1
            candidates = emptyList()
        }
        refresh()
    }

    fun choosePromotion(type: PieceType) {
        val choice = promotion ?: return
        promotion = null
        val move = game.legalMoves()
            .firstOrNull { it.from == choice.from && it.to == choice.to && it.promotion == type }
        if (move != null) apply(move) else refresh()
    }

    fun dismissPromotion() {
        promotion = null
        selection = -1
        candidates = emptyList()
        refresh()
    }

    fun newGame() {
        game = Game(startFen)
        lastMove = null
        selection = -1
        candidates = emptyList()
        promotion = null
        thinking = false
        notice = null
        review = null
        hint = null
        hintLoading = false
        refresh()
    }

    fun undo() {
        if (game.history.isEmpty()) return
        game.undoLast()
        val cpu = mode.computerSide
        if (cpu != null && game.position.side == cpu && game.history.isNotEmpty()) {
            game.undoLast()
        }
        lastMove = game.history.lastOrNull()?.move
        selection = -1
        candidates = emptyList()
        promotion = null
        thinking = false
        review = null
        hint = null
        emit(SoundEvent.MOVE)
        refresh()
    }

    fun toggleFlip() {
        flipped = !flipped
        refresh()
    }

    fun setMode(value: PlayMode) {
        mode = value
        flipped = value == PlayMode.VS_COMPUTER_WHITE
        selection = -1
        candidates = emptyList()
        hint = null
        refresh()
    }

    fun setThinking(value: Boolean) {
        thinking = value
        refresh()
    }

    fun applyComputerMove(move: Move?) {
        thinking = false
        if (move != null && !game.status.isOver && game.position.side == mode.computerSide) {
            if (game.play(move)) {
                lastMove = game.history.lastOrNull()?.move
                emit(cueFor(move))
            }
        }
        refresh()
    }

    // ------------------------------------------------------------------ review

    /** Jump to the position after [ply] moves; `ply >= history.size` returns to the live game. */
    fun reviewTo(ply: Int) {
        val live = game.history.size
        review = when {
            live == 0 -> null
            ply <= 0 -> 0
            ply >= live -> null
            else -> ply
        }
        selection = -1
        candidates = emptyList()
        hint = null
        promotion = null
        refresh()
    }

    fun stepBack() {
        if (game.history.isEmpty()) return
        reviewTo((review ?: game.history.size) - 1)
    }

    fun stepForward() {
        val current = review ?: return
        reviewTo(current + 1)
    }

    fun reviewStart() {
        if (game.history.isEmpty()) return
        reviewTo(0)
    }

    fun exitReview() {
        if (review == null) return
        review = null
        refresh()
    }

    // -------------------------------------------------------------------- hint

    fun requestHint() {
        val current = ui
        if (!current.canHint || hintLoading) return
        hintLoading = true
        hint = null
        refresh()
    }

    fun showHint(move: Move?) {
        hintLoading = false
        hint = move
        refresh()
    }

    // ---------------------------------------------------------------- settings

    fun updateSettings(transform: (Settings) -> Settings) {
        settings = transform(settings)
        SettingsStore.save(settings)
        refresh()
    }

    // ------------------------------------------------------------------ export

    fun copyFen() {
        val reviewing = review
        val text = if (reviewing == null) game.fen() else game.positionAt(reviewing).toFen()
        notice = copyToClipboard(text, "FEN copied to clipboard")
        refresh()
    }

    fun copyPgn() {
        notice = when {
            game.history.isEmpty() -> "No moves to copy yet"
            else -> copyToClipboard(game.toPgn(), "PGN copied to clipboard")
        }
        refresh()
    }

    fun clearNotice() {
        if (notice == null) return
        notice = null
        refresh()
    }

    private fun copyToClipboard(text: String, success: String): String = runCatching {
        val transferable = StringSelection(text)
        Toolkit.getDefaultToolkit().systemClipboard.setContents(transferable, transferable)
    }.fold(onSuccess = { success }, onFailure = { "Clipboard unavailable" })

    // ------------------------------------------------------------------ internals

    private fun apply(move: Move) {
        if (game.play(move)) {
            lastMove = move
            selection = -1
            candidates = emptyList()
            promotion = null
            hint = null
            review = null
            emit(cueFor(move))
        }
        refresh()
    }

    /** Picks the most meaningful sound for the move that was just played. */
    private fun cueFor(move: Move): SoundEvent = when (val current = game.status) {
        is GameStatus.Checkmate -> SoundEvent.GAME_END
        is GameStatus.Draw, GameStatus.Stalemate -> SoundEvent.DRAW
        is GameStatus.Check -> SoundEvent.CHECK
        else -> when {
            move.promotion != null -> SoundEvent.PROMOTE
            move.captured != 0 -> SoundEvent.CAPTURE
            move.isCastle -> SoundEvent.CASTLE
            else -> SoundEvent.MOVE
        }
    }

    private fun emit(event: SoundEvent) {
        soundCue = SoundCue(event, ++soundSequence)
    }

    private fun refresh() {
        ui = snapshot()
    }

    private fun snapshot(): BoardUi {
        val live = game.history.size
        val reviewPly = review ?: -1
        val displayPly = if (reviewPly >= 0) reviewPly else live
        val position = if (reviewPly >= 0) game.positionAt(reviewPly) else game.position
        val displayMove = if (reviewPly > 0) game.history[reviewPly - 1].move else lastMove?.takeIf { reviewPly < 0 }
        val checkSquare = if (position.inCheck(position.side)) position.kingSquare(position.side) else -1

        return BoardUi(
            cells = position.board.toList(),
            side = position.side,
            selected = selection,
            targets = candidates,
            lastFrom = displayMove?.from ?: -1,
            lastTo = displayMove?.to ?: -1,
            lastIsCastle = displayMove?.isCastle == true,
            checkSquare = checkSquare,
            status = game.status,
            mode = mode,
            flipped = flipped,
            thinking = thinking,
            notice = notice,
            promotion = promotion,
            rows = buildRows(),
            capturedByWhite = game.capturesByWhite(displayPly),
            capturedByBlack = game.capturesByBlack(displayPly),
            materialDiff = position.materialBalance(),
            fen = position.toFen(),
            ply = live,
            reviewPly = reviewPly,
            hint = hint,
            hintLoading = hintLoading,
            settings = settings,
            soundCue = soundCue,
        )
    }

    private fun buildRows(): List<MoveRow> {
        val history = game.history
        val rows = ArrayList<MoveRow>(history.size / 2 + 1)
        var index = 0
        while (index < history.size) {
            rows += MoveRow(
                number = index / 2 + 1,
                white = history[index].san,
                black = history.getOrNull(index + 1)?.san,
                whitePly = index + 1,
                blackPly = if (index + 1 < history.size) index + 2 else -1,
            )
            index += 2
        }
        return rows
    }
}

/**
 * Best-effort persistence: read-only homes simply fall back to defaults. Set the
 * `chess.noPrefs` system property to keep tests and screenshot runs from reading or
 * overwriting the user's real preferences.
 */
private object SettingsStore {
    private const val NODE = "dev/chessmate"
    private val persistenceEnabled: Boolean = System.getProperty("chess.noPrefs") == null

    fun load(): Settings = if (!persistenceEnabled) Settings() else runCatching {
        val prefs = Preferences.userRoot().node(NODE)
        Settings(
            theme = BoardTheme.entries.firstOrNull { it.name == prefs.get("theme", "") } ?: BoardTheme.SAGE,
            coordinates = prefs.getBoolean("coordinates", true),
            moveHints = prefs.getBoolean("hints", true),
            lastMoveHighlight = prefs.getBoolean("lastMove", true),
            difficulty = Engine.Difficulty.entries
                .firstOrNull { it.name == prefs.get("difficulty", "") } ?: Engine.Difficulty.NORMAL,
            sound = prefs.getBoolean("sound", true),
        )
    }.getOrDefault(Settings())

    fun save(settings: Settings) {
        if (!persistenceEnabled) return
        runCatching {
            Preferences.userRoot().node(NODE).apply {
                put("theme", settings.theme.name)
                putBoolean("coordinates", settings.coordinates)
                putBoolean("hints", settings.moveHints)
                putBoolean("lastMove", settings.lastMoveHighlight)
                put("difficulty", settings.difficulty.name)
                putBoolean("sound", settings.sound)
                flush()
            }
        }
    }
}
