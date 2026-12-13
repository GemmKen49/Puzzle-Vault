# Current status
**Milestone:** 3 (code delivered; not yet built on GitHub Actions). Milestones 1 and 2 were built and confirmed working.

**Completed in M3 (written):** grid sizes 4/6/9; variants X, Windoku, Anti-knight; symbol systems (digits, letters, custom); four solution-count policies; 12 presets; named saved configurations (Room table + migration); Accessibility section on the Sudoku screen with "Highlight same numbers" and "Number counter"; variant shading; settings screen removed.

**Verified locally (real Kotlin compiler, JVM):** all pure-logic code (spec/layout, rules, solver, logic grader, generator, policies, form, presets, puzzle-info description) compiles and 49 unit tests pass. Also checked: every supported size/variant combination generates verified-unique puzzles at all three difficulties; exact-N and range policies produce exactly the requested counts (verified by an independent count); 60 M2 puzzles regenerate byte-for-byte identically, so old seeds still replay.

**Not verified:** the Android/Compose/Room code (including the 1->2 migration), `SudokuRulesTest`, and the JSON-dependent cases in `SudokuPuzzleInfoTest` (they need kotlinx.serialization). The GitHub Actions run is the first real check.

**Known limitations:**
- 4x4 puzzles all grade Easy (singles solve everything), so Medium/Hard report "requested ..." on 4x4; 6x6 Medium is also often graded Easy.
- Exact-N or range policies combined with a manual starting-number count may return "no puzzle found"; X-Sudoku + Anti-knight needs 9x9; X + Windoku + Anti-knight is refused.
- Automatic Medium/Hard and policy puzzles are sparse (variants go down to about 8-18 numbers).
- Number counter shows remaining = size - placed (wrong placements still count) and hides at 0.
- No hints, possibility-aware solving or multi-solution handling beyond counting yet (Milestone 4); no jigsaw or larger grids (not requested).

**Build status:** M3 not yet built.

**Next planned task:** fix any M3 build/test failures, then wait for approval of Milestone 4.
