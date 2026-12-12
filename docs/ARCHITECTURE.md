# Architecture

## Stack
Kotlin 1.9.24, Jetpack Compose (Material 3, BOM 2024.06.00), Navigation Compose, Room 2.6.1 (KSP), kotlinx.serialization JSON, coroutines. AGP 8.5.2, Gradle 8.7, JDK 17, compileSdk/targetSdk 34, minSdk 26. Manual DI (no Hilt).

## Layout (single Gradle module until Milestone 9)
```
app/src/main/kotlin/com/dazzle/puzzlev/
  PuzzleVaultApp.kt, MainActivity.kt   app entry, navigation
  core/        PuzzleRepository, db/ (Room), stats/
  engine/      PuzzleEngine interface, SolveResult
  puzzles/sudoku/  rules, snapshot (state JSON), engine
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
