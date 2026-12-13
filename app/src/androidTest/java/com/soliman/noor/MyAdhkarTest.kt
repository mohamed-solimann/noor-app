package com.soliman.noor

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * «أذكاري» reads its entries from an asset, and he will fill that asset from his own images. This
 * checks the shape rather than the content: the file is there, it parses, every entry it holds has
 * text (a note is optional), and the section it builds is the one the screen opens. An entry added
 * later with a broken shape fails here instead of showing up as an empty card.
 */
@RunWith(AndroidJUnit4::class)
class MyAdhkarTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.filesDir, "myadhkar").apply { mkdirs() }

    @Test
    fun readsTheEntries() {
        val log = StringBuilder()

        val raw = ctx.assets.open("my_adhkar.json").bufferedReader().use { it.readText() }
        val root = JSONObject(raw)
        val entries = root.optJSONArray("entries")
        assertTrue("my_adhkar.json must carry an entries array", entries != null)
        log.append("entries in the asset: ").append(entries!!.length()).append('\n')

        for (i in 0 until entries.length()) {
            val o = entries.optJSONObject(i)
            assertTrue("entry $i must be an object", o != null)
            assertTrue("entry $i must have text", !o!!.optString("text").trim().isEmpty())
            log.append("  ").append(i)
                .append(" text=").append(o.optString("text").take(40))
                .append(" count=").append(o.optString("count"))
                .append(" note=").append(o.optString("note").take(40))
                .append('\n')
        }

        val group = MyAdhkar.group(ctx)
        assertTrue("the section is named «أذكاري»", group.title == MyAdhkar.TITLE)
        assertTrue("the section holds what the file holds", group.items.size == entries.length())
        assertTrue("no entry is blank", group.items.all { it.text.isNotBlank() })
        log.append("section: ").append(group.title).append(" with ").append(group.items.size).append(" entries\n")

        // The counting the rest of the sections use has to work for these too.
        group.items.forEachIndexed { di, d ->
            val target = dhikrTarget(d.count)
            assertTrue("entry $di must count at least once", target >= 1)
            log.append("  target ").append(di).append(" = ").append(target).append('\n')
        }

        File(out, "check.txt").writeText(log.toString())
    }
}
