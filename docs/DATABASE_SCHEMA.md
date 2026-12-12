# Database schema (Room, version 1, file `puzzlevault.db`)
Schema JSON is exported to `app/schemas/` by the Room compiler.

## puzzle_record
| column | type | notes |
|---|---|---|
| id | INTEGER PK autoinc | |
| typeId | TEXT | e.g. `sudoku`; no FK, survives module removal |
| seed | INTEGER NULL | null for hand-supplied puzzles |
| generatorVersion | INTEGER | |
| configJson | TEXT | |
| startStateJson | TEXT | versioned JSON |
| currentStateJson | TEXT | versioned JSON |
| status | TEXT | IN_PROGRESS / SOLVED / ABANDONED |
| moves | INTEGER | cell changes |
| playtimeMs | INTEGER | |
| hintsUsed | INTEGER | always 0 until hints exist |
| createdAt, lastPlayedAt | INTEGER | epoch ms |
| completedAt | INTEGER NULL | |
| rating, notes | NULL | reserved for Milestone 7, unused in M1 |
Indices: typeId, status.

Statistics are computed by one aggregate query over this table.
