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

## Milestone 5: Akari, pencil marks, hint-type statistics (0.5.0)
40. **Akari is the second puzzle type**, built on the same platform pieces: records, move log, saved hints, saved configurations (`typeId = "akari"`), hint log, win/pause/review flow, Statistics via `PuzzleCatalog`. Its own code lives in `puzzles/akari/`.
41. **Akari model**: `AkariPuzzle` (layout string: `.` white, `#` black, `0`-`4` numbered black), segments (maximal runs of white cells) and per-cell visibility. State convention for solving: 0 unknown, 1 bulb, 2 no bulb.
42. **Solver**: constraint propagation (a bulb rules out everything it sees; numbered cells; "only one cell can still light this one") plus backtracking on the unlit cell with fewest light sources. Branches are disjoint, so counting is exact. Cross-checked against brute force on 395 random 4x4 boards. Uses the same `SearchLimits`/`CountOutcome`/`SolveResult` types, so timeouts are never proofs.
43. **Difficulty by logic**: Easy = propagation only; Medium = propagation plus at most 4 contradiction tests ("if this cell had a bulb, something breaks"); Hard = more than that. Sound deductions only, so a logic-solved puzzle is unique.
44. **Generator**: random black cells, a random valid lighting, every black cell numbered from it, then numbers removed while the policy (unique / exactly N / range / unrestricted) and difficulty ceiling hold. Seeded and wall-clock independent, `AkariGenerator.VERSION = 1`. Bigger boards need more black cells for a unique solution, so recommended densities are 25/25/32/36 % for 5/7/10/14 and the screen says so; if none is found the result is "not found", never a wrong puzzle.
45. **Hints for Akari** use the same possibility-aware rules as Sudoku (`AkariAnalyzer`, `AkariHintEngine`): progress check, forced cell, reveal (bulb, or a dot for a forced "no bulb"), technique hint (only light source / number needs every free neighbour / contradiction test), count solutions. Dots are notes and ignored by analysis.
46. **Input**: tap = bulb (one move), hold = dot (a note). Holding a bulb removes it (one move) and leaves a dot. Hold time is the shared 200-500 ms setting.
47. **Pencil marks (Sudoku)**: per-cell digit bitmask stored in the state JSON (`notes`, optional, older saves load fine). Holding a digit button toggles a mark on the selected empty cell. Notes are not moves, are not in the move log, and hints ignore them. Optional setting clears a placed digit from its peers' marks.
48. **Replacing a number** with a different one is logged as an erase followed by the new number: 2 moves, 1 erase in the move log and statistics.
49. **Hint kinds in statistics**: every counted hint writes a `hint_use` row (database version 4). Statistics, the win pop-up and the review break hints down by kind; hints from before this change show as "Type not recorded".
50. **`GameChrome`** now holds everything the puzzle screens share (secure window, pause, back, top bar, pause menu, win screen, pop-ups, settings dialog frame); a puzzle screen only supplies its board, controls and puzzle-specific settings.

## Wrong-entry hints and completion check (0.5.1)
51. **Provably wrong entry**: an entry is wrong only if the puzzle's own numbers plus *that single entry* have no solution (a completed search), whatever else the player entered. Nothing is compared with one stored solution, so in puzzles with several solutions an entry that belongs to any solution is never called wrong. Akari does the same for bulbs.
52. **Combination conflicts**: if no entry is wrong alone but the set is contradictory (possible when a puzzle has several solutions), the hint shrinks the entries to a minimal contradictory core and highlights it ("cannot all be right together"). Fixing is then refused because no single entry can be picked.
53. **Fix a wrong cell** replaces the entry with the value forced by the puzzle's own numbers; if the value is not forced (several solutions) it only removes the entry and lists the possible values, so no possibility is lost. For Akari a wrong bulb is always replaced by "no bulb": the bulb is removed and a dot left. Hint replacements are logged as an erase then a fill (source HINT) and are not counted as player moves.
54. **Completion**: before any hint except solution counting, a finished and correct grid/board answers "already complete and correct, press Check" (not counted as a hint), so hints never claim there is nothing safe to reveal on a finished puzzle.
55. Akari numbered black cells use a lighter slate with a bright frame; plain black cells are near-black.

## Merged wrong-cell hints and Akari palette (0.5.2)
56. **One highlight and one reveal**: "Highlight a cell" shows a correct forced cell as usual, but if any entry is provably wrong it highlights the wrong entries (or the smallest conflicting set). "Reveal a cell" fills in a forced value as usual, but if an entry is provably wrong it replaces it with the right value (or only removes it when the value is not forced). `HintKind` is back to PROGRESS, FORCED_CELL, REVEAL, TECHNIQUE, COUNT; statistics label them "Cell highlights" and "Cell reveals".
57. **Akari board palette is fixed, not themed**: walls near-black, numbered walls slate with a frame, empty cells light grey, lit cells yellow, so walls and empty cells can never blend in dark mode (the old themed empty cells looked black).
58. Scoring is specified in `SCORING_SPEC_DRAFT.md` (the user's draft) with review and proposed values in `SCORING_PROPOSAL.md`; nothing is implemented yet.
