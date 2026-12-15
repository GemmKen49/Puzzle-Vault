package com.dazzle.puzzlev.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.core.db.SavedConfig
import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.akari.AkariConfig
import com.dazzle.puzzlev.puzzles.akari.AkariForm
import com.dazzle.puzzlev.puzzles.akari.AkariGenerator
import com.dazzle.puzzlev.puzzles.akari.AkariOutcome
import com.dazzle.puzzlev.puzzles.akari.parseAkariForm
import com.dazzle.puzzlev.puzzles.akari.toJson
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

data class AkariGenerateUiState(
    val form: AkariForm = AkariForm(),
    val seedText: String = "",
    val saveName: String = "",
    val saved: List<SavedConfig> = emptyList(),
    val generating: Boolean = false,
    val message: String? = null,
    val hasUnfinished: Boolean = false,
    val readyToPlay: Boolean = false
) {
    val formError: String? get() = form.validate()
}

class AkariGenerateViewModel(
    private val repo: PuzzleRepository,
    private val settings: SettingsStore
) : ViewModel() {

    private val _ui = MutableStateFlow(AkariGenerateUiState(form = settings.loadAkariForm()))
    val ui: StateFlow<AkariGenerateUiState> = _ui.asStateFlow()
    private var job: Job? = null

    init {
        viewModelScope.launch { _ui.value = _ui.value.copy(hasUnfinished = repo.latestInProgressAkari() != null) }
        viewModelScope.launch { repo.savedAkariConfigs.collect { list -> _ui.value = _ui.value.copy(saved = list) } }
    }

    private fun edit(transform: (AkariForm) -> AkariForm) {
        _ui.value = _ui.value.copy(form = transform(_ui.value.form).normalized(), message = null)
    }

    /** Changing the size also resets the black-cell share to that size's recommended value. */
    fun setSize(size: Int) = edit { it.copy(size = size, blackPercent = AkariConfig.defaultBlackPercent(size)) }
    fun setBlackPercent(p: Int) = edit { it.copy(blackPercent = p) }
    fun setDifficulty(name: String) = edit { it.copy(difficulty = name) }
    fun setAutoClues(auto: Boolean) = edit { it.copy(autoClues = auto) }
    fun setCluePercent(p: Int) = edit { it.copy(cluePercent = p) }
    fun setPolicy(kind: String) = edit { it.copy(policy = kind) }
    fun setPolicyN(n: Int) = edit { it.copy(policyN = n) }
    fun setPolicyMin(n: Int) = edit { it.copy(policyMin = n, policyMax = maxOf(it.policyMax, n + 1)) }
    fun setPolicyMax(n: Int) = edit { it.copy(policyMax = n, policyMin = minOf(it.policyMin, n - 1)) }
    fun setSeedText(t: String) { _ui.value = _ui.value.copy(seedText = t.filter { it.isDigit() }.take(18)) }
    fun setSaveName(t: String) { _ui.value = _ui.value.copy(saveName = t.take(40)) }
    fun consumeReady() { _ui.value = _ui.value.copy(readyToPlay = false) }
    fun applyForm(form: AkariForm) { _ui.value = _ui.value.copy(form = form.normalized(), message = null) }

    fun applySaved(config: SavedConfig) {
        val form = parseAkariForm(config.configJson)
        _ui.value = if (form == null) _ui.value.copy(message = "That saved configuration could not be read.")
        else _ui.value.copy(form = form, saveName = config.name, message = "Applied \"${config.name}\".")
    }

    fun saveCurrent() {
        val s = _ui.value
        val name = s.saveName.trim()
        when {
            name.isEmpty() -> _ui.value = s.copy(message = "Enter a name to save this configuration.")
            s.formError != null -> _ui.value = s.copy(message = s.formError)
            else -> viewModelScope.launch {
                repo.saveAkariConfig(name, s.form.toJson())
                _ui.value = _ui.value.copy(message = "Saved \"$name\".")
            }
        }
    }

    fun deleteSaved(config: SavedConfig) { viewModelScope.launch { repo.deleteSavedConfig(config.id) } }

    fun generate() {
        val s = _ui.value
        if (s.generating) return
        s.formError?.let { _ui.value = s.copy(message = it); return }
        val seed = if (s.seedText.isBlank()) Random().nextInt(900_000_000).toLong() + 100_000_000L else s.seedText.toLongOrNull()
        if (seed == null) { _ui.value = s.copy(message = "That seed is not a valid number."); return }
        val form = s.form
        val config = form.toConfig(seed)
        settings.saveAkariForm(form)
        _ui.value = s.copy(generating = true, message = null)

        job = viewModelScope.launch {
            try {
                val outcome = withContext(Dispatchers.Default) {
                    AkariGenerator.generate(config, SearchLimits.withTimeoutMs(TIME_BUDGET_MS) { !isActive })
                }
                when (outcome) {
                    is AkariOutcome.Success -> {
                        repo.startAkari(outcome.puzzle)
                        _ui.value = _ui.value.copy(readyToPlay = true, hasUnfinished = true)
                    }
                    AkariOutcome.TimedOut -> _ui.value = _ui.value.copy(
                        message = "Generation exceeded ${TIME_BUDGET_MS / 1000} s and was stopped. Try another seed or a smaller board."
                    )
                    AkariOutcome.NotFound -> _ui.value = _ui.value.copy(
                        message = "No puzzle matching those settings was found. Try more black cells (a bigger percentage), another seed, or wider solution-count settings."
                    )
                    AkariOutcome.Cancelled -> Unit
                    AkariOutcome.Failed -> _ui.value = _ui.value.copy(message = "Generation failed an internal check. Please try a different seed.")
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _ui.value = _ui.value.copy(generating = false)
            }
        }
    }

    fun cancel() { job?.cancel() }

    class Factory(private val repo: PuzzleRepository, private val settings: SettingsStore) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AkariGenerateViewModel(repo, settings) as T
    }

    private companion object { const val TIME_BUDGET_MS = 30_000L }
}
