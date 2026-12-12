# Changelog
## 0.1.0-m1
- Initial project: Compose app shell with Home, Sudoku, Statistics, History screens.
- Built-in deterministic Sudoku (classic puzzle, unique solution), rule-based conflict highlighting, Check, Restart/New game.
- Room database with `puzzle_record`; statistics derived via SQL aggregates.
- Save/resume of in-progress puzzle; playtime tracking.
- GitHub Actions workflow: ingest `update.zip` (full replace), unit tests, debug APK, diagnostics artifacts.
- Fixed signing keystore (private repo).
