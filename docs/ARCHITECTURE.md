# Architecture

## Stack
Kotlin 1.9.24, Jetpack Compose (Material 3, BOM 2024.06.00), Navigation Compose, Room 2.6.1 (KSP), kotlinx.serialization JSON, coroutines. AGP 8.5.2, Gradle 8.7, JDK 17, compileSdk/targetSdk 34, minSdk 26. Manual DI (no Hilt).

## Layout (single Gradle module until Milestone 9)
```
app/src/main/kotlin/com/dazzle/puzzlev/
  PuzzleVaultApp.kt, MainActivity.kt   app entry, navigation
  core/        PuzzleRepository, SettingsStore, db/ (Room), stats/
  engine/      PuzzleEngine, SolveResult, SearchLimits (timeout/cancel budget)
  puzzles/sudoku/  rules, snapshot (state JSON), puzzle info (config JSON),
                   SudokuSolver (backtracking), LogicSolver (technique grading), SudokuGenerator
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
