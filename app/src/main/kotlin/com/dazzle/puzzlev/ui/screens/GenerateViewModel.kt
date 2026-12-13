package com.dazzle.puzzlev.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.core.db.SavedConfig
import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorForm
import com.dazzle.puzzlev.puzzles.sudoku.SudokuGenerator
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import com.dazzle.puzzlev.puzzles.sudoku.SudokuVariant
import com.dazzle.puzzlev.puzzles.sudoku.parseGeneratorForm
import com.dazzle.puzzlev.puzzles.sudoku.toJson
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
    val form: GeneratorForm = GeneratorForm(),
    val seedText: String = "",
    val saveName: String = "",
    val saved: List<SavedConfig> = emptyList(),
    val generating: Boolean = false,
    val message: String? = null,
    val hasUnfinished: Boolean = false,
    /** Set when a puzzle was created; the screen navigates to it and calls [GenerateViewModel.consumeReady]. */
    val readyToPlay: Boolean = false
) {
    /** Problem with the current form (shown inline, and blocks Generate), or null. */
    val formError: String? get() = form.validate()
}

class GenerateViewModel(
    private val repo: PuzzleRepository,
    private val settings: SettingsStore
) : ViewModel() {

    private val _ui = MutableStateFlow(GenerateUiState(form = settings.loadGeneratorForm()))
    val ui: StateFlow<GenerateUiState> = _ui.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            _ui.value = _ui.value.copy(hasUnfinished = repo.latestInProgressSudoku() != null)
        }
        viewModelScope.launch {
            repo.savedSudokuConfigs.collect { list -> _ui.value = _ui.value.copy(saved = list) }
        }
    }

    // ---- form editing ----

    private fun edit(transform: (GeneratorForm) -> GeneratorForm) {
        _ui.value = _ui.value.copy(form = transform(_ui.value.form).normalized(), message = null)
    }

    fun setSize(size: Int) = edit { it.copy(size = size) }
    fun setSymbolMode(mode: String) = edit { it.copy(symbolMode = mode) }
    fun setCustomSymbols(text: String) = edit { it.copy(customSymbols = text.filterNot { c -> c.isWhitespace() }.take(9)) }
    fun setPolicy(kind: String) = edit { it.copy(policy = kind) }
    fun setPolicyN(n: Int) = edit { it.copy(policyN = n) }
    fun setPolicyMin(n: Int) = edit { it.copy(policyMin = n, policyMax = maxOf(it.policyMax, n + 1)) }
    fun setPolicyMax(n: Int) = edit { it.copy(policyMax = n, policyMin = minOf(it.policyMin, n - 1)) }
    fun setDifficulty(name: String) = edit { it.copy(difficulty = name) }
    fun setAutoClues(auto: Boolean) = edit { it.copy(autoClues = auto) }
    fun setClues(n: Int) = edit { it.copy(clues = n) }
    fun setSeedText(t: String) { _ui.value = _ui.value.copy(seedText = t.filter { it.isDigit() }.take(MAX_SEED_DIGITS)) }
    fun setSaveName(t: String) { _ui.value = _ui.value.copy(saveName = t.take(40)) }
    fun consumeReady() { _ui.value = _ui.value.copy(readyToPlay = false) }

    /** Toggles a variant; combinations without valid grids are refused with an explanation. */
    fun toggleVariant(variant: SudokuVariant) {
        val form = _ui.value.form
        val next = form.variantSet().let { if (variant in it) it - variant else it + variant }
        val reason = SudokuSpec.unsupportedReason(form.size, next)
        if (reason != null) {
            _ui.value = _ui.value.copy(message = reason)
        } else {
            edit { it.copy(variants = next.map { v -> v.name }) }
        }
    }

    fun applyForm(form: GeneratorForm) {
        _ui.value = _ui.value.copy(form = form.normalized(), message = null)
    }

    fun applySaved(config: SavedConfig) {
        val form = parseGeneratorForm(config.configJson)
        if (form == null) {
            _ui.value = _ui.value.copy(message = "That saved configuration could not be read.")
        } else {
            _ui.value = _ui.value.copy(form = form, saveName = config.name, message = "Applied \"${config.name}\".")
        }
    }

    fun saveCurrent() {
        val s = _ui.value
        val name = s.saveName.trim()
        when {
            name.isEmpty() -> _ui.value = s.copy(message = "Enter a name to save this configuration.")
            s.formError != null -> _ui.value = s.copy(message = s.formError)
            else -> viewModelScope.launch {
                repo.saveSudokuConfig(name, s.form.toJson())
                _ui.value = _ui.value.copy(message = "Saved \"$name\".")
            }
        }
    }

    fun deleteSaved(config: SavedConfig) {
        viewModelScope.launch { repo.deleteSavedConfig(config.id) }
    }

    // ---- generation ----

    fun generate() {
        val s = _ui.value
        if (s.generating) return
        s.formError?.let { _ui.value = s.copy(message = it); return }
        val seed = if (s.seedText.isBlank()) Random().nextInt(900_000_000).toLong() + 100_000_000L
                   else s.seedText.toLongOrNull()
        if (seed == null) {
            _ui.value = s.copy(message = "That seed is not a valid number.")
            return
        }
        val form = s.form
        val config = form.toConfig(seed)
        settings.saveGeneratorForm(form)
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
                        repo.startGenerated(outcome.puzzle, form.symbols())
                        _ui.value = _ui.value.copy(readyToPlay = true, hasUnfinished = true)
                    }
                    GenerationOutcome.TimedOut -> _ui.value = _ui.value.copy(
                        message = "Generation exceeded ${TIME_BUDGET_MS / 1000} s and was stopped. Try another seed or easier settings."
                    )
                    GenerationOutcome.NotFound -> _ui.value = _ui.value.copy(
                        message = "No puzzle matching those solution-count and starting-number settings was found. " +
                            "Try another seed, a wider range, or automatic starting numbers."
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
