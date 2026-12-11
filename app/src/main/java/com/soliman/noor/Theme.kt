package com.soliman.noor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Night = Color(0xFF0B1020)
val Night2 = Color(0xFF131A2E)
val Card2 = Color(0xFF18203A)
val Gold = Color(0xFFF4D06F)
val Mint = Color(0xFF7FD1C1)
val TextMain = Color(0xFFF3F1EA)
val TextDim = Color(0xFF9AA4BF)

private val scheme = darkColorScheme(
    primary = Gold,
    onPrimary = Color(0xFF20180A),
    secondary = Mint,
    onSecondary = Color(0xFF06231F),
    background = Night,
    onBackground = TextMain,
    surface = Card2,
    onSurface = TextMain,
    surfaceVariant = Night2,
    onSurfaceVariant = TextDim
)

private val type = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 17.sp),
    bodyMedium = TextStyle(fontSize = 15.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun NoorTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
