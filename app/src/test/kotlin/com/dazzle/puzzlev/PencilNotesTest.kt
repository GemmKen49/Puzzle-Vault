package com.dazzle.puzzlev

import com.dazzle.puzzlev.puzzles.sudoku.PencilNotes
import com.dazzle.puzzlev.puzzles.sudoku.SudokuLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PencilNotesTest {

    @Test
    fun toggleAddsAndRemovesAMark() {
        val n = IntArray(81)
        PencilNotes.toggle(n, 10, 4); PencilNotes.toggle(n, 10, 7)
        assertTrue(PencilNotes.has(n, 10, 4) && PencilNotes.has(n, 10, 7))
        assertEquals(listOf(4, 7), PencilNotes.digits(n[10], 9))
        PencilNotes.toggle(n, 10, 4)
        assertFalse(PencilNotes.has(n, 10, 4))
    }

    @Test
    fun encodeDecodeRoundTripsAndIgnoresGarbage() {
        val n = IntArray(81); n[0] = 0b1010; n[80] = 0b100000000
        val text = PencilNotes.encode(n)
        assertEquals("0:10,80:256", text)
        assertEquals(n.toList(), PencilNotes.decode(text, 81).toList())
        assertTrue(PencilNotes.decode("", 81).all { it == 0 })
        assertTrue(PencilNotes.decode("x:y,999:3,5", 81).all { it == 0 })
    }

    @Test
    fun placingANumberCanClearItFromPeersOnly() {
        val layout = SudokuLayout.CLASSIC
        val n = IntArray(81) { 0b111111110 }        // every digit noted everywhere
        PencilNotes.clearFromPeers(layout, n, 0, 5)
        for (p in layout.peers[0]) assertFalse(PencilNotes.has(n, p, 5))
        assertTrue("the cell itself is cleared separately", PencilNotes.has(n, 0, 5))
        assertTrue("a cell sharing nothing keeps it", PencilNotes.has(n, 4 * 9 + 4, 5))
        assertTrue("other digits untouched", PencilNotes.has(n, 1, 6))
    }
}
