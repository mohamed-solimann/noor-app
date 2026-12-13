package com.soliman.noor

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** [note] is the شرح or the فضل of the dhikr, shown under it; the bundled sections have none. */
data class Dhikr(val text: String, val count: String = "", val note: String = "")
data class DhikrGroup(val title: String, val items: List<Dhikr>)

object AdhkarData {
    val groups = listOf(
        DhikrGroup(
            "أذكار الصباح", listOf(
                Dhikr("أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ", "مرة"),
                Dhikr("اللَّهُمَّ بِكَ أَصْبَحْنَا، وَبِكَ أَمْسَيْنَا، وَبِكَ نَحْيَا، وَبِكَ نَمُوتُ، وَإِلَيْكَ الْمَصِيرُ", "مرة"),
                Dhikr("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", "١٠٠ مرة"),
                Dhikr("أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ", "٣ مرات"),
                Dhikr("حَسْبِيَ اللَّهُ لَا إِلَهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ وَهُوَ رَبُّ الْعَرْشِ الْعَظِيمِ", "٧ مرات")
            )
        ),
        DhikrGroup(
            "أذكار المساء", listOf(
                Dhikr("أَمْسَيْنَا وَأَمْسَى الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ", "مرة"),
                Dhikr("اللَّهُمَّ بِكَ أَمْسَيْنَا، وَبِكَ أَصْبَحْنَا، وَبِكَ نَحْيَا، وَبِكَ نَمُوتُ، وَإِلَيْكَ الْمَصِيرُ", "مرة"),
                Dhikr("بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ مَعَ اسْمِهِ شَيْءٌ فِي الْأَرْضِ وَلَا فِي السَّمَاءِ وَهُوَ السَّمِيعُ الْعَلِيمُ", "٣ مرات"),
                Dhikr("رَضِيتُ بِاللَّهِ رَبًّا، وَبِالْإِسْلَامِ دِينًا، وَبِمُحَمَّدٍ صَلَّى اللَّهُ عَلَيْهِ وَسَلَّمَ نَبِيًّا", "٣ مرات"),
                Dhikr("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", "١٠٠ مرة")
            )
        ),
        DhikrGroup(
            "أذكار النوم", listOf(
                Dhikr("بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا", "مرة"),
                Dhikr("اللَّهُمَّ قِنِي عَذَابَكَ يَوْمَ تَجْمَعُ عِبَادَكَ", "٣ مرات"),
                Dhikr("آيَةُ الْكُرْسِيِّ", "مرة"),
                Dhikr("سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ", "٣٣، ٣٣، ٣٣، ٣٤")
            )
        ),
        DhikrGroup(
            "أذكار بعد الصلاة", listOf(
                Dhikr("أَسْتَغْفِرُ اللَّهَ", "٣ مرات"),
                Dhikr("اللَّهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ، تَبَارَكْتَ يَا ذَا الْجَلَالِ وَالْإِكْرَامِ", "مرة"),
                Dhikr("سُبْحَانَ اللَّهِ", "٣٣ مرة"),
                Dhikr("الْحَمْدُ لِلَّهِ", "٣٣ مرة"),
                Dhikr("اللَّهُ أَكْبَرُ", "٣٣ مرة")
            )
        ),
        DhikrGroup(
            "أذكار الخروج من المنزل", listOf(
                Dhikr("بِسْمِ اللَّهِ، تَوَكَّلْتُ عَلَى اللَّهِ، وَلَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ", "مرة"),
                Dhikr("اللَّهُمَّ إِنِّي أَعُوذُ بِكَ أَنْ أَضِلَّ، أَوْ أُضَلَّ، أَوْ أَزِلَّ، أَوْ أُزَلَّ، أَوْ أَظْلِمَ، أَوْ أُظْلَمَ، أَوْ أَجْهَلَ، أَوْ يُجْهَلَ عَلَيَّ", "مرة")
            )
        ),
        DhikrGroup(
            "أدعية مأثورة", listOf(
                Dhikr("رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ"),
                Dhikr("اللَّهُمَّ إِنِّي أَسْأَلُكَ الْهُدَى وَالتُّقَى وَالْعَفَافَ وَالْغِنَى"),
                Dhikr("لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ")
            )
        )
    )
}

/** How many times a dhikr is said, read off his own count line: the figures in it added up
 *  ("٣ مرات" is ٣, "٣٣، ٣٣، ٣٣، ٣٤" is ١٣٣), and once when the line carries no figure at all. */
fun dhikrTarget(count: String): Int {
    val digits = "٠١٢٣٤٥٦٧٨٩"
    var sum = 0
    var cur = -1
    for (ch in count) {
        val d = digits.indexOf(ch)
        when {
            d >= 0 -> cur = if (cur < 0) d else cur * 10 + d
            ch in '0'..'9' -> cur = if (cur < 0) (ch - '0') else cur * 10 + (ch - '0')
            else -> if (cur >= 0) { sum += cur; cur = -1 }
        }
    }
    if (cur >= 0) sum += cur
    return if (sum <= 0) 1 else sum
}

/**
 * «أذكاري»: the adhkar he sends himself, each with its شرح or فضل written under it.
 *
 * The entries live in assets/my_adhkar.json and not in code, so adding one is a line of data:
 * its text, the count if he says it a set number of times, and the note that shows beneath it.
 * An entry without text is skipped rather than drawn empty, and a missing or broken file leaves the
 * section empty instead of taking the screen down with it.
 */
object MyAdhkar {
    const val TITLE = "أذكاري"
    private const val FILE = "my_adhkar.json"

    fun items(ctx: Context): List<Dhikr> {
        val raw = try {
            ctx.assets.open(FILE).bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            return emptyList()
        }
        return try {
            val entries = JSONObject(raw).optJSONArray("entries") ?: JSONArray()
            (0 until entries.length()).mapNotNull { i ->
                val o = entries.optJSONObject(i) ?: return@mapNotNull null
                val text = o.optString("text").trim()
                if (text.isEmpty()) return@mapNotNull null
                Dhikr(text, o.optString("count").trim(), o.optString("note").trim())
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun group(ctx: Context): DhikrGroup = DhikrGroup(TITLE, items(ctx))
}
