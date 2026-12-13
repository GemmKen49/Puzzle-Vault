package com.dazzle.puzzlev

import com.dazzle.puzzlev.engine.SearchLimits
import com.dazzle.puzzlev.puzzles.sudoku.GenerationOutcome
import com.dazzle.puzzlev.puzzles.sudoku.GeneratorForm
import com.dazzle.puzzlev.puzzles.sudoku.PolicyKind
import com.dazzle.puzzlev.puzzles.sudoku.SudokuGenerator
import com.dazzle.puzzlev.puzzles.sudoku.SudokuPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeneratorFormTest {

    @Test
    fun defaultFormIsAValidClassicEasyConfig() {
        val f = GeneratorForm()
        assertNull(f.validate())
        val c = f.toConfig(5)
        assertEquals(9, c.spec.size)
        assertEquals(PolicyKind.ONE, c.policy.kind)
        assertNull(c.targetClues)
    }

    @Test
    fun everyPresetIsValidAndGeneratesAPuzzle() {
        assertTrue(SudokuPresets.all.size >= 10)
        assertEquals(SudokuPresets.all.size, SudokuPresets.all.map { it.name }.toSet().size)
        for (p in SudokuPresets.all) {
            assertNull("${p.name}: ${p.form.validate()}", p.form.validate())
            val out = SudokuGenerator.generate(p.form.toConfig(21), SearchLimits.withTimeoutMs(60_000))
            assertTrue("${p.name} -> $out", out is GenerationOutcome.Success)
        }
    }

    @Test
    fun symbolSetsAreValidatedAgainstTheGridSize() {
        assertEquals("1234", GeneratorForm(size = 4).symbols())
        assertEquals("ABCDEF", GeneratorForm(size = 6, symbolMode = GeneratorForm.LETTERS).symbols())
        val ok = GeneratorForm(size = 4, symbolMode = GeneratorForm.CUSTOM, customSymbols = "★♦♣♠")
        assertNull(ok.validate())
        assertEquals("★♦♣♠", ok.symbols())
        assertNotNull(ok.copy(customSymbols = "abc").validate())       // too few
        assertNotNull(ok.copy(customSymbols = "aabc").validate())      // duplicate
        assertNotNull(ok.copy(customSymbols = "ab c").validate())      // whitespace inside
        assertNotNull(ok.copy(customSymbols = "abcde").validate())     // too many
    }

    @Test
    fun invalidCombinationsAreReportedNotThrown() {
        assertNotNull(GeneratorForm(size = 6, variants = listOf("WINDOKU")).validate())
        assertNotNull(GeneratorForm(variants = listOf("X", "WINDOKU", "ANTI_KNIGHT")).validate())
        assertNotNull(GeneratorForm(size = 4, variants = listOf("X", "ANTI_KNIGHT")).validate())
        assertNotNull(GeneratorForm(policy = "EXACT", policyN = 1).validate())
        assertNotNull(GeneratorForm(policy = "RANGE", policyMin = 5, policyMax = 5).validate())
    }

    @Test
    fun normalizationFixesDependentValues() {
        val n = GeneratorForm(size = 6, variants = listOf("WINDOKU", "X", "X"), clues = 50,
            policy = "RANGE", policyMin = 9, policyMax = 2).normalized()
        assertEquals(listOf("X"), n.variants)
        assertEquals(24, n.clues)                 // clamped to the 6x6 range
        assertTrue(n.policyMin < n.policyMax)
        assertNull(n.validate())
        assertEquals(9, GeneratorForm(size = 7).normalized().size)
    }

    @Test
    fun manualClueCountIsClampedIntoTheSizeRange() {
        val c = GeneratorForm(size = 4, autoClues = false, clues = 50).toConfig(1)
        assertEquals(12, c.targetClues)
    }
}
