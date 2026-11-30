package chess.ui

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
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

    fun render(name: String, session: ChessSession) {
        val scene = ImageComposeScene(width = WIDTH, height = HEIGHT, density = Density(1f)) {
            ChessTheme { App(session) }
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

    fun ChessSession.tap(square: String) = tapSquare(parseSquare(square))
    fun ChessSession.move(from: String, to: String) {
        tap(from)
        tap(to)
    }

    // 1. Opening position.
    render("01-start", ChessSession())

    // 2. Middlegame with a piece selected, showing legal-move hints.
    val midgame = ChessSession()
    listOf(
        "e2" to "e4", "e7" to "e5",
        "g1" to "f3", "b8" to "c6",
        "f1" to "b5", "a7" to "a6",
    ).forEach { (from, to) -> midgame.move(from, to) }
    midgame.tap("b5")
    render("02-selection", midgame)

    // 3. Checkmate: Fool's mate, with captured material and the mate badge.
    val mate = ChessSession()
    listOf("f2" to "f3", "e7" to "e5", "g2" to "g4", "d8" to "h4")
        .forEach { (from, to) -> mate.move(from, to) }
    render("03-checkmate", mate)

    // 4. Promotion picker.
    val promo = ChessSession("8/P6k/8/8/8/8/8/K7 w - - 0 1")
    promo.move("a7", "a8")
    render("04-promotion", promo)

    // 5. Flipped board, playing black against the computer.
    val flipped = ChessSession()
    listOf("e2" to "e4", "e7" to "e5", "g1" to "f3").forEach { (from, to) -> flipped.move(from, to) }
    flipped.setMode(PlayMode.VS_COMPUTER_WHITE)
    render("05-flipped", flipped)

    println("done")
}
