package com.dazzle.puzzlev

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.ui.screens.GenerateScreen
import com.dazzle.puzzlev.ui.screens.GenerateViewModel
import com.dazzle.puzzlev.ui.screens.HistoryScreen
import com.dazzle.puzzlev.ui.screens.HomeScreen
import com.dazzle.puzzlev.ui.screens.StatsScreen
import com.dazzle.puzzlev.ui.screens.SudokuScreen
import com.dazzle.puzzlev.ui.screens.SudokuViewModel
import com.dazzle.puzzlev.ui.theme.PuzzleVaultTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as PuzzleVaultApp
        setContent {
            PuzzleVaultTheme { AppNav(app.repository, app.settings) }
        }
    }
}

@Composable
private fun AppNav(repo: PuzzleRepository, settings: SettingsStore) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                repo = repo,
                onResumeSudoku = { nav.navigate("sudoku") },
                onNewSudoku = { nav.navigate("generate") },
                onStats = { nav.navigate("stats") },
                onHistory = { nav.navigate("history") }
            )
        }
        composable("generate") {
            val vm: GenerateViewModel = viewModel(factory = GenerateViewModel.Factory(repo, settings))
            GenerateScreen(
                vm = vm,
                onBack = { nav.popBackStack() },
                // Replace everything above Home so Back from the puzzle returns Home, not to the generator.
                onPlay = { nav.navigate("sudoku") { popUpTo("home") } }
            )
        }
        composable("sudoku") {
            val vm: SudokuViewModel = viewModel(factory = SudokuViewModel.Factory(repo, settings))
            val highlightSame by settings.highlightSameNumbers.collectAsStateWithLifecycle()
            val numberCounter by settings.numberCounter.collectAsStateWithLifecycle()
            val budgetSeconds by settings.solverBudgetSeconds.collectAsStateWithLifecycle()
            SudokuScreen(
                vm = vm,
                highlightSame = highlightSame,
                numberCounter = numberCounter,
                onHighlightSameChange = settings::setHighlightSameNumbers,
                onNumberCounterChange = settings::setNumberCounter,
                budgetSeconds = budgetSeconds,
                onBudgetChange = settings::setSolverBudgetSeconds,
                onBack = { nav.popBackStack() },
                onNewPuzzle = { nav.navigate("generate") }
            )
        }
        composable("stats") { StatsScreen(repo) { nav.popBackStack() } }
        composable("history") { HistoryScreen(repo) { nav.popBackStack() } }
    }
}
