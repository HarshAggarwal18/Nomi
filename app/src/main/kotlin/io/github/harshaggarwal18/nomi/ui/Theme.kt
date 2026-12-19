package io.github.harshaggarwal18.nomi.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.harshaggarwal18.nomi.R

/** Colours from the design canvas: sky, cocoa ink and one star-yellow for the main action. */
object Nomi {
    val Sky = Color(0xFFCFE6FA)
    val Mist = Color(0xFFEEF6FD)
    val Segment = Color(0xFFD9E9F8)
    val White = Color(0xFFFFFFFF)
    val Star = Color(0xFFFFC83A)
    val Cocoa = Color(0xFF2B1A0E)
    val CocoaBody = Color(0xFF3D2A1C)
    val Muted = Color(0xFF5A4434)
    val Faded = Color(0xFF8A7563)
    val Caramel = Color(0xFFB85A1E)
    val Overdue = Color(0xFFA3203A)
    val OverdueBg = Color(0xFFFFE3E8)
    val Success = Color(0xFF2E8A55)
    val Night = Color(0xFF1C2541)
    val NightInk = Color(0xFFFFF5E8)
    val Dough = Color(0xFFFFF8EC)
    val Scrim = Color(0x8C1C2541)
    val TodayBg = Color(0xFFFFF1D6)
    val TodayInk = Color(0xFF7A4A00)
    val LaterBg = Color(0xFFE3EFFB)
    val LaterInk = Color(0xFF1F4F8F)
}

val Nunito = FontFamily(
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
    Font(R.font.nunito_black, FontWeight.Black),
)

val DmSans = FontFamily(
    Font(R.font.dm_sans_regular, FontWeight.Normal),
    Font(R.font.dm_sans_medium, FontWeight.Medium),
    Font(R.font.dm_sans_bold, FontWeight.Bold),
)

private val base = TextStyle(fontFamily = DmSans, color = Nomi.Cocoa)

val NomiType = Typography(
    headlineLarge = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = 34.sp, lineHeight = 36.sp, color = Nomi.Cocoa),
    headlineMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = 26.sp, lineHeight = 28.sp, color = Nomi.Cocoa),
    headlineSmall = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = 22.sp, lineHeight = 24.sp, color = Nomi.Cocoa),
    titleMedium = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = 15.sp, lineHeight = 20.sp, color = Nomi.Muted),
    bodyLarge = base.copy(fontSize = 17.sp, lineHeight = 25.sp),
    bodyMedium = base.copy(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = base.copy(fontSize = 13.sp, lineHeight = 18.sp, color = Nomi.Muted),
    labelLarge = base.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
    labelMedium = base.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
    labelSmall = base.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
)

private val colors = lightColorScheme(
    primary = Nomi.Star,
    onPrimary = Nomi.Cocoa,
    secondary = Nomi.Sky,
    onSecondary = Nomi.Cocoa,
    background = Nomi.Mist,
    onBackground = Nomi.Cocoa,
    surface = Nomi.White,
    onSurface = Nomi.Cocoa,
    surfaceVariant = Nomi.Mist,
    onSurfaceVariant = Nomi.Muted,
    error = Nomi.Overdue,
    outline = Nomi.Muted,
)

@Composable
fun NomiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = NomiType, content = content)
}
