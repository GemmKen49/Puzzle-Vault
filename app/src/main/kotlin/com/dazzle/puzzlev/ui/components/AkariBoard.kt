package com.dazzle.puzzlev.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dazzle.puzzlev.puzzles.akari.AkariPuzzle
import com.dazzle.puzzlev.puzzles.akari.AkariRules

/**
 * Fixed palette (not themed) so walls always stand out from empty cells, in light and dark mode:
 * walls are near-black, numbered walls a lighter slate with a bright frame, empty cells light grey, lit cells yellow.
 */
private val WALL = Color(0xFF0B0B0C)
private val NUMBERED_WALL = Color(0xFF455A64)
private val NUMBER_FRAME = Color(0xFFECEFF1)
private val EMPTY_CELL = Color(0xFFECEFF1)
private val LIT_CELL = Color(0xFFFFEE58)
private val GRID_LINE = Color(0xFF90A4AE)
private val BOARD_FRAME = Color(0xFF263238)
private val FOCUS_CELL = Color(0xFF90CAF9)
private val HINT_CELL = Color(0xFF80DEEA)
private val DOT = Color(0xFF546E7A)
private val BULB = Color(0xFFFF9800)
private val BULB_BAD = Color(0xFFE53935)
private val CLUE_BAD = Color(0xFFFF5252)

/**
 * The Akari grid (used for playing and for match review). Tap/hold callbacks null = read-only.
 * [focus] highlights one cell (the last move in review); [bad] are cells that break a rule.
 */
@Composable
fun AkariBoard(
    puzzle: AkariPuzzle,
    bulbs: List<Boolean>,
    dots: List<Boolean>,
    bad: Set<Int>,
    hintCells: Set<Int>,
    focus: Int?,
    holdMs: Int,
    onTap: ((Int) -> Unit)?,
    onHold: ((Int) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val n = puzzle.size
    val lit = remember(puzzle, bulbs) { AkariRules.lit(puzzle, BooleanArray(puzzle.cells) { bulbs.getOrElse(it) { false } }) }
    val clueSize = when (n) { 5 -> 26.sp; 7 -> 22.sp; 10 -> 17.sp; else -> 13.sp }

    Column(modifier.fillMaxWidth().aspectRatio(1f).border(2.dp, BOARD_FRAME)) {
        for (r in 0 until n) {
            Row(Modifier.weight(1f).fillMaxWidth()) {
                for (c in 0 until n) {
                    val i = r * n + c
                    val black = puzzle.black[i]
                    val numbered = black && puzzle.clue[i] >= 0
                    val bg = when {
                        numbered -> NUMBERED_WALL
                        black -> WALL
                        i == focus -> FOCUS_CELL
                        i in hintCells -> HINT_CELL
                        lit[i] -> LIT_CELL
                        else -> EMPTY_CELL
                    }
                    var cellModifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(bg)
                        .drawBehind {
                            drawLine(GRID_LINE, Offset(size.width, 0f), Offset(size.width, size.height), 0.6.dp.toPx())
                            drawLine(GRID_LINE, Offset(0f, size.height), Offset(size.width, size.height), 0.6.dp.toPx())
                        }
                    if (numbered) {
                        cellModifier = cellModifier.padding(2.dp).border(1.5.dp, NUMBER_FRAME)
                    }
                    if (!black && (onTap != null || onHold != null)) {
                        cellModifier = cellModifier.tapOrHold(true, holdMs, { onTap?.invoke(i) }, { onHold?.invoke(i) })
                    }
                    Box(cellModifier, contentAlignment = Alignment.Center) {
                        if (black && puzzle.clue[i] >= 0) {
                            Text(
                                puzzle.clue[i].toString(), fontSize = clueSize, fontWeight = FontWeight.Bold,
                                color = if (i in bad) CLUE_BAD else Color.White
                            )
                        } else if (!black && bulbs.getOrElse(i) { false }) {
                            Box(Modifier.fillMaxHeight(0.62f).aspectRatio(1f).drawBehind {
                                val color = if (i in bad) BULB_BAD else BULB
                                drawCircle(color)
                                drawCircle(Color(0x99000000), style = Stroke(width = 1.5.dp.toPx()))
                            })
                        } else if (!black && dots.getOrElse(i) { false }) {
                            Box(Modifier.fillMaxHeight(0.2f).aspectRatio(1f).drawBehind { drawCircle(DOT) })
                        }
                    }
                }
            }
        }
    }
}
