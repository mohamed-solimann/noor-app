package com.soliman.noor

import android.content.Context
import java.util.Calendar
import java.util.Locale

/**
 * How many times he has said each dhikr today.
 *
 * The counts belong to the day: a new day starts every dhikr back at zero, and yesterday's
 * keys are dropped the first time the screen is opened that day, so the file never grows.
 */
object AdhkarStore {
    private const val P = "noor_adhkar"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    private fun today(): String {
        val c = Calendar.getInstance()
        return String.format(
            Locale.US, "%04d-%02d-%02d",
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)
        )
    }

    // Keyed by the section's title, not by where it sits in the list: «أذكاري» comes first on the
    // screen, and a section's counts must not move because another section was added above it.
    private fun key(day: String, group: String, di: Int) = "a_${day}_${group}_$di"

    fun count(ctx: Context, group: String, di: Int): Int = sp(ctx).getInt(key(today(), group, di), 0)

    /** One tap: never goes past the dhikr's own count, so the tick stays honest. */
    fun bump(ctx: Context, group: String, di: Int, target: Int): Int {
        val now = count(ctx, group, di)
        if (now >= target) return now
        val next = now + 1
        sp(ctx).edit().putInt(key(today(), group, di), next).apply()
        return next
    }

    /** One tap with no ceiling: «أذكاري» is counted as far as he wants to go. */
    fun bumpOpen(ctx: Context, group: String, di: Int): Int {
        val next = count(ctx, group, di) + 1
        sp(ctx).edit().putInt(key(today(), group, di), next).apply()
        return next
    }

    fun reset(ctx: Context, group: String, di: Int) {
        sp(ctx).edit().remove(key(today(), group, di)).apply()
    }

    fun resetGroup(ctx: Context, group: String, size: Int) {
        val ed = sp(ctx).edit()
        for (di in 0 until size) ed.remove(key(today(), group, di))
        ed.apply()
    }

    /** How many dhikr of this group reached their own count today. */
    fun groupDone(ctx: Context, group: String, items: List<Dhikr>): Int =
        items.indices.count { count(ctx, group, it) >= dhikrTarget(items[it].count) }

    fun prune(ctx: Context) {
        val day = today()
        val prefs = sp(ctx)
        val stale = prefs.all.keys.filter { it.startsWith("a_") && !it.startsWith("a_${day}_") }
        if (stale.isEmpty()) return
        val ed = prefs.edit()
        stale.forEach { ed.remove(it) }
        ed.apply()
    }
}
