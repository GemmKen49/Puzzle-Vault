package com.dazzle.puzzlev.core

import android.content.Context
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

    private companion object {
        const val KEY_HIGHLIGHT_SAME = "highlight_same_numbers"
        const val KEY_NUMBER_COUNTER = "number_counter"
        const val KEY_GEN_FORM = "gen_form_v1"
        // Milestone 2 keys, read once as a fallback:
        const val KEY_GEN_DIFFICULTY = "gen_difficulty"
        const val KEY_GEN_AUTO = "gen_auto_clues"
        const val KEY_GEN_CLUES = "gen_clues"
    }
}
