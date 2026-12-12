# Development notes
- Restart marks an unfinished puzzle ABANDONED (even with zero moves) and starts a new record; this counts in the Abandoned stat.
- Solved is detected by rules (complete grid, no conflicts). With a unique-solution puzzle that equals the stored solution.
- Playtime counts only while the Sudoku screen is visible.
- Room has no instrumented tests yet (they need an emulator); DB logic is exercised manually.
- Workflow files cannot be changed by `update.zip` (GITHUB_TOKEN limitation).
