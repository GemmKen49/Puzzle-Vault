# Changelog
## 0.4.1
- Anti-screenshot and hidden recent-apps preview while a puzzle is open (not on review pages).
- New game layout: digit keypad on the left shaped like the box (2x2 for 4x4, 3x2 for 6x6, 3x3 for 9x9), Erase / Hint / Check stacked on the right; the number counter badge is kept.
- No back button on the game screen; the game name is centered (shared `GameScaffold` for future puzzles); the system back gesture opens the pause menu.
- Pause icon replaces the gear. Pause menu (hides the board, stops the clock): Resume, New game, Restart, Settings, Give up, Save & quit, with icons; confirmation prompts for the last five except Settings. Leaving the app shows the pause menu.
- Tapping the game name opens a Game details pop-up (grid, variants, difficulty, starting numbers, solutions, seed ...) and pauses the game until it is closed.
- Hint answers appear in a pop-up over the bottom of the screen with a Dismiss button; dismissed hints go to "saved hints" at the top-left (count badge; brief notice when empty), are stored on disk and removed when the game ends.
- Give up counts as abandoned and returns Home.
- Move log for every game and a match-review page: board on top, bottom tabs Stats and Moves, move list "n at (x, y)  m:s", Prev/Next and tap-to-jump.
- Statistics expanded (started, in progress, solve rate, average moves per solve ...) with one clickable row per puzzle type -> that type's full history -> review. Home > History rows open the review too.
- Database version 3 (two new tables, migration included).
- Tests: move replay, time format, keypad shape, game-details rows.

## 0.4.0-m4
- Gear icon in the top bar of the game opens an Options pop-up with collapsible "Accessibility" (highlight same numbers, number counter) and "Solver" (hint time limit, 1-30 s) sections. The old bottom section is gone.
- New Hint menu: progress check, highlight a forced cell, reveal a forced value, technique hint, count solutions of the starting puzzle.
- Possibility-aware solver: contradiction only when proven, timeouts and cancels reported as "could not decide", partial results kept, no judgement against a single arbitrary solution.
- Multiple-solution handling: hints work for puzzles with several or many solutions; reveal refuses to pick a value that is not forced.
- Session cache of verified solutions; solution enumeration in the solver.
- Variants that cannot be combined with the ones already ticked are greyed out (with the reason) on the New Sudoku screen.
- Hints are counted in the "hints used" statistic when they give a conclusive answer.
- No database change (still version 2).
- Tests: enumeration, possibility analysis (both strategies), cache, logic steps, hint engine.

## 0.3.0-m3
- Grid sizes 4x4, 6x6 (2x3 boxes) and 9x9.
- Variants: X-Sudoku, Windoku (9x9) and Anti-knight, combinable where valid; invalid combinations are refused with a reason.
- Symbol systems: digits, letters, or your own characters.
- Solution-count policies: exactly one, exactly N, range, unrestricted. Verified counts are stored and shown.
- Generation presets (12 built in) and named saved configurations (new `saved_config` table, DB version 2 with a migration).
- Sudoku screen: collapsed "Accessibility" section with checkboxes "Highlight same numbers" (moved here from Settings) and the new "Number counter" (small remaining-count badge at the top-right of each digit button).
- Settings screen and its Home button removed (its only option moved to the Sudoku screen).
- Faster counting search; generator output for existing seeds is unchanged.
- Variant cells (diagonals, windoku windows) are lightly shaded.
- Tests: layout, variants, policies, presets/forms, plus extended puzzle-info tests.

## 0.2.0-m2
- Settings screen (from Home) with "Highlight same numbers": cells holding the same digit as the selected cell are highlighted (default on).
- New Sudoku screen: difficulty (Easy/Medium/Hard), automatic or manual starting-number count (22-60), optional seed, cancel while generating, 30 s budget.
- Seeded, reproducible generator with uniqueness verification and technique-based difficulty grading.
- Solver with solution counting (exact vs capped), explicit TimedOut/Cancelled results.
- Sudoku screen shows difficulty, starting numbers and seed; Restart replays the same starting grid; New puzzle button.
- The M1 built-in test puzzle remains available from the New Sudoku screen.
- Tests for solver, logic grader, generator and puzzle-info JSON.
- No database schema change (still version 1); M1 records load unchanged.

## 0.1.0-m1
- Initial project: Compose app shell with Home, Sudoku, Statistics, History screens.
- Built-in deterministic Sudoku (classic puzzle, unique solution), rule-based conflict highlighting, Check, Restart/New game.
- Room database with `puzzle_record`; statistics derived via SQL aggregates.
- Save/resume of in-progress puzzle; playtime tracking.
- GitHub Actions workflow: ingest `update.zip` (full replace), unit tests, debug APK, diagnostics artifacts.
- Fixed signing keystore (private repo).
