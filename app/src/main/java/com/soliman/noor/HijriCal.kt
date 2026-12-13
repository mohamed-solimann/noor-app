package com.soliman.noor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

/** A day in the Hijri calendar. */
data class HijriDate(val year: Int, val month: Int, val day: Int)

/**
 * The Umm al-Qura calendar, the one Saudi Arabia uses and the one the app's dates are read from.
 *
 * The month lengths below are the official Umm al-Qura months from 1390 AH to 1500 AH
 * (1970-03-09 to 2077-11-16). Every date in the app goes through here, so the header, the
 * calendar and the occasions can never disagree with each other.
 */
object HijriCal {
    const val MIN_YEAR = 1390
    const val MAX_YEAR = 1500

    /** Day number of 1 محرم 1390 as a reduced Julian day. */
    private const val FIRST_MONTH_RJD = 40655

    /** epochDay + this = reduced Julian day. */
    private const val EPOCH_TO_RJD = 40588L

    /** '1' where the month has 30 days, '0' where it has 29, from 1390-01 to 1500-12. */
    private const val MONTH_BITS =
        "101010110100101010101011001010101011101000101011101010100110101101001010101110100101010110101010101010110101" +
        "010101010110110100101011010101001010111010100101011101010010011011101001001101101010101010101101010101010101" +
        "101010100101101101010010101110101001010110110100100110111010010011011011001001011101010100101101101010100101" +
        "101011010100101011101010010101101101010010111101001000111101100100011101101010010101101101001010101101011010" +
        "010101101101001010110110100100111011010010011011011001010101011010101001011101010100101101101010010101101100" +
        "101010101101010101010101101100101001101110010010101110101001010111010100101011011010010101011010101010101011" +
        "010110010101011101001001011101100100101110101010010110110101001010110110101001010110110100101010111010010101" +
        "011100101010011101010101001101011010100101011101010010011011101001001101110100100110110101010011010110101010" +
        "101010101101010010110110101001010111010100100111101010010101101101001010101101010101001101101100100110101110" +
        "010010110110101010010110101101001010110110100101010111010010010111011001001011011100100101101101010010101101" +
        "011001010101011011010010101101101001001101110100100110110110010011010111001010101011010101001011011010100101" +
        "011101010010101101101001010101101011001010101101100101001101110010010101110101001010111010100101011011001010" +
        "101011010101010101010110110010010111"

