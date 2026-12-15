package com.dazzle.puzzlev.core

import android.content.Context
import com.dazzle.puzzlev.puzzles.akari.AkariForm
import com.dazzle.puzzlev.puzzles.akari.parseAkariForm
import com.dazzle.puzzlev.puzzles.akari.toJson as akariFormToJson
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorForm
import com.dazzle.puzzlev.puzzles.sudoku.parseGeneratorForm
import com.dazzle.puzzlev.puzzles.sudoku.toJson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Small key-value settings in SharedPreferences (no extra dependency). */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("puzzlevault_settings", Context.MODE_PRIVATE)

    // ---- Sudoku accessibility options ----

    private val _highlightSameNumbers = MutableStateFlow(prefs.getBoolean(KEY_HIGHLIGHT_SAME, true))
    val highlightSameNumbers: StateFlow<Boolean> = _highlightSameNumbers.asStateFlow()

    fun setHighlightSameNumbers(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIGHLIGHT_SAME, enabled).apply()
        _highlightSameNumbers.value = enabled
    }

    private val _numberCounter = MutableStateFlow(prefs.getBoolean(KEY_NUMBER_COUNTER, false))
    val numberCounter: StateFlow<Boolean> = _numberCounter.asStateFlow()

    fun setNumberCounter(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_NUMBER_COUNTER, enabled).apply()
        _numberCounter.value = enabled
    }

    // ---- hold gesture and pencil marks ----

    private val _holdMs = MutableStateFlow(
        prefs.getInt(KEY_HOLD_MS, DEFAULT_HOLD_MS).coerceIn(MIN_HOLD_MS, MAX_HOLD_MS)
    )
    /** How long a digit button (or an Akari cell) must be held to add a pencil mark / dot. */
    val holdMs: StateFlow<Int> = _holdMs.asStateFlow()

    fun setHoldMs(ms: Int) {
        // 10 ms steps between 200 and 500
        val v = ((ms + 5) / 10 * 10).coerceIn(MIN_HOLD_MS, MAX_HOLD_MS)
        prefs.edit().putInt(KEY_HOLD_MS, v).apply()
        _holdMs.value = v
    }

    private val _autoClearNotes = MutableStateFlow(prefs.getBoolean(KEY_AUTO_CLEAR_NOTES, false))
    /** Placing a number removes that digit from the pencil marks of its row, column, box and variant peers. */
    val autoClearNotes: StateFlow<Boolean> = _autoClearNotes.asStateFlow()

    fun setAutoClearNotes(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_CLEAR_NOTES, enabled).apply()
        _autoClearNotes.value = enabled
    }

    // ---- solver time budget (hints, analysis) ----

    private val _solverBudgetSeconds = MutableStateFlow(
        prefs.getInt(KEY_SOLVER_BUDGET, DEFAULT_BUDGET_SECONDS).coerceIn(MIN_BUDGET_SECONDS, MAX_BUDGET_SECONDS)
    )
    /** How long a hint may search before it gives up and says "unknown" (never "impossible"). */
    val solverBudgetSeconds: StateFlow<Int> = _solverBudgetSeconds.asStateFlow()

    fun setSolverBudgetSeconds(seconds: Int) {
        val v = seconds.coerceIn(MIN_BUDGET_SECONDS, MAX_BUDGET_SECONDS)
        prefs.edit().putInt(KEY_SOLVER_BUDGET, v).apply()
        _solverBudgetSeconds.value = v
    }

    // ---- last-used generator form ----

    /** Last-used form; falls back to the Milestone 2 individual keys, then to defaults. */
    fun loadGeneratorForm(): GeneratorForm {
        prefs.getString(KEY_GEN_FORM, null)?.let { json -> parseGeneratorForm(json)?.let { return it } }
        return GeneratorForm(
            difficulty = (Difficulty.fromName(prefs.getString(KEY_GEN_DIFFICULTY, null)) ?: Difficulty.EASY).name,
            autoClues = prefs.getBoolean(KEY_GEN_AUTO, true),
            clues = prefs.getInt(KEY_GEN_CLUES, 32)
        ).normalized()
    }

    fun saveGeneratorForm(form: GeneratorForm) {
        prefs.edit().putString(KEY_GEN_FORM, form.toJson()).apply()
    }

    fun loadAkariForm(): AkariForm =
        prefs.getString(KEY_AKARI_FORM, null)?.let { parseAkariForm(it) } ?: AkariForm.forSize(7)

    fun saveAkariForm(form: AkariForm) {
        prefs.edit().putString(KEY_AKARI_FORM, form.akariFormToJson()).apply()
    }

    companion object {
        const val MIN_HOLD_MS = 200
        const val MAX_HOLD_MS = 500
        const val DEFAULT_HOLD_MS = 300
        private const val KEY_HOLD_MS = "hold_ms"
        private const val KEY_AUTO_CLEAR_NOTES = "auto_clear_notes"
        const val MIN_BUDGET_SECONDS = 1
        const val MAX_BUDGET_SECONDS = 30
        const val DEFAULT_BUDGET_SECONDS = 5
        private const val KEY_SOLVER_BUDGET = "solver_budget_seconds"
        private const val KEY_HIGHLIGHT_SAME = "highlight_same_numbers"
        private const val KEY_NUMBER_COUNTER = "number_counter"
        private const val KEY_GEN_FORM = "gen_form_v1"
        private const val KEY_AKARI_FORM = "akari_form_v1"
        // Milestone 2 keys, read once as a fallback:
        private const val KEY_GEN_DIFFICULTY = "gen_difficulty"
        private const val KEY_GEN_AUTO = "gen_auto_clues"
        private const val KEY_GEN_CLUES = "gen_clues"
    }
}
