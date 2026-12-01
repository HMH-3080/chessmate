# Chessmate

[![build](https://github.com/HMH-3080/chessmate/actions/workflows/build.yml/badge.svg)](https://github.com/HMH-3080/chessmate/actions/workflows/build.yml)

**A complete chess game for the desktop, built with Kotlin and Compose Multiplatform — including its own rules engine, with no chess libraries.**

![Chessmate — opening position](docs/opening.png)

| Kotlin | Compose Multiplatform | Gradle | JVM target | Tests |
|:--|:--|:--|:--|:--|
| 2.3.21 | 1.12.2 | 8.14.4 (wrapper) | 21+ | 59 passing |

Chessmate plays a full game of chess under FIDE rules — castling, en passant, promotion, check,
checkmate, stalemate and the three drawing rules — with a clean board, an algebraic move list you
can step back through, board themes, and a built-in opponent with three strength levels. The move
generator is verified against the standard **perft** node counts, so "it plays chess" is a tested
claim rather than a demo.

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
- **A real UI.** Pieces slide to their destination (castling moves both), legal-move hints, last-move
  trail, check glow, promotion picker, captured-material tray and a SAN move list.
- **Review the game.** Click any move — or use `←` `→` — to step through the game position by
  position without disturbing it, then jump back to the live board.
- **Ask for a hint.** The engine highlights its suggestion on the board with an arrow.
- **Plays alone or against the computer.** Pass & play, or take either colour against the engine at
  Easy, Normal or Strong.
- **Make it yours.** Four themes — Sage, Walnut, Slate and a translucent **Glass** mode that frosts
  the whole interface — plus toggles for coordinates, move hints and the last-move highlight,
  remembered between sessions.
- **Export.** Copy the current position as FEN, or the whole game as PGN.
- **Sound, synthesised rather than shipped.** Distinct cues for a quiet move, a capture, castling,
  check, promotion, a win and a draw — generated as PCM at runtime, with a switch to mute them and a
  **Test** button that reports the reason if no audio device can be opened. The move effects are
  deliberately bright: a purely low knock is inaudible on laptop speakers.
- **No chess dependencies.** Engine, rules, notation and UI are all first-party Kotlin; the only
  third-party code is Compose itself.
- **Tested headlessly.** 47 tests cover rules, search and UI state; the UI renders itself to PNG
  without a display server.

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
java -jar build/compose/jars/ChessMate-linux-x64-1.3.1.jar
```

## Controls

| Action | Mouse | Keyboard |
|:--|:--|:--|
| Select a piece / play a move | Click the piece, then the target square | — |
| Clear the selection | Click an empty square that is not a legal target | — |
| Review the game | Click any move in the move list | `←` `→` step · `Home` start · `End` live |
| Leave review | **Back to live** button | `Esc` |
| Ask for a hint | **Hint** button | `H` |
| Undo | **Undo** button | `Ctrl+Z` |
| New game | **New game** button | `Ctrl+N` |
| Flip the board | **Flip** button | `F` |
| Settings | **Settings** button | `S` |
| Copy FEN | **FEN** button | `Ctrl+C` |
| Copy PGN | **PGN** button | `Ctrl+Shift+C` |
| Choose an opponent | **Pass & play** / **You: White** / **You: Black** | — |

When a pawn reaches the back rank, a picker appears offering queen, rook, bishop or knight.
Settings cover the board theme (Sage, Walnut, Slate, Glass), computer strength, three display
toggles and sound effects.

## Screenshots

| Selecting a piece shows its legal moves | Reviewing an earlier position |
|---|---|
| ![Legal move hints](docs/selection.png) | ![Review mode](docs/review.png) |

| Glass theme: frosted board and panels | Glass theme settings |
|---|---|---|
| ![Glass theme](docs/glass.png) | ![Glass settings](docs/glass-settings.png) |

| Settings: themes, strength, display | Hint drawn as an arrow |
|---|---|
| ![Settings](docs/settings.png) | ![Hint arrow](docs/hint.png) |

| Checkmate, with the king highlighted | Promotion picker |
|---|---|
| ![Checkmate](docs/checkmate.png) | ![Promotion](docs/promotion.png) |

Playing black against the computer — the board flips to put your pieces at the bottom:

![Flipped board](docs/flipped.png)

## How it works

The project is split into four layers, each usable on its own:

| Package | Responsibility |
|:--|:--|
| `chess.engine` | Board representation, move generation, attack detection, make/unmake, FEN, SAN, perft |
| `chess.game` | Game state: move history with SAN, statuses, draw rules, position replay, PGN |
| `chess.ai` | Alpha-beta search used for the opponent and for hints |
| `chess.ui` | Compose UI: board canvas, side panel, session state, theme, piece sprites |

A move flows through the system like this:

```
click → ChessSession.tapSquare()            (select / validate / promote)
      → Game.play(move)                     (SAN, make move, recompute status)
      → BoardUi snapshot                    (immutable, Compose-observable value)
      → BoardView / SidePanel               (pure rendering)
```

A few decisions worth calling out:

- **Review mode rebuilds, it does not rewind.** `Game.positionAt(ply)` replays the move list from the
  start into a fresh `Position`. The session then renders that position while the live game is
  untouched, so stepping through history can never corrupt the game or its repetition bookkeeping.
- **Pieces are Skia-rendered sprites.** Each piece glyph is rasterised once into a bitmap with a
  contact shadow, an outer rim and a solid fill, then blitted per frame. Sliding is just a lerp
  between two squares, and castling animates the rook as well.
- **The board is one `Canvas`.** Squares, highlights, glows, pieces, hints, the hint arrow and
  coordinates are drawn in a single pass; pointer positions map to squares arithmetically, which is
  why flipping costs nothing.
- **Immutable UI snapshots.** `ChessSession` mutates the game and rebuilds a `BoardUi` value, so
  Compose renders a consistent state and the UI holds no rules logic of its own.
- **Sound without audio files.** Each effect is a short PCM buffer: a high-passed noise click for the
  board contact, a pitched body for weight, and a filtered envelope on top. The click carries most
  of the energy above 800 Hz on purpose — small speakers cannot reproduce a 190 Hz thump, which is
  exactly why the first version was inaudible. Buffers are rendered on first use and written to one
  persistent output line on a daemon thread, so playback never blocks the UI; identical events
  retrigger via a sequence number, and a missing audio device disables sound with a visible reason
  instead of failing silently.
- **One colour system, four looks.** A `Chrome` value (panels, text, accent, page gradient) is
  provided through a `CompositionLocal` derived from the selected board theme, so the whole UI —
  not just the board — switches between the dark-green and glass styles. The glass look is built
  from translucency, hairline light borders and soft radial blooms rather than a real backdrop
  blur, which keeps it cheap to draw on every frame.
- **The search is small but not naive.** Iterative deepening, a transposition table (Zobrist keys),
  killer and history move ordering, MVV-LVA captures, quiescence search, and an evaluation with
  piece-square tables plus bishop pair, doubled/isolated/passed pawns and rooks on open files. It is
  a solid club opponent — not a replacement for a real engine.

## Correctness & testing

```bash
./gradlew test
```

**59 tests, no failures.** The most important are the perft tests: they count every leaf of the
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

And the higher layers:

- `positionAt(ply)` reproduces exactly the FEN recorded after every move
- PGN export contains the move list and the right result token (`1-0`, `0-1`, `*`)
- review mode shows the historical position, blocks input, and keeps captured material in step
- only the Glass theme is translucent, and its light squares stay brighter than its dark ones
- every effect synthesises well-formed, audible 16-bit PCM of the expected length, and the cues
  asked for by moves, captures, castling, checks, promotions and checkmate are all correct
- playing a move in a real composition asks the sound layer for the right effect, and a capture
  asks for the capture sound — the app-to-audio wiring is covered, not just the synthesis
- stepping with `←` `→` clamps at both ends and returns to the live game
- hints produce a legal move, clear when you play, and are unavailable on the computer's turn
- settings changes reach the UI snapshot; every difficulty returns a legal move
- every rule test you would expect for the session layer (taps, promotion dialog, computer turn,
  undo-through-the-reply)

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
println(game.positionAt(1).toFen())                 // position after 1. e4
println(game.toPgn())                               // headers + "1. e4 e5 *"
```

Positions can also be driven directly, which is what perft and the search do:

```kotlin
import chess.ai.Engine
import chess.engine.Position

val position = Position.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1")
println(position.generateLegalMoves().size)         // 48
println(position.perft(3))                          // 97862

val reply = Engine.bestMove(position, Engine.Difficulty.STRONG)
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
    │   ├── game/         Game: history, status, draw rules, position replay, PGN
    │   ├── ai/           Alpha-beta search with a transposition table
    │   └── ui/           Main, App, BoardView, SidePanel, Session, Theme, PieceArt
    └── test/kotlin/chess/
        ├── engine/       PerftTest, RulesTest
        ├── ai/           EngineTest, DifficultyTest
        └── ui/           SessionTest, SessionFeaturesTest, ScreenshotHarness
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

- The computer opponent has no opening book, no endgame knowledge and no pondering. Strong is a
  decent club-level player, not a challenge for a serious engine.
- No chess clocks, no PGN *import*, no engine-analysis panel — the hint shows one move.
- One game at a time, and positions cannot be set up from the UI (the engine layer accepts any FEN).
- Draws by fifty-move and threefold repetition are applied automatically rather than offered as a
  claim, which is friendlier for casual play.

## Development

```bash
./gradlew test          # perft, rules, search, session and feature tests
./gradlew screenshot    # render every UI state to build/screenshots
```

The `screenshot` task is the quickest way to review a layout change: it renders the real UI
through Compose's `ImageComposeScene` and writes PNGs, with no window or display server involved.
It also captures a mid-slide frame, which is how the piece animation was verified. The images in
`docs/` were produced by it.

## Credits

- Piece silhouettes are Unicode chess glyphs (U+265A–U+265F) rendered in **DejaVu Sans**.
- Perft reference values come from the [Chess Programming Wiki](https://www.chessprogramming.org/Perft_Results).
- Built with [Compose Multiplatform](https://www.jetbrains.com/lp/compose-multiplatform/) and Kotlin.

## License

No license has been chosen yet — add one before distributing or publishing this project.
