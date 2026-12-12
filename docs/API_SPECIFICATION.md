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

## Sudoku config JSON (M1)
`{"puzzleId":"classic-test-1"}`
