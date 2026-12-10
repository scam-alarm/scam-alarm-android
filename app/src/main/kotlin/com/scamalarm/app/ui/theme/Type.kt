package com.scamalarm.app.ui.theme

import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.scamalarm.app.R

/** Space Mono only (design rule). Bundled, SIL Open Font License (src/main/SPACE_MONO_OFL.txt). */
val SpaceMono = FontFamily(
    Font(R.font.space_mono_regular, FontWeight.Normal),
    Font(R.font.space_mono_bold, FontWeight.Bold),
)

/** Text styles from the canvas. Names say where they are used. */
object SaType {
    /** Lines centred in their line height with no extra padding, as a browser does (matches the canvas). */
    private val base = TextStyle(
        fontFamily = SpaceMono,
        color = SaColors.Text,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
        // Break lines where a browser would (fill each line), so wrapping matches the canvas.
        lineBreak = LineBreak.Simple,
    )

    /** Screen titles ("All quiet so far."). 28-30px, tight. */
    val Title = base.copy(fontSize = 30.sp, lineHeight = 33.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em)
    val TitleSmall = Title.copy(fontSize = 28.sp, lineHeight = 31.sp)
    /** Big numbers on the week card. */
    val Number = base.copy(fontSize = 40.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.04).em)
    val Body = base.copy(fontSize = 15.sp, lineHeight = 20.sp)
    val BodyMuted = base.copy(fontSize = 14.sp, lineHeight = 20.sp, color = SaColors.Muted)
    val RowTitle = base.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    val CardTitle = base.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    val Small = base.copy(fontSize = 13.sp, lineHeight = 18.sp, color = SaColors.Muted)
    /** Upper-case labels ("MESSAGES CHECKED", "WHATSAPP · TODAY 14:32"). */
    val Label = base.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em, color = SaColors.Muted)
    val LabelWide = Label.copy(fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.06.em)
    val Pill = base.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.04.em)
    val Button = base.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
    val ButtonBig = base.copy(fontSize = 20.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold)
}
