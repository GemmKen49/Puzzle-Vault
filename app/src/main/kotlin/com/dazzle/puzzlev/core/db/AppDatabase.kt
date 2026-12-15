package com.dazzle.puzzlev.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [PuzzleRecord::class, SavedConfig::class, GameMove::class, SavedHint::class, HintUse::class],
    version = 4,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun puzzleDao(): PuzzleDao
    abstract fun savedConfigDao(): SavedConfigDao
    abstract fun gameLogDao(): GameLogDao

    companion object {
        /** Milestone 3: adds saved generator configurations. Existing history is untouched. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_config` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`typeId` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`configJson` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_saved_config_typeId_name` " +
                        "ON `saved_config` (`typeId`, `name`)"
                )
            }
        }

        /** Adds the move log (match review) and saved hints. Existing records are untouched. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_move` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`recordId` INTEGER NOT NULL, " +
                        "`seq` INTEGER NOT NULL, " +
                        "`cell` INTEGER NOT NULL, " +
                        "`digit` INTEGER NOT NULL, " +
                        "`source` TEXT NOT NULL, " +
                        "`elapsedMs` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_game_move_recordId_seq` " +
                        "ON `game_move` (`recordId`, `seq`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `saved_hint` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`recordId` INTEGER NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`cells` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_saved_hint_recordId` ON `saved_hint` (`recordId`)")
            }
        }

        /** Adds the per-kind hint log. Existing records are untouched. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `hint_use` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`recordId` INTEGER NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`elapsedMs` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_hint_use_recordId` ON `hint_use` (`recordId`)")
            }
        }

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "puzzlevault.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4) // never fall back to destructive migration: history must survive
                .build()
    }
}
