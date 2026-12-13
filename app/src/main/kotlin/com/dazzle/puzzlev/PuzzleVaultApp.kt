package com.dazzle.puzzlev

import android.app.Application
import com.dazzle.puzzlev.core.PuzzleRepository
import com.dazzle.puzzlev.core.SettingsStore
import com.dazzle.puzzlev.core.db.AppDatabase

class PuzzleVaultApp : Application() {
    // Manual DI: created lazily so nothing heavy loads at process start.
    val database by lazy { AppDatabase.create(this) }
    val repository by lazy { PuzzleRepository(database.puzzleDao(), database.savedConfigDao(), database.gameLogDao()) }
    val settings by lazy { SettingsStore(this) }
}
