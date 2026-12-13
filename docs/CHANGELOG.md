# Changelog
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
