# Current status
**Milestone:** 1 (code delivered; not yet built).

**Completed (written, unbuilt):** app shell and navigation; playable Sudoku (select cell, digit pad, erase, conflict highlight, Check, Restart/New game); Room persistence; statistics (solved, playtime, average/fastest/slowest solve, moves, hints, abandoned); history list; save/resume; unit tests; workflow.

**Incomplete / not in scope:** generator, configs, solver, hints (hints stat is always 0), other puzzles, module system, backup, pencil marks, settings screen, theme customisation.

**Known bugs:** none confirmed. Nothing has been compiled or run yet, so compile errors are possible.

**Build status:** never built. Awaiting first GitHub Actions report.

**Next planned task:** fix any M1 build/test failures, then wait for approval of Milestone 2.

**Decisions:** see ARCHITECTURE.md. Package `com.dazzle.puzzlev`; `update.zip` at repo root, full replace, deleted after commit.
