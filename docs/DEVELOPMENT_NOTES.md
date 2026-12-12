# Development notes
- Restart marks the current puzzle ABANDONED (even with zero moves) and starts a new record with the same starting grid and seed; this counts in the Abandoned stat. Generating a new puzzle abandons any unfinished one.
- Solved is detected by rules (complete grid, no conflicts). With a unique-solution puzzle that equals the stored solution.
- Playtime counts only while the Sudoku screen is visible.
- Room has no instrumented tests yet (they need an emulator); DB logic is exercised manually.
- Workflow files cannot be changed by `update.zip` (GITHUB_TOKEN limitation).
- Local verification trick: pure-logic Kotlin (no Android/serialization imports) can be compiled with a standalone kotlinc and run against stub JUnit annotations; see CURRENT_STATUS for what was and was not run.
- `Difficulty.autoClues` and the 20-attempt cap are tuning knobs in SudokuGenerator; changing output for an existing config requires bumping `SudokuGenerator.VERSION`.
