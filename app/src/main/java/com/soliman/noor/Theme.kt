package com.soliman.noor

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Green = Color(0xFF2E6B4F)
val GreenDeep = Color(0xFF1F4D3A)
val GreenSoft = Color(0xFFDCEFE4)
val Cream = Color(0xFFF4F1E8)
val Sand = Color(0xFFEAE5D8)
val Ink = Color(0xFF1F2A24)
val InkSoft = Color(0xFF5D6B62)
val Amber2 = Color(0xFFC08A2E)

val Night = Color(0xFF0D1512)
val Night2 = Color(0xFF15211B)
val Card2 = Color(0xFF1B2A22)
val Mint = Color(0xFF9FD9B6)
val TextMain = Color(0xFFF1F4F0)
val TextDim = Color(0xFF9FB2A6)

/** How big a mushaf page opens before he zooms it himself: bigger than the plain fit, so the
 *  page nearly fills the width of the screen and reads at a comfortable size. */
const val MushafDefaultZoom = 1.25f

val Cairo = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_semibold, FontWeight.SemiBold),
    Font(R.font.cairo_bold, FontWeight.Bold)
)

object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("noor_settings", Context.MODE_PRIVATE)
    fun dark(ctx: Context): Boolean = sp(ctx).getBoolean("dark", false)
    fun setDark(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("dark", v).apply() }
    fun reciter(ctx: Context): Int = sp(ctx).getInt("reciter", 7)
    fun city(ctx: Context): Int = sp(ctx).getInt("city", 0)
    fun setCity(ctx: Context, i: Int) { sp(ctx).edit().putInt("city", i).apply() }
    fun method(ctx: Context): Int = sp(ctx).getInt("method", 0)
    fun setMethod(ctx: Context, i: Int) { sp(ctx).edit().putInt("method", i).apply() }
    fun wirdTarget(ctx: Context): Int = sp(ctx).getInt("wird", 2)
    fun setWirdTarget(ctx: Context, n: Int) { sp(ctx).edit().putInt("wird", n).apply() }
    fun setReciter(ctx: Context, id: Int) { sp(ctx).edit().putInt("reciter", id).apply() }
    fun mushafImages(ctx: Context): Boolean = sp(ctx).getBoolean("mushaf_images", true)
    fun setMushafImages(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("mushaf_images", v).apply() }
    // Zoom level chosen for the mushaf pages, shared by every page until he changes it.
    // 2.0 opens the page bigger than before: a stored 1.0 (the old default) or no stored level
    // becomes MushafDefaultZoom once, and a level he set himself above that is left alone.
    fun mushafZoom(ctx: Context): Float {
        val prefs = sp(ctx)
        if (!prefs.getBoolean("mushaf_zoom_v2", false)) {
            val old = prefs.getFloat("mushaf_zoom", 1f)
            val next = if (old <= 1.05f) MushafDefaultZoom else old
            prefs.edit().putFloat("mushaf_zoom", next).putBoolean("mushaf_zoom_v2", true).apply()
            return next.coerceIn(1f, 4f)
        }
        return prefs.getFloat("mushaf_zoom", MushafDefaultZoom).coerceIn(1f, 4f)
    }
    fun setMushafZoom(ctx: Context, v: Float) { sp(ctx).edit().putFloat("mushaf_zoom", v.coerceIn(1f, 4f)).apply() }
    // Reading-only mode of the mushaf (everything hidden but the page), remembered until he changes it.
    // The online-recognition choice for tasmee: 0 = never asked, 1 = he allowed it, 2 = he said no.
    // Asked once, before the first time the words would leave the phone, and his answer is kept.
    fun onlineSpeech(ctx: Context): Int = sp(ctx).getInt("online_speech", 0)
    fun setOnlineSpeech(ctx: Context, v: Int) { sp(ctx).edit().putInt("online_speech", v).apply() }
    // The age answer the online tasmee path depends on: "" = not answered, "u13" = under 13,
    // "13p" = 13 or over. It stays on this phone and is never sent anywhere.
    fun ageBand(ctx: Context): String = sp(ctx).getString("age_band", "") ?: ""
    fun setAgeBand(ctx: Context, v: String) { sp(ctx).edit().putString("age_band", v).apply() }
    fun ageAsked(ctx: Context): Boolean = sp(ctx).getBoolean("age_asked", false)
    fun setAgeAsked(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("age_asked", v).apply() }
    fun mushafImmersive(ctx: Context): Boolean = sp(ctx).getBoolean("mushaf_immersive", false)
    fun setMushafImmersive(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("mushaf_immersive", v).apply() }
}

private val light = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = GreenSoft,
    onPrimaryContainer = GreenDeep,
    secondary = Amber2,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF3E6C8),
    onSecondaryContainer = Color(0xFF43300A),
    background = Cream,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = InkSoft
)

private val dark = darkColorScheme(
    primary = Mint,
    onPrimary = Color(0xFF06281B),
    primaryContainer = Color(0xFF1D3A2C),
    onPrimaryContainer = Color(0xFFDCEFE4),
    secondary = Color(0xFFE7C67F),
    onSecondary = Color(0xFF2A1F06),
    secondaryContainer = Color(0xFF3A2E12),
    onSecondaryContainer = Color(0xFFF3E6C8),
    background = Night,
    onBackground = TextMain,
    surface = Card2,
    onSurface = TextMain,
    surfaceVariant = Night2,
    onSurfaceVariant = TextDim
)

private val type = Typography(
    displaySmall = TextStyle(fontFamily = Cairo, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold),
    headlineMedium = TextStyle(fontFamily = Cairo, fontSize = 28.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontFamily = Cairo, fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = Cairo, fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontFamily = Cairo, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = Cairo, fontSize = 17.sp),
    bodyMedium = TextStyle(fontFamily = Cairo, fontSize = 15.sp),
    labelLarge = TextStyle(fontFamily = Cairo, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun NoorTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) dark else light, typography = type) {
        // The app is Arabic only, so it reads right to left whatever language the phone is set to.
        // Without this the whole layout followed the phone's language: on an English phone every
        // row ran left to right and every arrow sat on the wrong edge pointing the wrong way.
        // Pinned here, at the top, so every screen, sheet and dialog inherits it.
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            androidx.compose.material3.LocalTextStyle provides TextStyle(fontFamily = Cairo)
        ) { content() }
    }
}
