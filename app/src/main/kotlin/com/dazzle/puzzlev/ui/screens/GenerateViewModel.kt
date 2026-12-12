package com.dazzle.puzzlev.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dazzle.puzzlev.core.GeneratorPrefs
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.sudoku.Difficulty
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorConfig
import com.dazzle.puzzlev.puzzles.sudoku.SudokuGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Random

data class GenerateUiState(
    val difficulty: Difficulty = Difficulty.EASY,
    val autoClues: Boolean = true,
    val clues: Int = 32,
    val seedText: String = "",
    val generating: Boolean = false,
    val message: String? = null,
    val hasUnfinished: Boolean = false,
    /** Set when a puzzle was created; the screen navigates to it and calls [GenerateViewModel.consumeReady]. */
    val readyToPlay: Boolean = false
)

class GenerateViewModel(
    private val repo: PuzzleRepository,
    private val settings: SettingsStore
) : ViewModel() {

    private val _ui = MutableStateFlow(
        settings.loadGeneratorPrefs().let {
            GenerateUiState(difficulty = it.difficulty, autoClues = it.autoClues, clues = it.clues)
        }
    )
    val ui: StateFlow<GenerateUiState> = _ui.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(hasUnfinished = repo.latestInProgressSudoku() != null)
        }
    }

    fun setDifficulty(d: Difficulty) { _ui.value = _ui.value.copy(difficulty = d) }
    fun setAutoClues(auto: Boolean) { _ui.value = _ui.value.copy(autoClues = auto) }
    fun setClues(n: Int) { _ui.value = _ui.value.copy(clues = n.coerceIn(GeneratorConfig.MIN_CLUES, GeneratorConfig.MAX_CLUES)) }
    fun setSeedText(t: String) { _ui.value = _ui.value.copy(seedText = t.filter { it.isDigit() }.take(MAX_SEED_DIGITS)) }
    fun consumeReady() { _ui.value = _ui.value.copy(readyToPlay = false) }

    fun generate() {
        val s = _ui.value
        if (s.generating) return
        val seed = if (s.seedText.isBlank()) Random().nextInt(900_000_000).toLong() + 100_000_000L
                   else s.seedText.toLongOrNull()
        if (seed == null) {
            _ui.value = s.copy(message = "That seed is not a valid number.")
            return
        }
        val config = GeneratorConfig(s.difficulty, if (s.autoClues) null else s.clues, seed)
        settings.saveGeneratorPrefs(GeneratorPrefs(s.difficulty, s.autoClues, s.clues))
        _ui.value = s.copy(generating = true, message = null)

        job = viewModelScope.launch {
            try {
                val outcome = withContext(Dispatchers.Default) {
                    SudokuGenerator.generate(
                        config,
                        SearchLimits.withTimeoutMs(TIME_BUDGET_MS) { !isActive }
                    )
                }
                when (outcome) {
                    is GenerationOutcome.Success -> {
                        repo.startGenerated(outcome.puzzle)
                        _ui.value = _ui.value.copy(readyToPlay = true, hasUnfinished = true)
                    }
                    GenerationOutcome.TimedOut -> _ui.value = _ui.value.copy(
                        message = "Generation exceeded ${TIME_BUDGET_MS / 1000} s and was stopped. Try another seed or easier settings."
                    )
                    GenerationOutcome.Cancelled -> Unit
                    GenerationOutcome.Failed -> _ui.value = _ui.value.copy(
                        message = "Generation failed an internal check. Please try a different seed."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _ui.value = _ui.value.copy(generating = false)
            }
        }
    }

    fun cancel() { job?.cancel() }

    fun playTestPuzzle() {
        if (_ui.value.generating) return
        viewModelScope.launch {
            repo.startTestPuzzle()
            _ui.value = _ui.value.copy(readyToPlay = true, hasUnfinished = true)
        }
    }

    class Factory(private val repo: PuzzleRepository, private val settings: SettingsStore) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = GenerateViewModel(repo, settings) as T
    }

    private companion object {
        const val TIME_BUDGET_MS = 30_000L
        const val MAX_SEED_DIGITS = 18
    }
}
