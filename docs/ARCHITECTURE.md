# Architecture

## Stack
Kotlin 1.9.24, Jetpack Compose (Material 3, BOM 2024.06.00), Navigation Compose, Room 2.6.1 (KSP), kotlinx.serialization JSON, coroutines. AGP 8.5.2, Gradle 8.7, JDK 17, compileSdk/targetSdk 34, minSdk 26. Manual DI (no Hilt).

## Layout (single Gradle module until Milestone 9)
```
app/src/main/kotlin/com/dazzle/puzzlev/
  PuzzleVaultApp.kt, MainActivity.kt   app entry, navigation
  core/        PuzzleRepository, SettingsStore, db/ (Room: puzzle_record, saved_config), stats/
  engine/      PuzzleEngine, SolveResult, SearchLimits (timeout/cancel budget)
  puzzles/sudoku/  SudokuSpec/SudokuLayout (size + variants -> units and peers), SolutionPolicy,
                   rules, snapshot (state JSON), puzzle info (config JSON), GeneratorForm + presets,
                   SudokuSolver (backtracking + enumeration), LogicSolver (technique grading), SudokuGenerator,
                   PossibilityAnalyzer, SolutionCache, LogicSteps, HintEngine
  ui/          theme, screens, formatting
app/src/test/  JVM unit tests (no Android dependencies)
```
Package boundaries stand in for modules; real Gradle modules arrive at Milestone 9.

## Decisions
1. **Hardware**: no device-specific limits. Memory/time budgets will be runtime-configurable (Milestone 4+), defaulting from `ActivityManager.memoryClass`, overridable in Settings.
2. **State as versioned JSON text** in the history table; new puzzle types need no schema migration.
3. **History is decoupled from modules**: records reference `typeId` as a plain string, never a foreign key.
4. **Stats are derived** from history rows by SQL aggregates; no separate counters.
5. **SolveResult** is a sealed type so a timeout is never treated as "no solution".
6. **Writes** go through a repository-level scope with an ordered lock, so saves survive screen/ViewModel teardown and cannot reorder.
7. **Timer** accumulates `SystemClock.elapsedRealtime` deltas only while the Sudoku screen is started; saved every 10 s, on every move, and on stop.
8. **Signing**: fixed keystore committed (private repo) so updates install in place.
9. **Module format (Milestone 10)**: declarative manifest + restricted interpreter; no dynamic dex loading.

## Milestone 2 additions
10. **Generator**: seeded `java.util.Random`; builds a random full grid, then removes cells in a seeded random order while keeping the puzzle unique (Hard) or solvable by the difficulty's techniques (Easy/Medium). Output is a pure function of (`SudokuGenerator.VERSION`, config). Wall-clock limits can only abort (TimedOut), never change a result, so seeds stay reproducible. Bump `VERSION` if output for a config ever changes.
11. **Difficulty is graded by technique, not clue count**: level 1 = naked and hidden singles; level 2 adds locked candidates and naked pairs; level 3 = anything else. The techniques are sound, so a puzzle they complete has exactly one solution. Every generated puzzle is also independently verified unique by the backtracking solver.
12. **Search budgets**: `SearchLimits` (deadline + cancel callback) is polled inside the solver; a stopped search returns `TimedOut`/`Cancelled`, never a count or a "no solution" claim.
13. **Settings** (same-number highlight, last-used generator options) live in SharedPreferences behind `SettingsStore`; no new dependency. Named saved configurations are Milestone 3.
14. **One unfinished Sudoku at a time**: generating a new puzzle marks any unfinished one ABANDONED (queued behind pending saves so a late save cannot revive it).

## Milestone 3 additions
15. **Spec -> Layout**: a `SudokuSpec` (size 4/6/9 + variants X, Windoku, Anti-knight) is compiled once into a `SudokuLayout`: `units` (groups that must hold every digit once: rows, columns, boxes, diagonals, windoku windows) and `peers` (cells that may not match: unit mates plus knight neighbours). Rules, solver, logic grader and UI all work from the layout, so adding a variant means adding units or peers, not touching the algorithms. 6x6 uses 2x3 boxes. Digits are always 1..size internally; symbols are display only.
16. **Supported combinations were tested, not assumed**: with the solver, X + Anti-knight has no valid grid at 4x4/6x6 (proven), and X + Windoku + Anti-knight at 9x9 found none within budget; both are refused with an explanation (`SudokuSpec.unsupportedReason`).
17. **Solution-count policies** (`SolutionPolicy`): exactly one, exactly N (2-10), range (1-10), unrestricted. Removing a clue can only raise the solution count, so generation removes greedily while the count stays <= the upper bound and a final independent count must land in [lower, upper]; otherwise the attempt is discarded. No puzzle that violates its policy is ever returned. Unrestricted is not counted (`solutionCount = null`). Difficulty grading only applies to "exactly one".
18. **Counting search got stronger**: counting (not the seeded random fill) also branches on "where does digit d go in this unit?" and prunes units that can no longer receive a digit. Worst automatic Hard generation dropped from about 12 s to about 2 s, and generator output is unchanged (so `SudokuGenerator.VERSION` stays 1 and all M2 seeds still reproduce the same puzzles; checked on 60 puzzles).
19. **GeneratorForm** is the single description of everything on the New Sudoku screen. Presets, saved configurations and last-used settings are all `GeneratorForm` JSON.
20. **Saved configurations** live in Room (`saved_config`, database version 2) via an explicit `MIGRATION_1_2`; there is no destructive fallback, so history is never wiped by a schema mismatch.
21. **Accessibility options** (same-number highlight, number counter) are per-device preferences in `SettingsStore` and are edited on the Sudoku screen. The old Settings screen was removed because its only content moved.

