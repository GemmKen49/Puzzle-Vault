package com.dazzle.puzzlev.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A named, reusable generator configuration. [configJson] is type-specific (Sudoku: GeneratorForm JSON). */
@Entity(
    tableName = "saved_config",
    indices = [Index(value = ["typeId", "name"], unique = true)]
)
data class SavedConfig(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val typeId: String,
    val name: String,
    val configJson: String,
    val createdAt: Long,
    val updatedAt: Long
)
