package com.scamalarm.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Colours from the approved screens canvas (9 Dec 2026). Light only (Jon, 10 Dec 2026). */
object SaColors {
    val Background = Color(0xFFF2F4F7)
    val Card = Color(0xFFFFFFFF)
    val Text = Color(0xFF101828)
    val Text2 = Color(0xFF344054)
    val Muted = Color(0xFF475467)
    val Muted2 = Color(0xFF667085)
    val Chevron = Color(0xFF98A2B3)
    val Line = Color(0xFFEAECF0)
    val Border = Color(0xFFD0D5DD)
    val Disabled = Color(0xFFD0D5DD)
    val Neutral = Color(0xFFE4E7EC)
    val Behind = Color(0xFFE9EAEC)
    val Scrim = Color(0x73101828) // rgba(16,24,40,0.45)

    /** High risk. */
    val Red = Color(0xFFB42318)
    val RedPill = Color(0xFFFEE4E2)
    /** Medium risk. */
    val Amber = Color(0xFFB54708)
    val AmberTile = Color(0xFFF79009)
    val AmberPill = Color(0xFFFEF0C7)
    val Green = Color(0xFF027A48)
    val GreenDot = Color(0xFF12B76A)
    val GreenPill = Color(0xFFD1FADF)
    val GreenTile = Color(0xFFDCFAE6)
    val Blue = Color(0xFF1D4ED8)
    val BlueTile = Color(0xFFDCE7FB)
    val BlueSoft = Color(0xFFEFF4FF)
    val Shield = Color(0xFF84ADFF)
    val IllustrationBg = Color(0xFFEEF2F6)

    /** App icon tiles (placeholders on the canvas until real icons are licensed). */
    val WhatsApp = Color(0xFF16A34A)
    val Messages = Color(0xFF1D4ED8)
    val Gmail = Color(0xFFD92D20)
    val Messenger = Color(0xFF7C3AED)
    val Telegram = Color(0xFF0EA5E9)
}

object SaShapes {
    val Card = 20.dp
    val Sheet = 28.dp
    val Banner = 24.dp
    val Tile = 12.dp
    val SmallTile = 10.dp
    val Pill = 999.dp
}

object SaSpace {
    val Screen = 20.dp
    val Gap = 14.dp
    val CardPad = 16.dp
    val TopBar = 80.dp
    val ButtonTall = 60.dp
    val Button = 48.dp
    val Round = 48.dp
}
