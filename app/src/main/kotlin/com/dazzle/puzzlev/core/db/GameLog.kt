package com.dazzle.puzzlev.core.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * One entry in a game's move log (kept for match review). [digit] 0 = erase.
 * There is deliberately no foreign key: history must outlive anything else (see ARCHITECTURE).
 */
@Entity(tableName = "game_move", indices = [Index(value = ["recordId", "seq"], unique = true)])
data class GameMove(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordId: Long,
    /** 1-based position in the game. */
    val seq: Int,
    val cell: Int,
    val digit: Int,
    /** "PLAYER" or "HINT". */
    val source: String,
    /** Play time (excluding pauses) when the move was made. */
    val elapsedMs: Long
)

/** A hint the player dismissed to "saved hints". Deleted automatically when its game ends. */
@Entity(tableName = "saved_hint", indices = [Index("recordId")])
data class SavedHint(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordId: Long,
    val text: String,
    /** Highlighted cells, comma separated (may be empty). */
    val cells: String,
    val createdAt: Long
) {
    fun cellSet(): Set<Int> = cells.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
}

/** One counted hint use, with its kind (HintKind name) so statistics can break hints down by type. */
@Entity(tableName = "hint_use", indices = [Index("recordId")])
data class HintUse(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordId: Long,
    val kind: String,
    val elapsedMs: Long,
    val createdAt: Long
)

/** Result row of the per-kind hint queries. */
data class HintKindCount(val kind: String, val uses: Int)

@Dao
interface GameLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMove(move: GameMove)

    @Query("SELECT * FROM game_move WHERE recordId = :recordId ORDER BY seq")
    suspend fun moves(recordId: Long): List<GameMove>

    @Query("SELECT COUNT(*) FROM game_move WHERE recordId = :recordId")
    suspend fun moveCount(recordId: Long): Int

    @Insert
    suspend fun insertHint(hint: SavedHint): Long

    @Query("SELECT * FROM saved_hint WHERE recordId = :recordId ORDER BY createdAt, id")
    fun observeHints(recordId: Long): Flow<List<SavedHint>>

    @Query("DELETE FROM saved_hint WHERE recordId = :recordId")
    suspend fun deleteHints(recordId: Long)

    @Query("DELETE FROM saved_hint WHERE recordId IN (SELECT id FROM puzzle_record WHERE typeId = :typeId AND status = 'IN_PROGRESS')")
    suspend fun deleteHintsOfUnfinished(typeId: String)

    @Insert
    suspend fun insertHintUse(use: HintUse)

    @Query("SELECT kind AS kind, COUNT(*) AS uses FROM hint_use WHERE recordId = :recordId GROUP BY kind")
    suspend fun hintKindsOf(recordId: Long): List<HintKindCount>

    @Query("SELECT h.kind AS kind, COUNT(*) AS uses FROM hint_use h INNER JOIN puzzle_record r ON r.id = h.recordId GROUP BY h.kind")
    fun observeHintKinds(): Flow<List<HintKindCount>>

    @Query("SELECT h.kind AS kind, COUNT(*) AS uses FROM hint_use h INNER JOIN puzzle_record r ON r.id = h.recordId WHERE r.typeId = :typeId GROUP BY h.kind")
    fun observeHintKindsForType(typeId: String): Flow<List<HintKindCount>>
}
