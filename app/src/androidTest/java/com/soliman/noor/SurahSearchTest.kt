package com.soliman.noor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SurahSearchTest {
    @Test fun searchesActualArabicTitlesAndPreservesExistingQueries() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val all = QuranRepo.all(ctx)
        assertFalse(all[5].name.contains("الأنعام")) // The old substring filter missed the marked title.
        for (query in listOf("الأنعام", "الانعام", "سورة الانعام", "سُورَة ٱلْأَنْعَام", "أنعام", "نعام", "Al-An'aam", "6", "٦", "۶")) {
            assertEquals(query, 6, SurahSearch.filter(all, query).first().number)
            println("Surah search variant passed: $query -> ${all[5].number}")
        }
        assertEquals(3, SurahSearch.filter(all, "ال عمران").first().number)
        assertEquals(2, SurahSearch.filter(all, "البقره").first().number)
        assertEquals(5, SurahSearch.filter(all, "المائده").first().number)
        assertEquals(1, SurahSearch.filter(all, "Al-Faatiha").first().number)
        assertTrue(SurahSearch.filter(all, "سورة").size == 114)
        assertTrue(SurahSearch.filter(all, "اسم مش موجود").isEmpty())
        assertEquals(6, all[5].number)
        assertTrue(all[5].name.contains('ُ'))
    }
}
