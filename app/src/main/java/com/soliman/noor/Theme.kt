package com.soliman.noor

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Teal = Color(0xFF0F766E)
val TealDeep = Color(0xFF0B4F4A)
val Sand = Color(0xFFF6EFE3)
val Cream = Color(0xFFFBF7F0)
val Amber = Color(0xFFB7791F)
val Ink = Color(0xFF1B1B1F)
val InkSoft = Color(0xFF5C5C66)

val Night = Color(0xFF0B1020)
val Night2 = Color(0xFF131A2E)
val Card2 = Color(0xFF18203A)
val Gold = Color(0xFFF4D06F)
val Mint = Color(0xFF7FD1C1)
val TextMain = Color(0xFFF3F1EA)
val TextDim = Color(0xFF9AA4BF)

object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("noor_settings", Context.MODE_PRIVATE)
    fun dark(ctx: Context): Boolean = sp(ctx).getBoolean("dark", false)
    fun setDark(ctx: Context, v: Boolean) { sp(ctx).edit().putBoolean("dark", v).apply() }
}

private val light = lightColorScheme(
    primary = Teal,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE9E4),
    onPrimaryContainer = TealDeep,
    secondary = Amber,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF6E3C0),
    onSecondaryContainer = Color(0xFF4A3208),
    background = Cream,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    surfaceVariant = Sand,
    onSurfaceVariant = InkSoft
)

private val dark = darkColorScheme(
    primary = Mint,
    onPrimary = Color(0xFF04241F),
    primaryContainer = Color(0xFF17423B),
    onPrimaryContainer = Color(0xFFCDE9E4),
    secondary = Gold,
    onSecondary = Color(0xFF2A1F06),
    secondaryContainer = Color(0xFF3A2E12),
    onSecondaryContainer = Color(0xFFF6E3C0),
    background = Night,
    onBackground = TextMain,
    surface = Card2,
    onSurface = TextMain,
    surfaceVariant = Night2,
    onSurfaceVariant = TextDim
)

private val type = Typography(
    displaySmall = TextStyle(fontSize = 36.sp, fontWeight = FontWeight.ExtraBold),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp),
    bodyMedium = TextStyle(fontSize = 15.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun NoorTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) dark else light, typography = type, content = content)
}
