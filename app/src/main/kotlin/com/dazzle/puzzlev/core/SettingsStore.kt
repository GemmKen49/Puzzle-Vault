package com.dazzle.puzzlev.core

import android.content.Context
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Last-used generator options (named saved configurations arrive in Milestone 3). */
data class GeneratorPrefs(
    val difficulty: Difficulty = Difficulty.EASY,
    val autoClues: Boolean = true,
    val clues: Int = 32
)

/** Small key-value settings in SharedPreferences (no extra dependency). */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("puzzlevault_settings", Context.MODE_PRIVATE)

    private val _highlightSameNumbers = MutableStateFlow(prefs.getBoolean(KEY_HIGHLIGHT_SAME, true))
    val highlightSameNumbers: StateFlow<Boolean> = _highlightSameNumbers.asStateFlow()

    fun setHighlightSameNumbers(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HIGHLIGHT_SAME, enabled).apply()
        _highlightSameNumbers.value = enabled
    }

    fun loadGeneratorPrefs(): GeneratorPrefs = GeneratorPrefs(
        difficulty = Difficulty.fromName(prefs.getString(KEY_GEN_DIFFICULTY, null)) ?: Difficulty.EASY,
        autoClues = prefs.getBoolean(KEY_GEN_AUTO, true),
        clues = prefs.getInt(KEY_GEN_CLUES, 32).coerceIn(GeneratorConfig.MIN_CLUES, GeneratorConfig.MAX_CLUES)
    )

    fun saveGeneratorPrefs(p: GeneratorPrefs) {
        prefs.edit()
            .putString(KEY_GEN_DIFFICULTY, p.difficulty.name)
            .putBoolean(KEY_GEN_AUTO, p.autoClues)
            .putInt(KEY_GEN_CLUES, p.clues)
            .apply()
    }

    private companion object {
        const val KEY_HIGHLIGHT_SAME = "highlight_same_numbers"
        const val KEY_GEN_DIFFICULTY = "gen_difficulty"
        const val KEY_GEN_AUTO = "gen_auto_clues"
        const val KEY_GEN_CLUES = "gen_clues"
    }
}
