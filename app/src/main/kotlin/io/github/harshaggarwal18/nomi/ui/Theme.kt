package io.github.harshaggarwal18.nomi.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.harshaggarwal18.nomi.R
import io.github.harshaggarwal18.nomi.data.Avatar

/** The colours that change with the avatar. Everything else (ink, warnings, success) stays the same. */
class PaletteColors(
    val sky: Color,
    val mist: Color,
    val segment: Color,
    /** The main action: buttons, the selected chip, the slider thumb. Dark cocoa text sits on it. */
    val star: Color,
    /** Links and small accents on white. */
    val caramel: Color,
    val laterBg: Color,
    val laterInk: Color,
    /** Dividers between rows. */
    val line: Color,
    /** The grey bars that stand in for hidden text. */
    val placeholder: Color,
    /** A switch that is on. */
    val toggle: Color = Color(0xFF2E8A55),
    /** The chosen option of a few side by side ("Simple | Detailed"). */
    val chosen: Color = Color(0xFFFFFFFF),
    /** The list panel's sheet. */
    val sheet: Color = Color(0xFFFFFFFF),
)

object Palette {
    /** Sky blue and star yellow: Classic and Nomi. */
    val sky = PaletteColors(
        sky = Color(0xFFCFE6FA),
        mist = Color(0xFFEEF6FD),
        segment = Color(0xFFD9E9F8),
        star = Color(0xFFFFC83A),
        caramel = Color(0xFFB85A1E),
        laterBg = Color(0xFFE3EFFB),
        laterInk = Color(0xFF1F4F8F),
        line = Color(0xFFEEF2F6),
        placeholder = Color(0xFFE6EDF4),
    )

    /**
     * Poni's pinks, taken from her icon background (#F0D8E4) and her body (#F0A8B4).
     * Cocoa text on [PaletteColors.star] is about 8:1, raspberry links on white about 6.5:1.
     */
    val pink = PaletteColors(
        sky = Color(0xFFF9DCE6),
        mist = Color(0xFFFFF2F6),
        segment = Color(0xFFF6D3E0),
        star = Color(0xFFF7A3B7),
        caramel = Color(0xFFB02E5C),
        laterBg = Color(0xFFF5E1F3),
        laterInk = Color(0xFF7D2A6B),
        line = Color(0xFFF5E4EA),
        placeholder = Color(0xFFF3DDE5),
    )

    /**
     * The boy Nomi's blues, taken from his cap (#6090C0 to #B0D0F0) and his icon background
     * (#D0E0F0), with a mint accent for "later" so it isn't all one blue. The main button is
     * cap blue instead of the Classic yellow. Cocoa text on [PaletteColors.star] is about 9:1,
     * the deep-blue links on white about 7:1.
     */
    val blue = PaletteColors(
        sky = Color(0xFFD5E8FB),
        mist = Color(0xFFF2F8FF),
        segment = Color(0xFFD4E3F7),
        star = Color(0xFF8CC4EE),
        caramel = Color(0xFF2C5C9C),
        laterBg = Color(0xFFDDF3EC),
        laterInk = Color(0xFF1D6650),
        line = Color(0xFFE6EFF9),
        placeholder = Color(0xFFDFE9F5),
    )

    // Compose state, so every screen recolours when the avatar changes.
    var current by mutableStateOf(sky)
        private set

    /** The buddy's own palette, or [picture] (colours from a picture of your own) when given. */
    fun use(avatar: Avatar, picture: PaletteColors? = null) {
        val next = picture ?: of(avatar)
        if (current !== next) current = next
    }

    fun of(avatar: Avatar): PaletteColors = when (avatar) {
        Avatar.PONI -> pink
        Avatar.NOMI -> blue
        Avatar.CLASSIC -> sky
    }

    /** Nomi's palette parts, in a picture's colours. */
    fun fromPicture(c: io.github.harshaggarwal18.nomi.core.PictureTheme.Colors) = PaletteColors(
        sky = Color(c.sky),
        mist = Color(c.mist),
        segment = Color(c.segment),
        star = Color(c.star),
        caramel = Color(c.caramel),
        laterBg = Color(c.laterBg),
        laterInk = Color(c.laterInk),
        line = Color(c.line),
        placeholder = Color(c.placeholder),
        toggle = Color(c.toggle),
        chosen = Color(c.chosen),
        sheet = Color(c.sheet),
    )
}

/** Colours from the design canvas: sky (or Poni's pink), cocoa ink and one bright colour for the main action. */
object Nomi {
    val Sky: Color get() = Palette.current.sky
    val Mist: Color get() = Palette.current.mist
    val Segment: Color get() = Palette.current.segment
    val Star: Color get() = Palette.current.star
    val Caramel: Color get() = Palette.current.caramel
    val LaterBg: Color get() = Palette.current.laterBg
    val LaterInk: Color get() = Palette.current.laterInk
    val Line: Color get() = Palette.current.line
    val Placeholder: Color get() = Palette.current.placeholder
    val Toggle: Color get() = Palette.current.toggle
    val Chosen: Color get() = Palette.current.chosen
    val Sheet: Color get() = Palette.current.sheet

    val White = Color(0xFFFFFFFF)
    val Cocoa = Color(0xFF2B1A0E)
    val CocoaBody = Color(0xFF3D2A1C)
    val Muted = Color(0xFF5A4434)
    val Faded = Color(0xFF8A7563)
    val Overdue = Color(0xFFA3203A)
    val OverdueBg = Color(0xFFFFE3E8)
    val Success = Color(0xFF2E8A55)
    val SuccessBg = Color(0xFFD9F0E2)
    val Night = Color(0xFF1C2541)
    val NightInk = Color(0xFFFFF5E8)
    val Dough = Color(0xFFFFF8EC)
    val Scrim = Color(0x8C1C2541)
    val TodayBg = Color(0xFFFFF1D6)
    val TodayInk = Color(0xFF7A4A00)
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

@Composable
fun NomiTheme(content: @Composable () -> Unit) {
    val palette = Palette.current
    val colors = remember(palette) {
        lightColorScheme(
            primary = palette.star,
            onPrimary = Nomi.Cocoa,
            secondary = palette.sky,
            onSecondary = Nomi.Cocoa,
            background = palette.mist,
            onBackground = Nomi.Cocoa,
            surface = Nomi.White,
            onSurface = Nomi.Cocoa,
            surfaceVariant = palette.mist,
            onSurfaceVariant = Nomi.Muted,
            error = Nomi.Overdue,
            outline = Nomi.Muted,
        )
    }
    MaterialTheme(colorScheme = colors, typography = NomiType, content = content)
}
