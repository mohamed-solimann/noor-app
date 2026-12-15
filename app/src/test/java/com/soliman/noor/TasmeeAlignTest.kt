package com.soliman.noor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tasmee alignment, checked on its own: the ayah as printed against what a recognizer tends to
 * return for it. These are the cases that decide whether the screen shows the truth — a good
 * recitation, one wrong word, a skipped word, a repeated word, and an ayah recited out of place.
 */
class TasmeeAlignTest {

    private val aligner = LevenshteinAligner

    private fun states(expected: String, heard: String) =
        aligner.states(TasmeeText.displayWords(expected), TasmeeText.words(heard))

    @Test
    fun aCorrectRecitationShowsEveryWord() {
        val expected = "إِيَّاكَ نَعْبُدُ وَإِيَّاكَ نَسْتَعِينُ"
        val heard = "إياك نعبد وإياك نستعين"
        assertEquals(List(4) { WordState.CORRECT }, states(expected, heard))
    }

    @Test
    fun theRecognizerDroppingDiacriticsChangesNothing() {
        val expected = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ"
        val heard = "بسم الله الرحمن الرحيم"
        assertEquals(List(4) { WordState.CORRECT }, states(expected, heard))
    }

    @Test
    fun aMaddWrittenWithItsAlefIsTheSameWord() {
        val expected = "الرَّحْمَٰنِ"
        val heard = "الرحمان"
        assertEquals(listOf(WordState.CORRECT), states(expected, heard))
    }

    @Test
    fun aHamzaSeatThatMovedIsTheSameWord() {
        val expected = "أَنْعَمْتَ عَلَيْهِمْ"
        val heard = "انعمت عليهم"
        assertEquals(List(2) { WordState.CORRECT }, states(expected, heard))
    }

    @Test
    fun oneWrongWordTurnsRedAndTheRestStaysRight() {
        val expected = "اهْدِنَا الصِّرَاطَ الْمُسْتَقِيمَ"
        val heard = "اهدنا الكتاب المستقيم"
        val got = states(expected, heard)
        assertEquals(WordState.CORRECT, got[0])
        assertEquals(WordState.WRONG, got[1])
        assertEquals(WordState.CORRECT, got[2])
    }

    @Test
    fun aSkippedWordIsAMistakeAndTheWordsAfterItAreStillRight() {
        val expected = "رَبِّ الْعَالَمِينَ الرَّحْمَٰنِ الرَّحِيمِ"
        val heard = "رب الرحمن الرحيم"
        val got = states(expected, heard)
        assertEquals(WordState.CORRECT, got[0])
        assertEquals(WordState.WRONG, got[1])
        assertEquals(WordState.CORRECT, got[2])
        assertEquals(WordState.CORRECT, got[3])
    }

    @Test
    fun repeatingAWordIsNotAMistake() {
        val expected = "الْحَمْدُ لِلَّهِ"
        val heard = "الحمد الحمد لله"
        assertEquals(List(2) { WordState.CORRECT }, states(expected, heard))
    }

    @Test
    fun nothingHeardLeavesEveryWordHidden() {
        val expected = "قُلْ هُوَ اللَّهُ أَحَدٌ"
        assertEquals(List(4) { WordState.HIDDEN }, states(expected, ""))
    }

    @Test
    fun halfTheAyahConfirmedLeavesTheRestHidden() {
        val expected = "قُلْ هُوَ اللَّهُ أَحَدٌ"
        val got = states(expected, "قل هو")
        assertEquals(listOf(WordState.CORRECT, WordState.CORRECT, WordState.HIDDEN, WordState.HIDDEN), got)
    }

    @Test
    fun anotherAyahEntirelyIsAMistake() {
        val expected = "قُلْ أَعُوذُ بِرَبِّ الْفَلَقِ"
        val heard = "الله الصمد لم يلد ولم يولد"
        val got = states(expected, heard)
        assertTrue("nothing in that belongs to this ayah", got.none { it == WordState.CORRECT })
    }

    @Test
    fun aDifferentWordOfTheSameShapeIsStillAMistake() {
        assertFalse(TasmeeText.similar(TasmeeText.normalize("الصراط"), TasmeeText.normalize("الكتاب")))
        assertFalse(TasmeeText.similar(TasmeeText.normalize("نستعين"), TasmeeText.normalize("نستغفر")))
        assertTrue(TasmeeText.similar(TasmeeText.normalize("الرحمن"), TasmeeText.normalize("الرحمان")))
    }

    @Test
    fun thePrintedAyahKeepsItsOwnSpelling() {
        val printed = "بِسْمِ اللَّهِ"
        assertEquals(listOf("بِسْمِ", "اللَّهِ"), TasmeeText.displayWords(printed))
        assertEquals(listOf("بسم", "الله"), TasmeeText.words(printed))
    }
}
