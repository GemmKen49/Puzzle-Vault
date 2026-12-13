package com.dazzle.puzzlev.core.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.dazzle.puzzlev.core.stats.StatsRow
import kotlinx.coroutines.flow.Flow

internal const val STATS_SELECT = """SELECT
    COUNT(*) AS started,
    COALESCE(SUM(CASE WHEN status = 'SOLVED' THEN 1 ELSE 0 END), 0) AS solved,
    COALESCE(SUM(CASE WHEN status = 'ABANDONED' THEN 1 ELSE 0 END), 0) AS abandoned,
    COALESCE(SUM(CASE WHEN status = 'IN_PROGRESS' THEN 1 ELSE 0 END), 0) AS inProgress,
    COALESCE(SUM(playtimeMs), 0) AS totalPlaytimeMs,
    COALESCE(SUM(moves), 0) AS totalMoves,
    COALESCE(SUM(hintsUsed), 0) AS hintsUsed,
    AVG(CASE WHEN status = 'SOLVED' THEN playtimeMs END) AS averageSolveMs,
    MIN(CASE WHEN status = 'SOLVED' THEN playtimeMs END) AS fastestSolveMs,
    MAX(CASE WHEN status = 'SOLVED' THEN playtimeMs END) AS slowestSolveMs,
    AVG(CASE WHEN status = 'SOLVED' THEN moves END) AS averageSolveMoves
FROM puzzle_record"""

@Dao
interface PuzzleDao {
    @Insert
    suspend fun insert(record: PuzzleRecord): Long

    @Update
    suspend fun update(record: PuzzleRecord)

    @Query("SELECT * FROM puzzle_record WHERE id = :id")
    suspend fun byId(id: Long): PuzzleRecord?

    @Query("SELECT * FROM puzzle_record WHERE typeId = :typeId AND status = 'IN_PROGRESS' ORDER BY lastPlayedAt DESC LIMIT 1")
    suspend fun latestInProgress(typeId: String): PuzzleRecord?

    @Query("UPDATE puzzle_record SET status = 'ABANDONED', lastPlayedAt = :now WHERE typeId = :typeId AND status = 'IN_PROGRESS'")
    suspend fun abandonAllInProgress(typeId: String, now: Long)

    @Query("SELECT * FROM puzzle_record ORDER BY lastPlayedAt DESC")
    fun observeAll(): Flow<List<PuzzleRecord>>

    @Query("SELECT * FROM puzzle_record WHERE typeId = :typeId ORDER BY lastPlayedAt DESC")
    fun observeByType(typeId: String): Flow<List<PuzzleRecord>>

    @Query(STATS_SELECT)
    fun observeStats(): Flow<StatsRow>

    @Query(STATS_SELECT + " WHERE typeId = :typeId")
    fun observeStatsForType(typeId: String): Flow<StatsRow>
}
