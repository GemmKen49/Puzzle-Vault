# Current status
**Milestone:** 4 complete (built and confirmed working). Versions 0.4.1 (game-screen redesign, security, saved hints, match review, expanded statistics) and 0.4.2 (win screen, finished-games-only review, picture Home) are delivered; 0.4.1 was not yet reported built when 0.4.2 was written. Milestone 5 (Akari) has NOT been started; it waits for approval.

**Completed in 0.4.2 (written):** win screen with stats, details pop-up and four buttons; review restricted to solved/abandoned games; game name in history rows; picture-row Home with Statistics/History buttons above.

**Completed in 0.4.1 (written):** secure window during play; keypad/side-button layout; pause menu with confirmations and icons; game-details pop-up; bottom hint pop-up and on-disk saved hints; give up; move log; statistics rows -> game history -> match review (stats and moves tabs); database v3.

**Verified locally (real Kotlin compiler, JVM):** 86 unit tests pass, including the replay/format/keypad/details and game-summary tests, and generator output for old seeds is still byte-identical to Milestone 2.

**Not verified:** all Android/Compose/Room code of this update, including the 2 -> 3 migration and the secure-window behaviour on your phone, `SudokuRulesTest` and the JSON-dependent cases in `SudokuPuzzleInfoTest`. The GitHub Actions run is the first real check.

**Known limitations:**
- Games played before this update have no move log: their review shows statistics only.
- A saved hint's highlighted cells are re-applied as written even if the grid has changed since.
- Dialogs (details, settings, saved hints, confirmations) are separate windows; they contain no board, but they are not covered by the secure flag.
- On devices where FLAG_SECURE is overridden by the vendor (rare) screenshots could still work; it works on stock Android behaviour.
- Give up and restart both count as abandoned (no separate "gave up" status, as requested).
- Statistics lists only puzzle types that exist (Sudoku).
- The Home banner is a drawn placeholder (`banner_sudoku.xml`); drop in your own artwork under the same name to replace it.
- With a game in progress, the Home row resumes it; to start a different one use the pause menu's New game (as requested).

**Build status:** 0.4.2 not yet built.

**Next planned task:** fix any build/test failures from 0.4.1/0.4.2, then wait for approval of Milestone 5.
