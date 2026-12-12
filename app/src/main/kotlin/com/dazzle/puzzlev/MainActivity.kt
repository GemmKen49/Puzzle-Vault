package com.dazzle.puzzlev

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dazzle.puzzlev.ui.screens.HistoryScreen
import com.dazzle.puzzlev.ui.screens.HomeScreen
import com.dazzle.puzzlev.ui.screens.StatsScreen
import com.dazzle.puzzlev.ui.screens.SudokuScreen
import com.dazzle.puzzlev.ui.screens.SudokuViewModel
import com.dazzle.puzzlev.ui.theme.PuzzleVaultTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repo = (application as PuzzleVaultApp).repository
        setContent {
            PuzzleVaultTheme { AppNav(repo) }
        }
    }
}

@Composable
private fun AppNav(repo: com.dazzle.puzzlev.core.PuzzleRepository) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = "home") {
        composable("home") {
            HomeScreen(
                repo = repo,
                onSudoku = { nav.navigate("sudoku") },
                onStats = { nav.navigate("stats") },
                onHistory = { nav.navigate("history") }
            )
        }
        composable("sudoku") {
            val vm: SudokuViewModel = viewModel(factory = SudokuViewModel.Factory(repo))
            SudokuScreen(vm = vm, onBack = { nav.popBackStack() })
        }
        composable("stats") { StatsScreen(repo) { nav.popBackStack() } }
        composable("history") { HistoryScreen(repo) { nav.popBackStack() } }
    }
}
