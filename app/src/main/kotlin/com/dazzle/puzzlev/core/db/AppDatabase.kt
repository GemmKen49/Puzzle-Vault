package com.dazzle.puzzlev.core.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [PuzzleRecord::class, SavedConfig::class], version = 2, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun puzzleDao(): PuzzleDao
    abstract fun savedConfigDao(): SavedConfigDao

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

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "puzzlevault.db")
                .addMigrations(MIGRATION_1_2) // never fall back to destructive migration: history must survive
                .build()
    }
}
