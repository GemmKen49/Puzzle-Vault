# Changelog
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
