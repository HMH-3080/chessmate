package chess.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import chess.ai.Engine
import chess.engine.parseSquare
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/**
 * Development harness: renders the whole UI off-screen with the Skia scene renderer so layout,
 * typography and piece sprites can be reviewed without opening a window.
 *
 * Run with `./gradlew screenshot`.
 */
private const val WIDTH = 1240
private const val HEIGHT = 880

fun main(args: Array<String>) {
    val outDir = File(args.getOrElse(0) { "build/screenshots" }).apply { mkdirs() }
    PieceArt.preload()

    fun shot(name: String, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(width = WIDTH, height = HEIGHT, density = Density(1f)) {
            content()
        }
        try {
            scene.render()
            scene.render()
            val image = scene.render()
            val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("Unable to encode PNG")
            val target = outDir.resolve("$name.png")
            target.writeBytes(data.bytes)
            println("wrote $target")
        } finally {
            scene.close()
        }
    }

    fun appShot(name: String, session: ChessSession) = shot(name) {
        ChessTheme(session.ui.settings.theme) { App(session) }
    }

    fun ChessSession.tap(square: String) = tapSquare(parseSquare(square))
    fun ChessSession.move(from: String, to: String) {
        tap(from)
        tap(to)
    }

    // 1. Opening position.
    appShot("01-start", ChessSession())

    // 2. Middlegame with a piece selected, showing legal-move hints.
    val midgame = ChessSession()
    listOf(
        "e2" to "e4", "e7" to "e5",
        "g1" to "f3", "b8" to "c6",
        "f1" to "b5", "a7" to "a6",
    ).forEach { (from, to) -> midgame.move(from, to) }
    midgame.tap("b5")
    appShot("02-selection", midgame)

    // 3. Checkmate: Fool's mate, with captured material and the mate badge.
    val mate = ChessSession()
    listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")
        .forEach { (from, to) -> mate.move(from, to) }
    appShot("03-checkmate", mate)

    // 4. Promotion picker.
    val promo = ChessSession("8/P6k/8/8/8/8/8/K7 w - - 0 1")
    promo.move("a7", "a8")
    appShot("04-promotion", promo)

    // 5. Flipped board, playing black against the computer.
    val flipped = ChessSession()
    listOf("e2" to "e4", "e7" to "e5", "g1" to "f3").forEach { (from, to) -> flipped.move(from, to) }
    flipped.setMode(PlayMode.VS_COMPUTER_WHITE)
    appShot("05-flipped", flipped)

    // 6. Reviewing an earlier position from the move list.
    val review = ChessSession()
    listOf(
        "e2" to "e4", "e7" to "e5",
        "g1" to "f3", "b8" to "c6",
        "f1" to "b5", "a7" to "a6",
        "b5" to "a4", "g8" to "f6",
    ).forEach { (from, to) -> review.move(from, to) }
    review.reviewTo(5)
    appShot("06-review", review)

    // 7. Settings dialog.
    val settingsSession = ChessSession()
    settingsSession.move("d2", "d4")
    settingsSession.move("d7", "d5")
    shot("07-settings") {
        Box(Modifier.fillMaxSize()) {
            App(settingsSession)
            SettingsOverlay(settingsSession) {}
        }
    }

    // 8. Engine hint, drawn as an arrow.
    val hinted = ChessSession()
    listOf("e2" to "e4", "e7" to "e5", "g1" to "f3", "b8" to "c6").forEach { (from, to) -> hinted.move(from, to) }
    hinted.requestHint()
    hinted.showHint(Engine.bestMove(hinted.currentPosition(), timeMs = 700, maxDepth = 5))
    appShot("08-hint", hinted)

    // 9. A mid-slide frame, to verify the piece animation draws between squares.
    run {
        fun pump() {
            repeat(8) {
                runCatching { java.awt.EventQueue.invokeAndWait { } }
                Thread.sleep(4)
            }
        }

        val animated = ChessSession()
        animated.move("e2", "e4")
        val scene = ImageComposeScene(width = WIDTH, height = HEIGHT, density = Density(1f)) {
            ChessTheme(animated.ui.settings.theme) { App(animated) }
        }
        try {
            scene.render(0L)
            pump()
            animated.move("e7", "e5")   // a fresh move starts the slide
            scene.render(0L)            // effect launches here
            pump()
            scene.render(60_000_000L)   // mid-flight frames
            scene.render(95_000_000L)
            val image = scene.render(100_000_000L)
            val data = image.encodeToData(EncodedImageFormat.PNG) ?: error("encode failed")
            outDir.resolve("10-animation.png").writeBytes(data.bytes)
            println("wrote " + outDir.resolve("10-animation.png"))
        } finally {
            scene.close()
        }
    }

    // 11. Alternate board theme.
    val walnut = ChessSession()
    walnut.updateSettings { it.copy(theme = BoardTheme.WALNUT) }
    listOf("d2" to "d4", "g8" to "f6", "c2" to "c4", "e7" to "e6").forEach { (from, to) -> walnut.move(from, to) }
    walnut.tap("c1")
    appShot("11-walnut", walnut)

    // 12. Glassmorphism theme: translucent board over coloured light.
    val glass = ChessSession()
    glass.updateSettings { it.copy(theme = BoardTheme.GLASS) }
    listOf(
        "e2" to "e4", "e7" to "e5",
        "g1" to "f3", "b8" to "c6",
        "f1" to "b5", "a7" to "a6",
    ).forEach { (from, to) -> glass.move(from, to) }
    glass.tap("b5")
    appShot("12-glass", glass)

    // 13. Settings with the glass theme selected.
    val glassSettings = ChessSession()
    glassSettings.updateSettings { it.copy(theme = BoardTheme.GLASS) }
    glassSettings.move("d2", "d4")
    glassSettings.move("d7", "d5")
    shot("13-glass-settings") {
        ChessTheme(glassSettings.ui.settings.theme) {
            Box(Modifier.fillMaxSize()) {
                App(glassSettings)
                SettingsOverlay(glassSettings) {}
            }
        }
    }

    println("done")
}
