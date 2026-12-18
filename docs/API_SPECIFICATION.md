# API specification (internal, pre-SDK)
Not a public module API yet; formalised in Milestone 9.

## PuzzleEngine
- `typeId: String` - stable identifier stored in history. Never change once released.
- `generatorVersion: Int` - bumped when generation logic changes; 0 = hand-supplied puzzle.

## SolveResult<S>
`Solved(solution)`, `NoSolutionProven`, `TimedOut`, `Cancelled`, `CountUnknown`.
Rule: only `NoSolutionProven` (completed search) may be reported as "no solution".

## Sudoku state JSON (version 1)
`{"v":1,"cells":"<81 digits, 0 = empty>"}`

## Sudoku config JSON (`SudokuPuzzleInfo`, version 1; all fields optional)
`{"v":1,"puzzleId":null,"requestedDifficulty":"MEDIUM","requestedClues":null,"actualClues":24,"actualGrade":2,"attempts":3}`
M1 records contain only `{"puzzleId":"classic-test-1"}` and still parse.

## SearchLimits
`SearchLimits(deadlineNanos, isCancelled)`; `stopReason()` returns `TIMED_OUT`, `CANCELLED` or null. Searches poll it and must report the stop, never a result.

## SudokuSolver
- `countSolutions(grid, limit=2, limits): CountOutcome` -> `Counted(count, capped)` | `TimedOut` | `Cancelled`. `capped=true` means "at least `count`"; `capped=false` means exact (search completed).
- `solve(grid, rng?, limits): SolveResult<IntArray>` -> `Solved` | `NoSolutionProven` | `TimedOut` | `Cancelled`.

## LogicSolver
`run(grid, maxLevel): Result(solved, grid)`; `grade(grid): 1..3` (see ARCHITECTURE decision 11).

## SudokuSpec / SudokuLayout
- `SudokuSpec(size in {4,6,9}, variants: Set<SudokuVariant>)`; `SudokuSpec.unsupportedReason(size, variants)` returns null when supported.
- `SudokuLayout.of(spec)` (cached): `units`, `peers`, `boxOf`, `boxRows/boxCols`, `allMask`, `shaded` (cells in diagonals/windoku windows, UI only).
- Unit order: rows, columns, boxes, then variant units.

## SolutionPolicy
`SolutionPolicy.ONE`, `exactly(n)` (2..10), `range(min, max)` (1 <= min < max <= 10), `ANY`. `lower`/`upper` bounds, `accepts(count)`.

## SudokuRules / SudokuSolver / LogicSolver
All take a `SudokuLayout` first (`SudokuRules.conflicts(layout, cells)`, `SudokuSolver.countSolutions(layout, grid, limit, limits)`, `SudokuSolver.solve(layout, grid, rng, limits)`, `LogicSolver.run/grade(layout, ...)`). Classic 9x9 overloads without a layout remain for Milestone 1/2 callers.

## SudokuGenerator
`generate(GeneratorConfig(difficulty, targetClues?, seed, spec = classic, policy = ONE), limits): GenerationOutcome` -> `Success(GeneratedPuzzle)` | `TimedOut` | `Cancelled` | `NotFound` | `Failed`.
- `GeneratedPuzzle`: `puzzle`, `solution`, `grade` (1..3, null unless policy is ONE), `solutionCount` (null for ANY), `clues`, `attempts`.
- Policy ONE, `targetClues == null`: Easy targets `spec.easyClues` (grade 1); Medium/Hard remove as many as possible and must grade at that level (up to 20 attempts, then the closest result is returned; the mismatch is reported).
- Policy EXACT/RANGE: remove greedily while count <= upper; final count must be in range (up to 60 attempts, else `NotFound`).
- Policy ANY: no counting; uses `targetClues` or `spec.defaultClues`.
- `targetClues = N` (inside `spec.clueRange`): stop at exactly N if reachable; with ONE, difficulty is a ceiling and the actual grade is reported.
- `SudokuGenerator.VERSION` (still 1) is stored as `generatorVersion` on every generated record.

## GeneratorForm (JSON, all fields optional)
`size`, `variants` (names), `symbolMode` (DIGITS/LETTERS/CUSTOM), `customSymbols`, `policy` (ONE/EXACT/RANGE/ANY), `policyN`, `policyMin`, `policyMax`, `difficulty`, `autoClues`, `clues`. `validate()` returns a message or null; `toConfig(seed)`; `normalized()` clamps dependent values. Used for presets (`SudokuPresets`), saved configurations and last-used settings.

## Sudoku config JSON (`SudokuPuzzleInfo`, version 1; all fields optional)
Adds in Milestone 3: `size`, `variants`, `symbols` (null = digits), `policy`, `policyMin`, `policyMax`, `solutionCount`. Records without them are classic 9x9 digit puzzles with exactly one solution.

