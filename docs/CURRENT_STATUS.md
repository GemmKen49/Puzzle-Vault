# Current status
**Milestone:** 4 (code delivered; not yet built on GitHub Actions). Milestones 1-3 were built and confirmed working.

**Completed in M4 (written):** gear-icon options pop-up with collapsible Accessibility and Solver sections; Hint menu with five actions; possibility-aware analysis (compatible / proven contradiction / unknown); forced-value detection by enumeration or targeted queries; technique hints; cancellable background hints with a 1-30 s budget; in-memory solution cache; hint counting in statistics; variant greying on the New Sudoku screen.

**Verified locally (real Kotlin compiler, JVM):** all pure-logic code compiles and 77 unit tests pass. Checked specifically: forced values equal the values shared by all solutions, via both strategies, on puzzles with 3 solutions; a rule-legal wrong entry is a proven contradiction; a valid grid taken from a *different* solution is never called wrong; timeout and cancel never become a contradiction; a cached solution proves compatibility with no search; partial results contain only proven facts; every step the technique finder returns matches the true solution, and it solves Easy puzzles with singles and Medium puzzles with level 2. Generator output for old seeds is still byte-identical to Milestone 2.
Hint analysis took at most a few hundred milliseconds in every case measured (classic, X + Anti-knight, sparse unrestricted puzzles, 6x6).

**Not verified:** all Android code (Compose screens, pop-up, dropdown, ViewModel hint plumbing), Room, `SudokuRulesTest` and the JSON-dependent cases in `SudokuPuzzleInfoTest`. The GitHub Actions run is the first real check.

**Known limitations:**
- The progress check says how many completions remain up to 64 ("at least 64" beyond that).
- Technique hints cover singles, pointing/claiming and naked pairs; harder deductions get "no basic technique applies".
- A contradiction does not say which entry is wrong (only that at least one is).
- The hint time limit applies to hints only; generation keeps its own 30 s limit. The cache is not saved to disk, so the first hint after reopening a puzzle searches again (fast in practice).
- 4x4/6x6 difficulty and sparse-puzzle notes from Milestone 3 still apply.

**Build status:** M4 not yet built.

**Next planned task:** fix any M4 build/test failures, then wait for approval of Milestone 5 (Akari).
