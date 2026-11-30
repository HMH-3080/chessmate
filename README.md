# Chessmate

[![build](https://github.com/HMH-3080/chessmate/actions/workflows/build.yml/badge.svg)](https://github.com/HMH-3080/chessmate/actions/workflows/build.yml)

**A complete chess game for the desktop, built with Kotlin and Compose Multiplatform — including its own rules engine, with no chess libraries.**

![Chessmate — opening position](docs/opening.png)

| Kotlin | Compose Multiplatform | Gradle | JVM target | Tests |
|:--|:--|:--|:--|:--|
| 2.3.21 | 1.12.2 | 8.14.4 (wrapper) | 21+ | 35 passing |

Chessmate plays a full game of chess under FIDE rules — castling, en passant, promotion, check,
checkmate, stalemate and the three drawing rules — with a clean board, a move list in algebraic
notation, undo, board flipping, and an optional computer opponent. The move generator is verified
against the standard **perft** node counts, so "it plays chess" is a tested claim rather than a
demo.

---

## Contents

- [Highlights](#highlights)
- [Requirements](#requirements)
- [Quick start](#quick-start)
- [Controls](#controls)
- [Screenshots](#screenshots)
- [How it works](#how-it-works)
- [Correctness & testing](#correctness--testing)
- [Using the engine from code](#using-the-engine-from-code)
- [Project layout](#project-layout)
- [Packaging](#packaging)
- [Troubleshooting](#troubleshooting)
- [Limitations](#limitations)
- [Development](#development)
- [Credits](#credits)

## Highlights

- **Complete, correct rules.** Castling with all its restrictions, en passant, underpromotion,
  checkmate and stalemate detection, draws by fifty-move rule, threefold repetition and
  insufficient material.
- **Verified move generation.** Perft matches published node counts on six reference positions,
  five plies deep — around **5 million positions** compared exactly.
- **A real UI.** Legal-move hints (dots for quiet moves, rings for captures), last-move trail,
  check glow, promotion picker, SAN move list, captured-material tray and a subtle settle
  animation on the moved piece.
- **Plays alone or against the computer.** Pass & play, or take either colour against a built-in
  alpha-beta engine.
- **No chess dependencies.** Engine, rules, notation and UI are all first-party Kotlin; the only
  third-party code is Compose itself.
- **Tested headlessly.** 35 tests cover rules, search and UI wiring; the UI can render itself to
  PNG without a display server.

## Requirements

- **JDK 21 or newer** (the build targets JVM 21; developed and tested on JDK 24).
- A desktop session (X11 or Wayland). Linux is the tested platform; the code is ordinary Compose
  Desktop and should run on macOS and Windows as well.

Everything else — Gradle, Kotlin, Compose — is fetched by the wrapper on first run.

## Quick start

```bash
git clone https://github.com/HMH-3080/chessmate.git
cd chessmate
./gradlew run
```

The first build downloads the Compose toolchain and takes a minute or two; subsequent launches
start in a couple of seconds.

To build a single self-contained jar and run it without Gradle:

```bash
./gradlew packageUberJarForCurrentOS
java -jar build/compose/jars/ChessMate-linux-x64-1.0.0.jar
```

## Controls

| Action | Mouse | Keyboard |
|:--|:--|:--|
| Select a piece / play a move | Click the piece, then the target square | — |
| Clear the selection | Click an empty square that is not a legal target | — |
| Undo | **Undo** button | `Ctrl+Z` |
| New game | **New game** button | `Ctrl+N` |
| Flip the board | **Flip** button | `F` |
| Copy the FEN | **Copy FEN** button | `Ctrl+C` |
| Choose an opponent | **Pass & play** / **You: White** / **You: Black** chips | — |

When a pawn reaches the back rank, a picker appears offering queen, rook, bishop or knight.

## Screenshots

| Selecting a piece shows its legal moves | Checkmate, with the king highlighted |
|---|---|
| ![Legal move hints](docs/selection.png) | ![Checkmate](docs/checkmate.png) |

| Promotion picker | Playing black against the computer (flipped) |
|---|---|
| ![Promotion](docs/promotion.png) | ![Flipped board](docs/flipped.png) |

## How it works

The project is split into four layers, each usable on its own:

| Package | Responsibility |
|:--|:--|
| `chess.engine` | Board representation, move generation, attack detection, make/unmake, FEN, SAN, perft |
| `chess.game` | Game state: move history with SAN, statuses, repetition and draw rules |
| `chess.ai` | Alpha-beta search with quiescence, used by the computer opponent |
| `chess.ui` | Compose UI: board canvas, side panel, session state, theme, piece sprites |

A move flows through the system like this:

```
click → ChessSession.tapSquare()            (select / validate / promote)
      → Game.play(move)                     (SAN, make move, recompute status)
      → BoardUi snapshot                    (immutable, Compose-observable value)
      → BoardView / SidePanel               (pure rendering)
```

A few decisions worth calling out:

- **Pieces are Skia-rendered sprites.** Each piece glyph is rasterised once into a bitmap with a
  contact shadow, an outer rim and a solid fill, then blitted per frame. That is cheaper than
  shaping text on every redraw and keeps white and black pieces visually consistent.
- **The board is one `Canvas`.** Squares, highlights, glows, pieces, hints and coordinates are
  drawn in a single pass, and pointer positions are mapped to squares arithmetically — which is
  why flipping the board costs nothing.
- **Immutable UI snapshots.** `ChessSession` mutates the game and rebuilds a `BoardUi` value, so
  Compose renders a consistent state and the UI holds no rules logic of its own.
- **Search is deliberately small.** Material plus piece-square tables, MVV-LVA move ordering,
  quiescence search and iterative deepening under a ~1.1 s budget. It plays a decent club game;
  it is not a substitute for a real engine.

## Correctness & testing

```bash
./gradlew test
```

**35 tests, no failures.** The most important are the perft tests: they count every leaf of the
legal move tree and compare against the known values from the Chess Programming Wiki. A single
mistake in castling rights, en passant or pin detection changes these numbers.

| Position | Depth | Nodes |
|:--|:--:|--:|
| Start position | 5 | 4,865,609 |
| [Kiwipete](https://www.chessprogramming.org/Perft_Results) | 3 | 97,862 |
| Position 3 (en passant / promotion edge cases) | 4 | 43,238 |
| Position 4 (promotions, checks) | 3 | 9,467 |
| Position 5 | 3 | 62,379 |
| Position 6 | 3 | 89,890 |

Around these, targeted tests pin down the individual rules:

- castling moves the rook; you cannot castle out of, through or into check; rights are lost when
  a rook moves or is captured
- en passant removes the pawn behind the target square
- promotion offers exactly four pieces and produces the right one, with correct SAN (`a8=N`)
- Fool's mate is reported as checkmate with `Qh4#`
- stalemate, threefold repetition, fifty-move rule and insufficient material each end the game
- pinned pieces cannot expose their king; the king cannot step onto an attacked square
- SAN disambiguation picks file, rank or both
- the search finds a mate in one and never moves in a finished position
- the UI session handles taps, promotion dialogs, the computer's turn and undo-through-the-reply

## Using the engine from code

The rules engine has no UI or Compose dependency:

```kotlin
import chess.game.Game

val game = Game()                                   // or Game("fen ...")

game.play(game.legalMoves().first { it.uci() == "e2e4" })
game.play(game.legalMoves().first { it.uci() == "e7e5" })

println(game.history.map { it.san })                // [e4, e5]
println(game.fen())                                 // rnbqkbnr/pppp1ppp/...
println(game.status)                                // InProgress
```

Positions can also be driven directly, which is what perft and the search do:

```kotlin
import chess.engine.Position
import chess.ai.Engine

val position = Position.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
println(position.generateLegalMoves().size)         // 48
println(position.perft(3))                          // 97862

val reply = Engine.bestMove(position, timeMs = 1000, maxDepth = 4)
```

## Project layout

```
chessmate/
├── build.gradle.kts      Build: Kotlin + Compose Desktop, tests, screenshot task
├── settings.gradle.kts   Repositories and project name
├── gradlew               Gradle wrapper 8.14.4
├── icons/chess.png       Application icon
├── docs/                 Screenshots used in this README
├── README.md
└── src
    ├── main/kotlin/chess/
    │   ├── engine/       Board, Move, Position (move generation, attacks, perft), FEN, SAN
    │   ├── game/         Game: move history, status, draw rules
    │   ├── ai/           Alpha-beta search
    │   └── ui/           Main, App, BoardView, SidePanel, Session, Theme, PieceArt
    └── test/kotlin/chess/
        ├── engine/       PerftTest, RulesTest
        ├── ai/           EngineTest
        └── ui/           SessionTest, ScreenshotHarness
```

## Packaging

```bash
./gradlew packageUberJarForCurrentOS        # single runnable jar (verified)
./gradlew packageDistributionForCurrentOS   # native app image / installer
```

The uber jar is self-contained (about 38 MB) and only needs a JVM. The native distribution is
wired through `jpackage` for `.deb`, `.rpm` and AppImage; producing those formats additionally
requires the platform's packaging tools (`dpkg-deb`, `rpmbuild`, `appimagetool`).

## Troubleshooting

**`... /.skiko/.skiko.lock: Read-only file system`** — Skiko extracts native libraries into the
home directory. If `$HOME` is read-only (containers, sandboxes), point it elsewhere:

```bash
JAVA_TOOL_OPTIONS="-Dskiko.data.path=$PWD/.skiko" ./gradlew run
```

**Gradle cannot write to `~/.gradle`** — give it a project-local home:

```bash
GRADLE_USER_HOME=$PWD/.gradle-home ./gradlew run
```

**The window does not appear** — check `DISPLAY` / `WAYLAND_DISPLAY` is set for the shell that
launches the app. On a headless machine, run `./gradlew screenshot` instead to render the UI to
`build/screenshots`.

## Limitations

Kept honest, because they shape what the app is:

- The computer opponent is intentionally simple: no opening book, no endgame knowledge, no
  transposition table. Expect a solid but beatable club-level game.
- No chess clocks, no PGN import/export, no engine analysis, no online play.
- Single game at a time; positions cannot be set up from the UI (though the engine layer accepts
  any FEN).
- Draws by fifty-move and threefold repetition are applied automatically rather than offered as
  a claim, which is friendlier for casual play.

## Development

```bash
./gradlew test          # perft, rules, search and session tests
./gradlew screenshot    # render every UI state to build/screenshots
```

The `screenshot` task is the quickest way to review a layout change: it renders the real UI
through Compose's `ImageComposeScene` and writes PNGs, with no window or display server involved.
The images in `docs/` were produced by it.

## Credits

- Piece silhouettes are Unicode chess glyphs (U+265A–U+265F) rendered in **DejaVu Sans**.
- Perft reference values come from the [Chess Programming Wiki](https://www.chessprogramming.org/Perft_Results).
- Built with [Compose Multiplatform](https://www.jetbrains.com/lp/compose-multiplatform/) and Kotlin.

## License

No license has been chosen yet — add one before distributing or publishing this project.
