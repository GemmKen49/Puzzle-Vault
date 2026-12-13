package com.dazzle.puzzlev

import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import com.dazzle.puzzlev.puzzles.sudoku.SudokuRules
import com.dazzle.puzzlev.puzzles.sudoku.SudokuSpec
import com.dazzle.puzzlev.puzzles.sudoku.SudokuVariant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SudokuLayoutTest {

    private fun layout(size: Int, vararg v: SudokuVariant) = SudokuLayout.of(SudokuSpec(size, v.toSet()))

    @Test
    fun classicLayoutHas27UnitsAnd20PeersPerCell() {
        val l = layout(9)
        assertEquals(27, l.units.size)
        assertTrue(l.units.all { it.size == 9 })
        assertTrue(l.peers.all { it.size == 20 })
    }

    @Test
    fun sixBySixUsesTwoByThreeBoxes() {
        val l = layout(6)
        assertEquals(18, l.units.size)
        // cells (0,0) and (1,2) share a 2x3 box; (0,0) and (2,0) do not
        assertEquals(l.boxOf[0], l.boxOf[1 * 6 + 2])
        assertTrue(l.boxOf[0] != l.boxOf[2 * 6])
        val boxes = l.units.slice(12 until 18)
        assertTrue(boxes.all { it.size == 6 })
        assertEquals((0 until 36).toList(), boxes.flatMap { it.toList() }.sorted()) // boxes tile the grid
        assertTrue(l.peers.all { it.size == 5 + 5 + 2 }) // 5 row + 5 col + 2 box-only mates
    }

    @Test
    fun xSudokuAddsTwoDiagonalUnits() {
        val l = layout(9, SudokuVariant.X)
        assertEquals(29, l.units.size)
        assertTrue(l.peers[0].contains(80)) // opposite corners share the main diagonal
        assertTrue(l.shaded[0] && l.shaded[40] && l.shaded[8])
        assertFalse(l.shaded[1])
    }

    @Test
    fun windokuAddsFourExtraBoxes() {
        val l = layout(9, SudokuVariant.WINDOKU)
        assertEquals(31, l.units.size)
        assertTrue(l.peers[1 * 9 + 1].contains(3 * 9 + 3)) // both inside the top-left window
        assertTrue(l.shaded[1 * 9 + 1] && !l.shaded[0])
    }

    @Test
    fun antiKnightAddsKnightMovePeers() {
        val l = layout(9, SudokuVariant.ANTI_KNIGHT)
        assertEquals(27, l.units.size) // no extra unit, only pairwise constraints
        val centre = 4 * 9 + 4
        val knight = 2 * 9 + 3 // two rows up, one column left: a knight's move, no shared row/column/box
        assertTrue(l.peers[centre].contains(knight))
        assertFalse(layout(9).peers[centre].contains(knight))
        assertTrue(l.peers[centre].size == 28)
    }

    @Test
    fun conflictRulesFollowTheVariant() {
        val g = IntArray(81)
        g[0] = 5; g[10 * 4] = 5 // (0,0) and (4,4): same main diagonal only
        assertTrue(SudokuRules.conflicts(layout(9), g).isEmpty())
        assertEquals(setOf(0, 40), SudokuRules.conflicts(layout(9, SudokuVariant.X), g))

        val k = IntArray(81)
        k[4 * 9 + 4] = 7; k[2 * 9 + 3] = 7 // a knight's move apart, nothing else in common
        assertTrue(SudokuRules.conflicts(layout(9), k).isEmpty())
        assertEquals(setOf(40, 21), SudokuRules.conflicts(layout(9, SudokuVariant.ANTI_KNIGHT), k))
    }

    @Test
    fun unsupportedCombinationsAreRejectedWithAReason() {
        assertNull(SudokuSpec.unsupportedReason(9, setOf(SudokuVariant.X, SudokuVariant.ANTI_KNIGHT)))
        assertNotNull(SudokuSpec.unsupportedReason(6, setOf(SudokuVariant.WINDOKU)))
        assertNotNull(SudokuSpec.unsupportedReason(4, setOf(SudokuVariant.X, SudokuVariant.ANTI_KNIGHT)))
        assertNotNull(SudokuSpec.unsupportedReason(6, setOf(SudokuVariant.X, SudokuVariant.ANTI_KNIGHT)))
        assertNotNull(SudokuSpec.unsupportedReason(9, SudokuVariant.entries.toSet()))
        assertNotNull(SudokuSpec.unsupportedReason(5, emptySet()))
    }

    @Test
    fun unitsAndCellsHaveReadableNames() {
        val l = layout(9, SudokuVariant.X, SudokuVariant.WINDOKU)
        assertEquals("row 1", l.unitName(0))
        assertEquals("column 3", l.unitName(9 + 2))
        assertEquals("box 5", l.unitName(18 + 4))
        assertEquals("the main diagonal", l.unitName(27))
        assertEquals("the anti-diagonal", l.unitName(28))
        assertEquals("window 1", l.unitName(29))
        assertEquals("window 4", l.unitName(32))
        assertEquals("window 1", layout(9, SudokuVariant.WINDOKU).unitName(27))
        assertEquals("row 4, column 7", l.cellName(3 * 9 + 6))
    }
}
