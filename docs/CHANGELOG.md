# Changelog
## 0.5.2
- Akari: walls and empty cells could blend together in dark mode (empty cells followed the theme and looked black). The board now uses a fixed palette: near-black walls, slate numbered walls with a bright frame, light grey empty cells, yellow lit cells, stronger grid lines.
- "Highlight a wrong cell" and "Fix a wrong cell" are merged into the normal hints: "Highlight a cell" shows a correct forced cell, or the wrong entries if there is a conflict; "Reveal a cell" fills in a correct value, or replaces/removes a wrong entry if there is a conflict. Hint statistics now say "Cell highlights" and "Cell reveals".
- Added `docs/SCORING_SPEC_DRAFT.md` (your draft) and `docs/SCORING_PROPOSAL.md` (review, gaps and proposed values). No scoring code yet.

## 0.5.1
- New hint "Highlight a wrong cell": highlights entries (Sudoku numbers, Akari bulbs) that no valid solution contains. If nothing is wrong alone but entries conflict together, it highlights the smallest conflicting set. Puzzles with several solutions are handled safely: an entry that fits any valid solution is never called wrong.
- New hint "Fix a wrong cell": replaces a provably wrong entry with the correct value when that value is forced, otherwise just removes it and lists the possibilities; for Akari the wrong bulb is removed and a dot left.
- Hints now say when the puzzle is already complete and correct instead of "no safe cells"; this is not counted as a hint.
- Akari: numbered black cells are now a lighter slate with a bright frame, clearly different from plain black cells.
- Hint statistics include the two new hint types.
- Tests: wrong-cell and fix hints (Sudoku and Akari, unique and multi-solution), completed-grid messages, budgets.

## 0.5.0-m5
- **Akari**: second puzzle type with its own generator (seeded, verified solution count, 5x5 / 7x7 / 10x10 / 14x14, black-cell share, numbers share, difficulty by logic), solver, hints (progress check, forced cell, reveal, technique, solution count), presets, saved configurations, statistics, history and match review. Tap = bulb, hold = "no bulb" dot. Home gets an Akari picture row.
- **Pencil marks** in Sudoku: hold a digit button to add or remove a mark on the selected empty cell. Hold time is an Accessibility setting (200-500 ms, 10 ms steps). Optional automatic clearing from peers. Marks are saved with the game and are not moves.
- Replacing a number with a different one now counts as 2 moves and 1 erase (move log and statistics).
- Statistics, the win pop-up and the review break hints down by kind (progress check, forced-cell highlight, forced-value reveal, technique hint).
- Database version 4 (hint log table, migration included).
- Shared `GameChrome` for all puzzle screens; Sudoku screen rebuilt on it.
- Tests: Akari (rules, solver vs brute force, logic, generator, policies, hints, forms), pencil notes, hint breakdown, Akari move text.

## 0.4.2
- Win screen after solving: "Solved!" at the top centre, game name and seed, "Show more details" pop-up with the full stats, total time / total moves / hints used, then New game | Review game, and Home with a small retry icon beside it (restarts the same puzzle).
- Match review is only available for solved or abandoned games. Games in progress are listed (labelled) but not tappable, and the review page refuses them.
- History and per-game history rows now show the game name above the description.
- Home is a list of game rows with a large clipped banner picture and the game name (Sudoku for now). Tapping resumes a game in progress or opens New Sudoku. Statistics (left) and History (right) buttons sit above the list.
- Win-screen stats are built from the same `GameSummary` as the review page. Tests added for it.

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
