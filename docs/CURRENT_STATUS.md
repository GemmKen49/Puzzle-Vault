# Current status
**Milestone:** 5 (Akari) built and confirmed working. Updates 0.5.1 (wrong-cell hints, completion message) and 0.5.2 (merged hints, fixed Akari palette) are delivered but not yet built. Scoring is under review (see SCORING_PROPOSAL.md) and not started. Milestone 6 (Water Sort) has NOT been started.

**Completed in 0.5.1 (written):** wrong entries are handled inside "Highlight a cell" / "Reveal a cell" for Sudoku and Akari (0.5.2 merge); every hint recognises an already-complete correct puzzle; Akari numbered cells stand out from plain black cells.

**Completed earlier (written):**
- Akari: rules, solver, logic grading, generator with all four solution-count policies, hints, presets, saved configurations, game screen, setup screen, review, statistics, Home row, banner.
- Sudoku: pencil marks by holding a digit button (hold time setting, optional auto-clear), 2-moves-and-1-erase replace rule, hint kinds recorded and shown in statistics.
- Database v4; shared `GameChrome`.

**Verified locally (real Kotlin compiler, JVM):** 125 unit tests pass. Akari: solver agrees with brute force on 395 random boards; every logical step agrees with the unique solution; generated puzzles are verified unique/exact-N/range by independent counts; forced-cell analysis equals the values shared by all solutions (both strategies); timeouts and cancels never become contradictions. All sizes and difficulties generate in well under a second to a few seconds in the sandbox. Sudoku generator output for old seeds is still byte-identical to Milestone 2.

**Not verified:** all Android code (screens, hold gesture, GameChrome, navigation, Room including migration 3 -> 4), `SudokuRulesTest` and the JSON-dependent cases of `SudokuPuzzleInfoTest`. The GitHub Actions run is the first real check.

**Known limitations:**
- Akari Hard on 5x5 (and often Medium on tiny boards) cannot be reached, because small puzzles need few contradiction tests; the result says what grade you got.
- Large Akari boards need a decent share of black cells for a unique solution; with very few black cells generation can report "no puzzle found".
- Akari hints do not look at dots; dots are notes. A revealed "no bulb" shows as a dot.
- Pencil marks and dots are not recorded in the review.
- Older games have no hint-type data ("Type not recorded") and no move log.
- The Akari banner is a drawn placeholder (`banner_akari.xml`).
- "Wrong" means provably wrong by itself; entries that are only wrong in combination are reported as a conflicting set, and Fix refuses to guess among them.
- Akari dots are notes, so a wrong dot (a note on a cell that actually needs a bulb) is not reported.

**Build status:** 0.5.2 not yet built.

**Next planned task:** fix any build/test failures from 0.5.1, then wait for approval of Milestone 6 (Water Sort).