## Milestone 4 additions
22. **Possibility-aware analysis** (`PossibilityAnalyzer`): the player's grid is a hypothesis, not a comparison against one stored solution. `completion()` answers "does at least one valid completion exist?": `Compatible(count, exact)`, `Contradiction`, or `Unknown(reason)`. A contradiction is reported only if two entries break a rule or a *completed* search found no completion. A timeout or cancel is always `Unknown`.
23. **Forced values without storing every completion**: `analyze()` enumerates up to 64 completions; if the search finishes, whatever was never seen is impossible, so shared values are exact. For larger solution spaces it asks targeted questions ("is there a completion with this cell = d?") and learns from every solution it finds. A value is "forced" only when every other candidate was proven impossible. A budget cut-off returns a partial analysis that keeps everything already proven.
24. **Hints** (`HintEngine`): progress check, highlight a forced cell (no value shown), reveal a forced value (refuses and lists the possible values if the cell is not forced, so no possibility is lost), technique hint (`LogicSteps` finds the next naked/hidden single, naming any pointing/claiming/naked-pair step it depends on), and count solutions of the starting puzzle (exact or "at least"). Hints run off the main thread, can be cancelled, and are discarded if the grid changes meanwhile.
25. **Budgets**: one user setting (1-30 s, default 5) feeds `SearchLimits` for every hint; the generator keeps its own 30 s limit.
26. **Cache** (`SolutionCache`): verified solutions of the starting puzzle, in memory for the session only (max 64). A cached solution that agrees with the player's entries proves compatibility with no search. The starting puzzle's verified solution count is cached too.
27. **Hint accounting**: a hint adds to `hintsUsed` only when it gives a conclusive answer. Timeouts, cancellations, "nothing applies" and solution counting do not count.
28. **UI**: options moved into a pop-up opened from a gear icon in the top bar (collapsible Accessibility and Solver sections). Variants that cannot be combined with the ones already ticked are greyed out on the New Sudoku screen.

## Game-screen, review and statistics update (0.4.1, between Milestones 4 and 5)
29. **Secure window**: `SecureWindow()` sets `FLAG_SECURE` (and disables the recents screenshot on Android 13+) only while a puzzle screen is composed, so screenshots, screen recording and the recent-apps preview are blank during play. Review pages deliberately do not use it (bug reports are taken there). Dialogs are separate windows and contain no board.
30. **Pause model**: the ViewModel owns `paused`. Paused = board hidden behind the pause menu and clock stopped. The screen pauses on pause button, system back, tapping the game name (details pop-up) and whenever the screen stops (leaving the app). Resuming is explicit; returning to the app lands on the pause menu.
31. **`GameScaffold`** is the shared frame for every puzzle screen (no back button, centered title that opens the details pop-up, saved-hints button left, pause button right). New puzzle types reuse it. `SudokuBoard` is the reusable, read-only-capable board.
32. **Move log** (`game_move`) records every fill, erase and hint reveal with the play-time stamp (pauses excluded). A game's board at move k is `MoveReplay.gridAt(start, moves, k)`, so the review needs no stored snapshots. Games played before this update have no log and show statistics only.
33. **Saved hints** (`saved_hint`) are written when a hint pop-up is dismissed and deleted in the same write that ends the game (solved, give up, restart, new puzzle). Only conclusive hints are saved; timeouts, cancellations, "nothing applies" and solution counts are not.
34. **Statistics** are derived per puzzle type by SQL aggregates; `PuzzleCatalog` lists the types that exist, and each gets a row -> history page -> review page. Adding a puzzle type means adding a catalog entry.
35. **Database version 3** via `MIGRATION_2_3` (creates both tables and their indexes); still no destructive fallback.

## Win screen, review rules and Home (0.4.2)
36. **Win screen**: when a puzzle is solved the board is replaced by a result screen (still a secure window): "Solved!", game name and seed, total time / moves / hints, "Show more details" (game + performance rows from `GameSummary`), New game, Review game, Home and a small retry button (restarts the same puzzle). `GameSummary` is the single source of the numbers shown here and on the review page.
37. **Review only for finished games**: `GameSummary.isReviewable` (solved or abandoned). History rows for games in progress are shown but not tappable, and the review screen refuses an in-progress record, so a running game can never be peeked at through review.
38. **Home** lists `PuzzleCatalog` entries as picture rows (`banner_<game>` drawable, replaceable). Tapping resumes the game in progress or opens that game's New game screen. Statistics and History sit above the list.
39. `PuzzleRepository.moves()` takes the write lock first, so the winning move is always included when the win stats are built.
