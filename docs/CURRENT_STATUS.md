# Current status
**Milestone:** 5 (Akari) delivered with pencil marks, the replace-number move rule and hint-type statistics; not yet built. Milestones 1-4 and updates up to 0.4.2 were built and confirmed working (0.4.2 confirmed as "nice" before this pass). Milestone 6 (Water Sort) has NOT been started.

**Completed (written):**
- Akari: rules, solver, logic grading, generator with all four solution-count policies, hints, presets, saved configurations, game screen, setup screen, review, statistics, Home row, banner.
- Sudoku: pencil marks by holding a digit button (hold time setting, optional auto-clear), 2-moves-and-1-erase replace rule, hint kinds recorded and shown in statistics.
- Database v4; shared `GameChrome`.

**Verified locally (real Kotlin compiler, JVM):** 115 unit tests pass. Akari: solver agrees with brute force on 395 random boards; every logical step agrees with the unique solution; generated puzzles are verified unique/exact-N/range by independent counts; forced-cell analysis equals the values shared by all solutions (both strategies); timeouts and cancels never become contradictions. All sizes and difficulties generate in well under a second to a few seconds in the sandbox. Sudoku generator output for old seeds is still byte-identical to Milestone 2.

**Not verified:** all Android code (screens, hold gesture, GameChrome, navigation, Room including migration 3 -> 4), `SudokuRulesTest` and the JSON-dependent cases of `SudokuPuzzleInfoTest`. The GitHub Actions run is the first real check.

**Known limitations:**
- Akari Hard on 5x5 (and often Medium on tiny boards) cannot be reached, because small puzzles need few contradiction tests; the result says what grade you got.
- Large Akari boards need a decent share of black cells for a unique solution; with very few black cells generation can report "no puzzle found".
- Akari hints do not look at dots; dots are notes. A revealed "no bulb" shows as a dot.
- Pencil marks and dots are not recorded in the review.
- Older games have no hint-type data ("Type not recorded") and no move log.
- The Akari banner is a drawn placeholder (`banner_akari.xml`).

**Build status:** 0.5.0-m5 not yet built.

**Next planned task:** fix any build/test failures, then wait for approval of Milestone 6 (Water Sort).
