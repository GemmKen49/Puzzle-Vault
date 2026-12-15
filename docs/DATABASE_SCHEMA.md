# Database schema (Room, version 4, file `puzzlevault.db`)
Schema JSON is exported to `app/schemas/` by the Room compiler.

## puzzle_record
| column | type | notes |
|---|---|---|
| id | INTEGER PK autoinc | |
| typeId | TEXT | e.g. `sudoku`; no FK, survives module removal |
| seed | INTEGER NULL | generator seed; null for the built-in test puzzle |
| generatorVersion | INTEGER | 0 = built-in test puzzle, otherwise `SudokuGenerator.VERSION` |
| configJson | TEXT | `SudokuPuzzleInfo` JSON (see API_SPECIFICATION) |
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

Milestone 2 made no schema change.

## saved_config (added in version 2)
| column | type | notes |
|---|---|---|
| id | INTEGER PK autoinc | |
| typeId | TEXT | e.g. `sudoku` |
| name | TEXT | unique per typeId (saving an existing name replaces it) |
| configJson | TEXT | `GeneratorForm` JSON for Sudoku |
| createdAt, updatedAt | INTEGER | epoch ms |
Unique index `index_saved_config_typeId_name` on (typeId, name).

Migration 1 -> 2 (`AppDatabase.MIGRATION_1_2`) only creates this table and index; `puzzle_record` is untouched. There is no destructive-migration fallback.

## game_move (added in version 3)
| column | type | notes |
|---|---|---|
| id | INTEGER PK autoinc | |
| recordId | INTEGER | the puzzle_record; no foreign key |
| seq | INTEGER | 1-based order within the game |
| cell | INTEGER | cell index, row-major |
| digit | INTEGER | 0 = erase |
| source | TEXT | PLAYER or HINT |
| elapsedMs | INTEGER | play time at the move (pauses excluded) |
Unique index `index_game_move_recordId_seq` on (recordId, seq).

## saved_hint (added in version 3)
| column | type | notes |
|---|---|---|
| id | INTEGER PK autoinc | |
| recordId | INTEGER | |
| text | TEXT | the hint as shown |
| cells | TEXT | highlighted cells, comma separated |
| createdAt | INTEGER | epoch ms |
Index `index_saved_hint_recordId`. Rows are deleted when their game ends.

Migration 2 -> 3 (`AppDatabase.MIGRATION_2_3`) only creates these tables and indexes.

## hint_use (added in version 4)
| column | type | notes |
|---|---|---|
| id | INTEGER PK autoinc | |
| recordId | INTEGER | |
| kind | TEXT | HintKind name: PROGRESS, FORCED_CELL, REVEAL, TECHNIQUE |
| elapsedMs | INTEGER | play time when used |
| createdAt | INTEGER | epoch ms |
Index `index_hint_use_recordId`. Only conclusive hints are logged (the same ones that add to `puzzle_record.hintsUsed`).

Migration 3 -> 4 (`AppDatabase.MIGRATION_3_4`) only creates this table and index.

Akari reuses `puzzle_record` (typeId `akari`; `startStateJson`/`currentStateJson` are `AkariSnapshot` JSON), `game_move` (digit 1 = bulb, 0 = erase), `saved_hint`, `saved_config` and `hint_use`.
