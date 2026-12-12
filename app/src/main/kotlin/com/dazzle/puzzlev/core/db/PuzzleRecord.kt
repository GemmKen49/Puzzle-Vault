package com.dazzle.puzzlev.core.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object PuzzleStatus {
    const val IN_PROGRESS = "IN_PROGRESS"
    const val SOLVED = "SOLVED"
    const val ABANDONED = "ABANDONED"
}

/** One row per generated/started puzzle. History is never deleted when a type is removed. */
@Entity(
    tableName = "puzzle_record",
    indices = [Index("typeId"), Index("status")]
)
data class PuzzleRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val typeId: String,
    val seed: Long? = null,
    val generatorVersion: Int,
    val configJson: String,
    val startStateJson: String,
    val currentStateJson: String,
    val status: String = PuzzleStatus.IN_PROGRESS,
    val moves: Int = 0,
    val playtimeMs: Long = 0,
    val hintsUsed: Int = 0,
    val createdAt: Long,
    val lastPlayedAt: Long,
    val completedAt: Long? = null,
    // Reserved for Milestone 7 (columns exist now to avoid an early migration).
    val rating: Int? = null,
    val notes: String? = null
)