## Milestone 4: solver and hints
- `SudokuSolver.enumerate(layout, grid, max, limits): Enumeration(solutions, complete, stop)`. `complete && solutions.isEmpty()` proves no completion exists; a stopped or capped search proves nothing else.
- `PossibilityAnalyzer.completion(layout, grid, cache, limits, maxCount)` -> `Compatible(count, exact)` | `Contradiction(byRules, conflictingCells)` | `Unknown(reason)`.
- `PossibilityAnalyzer.analyze(layout, grid, cache, limits, onlyCells?, enumerationCap)` -> `Found(Possibilities)` | `Contradiction` | `Unknown`. `Possibilities`: `feasible[cell]`, `impossible[cell]` (digit bitmasks), `forcedValue(cell)`, `forcedCells()`, `possibleDigits(cell)`, `complete`, `stop`.
- `SolutionCache(layout, start)`: `add` (verifies rules and agreement with the starting puzzle), `findCompatible(grid)`, `startCount`.
- `LogicSteps.next(layout, grid, maxLevel)` -> `Step(cell, digit, technique, unit, prerequisites)`; `Technique`, `Elimination`.
- `HintEngine.run(HintRequest, limits)` -> `HintOutcome.Message(text, cells, select, countsAsHint)` | `HintOutcome.Reveal(cell, digit, text)`. `HintKind`: PROGRESS, FORCED_CELL, REVEAL, TECHNIQUE, COUNT.
- `SudokuLayout.unitName(index)`, `cellName(cell)` (1-based, human readable).
- Settings: `SettingsStore.solverBudgetSeconds` (1..30, default 5).

## Review and game-screen helpers (0.4.1)
- `MoveReplay.gridAt(start, moves, count)`, `describe(move, size, symbols)` ("n at (x, y)", x = column, y = row, 1-based; "erase at ..."; " (hint)" suffix), `timeTaken(moves, index)`, `clock(ms)` (m:ss, h:mm:ss from one hour), `padColumns(size, boxCols)`.
- `LoggedMove(cell, digit, source, elapsedMs)`.
- `SudokuPuzzleInfo.details(seed, generatorVersion)`: labelled rows for the Game details pop-up.
- `PuzzleCatalog.all / nameOf / describe(record)`.
- `PuzzleRepository`: `appendMoveAsync`, `moves`, `moveCount`, `savedHints`, `saveHintAsync`, `statsOf(typeId)`, `historyOf(typeId)`, `record(id)`.

## 0.4.2
- `GameSummary.statusLabel(status)`, `isReviewable(status)`, `performance(status, playtimeMs, moveCount, hintsUsed, createdAt, lastPlayedAt, completedAt, moves, formatDate)`.
- `HomeScreen(repo, onStats, onHistory, onResume(typeId), onNewGame(typeId))`; banner artwork is `R.drawable.banner_<typeId>`.

## Milestone 5 (Akari)
- `AkariPuzzle(size, layout)`: `black`, `clue`, `segments`, `visible`, `adjacent`, `whiteCells`, `clueCells`, `withClue`, `cellName`.
- `AkariRules`: `lit`, `conflictingBulbs`, `overfullClues`, `unsatisfiedClues`, `unlitCount`, `violations`, `isSolved`.
- `AkariSolver`: `enumerate`, `countSolutions`, `solve` (state arrays: 0 unknown, 1 bulb, 2 no bulb); `initialState`, `bulbsOf`.
- `AkariLogic`: `chain`, `grade` (1..3), `solvesWithin(level)`, `nextBulbStep`; `MEDIUM_PROBES = 4`.
- `AkariGenerator.generate(AkariConfig(size, blackPercent, difficulty, cluePercent?, seed, policy), limits)` -> `AkariOutcome` (`Success(GeneratedAkari)` | `TimedOut` | `Cancelled` | `NotFound` | `Failed`). Sizes 5, 7, 10, 14; black cells 10-40 %; numbers kept 20-100 % or automatic (Easy keeps about 70 %).
- `AkariAnalyzer.completion/analyze`, `AkariSolutionCache`, `AkariHintEngine.run(AkariHintRequest, limits)` -> `HintOutcome` (Reveal digit: 1 = bulb, 2 = dot).
- `AkariForm`, `AkariPresets`, `AkariPuzzleInfo` (`describe`, `details`), `AkariSnapshot(size, layout, bulbs, dots)`.
- Pencil marks: `PencilNotes` (`toggle`, `has`, `digits`, `clearFromPeers`, `encode`, `decode`); `SudokuSnapshot.notes`.
- `GameSummary.hintBreakdown(hintsUsed, kinds)`; `performance(..., hintKinds)`.
- `MoveReplay.describeAkari(move, size)`.
- Settings: `SettingsStore.holdMs` (200-500, step 10, default 300), `autoClearNotes`.

## 0.5.1
- `HintKind` gains `WRONG_CELL` and `FIX_WRONG`; `HintOutcome.Replace(cell, digit, text)` (Sudoku: digit 0 = remove only; Akari: digit 2 = remove bulb and leave a dot).
- `HintEngine.ALREADY_COMPLETE` / `AkariHintEngine.ALREADY_COMPLETE`: returned by every hint kind except COUNT when the puzzle is already complete and correct.
- Hint statistics labels: "Wrong-cell highlights", "Wrong-cell fixes".

## 0.5.2
- `HintKind.WRONG_CELL` / `FIX_WRONG` (added in 0.5.1, never released) are removed: `FORCED_CELL` and `REVEAL` handle wrong entries first. `HintOutcome.Replace` stays.
