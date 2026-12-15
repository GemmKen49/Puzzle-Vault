package com.dazzle.puzzlev.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout

/**
 * The Sudoku grid, used both for playing and for match review.
 * [onSelect] null = read-only. [selected] is the highlighted cell (the last move, in review).
 */
@Composable
fun SudokuBoard(
    layout: SudokuLayout,
    symbols: String,
    cells: List<Int>,
    givens: List<Boolean>,
    selected: Int?,
    conflicts: Set<Int>,
    hintCells: Set<Int>,
    highlightSame: Boolean,
    onSelect: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
    /** Pencil marks: per-cell digit bitmask (bit d = digit d); empty = none. */
    notes: List<Int> = emptyList()
) {
    val n = layout.size
    val lineColor = MaterialTheme.colorScheme.outline
    val selectedBg = MaterialTheme.colorScheme.primaryContainer
    val peerBg = MaterialTheme.colorScheme.surfaceVariant
    val errorBg = MaterialTheme.colorScheme.errorContainer
    val sameBg = MaterialTheme.colorScheme.tertiaryContainer
    val baseBg = MaterialTheme.colorScheme.surface
    val variantBg = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f).compositeOver(baseBg)
    val hintBg = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.55f).compositeOver(baseBg)
    val selectedValue = selected?.let { cells.getOrNull(it) } ?: 0
    val fontSize = when (n) { 4 -> 32.sp; 6 -> 26.sp; else -> 20.sp }

    // Cells that share a row, column, box or variant rule with the selected cell.
    val peerFlags = remember(selected, layout) {
        BooleanArray(layout.cells).also { flags ->
            if (onSelect != null) selected?.let { sel -> for (p in layout.peers[sel]) flags[p] = true }
        }
    }

    Column(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .border(2.dp, lineColor)
    ) {
        for (r in 0 until n) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0 until n) {
                    val i = r * n + c
                    val bg: Color = when {
                        i in conflicts -> errorBg
                        selected == i -> selectedBg
                        i in hintCells -> hintBg
                        highlightSame && selectedValue != 0 && cells[i] == selectedValue -> sameBg
                        peerFlags[i] -> peerBg
                        layout.shaded[i] -> variantBg
                        else -> baseBg
                    }
                    val thickRight = c % layout.boxCols == layout.boxCols - 1 && c < n - 1
                    val thickBottom = r % layout.boxRows == layout.boxRows - 1 && r < n - 1
                    var cellModifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(bg)
                        .drawBehind {
                            val thin = 0.5.dp.toPx()
                            val thick = 2.dp.toPx()
                            val rw = if (thickRight) thick else thin
                            val bw = if (thickBottom) thick else thin
                            drawLine(lineColor, Offset(size.width, 0f), Offset(size.width, size.height), rw)
                            drawLine(lineColor, Offset(0f, size.height), Offset(size.width, size.height), bw)
                        }
                    if (onSelect != null) cellModifier = cellModifier.clickable { onSelect(i) }
                    Box(modifier = cellModifier, contentAlignment = Alignment.Center) {
                        val v = cells[i]
                        val mask = notes.getOrElse(i) { 0 }
                        if (v == 0 && mask != 0) {
                            NoteGrid(mask, n, layout.boxCols, symbols, MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (v != 0) {
                            Text(
                                text = symbols.getOrNull(v - 1)?.toString() ?: v.toString(),
                                fontSize = fontSize,
                                fontWeight = if (givens[i]) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    i in conflicts -> MaterialTheme.colorScheme.error
                                    givens[i] -> MaterialTheme.colorScheme.onSurface
                                    else -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Small digits laid out like the keypad (same number of columns as the box is wide). */
@Composable
private fun NoteGrid(mask: Int, n: Int, columns: Int, symbols: String, color: Color) {
    val rows = (1..n).chunked(columns)
    val size = when (n) { 4 -> 13.sp; 6 -> 11.sp; else -> 9.sp }
    Column(Modifier.fillMaxSize().padding(1.dp)) {
        for (row in rows) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (d in row) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (mask and (1 shl d) != 0) {
                            Text(symbols.getOrNull(d - 1)?.toString() ?: d.toString(), fontSize = size, color = color)
                        }
                    }
                }
            }
        }
    }
}
