package com.scamalarm.app.ui.components

import com.scamalarm.app.ui.theme.SaText
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scamalarm.app.R
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.SaShapes
import com.scamalarm.app.ui.theme.SaSpace
import com.scamalarm.app.ui.theme.SaType

/** White rounded card. */
@Composable
fun SaCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(SaSpace.CardPad),
    gap: Dp = 10.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(padding),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, style: TextStyle = SaType.Title, center: Boolean = false) {
    SaText(text, modifier.semantics { heading() }, style = style, textAlign = if (center) TextAlign.Center else null)
}

/** Round 48dp grey button with an icon: Back, Settings. */
@Composable
fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(SaSpace.Round).clip(RoundedCornerShape(SaShapes.Pill)).background(SaColors.Background)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(22.dp), tint = SaColors.Text) }
}

/** White bar with the logo in the middle, optional Back on the left and an action on the right. */
@Composable
fun TopBar(onBack: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().height(SaSpace.TopBar).background(SaColors.Card).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(SaSpace.Round)) { if (onBack != null) RoundIconButton(SaIcons.Back, "Back", onBack) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Logo(height = 40.dp) }
        Box(Modifier.size(SaSpace.Round)) { if (onSettings != null) RoundIconButton(SaIcons.Settings, "Settings", onSettings) }
    }
}

@Composable
fun Logo(height: Dp, modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.logo), "Scam Alarm", modifier.height(height).aspectRatio(1259f / 256f))
}

enum class ButtonKind { Dark, Soft, White, Disabled, OnColour }

/** Pill button. [tall] is the 60dp main action at the bottom of a screen. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Dark,
    tall: Boolean = false,
    trailing: ImageVector? = null,
    small: Boolean = false,
) {
    val (bg, fg) = when (kind) {
        ButtonKind.Dark -> SaColors.Text to SaColors.Card
        ButtonKind.Soft -> SaColors.Background to SaColors.Text
        ButtonKind.White -> SaColors.Card to SaColors.Text
        ButtonKind.Disabled -> SaColors.Disabled to SaColors.Card
        ButtonKind.OnColour -> Color.White.copy(alpha = 0.18f) to SaColors.Card
    }
    Row(
        modifier.heightIn(min = if (tall) SaSpace.ButtonTall else if (small) 40.dp else SaSpace.Button).clip(RoundedCornerShape(SaShapes.Pill)).background(bg)
            .clickable(enabled = kind != ButtonKind.Disabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) 16.dp else 22.dp, vertical = if (small) 6.dp else 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = when {
            tall -> SaType.ButtonBig
            small -> SaType.Button.copy(fontSize = 14.sp, lineHeight = 18.sp)
            else -> SaType.Button
        }
        SaText(text, style = style, color = fg, textAlign = TextAlign.Center)
        if (trailing != null) {
            Spacer(Modifier.width(6.dp))
            Icon(trailing, null, Modifier.size(18.dp), tint = fg)
        }
    }
}

/** Small round-cornered square holding an icon: app tiles, "what we spotted" tiles. */
@Composable
fun IconTile(icon: ImageVector, background: Color, tint: Color, size: Dp = 40.dp, corner: Dp = SaShapes.Tile, iconSize: Dp = 22.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(corner)).background(background), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(iconSize), tint = tint)
    }
}

/** Upper-case pill: HIGH, MEDIUM, SAVE 27%. */
@Composable
fun Pill(text: String, background: Color, color: Color) {
    Box(Modifier.heightIn(min = 24.dp).clip(RoundedCornerShape(SaShapes.Pill)).background(background).padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        SaText(text, style = SaType.Pill, color = color)
    }
}

/** "STEP 3 OF 5" with the step dots. */
@Composable
fun StepDots(step: Int, of: Int) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SaText("STEP $step OF $of", Modifier.weight(1f), style = SaType.LabelWide)
        Row(Modifier.semantics { }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(of) { i ->
                Box(Modifier.width(22.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (i < step) SaColors.Text else SaColors.Border))
            }
        }
    }
}

/** Card-row style used for the "See a test warning" link. */
@Composable
fun LinkCard(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(icon, SaColors.BlueTile, SaColors.Blue)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SaText(title, style = SaType.RowTitle)
            SaText(subtitle, style = SaType.Small)
        }
        Icon(SaIcons.Chevron, null, Modifier.size(18.dp), tint = SaColors.Chevron)
    }
}

/** Selected-outline helper for radio cards. */
fun Modifier.selectedOutline(selected: Boolean): Modifier =
    border(2.dp, if (selected) SaColors.Text else Color.Transparent, RoundedCornerShape(SaShapes.Card))

/** The round radio mark on choice cards: filled with a white dot when chosen. */
@Composable
fun RadioDot(selected: Boolean) {
    Box(
        Modifier.size(26.dp).clip(RoundedCornerShape(SaShapes.Pill))
            .then(if (selected) Modifier.background(SaColors.Text) else Modifier.border(2.dp, SaColors.Chevron, RoundedCornerShape(SaShapes.Pill))),
        contentAlignment = Alignment.Center,
    ) { if (selected) Box(Modifier.size(10.dp).clip(RoundedCornerShape(SaShapes.Pill)).background(Color.White)) }
}
