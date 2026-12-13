package com.dazzle.puzzlev.puzzles.sudoku

/** Built-in generation presets. Applying one fills the form; it does not start a puzzle. */
object SudokuPresets {
    class Preset(val name: String, val form: GeneratorForm)

    val all: List<Preset> = listOf(
        Preset("Classic · Easy", GeneratorForm(difficulty = "EASY")),
        Preset("Classic · Medium", GeneratorForm(difficulty = "MEDIUM")),
        Preset("Classic · Hard", GeneratorForm(difficulty = "HARD")),
        Preset("Mini 4×4", GeneratorForm(size = 4)),
        Preset("Midi 6×6", GeneratorForm(size = 6, difficulty = "MEDIUM")),
        Preset("X-Sudoku", GeneratorForm(variants = listOf("X"), difficulty = "MEDIUM")),
        Preset("Windoku", GeneratorForm(variants = listOf("WINDOKU"), difficulty = "MEDIUM")),
        Preset("Anti-knight", GeneratorForm(variants = listOf("ANTI_KNIGHT"), difficulty = "MEDIUM")),
        Preset("Letters", GeneratorForm(symbolMode = GeneratorForm.LETTERS)),
        Preset("Two solutions", GeneratorForm(policy = "EXACT", policyN = 2)),
        Preset("A few solutions (2–5)", GeneratorForm(policy = "RANGE", policyMin = 2, policyMax = 5)),
        Preset("Anything goes", GeneratorForm(policy = "ANY", autoClues = false, clues = 30))
    )
}
