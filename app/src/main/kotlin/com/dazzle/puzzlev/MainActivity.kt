package com.dazzle.puzzlev

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.ui.screens.AkariGenerateScreen
import com.dazzle.puzzlev.ui.screens.AkariGenerateViewModel
import com.dazzle.puzzlev.ui.screens.AkariPrefs
import com.dazzle.puzzlev.ui.screens.AkariScreen
import com.dazzle.puzzlev.ui.screens.AkariViewModel
import com.dazzle.puzzlev.ui.screens.GameHistoryScreen
import com.dazzle.puzzlev.ui.screens.GenerateScreen
import com.dazzle.puzzlev.ui.screens.GenerateViewModel
import com.dazzle.puzzlev.ui.screens.HistoryScreen
import com.dazzle.puzzlev.ui.screens.HomeScreen
import com.dazzle.puzzlev.ui.screens.ReviewScreen
import com.dazzle.puzzlev.ui.screens.ReviewViewModel
import com.dazzle.puzzlev.ui.screens.StatsScreen
import com.dazzle.puzzlev.ui.screens.SudokuPrefs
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
                onStats = { nav.navigate("stats") },
                onHistory = { nav.navigate("history") },
                // Each puzzle type has its own game and setup route.
                onResume = { typeId -> nav.navigate(if (typeId == "akari") "akari" else "sudoku") },
                onNewGame = { typeId -> nav.navigate(if (typeId == "akari") "akari-generate" else "generate") }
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
            val autoClear by settings.autoClearNotes.collectAsStateWithLifecycle()
            val holdMs by settings.holdMs.collectAsStateWithLifecycle()
            val budgetSeconds by settings.solverBudgetSeconds.collectAsStateWithLifecycle()
            SudokuScreen(
                vm = vm,
                prefs = SudokuPrefs(
                    highlightSame = highlightSame, numberCounter = numberCounter, autoClearNotes = autoClear,
                    holdMs = holdMs, budgetSeconds = budgetSeconds,
                    onHighlightSameChange = settings::setHighlightSameNumbers,
                    onNumberCounterChange = settings::setNumberCounter,
                    onAutoClearNotesChange = settings::setAutoClearNotes,
                    onHoldChange = settings::setHoldMs,
                    onBudgetChange = settings::setSolverBudgetSeconds
                ),
                onHome = { nav.popBackStack("home", false) },
                onNewGame = { nav.navigate("generate") },
                onReview = { id -> nav.navigate("review/$id") }
            )
        }
        composable("akari-generate") {
            val vm: AkariGenerateViewModel = viewModel(factory = AkariGenerateViewModel.Factory(repo, settings))
            AkariGenerateScreen(
                vm = vm,
                onBack = { nav.popBackStack() },
                onPlay = { nav.navigate("akari") { popUpTo("home") } }
            )
        }
        composable("akari") {
            val vm: AkariViewModel = viewModel(factory = AkariViewModel.Factory(repo, settings))
            val holdMs by settings.holdMs.collectAsStateWithLifecycle()
            val budgetSeconds by settings.solverBudgetSeconds.collectAsStateWithLifecycle()
            AkariScreen(
                vm = vm,
                prefs = AkariPrefs(holdMs, budgetSeconds, settings::setHoldMs, settings::setSolverBudgetSeconds),
                onHome = { nav.popBackStack("home", false) },
                onNewGame = { nav.navigate("akari-generate") },
                onReview = { id -> nav.navigate("review/$id") }
            )
        }
        composable("stats") {
            StatsScreen(repo, onBack = { nav.popBackStack() }, onOpenGame = { typeId -> nav.navigate("games/$typeId") })
        }
        composable("history") {
            HistoryScreen(repo, onBack = { nav.popBackStack() }, onOpen = { id -> nav.navigate("review/$id") })
        }
        composable("games/{typeId}", arguments = listOf(navArgument("typeId") { type = NavType.StringType })) { entry ->
            GameHistoryScreen(
                typeId = entry.arguments?.getString("typeId").orEmpty(),
                repo = repo,
                onBack = { nav.popBackStack() },
                onOpen = { id -> nav.navigate("review/$id") }
            )
        }
        composable("review/{recordId}", arguments = listOf(navArgument("recordId") { type = NavType.LongType })) { entry ->
            val id = entry.arguments?.getLong("recordId") ?: -1L
            val vm: ReviewViewModel = viewModel(factory = ReviewViewModel.Factory(repo, id))
            ReviewScreen(vm = vm, onBack = { nav.popBackStack() })
        }
    }
}
