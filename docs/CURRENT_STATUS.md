# Current status
**Milestone:** 2 (code delivered; not yet built on GitHub Actions). Milestone 1 was built and confirmed working.

**Completed in M2 (written):** seeded generator with uniqueness verification; technique-based difficulty (Easy/Medium/Hard); manual starting-number count 22-60; optional seed; cancel and 30 s budget; solver with exact/capped counting and TimedOut/Cancelled results; Settings screen with "Highlight same numbers"; Sudoku screen shows difficulty/clues/seed; Restart replays the same grid.

**Verified locally (real Kotlin compiler, JVM):** the pure-logic code (solver, logic grader, generator) compiles and 23 unit tests pass, including determinism, uniqueness, timeout and cancellation. 40 seeds per difficulty: Easy 36 numbers/grade 1, Medium and Hard about 24 numbers and graded exactly at their level, each generated in under 100 ms.

**Not verified:** the Android/Compose/Room code and the tests that need kotlinx.serialization (`SudokuRulesTest`, `SudokuPuzzleInfoTest`) have not been compiled or run; the GitHub Actions run is the first real check.

**Incomplete / out of scope:** variants, other grid sizes, symbol sets, saved configurations (M3); hints, possibility-aware solving (M4); other puzzles; backup; pencil marks.

**Known limitations:** automatic Medium/Hard puzzles are sparse (about 24 numbers) because grading is by technique; very low manual counts (22-23) are often unreachable and return the closest result; difficulty grading is only as fine as the three techniques implemented.

**Build status:** first M2 build failed with one compile error (missing `isActive` import in GenerateViewModel); fixed, awaiting rebuild.

**Next planned task:** fix any M2 build/test failures, then wait for approval of Milestone 3.
