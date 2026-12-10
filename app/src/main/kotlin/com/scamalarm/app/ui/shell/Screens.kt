package com.scamalarm.app.ui.shell

import com.scamalarm.app.ui.theme.SaText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.scamalarm.app.ui.components.ButtonKind
import com.scamalarm.app.ui.components.GuardianCard
import com.scamalarm.app.ui.components.LinkCard
import com.scamalarm.app.ui.components.PillButton
import com.scamalarm.app.ui.components.Protection
import com.scamalarm.app.ui.components.Risk
import com.scamalarm.app.ui.components.SaIcons
import com.scamalarm.app.ui.components.ScamRow
import com.scamalarm.app.ui.components.ScreenTitle
import com.scamalarm.app.ui.components.ShieldIllustration
import com.scamalarm.app.ui.components.SourceApp
import com.scamalarm.app.ui.components.StatusLine
import com.scamalarm.app.ui.components.TopBar
import com.scamalarm.app.ui.components.WarningPanel
import com.scamalarm.app.ui.components.WeekCard
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.SaShapes
import com.scamalarm.app.ui.theme.SaType

/** A found scam as History lists it. [section] is "This week", "Last week" or "Earlier". */
data class HistoryItem(val id: Long, val app: SourceApp, val appLabel: String, val preview: String, val time: String, val risk: Risk, val section: String)

/** Screen frame: top bar, grey background, padded column. Scrolls when text is large. */
@Composable
fun ScreenFrame(onBack: (() -> Unit)? = null, onSettings: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(SaColors.Background).systemBarsPadding()) {
        TopBar(onBack, onSettings)
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

/** Home, first-day state from the canvas. Other states (off, web link checker off) come in step 6. */
@Composable
fun HomeScreen(checked: Int, found: Int, guardianName: String?, onSettings: () -> Unit, onHistory: () -> Unit, onTestWarning: () -> Unit) {
    ScreenFrame(onSettings = onSettings) {
        StatusLine(Protection.On)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreenTitle(if (found == 0) "All quiet so far." else "We found $found ${if (found == 1) "scam" else "scams"}.", style = SaType.TitleSmall, center = true)
            SaText("Scam Alarm is watching your messages.", style = SaType.BodyMuted, textAlign = TextAlign.Center)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ShieldIllustration() }
        WeekCard(checked, found)
        if (found > 0) LinkCard(SaIcons.Warning, "Scams we found", "See what we flagged", onHistory)
        LinkCard(SaIcons.Warning, "See a test warning", "So you know what to expect", onTestWarning)
        Spacer(Modifier.weight(1f))
        if (guardianName != null) GuardianCard(guardianName, "$guardianName gets a weekly summary", "ALERT HER INSTANTLY", {})
    }
}

@Composable
fun HistoryScreen(scams: List<HistoryItem>, onBack: () -> Unit, onOpen: (HistoryItem) -> Unit) {
    var filter by remember { mutableStateOf<Risk?>(null) }
    ScreenFrame(onBack = onBack) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ScreenTitle("Scams we found.")
            SaText("We only keep the scams we flagged. Everything else is forgotten.", style = SaType.BodyMuted)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, value) in listOf("All ${scams.size}" to null, "High ${scams.count { it.risk == Risk.High }}" to Risk.High, "Medium ${scams.count { it.risk == Risk.Medium }}" to Risk.Medium)) {
                PillButton(label, { filter = value }, kind = if (filter == value) ButtonKind.Dark else ButtonKind.White)
            }
        }
        val shown = scams.filter { filter == null || it.risk == filter }
        if (shown.isEmpty()) SaText("Nothing here yet.", style = SaType.BodyMuted)
        for ((section, rows) in shown.groupBy { it.section }) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SaText(section.uppercase(), Modifier.padding(horizontal = 4.dp), style = SaType.Label.copy(color = SaColors.Muted2, letterSpacing = SaType.LabelWide.letterSpacing))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = 16.dp)) {
                    rows.forEachIndexed { i, s -> ScamRow(s.app, s.preview, s.time, s.risk, { onOpen(s) }, divider = i < rows.lastIndex, appLabel = if (s.app == SourceApp.Other) s.appLabel else s.app.label) }
                }
            }
        }
    }
}

/** Placeholder until the Settings screens are built (step 5 and later). */
@Composable
fun SettingsPlaceholder(onBack: () -> Unit) {
    ScreenFrame(onBack = onBack) {
        ScreenTitle("Settings")
        SaText("Coming in a later step.", style = SaType.BodyMuted)
    }
}

/** The high-risk panel over a dimmed screen, as the canvas shows it. Used for "See a test warning". */
@Composable
fun HighWarningOverlay(onOk: () -> Unit, onWhy: () -> Unit, behind: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        behind()
        Box(Modifier.fillMaxSize().background(SaColors.Scrim))
        Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.BottomCenter) {
            WarningPanel("14:32", SourceApp.Sms, "+44 7700 900123", "Royal Mail: your parcel is on hold…", onOk, onWhy)
        }
    }
}

/** Pretend content behind the test warning: grey blocks like the canvas. */
@Composable
fun BlankAppBehind() {
    Column(Modifier.fillMaxSize().background(SaColors.Behind).padding(horizontal = 20.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.height(28.dp).fillMaxWidth(0.36f).clip(RoundedCornerShape(6.dp)).background(SaColors.Border))
        repeat(4) { Box(Modifier.height(64.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SaColors.Card)) }
    }
}