    val months = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )
    val weekDays = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")
    val weekDaysShort = listOf("أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة", "سبت")
    private val gregMonths = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    /** The first day of every Hijri month, in reduced Julian days, plus one past the end. */
    private val starts: IntArray by lazy {
        val out = IntArray(MONTH_BITS.length + 1)
        out[0] = FIRST_MONTH_RJD
        for (i in MONTH_BITS.indices) {
            out[i + 1] = out[i] + if (MONTH_BITS[i] == '1') 30 else 29
        }
        out
    }

    private fun indexOf(year: Int, month: Int) = (year - MIN_YEAR) * 12 + (month - 1)

    fun monthLength(year: Int, month: Int): Int {
        val i = indexOf(year, month)
        if (i < 0 || i >= starts.size - 1) return 30
        return starts[i + 1] - starts[i]
    }

    /** The first day of a Hijri month as a day number since 1970-01-01. */
    fun monthStart(year: Int, month: Int): Long {
        val i = indexOf(year, month)
        return starts[i.coerceIn(0, starts.size - 1)].toLong() - EPOCH_TO_RJD
    }

    /** The Hijri date of a day number since 1970-01-01. */
    fun fromEpoch(epoch: Long): HijriDate {
        val rjd = epoch + EPOCH_TO_RJD
        if (rjd < starts[0] || rjd >= starts[starts.size - 1]) return tabular(epoch)
        var lo = 0
        var hi = starts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (starts[mid] <= rjd) lo = mid else hi = mid - 1
        }
        return HijriDate(MIN_YEAR + lo / 12, lo % 12 + 1, (rjd - starts[lo] + 1).toInt())
    }

    /** The day number since 1970-01-01 of a Hijri date. */
    fun toEpoch(date: HijriDate): Long {
        val i = indexOf(date.year, date.month)
        if (i < 0 || i >= starts.size) return Long.MIN_VALUE
        return starts[i].toLong() - EPOCH_TO_RJD + (date.day - 1)
    }

    /** 0 = الأحد … 6 = السبت. */
    fun weekday(epoch: Long): Int = (((epoch + 4) % 7 + 7) % 7).toInt()

    /** The day a widget frame is drawn for, so the dates and the prayer times can never disagree. */
    fun epochOf(cal: Calendar): Long =
        epoch(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))

    fun todayEpoch(): Long {
        val c = Calendar.getInstance()
        return epoch(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun today(): HijriDate = fromEpoch(todayEpoch())

    fun text(date: HijriDate): String =
        "%s %s %s هـ".format(arabicNum(date.day), months[(date.month - 1).coerceIn(0, 11)], arabicNum(date.year))

    fun shortText(date: HijriDate): String =
        "%s %s".format(arabicNum(date.day), months[(date.month - 1).coerceIn(0, 11)])

    fun gregorianText(epoch: Long): String {
        val (y, m, d) = civil(epoch)
        return "%s، %s %s %s".format(weekDays[weekday(epoch)], arabicNum(d), gregMonths[m - 1], arabicNum(y))
    }

    fun gregorianMonth(epoch: Long): String {
        val (y, m, _) = civil(epoch)
        return "%s %s".format(gregMonths[m - 1], arabicNum(y))
    }

    fun gregorianShort(epoch: Long): String {
        val (y, m, d) = civil(epoch)
        return "%s %s %s".format(arabicNum(d), gregMonths[m - 1], arabicNum(y))
    }

    /** The Islamic occasions worth marking in a month, by Hijri month and day. */
    private val occasions = mapOf(
        (1 to 1) to "رأس السنة الهجرية",
        (1 to 10) to "يوم عاشوراء",
        (3 to 12) to "المولد النبوي",
        (7 to 27) to "الإسراء والمعراج",
        (8 to 15) to "ليلة النصف من شعبان",
        (9 to 1) to "أول رمضان",
        (9 to 27) to "ليلة القدر (المرجّحة)",
        (10 to 1) to "عيد الفطر",
        (12 to 9) to "يوم عرفة",
        (12 to 10) to "عيد الأضحى"
    )

    fun occasion(date: HijriDate): String? = occasions[date.month to date.day]

    // ---- day numbers <-> Gregorian dates, by integer arithmetic only ----

    fun civil(epoch: Long): Triple<Int, Int, Int> {
        val z = epoch + 719468
        val era = (if (z >= 0) z else z - 146096) / 146097
        val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val y = yoe + era * 400
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
        val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1
        val m = if (mp < 10) mp + 3 else mp - 9
        return Triple((if (m <= 2) y + 1 else y).toInt(), m.toInt(), d.toInt())
    }

    fun epoch(year: Int, month: Int, day: Int): Long {
        var y = year.toLong()
        val m = month.toLong()
        val d = day.toLong()
        if (m <= 2) y -= 1
        val era = (if (y >= 0) y else y - 399) / 400
        val yoe = y - era * 400
        val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

    /** Outside the tabulated range: the arithmetic Islamic calendar, so a date always shows. */
    private fun tabular(epoch: Long): HijriDate {
        val (gy, gm, gd) = civil(epoch)
        var y = gy
        var m = gm
        if (m < 3) { y -= 1; m += 12 }
        val a = y / 100
        val b = 2 - a + a / 4
        val jd = (365.25 * (y + 4716)).toInt() + (30.6001 * (m + 1)).toInt() + gd + b - 1524
        var l = jd - 1948440 + 10632
        val n = (l - 1) / 10631
        l = l - 10631 * n + 354
        val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
        l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val hm = (24 * l) / 709
        val hd = l - (709 * hm) / 24
        val hy = 30 * n + j - 30
        return HijriDate(hy, hm.coerceIn(1, 12), hd.coerceIn(1, 30))
    }
}

/**
 * The Hijri calendar page: a month at a time, the days running right to left like the mushaf,
 * the Gregorian date of every day under it, the occasion on the days that have one, and a way
 * back to today from wherever he wandered.
 */
@Composable
fun HijriCalendarScreen(onBack: () -> Unit) {
    val todayEpoch = remember { HijriCal.todayEpoch() }
    val today = remember(todayEpoch) { HijriCal.fromEpoch(todayEpoch) }
    var year by remember { mutableIntStateOf(today.year) }
    var month by remember { mutableIntStateOf(today.month) }
    var selected by remember { mutableLongStateOf(todayEpoch) }

    fun step(delta: Int) {
        var m = month + delta
        var y = year
        if (m < 1) { m = 12; y -= 1 }
        if (m > 12) { m = 1; y += 1 }
        if (y < HijriCal.MIN_YEAR || y > HijriCal.MAX_YEAR) return
        month = m
        year = y
    }

    val length = HijriCal.monthLength(year, month)
    val start = HijriCal.monthStart(year, month)
    val lead = HijriCal.weekday(start)
    val rows = (lead + length + 6) / 7
    val selectedDate = HijriCal.fromEpoch(selected)
    val selectedOccasion = HijriCal.occasion(selectedDate)
    val monthOccasions = remember(year, month) {
        (1..length).mapNotNull { d ->
            val date = HijriDate(year, month, d)
            val name = HijriCal.occasion(date) ?: return@mapNotNull null
            Triple(date, name, HijriCal.toEpoch(date))
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.Rounded.ChevronRight, contentDescription = "رجوع",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "التقويم الهجري", color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 20.sp, fontWeight = FontWeight.ExtraBold
                )
                Text(
                    "أم القرى · ${HijriCal.text(today)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                )
            }
            TextButton(onClick = {
                year = today.year
                month = today.month
                selected = todayEpoch
            }) {
                Icon(Icons.Rounded.Today, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("اليوم", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { step(-1) }) {
                        Icon(
                            Icons.Rounded.ChevronRight, contentDescription = "الشهر السابق",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "${HijriCal.months[month - 1]} ${arabicNum(year)}",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 20.sp, fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            HijriCal.gregorianMonth(start),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = { step(1) }) {
                        Icon(
                            Icons.Rounded.ChevronLeft, contentDescription = "الشهر الجاي",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // The days run right to left like the mushaf, whatever the phone's language is.
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
                        HijriCal.weekDaysShort.forEachIndexed { i, name ->
                            Text(
                                name,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                color = if (i == 5) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                                maxLines = 1, softWrap = false
                            )
                        }
                    }
                    for (r in 0 until rows) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                            for (c in 0 until 7) {
                                val dayNumber = r * 7 + c - lead + 1
                                Box(Modifier.weight(1f).padding(2.dp)) {
                                    if (dayNumber in 1..length) {
                                        val date = HijriDate(year, month, dayNumber)
                                        val epoch = start + dayNumber - 1
                                        DayCell(
                                            day = dayNumber,
                                            gregorianDay = HijriCal.civil(epoch).third,
                                            isToday = epoch == todayEpoch,
                                            isSelected = epoch == selected,
                                            hasOccasion = HijriCal.occasion(date) != null,
                                            onClick = { selected = epoch }
                                        )
                                    } else {
                                        Spacer(Modifier.height(44.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    HijriCal.text(selectedDate),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    fontSize = 20.sp, fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    HijriCal.gregorianText(selected),
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    fontSize = 13.sp
                )
                if (selectedOccasion != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(6.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondary)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            selectedOccasion,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (monthOccasions.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text(
                "مناسبات الشهر",
                modifier = Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            monthOccasions.forEach { (date, name, epoch) ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 3.dp)
                        .clickable { selected = epoch },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(30.dp).clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.CalendarMonth, null,
                                tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                name, color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                HijriCal.shortText(date),
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                            )
                        }
                        Text(
                            HijriCal.gregorianShort(epoch),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DayCell(
    day: Int,
    gregorianDay: Int,
    isToday: Boolean,
    isSelected: Boolean,
    hasOccasion: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val background = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isToday -> MaterialTheme.colorScheme.primaryContainer
        else -> Color.Transparent
    }
    val numberColor = when {
        isSelected -> MaterialTheme.colorScheme.onPrimary
        isToday -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(background)
            .then(
                if (isToday && !isSelected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary, shape)
                else Modifier
            )
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            arabicNum(day), color = numberColor, fontSize = 14.sp,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1, softWrap = false
        )
        Text(
            arabicNum(gregorianDay),
            color = numberColor.copy(alpha = 0.55f), fontSize = 8.sp,
            maxLines = 1, softWrap = false
        )
        if (hasOccasion) {
            Box(
                Modifier.padding(top = 1.dp).size(3.dp).clip(CircleShape)
                    .background(if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary)
            )
        }
    }
}
