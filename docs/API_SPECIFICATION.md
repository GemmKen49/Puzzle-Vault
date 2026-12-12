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

## SudokuGenerator
`generate(GeneratorConfig(difficulty, targetClues?, seed), limits): GenerationOutcome` -> `Success(GeneratedPuzzle)` | `TimedOut` | `Cancelled` | `Failed`.
- `targetClues == null`: Easy targets 36 numbers (grade 1); Medium/Hard remove as many as possible and must grade at that level (up to 20 attempts, then the closest result is returned; the mismatch is reported).
- `targetClues = N` (22..60): stop at exactly N if reachable; difficulty is a ceiling and the actual grade is reported.
- `SudokuGenerator.VERSION` is stored as `generatorVersion` on every record.
