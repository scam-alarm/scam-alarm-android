package com.scamalarm.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.scamalarm.app.ui.components.GuardianCard
import com.scamalarm.app.ui.components.IconTile
import com.scamalarm.app.ui.components.LinkCard
import com.scamalarm.app.ui.components.OffIllustration
import com.scamalarm.app.ui.components.PillButton
import com.scamalarm.app.ui.components.Protection
import com.scamalarm.app.ui.components.SaIcons
import com.scamalarm.app.ui.components.ScreenTitle
import com.scamalarm.app.ui.components.ShieldIllustration
import com.scamalarm.app.ui.components.SmallShield
import com.scamalarm.app.ui.components.StatusLine
import com.scamalarm.app.ui.components.TopBar
import com.scamalarm.app.ui.components.WeekCard
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.SaShapes
import com.scamalarm.app.ui.theme.SaText
import com.scamalarm.app.ui.theme.SaType

/** Which Home the canvas shows: first day, normal, or protection off. */
enum class HomeKind { FirstDay, Normal, Off }

/** Scam Alarm's own warnings can't fully reach the person (not on the canvas; handoff risks). */
enum class HomeNotice { WarningsOff, PanelOff }

data class HomeState(
    val kind: HomeKind,
    val checked: Int,
    val found: Int,
    /** The latest finds, newest first (Home shows up to 3). */
    val recent: List<HistoryItem> = emptyList(),
    val foundToday: Boolean = false,
    /** An app with nothing for about 2 weeks ("Viber is quiet"). */
    val quietApp: String? = null,
    val guardianName: String? = null,
    val linkCheckerOff: Boolean = false,
    val notice: HomeNotice? = null,
    /** "Last checked 2 days ago", for the off state. */
    val lastChecked: String? = null,
    val watchingApps: Int = 0,
)

/** Picks the Home state. No Android here, so it is easy to test. */
object HomeLogic {
    fun kind(notificationAccess: Boolean, everChecked: Boolean, anyFound: Boolean): HomeKind = when {
        !notificationAccess -> HomeKind.Off
        !everChecked && !anyFound -> HomeKind.FirstDay
        else -> HomeKind.Normal
    }

    fun notice(appNotifications: Boolean, overlay: Boolean): HomeNotice? = when {
        !appNotifications -> HomeNotice.WarningsOff
        !overlay -> HomeNotice.PanelOff
        else -> null
    }

    /** "Last checked 2 days ago · 214 messages · 2 scams found". */
    fun offLine(lastChecked: String?, checked: Int, found: Int): String = listOfNotNull(
        lastChecked?.let { "Last checked ${it.lowercase()}" },
        "%,d ${if (checked == 1) "message" else "messages"}".format(checked),
        "$found ${if (found == 1) "scam" else "scams"} found",
    ).joinToString(" · ")
}

class HomeActions(
    val onSettings: () -> Unit = {},
    val onHistory: () -> Unit = {},
    val onOpen: (HistoryItem) -> Unit = {},
    val onTestWarning: () -> Unit = {},
    val onCoveredApps: () -> Unit = {},
    val onTurnBackOn: () -> Unit = {},
    val onLinkChecker: () -> Unit = {},
    val onNotice: (HomeNotice) -> Unit = {},
    val onGuardian: () -> Unit = {},
)

private val SectionLabel = SaType.Label.copy(letterSpacing = 0.06.em, lineHeight = TextUnit.Unspecified)

/** Top bar with Settings, the content at the top and the guardian strip at the bottom. Scrolls when text is large. */
@Composable
private fun HomeFrame(onSettings: () -> Unit, top: Dp, bottom: @Composable ColumnScope.() -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(SaColors.Background).systemBarsPadding()) {
        TopBar(onSettings = onSettings)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val min = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = min).padding(start = 20.dp, end = 20.dp, top = top, bottom = 24.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
                Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = bottom)
            }
        }
    }
}

@Composable
fun HomeScreen(state: HomeState, actions: HomeActions = HomeActions()) {
    when (state.kind) {
        HomeKind.FirstDay -> FirstDayHome(state, actions)
        HomeKind.Normal -> NormalHome(state, actions)
        HomeKind.Off -> OffHome(state, actions)
    }
}

@Composable
private fun GuardianStrip(state: HomeState, actions: HomeActions) {
    val name = state.guardianName ?: return
    GuardianCard(name, "$name gets a weekly summary", "ALERT HER INSTANTLY", actions.onGuardian)
}

/** Amber notices: web link checker off (canvas), warnings off or limited (handoff risks). */
@Composable
private fun Notices(state: HomeState, actions: HomeActions) {
    when (state.notice) {
        HomeNotice.WarningsOff -> AmberNotice(
            "WARNINGS ARE OFF",
            "Scam Alarm's notifications are turned off, so you won't see a warning.",
            "Turn warnings back on",
        ) { actions.onNotice(HomeNotice.WarningsOff) }
        HomeNotice.PanelOff -> AmberNotice(
            "WARNINGS ARE SMALLER",
            "Scam Alarm can't show warnings over other apps, so a scam could be missed.",
            "Turn back on",
        ) { actions.onNotice(HomeNotice.PanelOff) }
        null -> {}
    }
    if (state.linkCheckerOff) {
        AmberNotice(
            "WEB LINK CHECKER IS OFF",
            "Web links you tap open without a check. Turn it on to be warned about fake websites.",
            "Turn on web link checker",
            actions.onLinkChecker,
        )
    }
}

@Composable
private fun AmberNotice(label: String, text: String, button: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.AmberPill)
            .border(1.dp, Color(0xFFFEC84B), RoundedCornerShape(SaShapes.Card)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SaText(label, style = SectionLabel, color = SaColors.Amber)
        SaText(text, style = SaType.Body.copy(lineHeight = 21.75.sp), color = Color(0xFF7A2E0E))
        PillButton(button, onClick, Modifier.fillMaxWidth().heightIn(min = 52.dp), trailing = null)
    }
}

// ---- first day (canvas HomeNew) ---------------------------------------------------------

@Composable
private fun FirstDayHome(state: HomeState, actions: HomeActions) {
    HomeFrame(actions.onSettings, top = 16.dp, bottom = { GuardianStrip(state, actions) }) {
        StatusLine(Protection.On)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreenTitle("All quiet so far.", style = SaType.TitleSmall, center = true)
            SaText("Scam Alarm is watching your messages.", style = SaType.BodyMuted, textAlign = TextAlign.Center)
        }
        Notices(state, actions)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ShieldIllustration() }
        WeekCard(state.checked, state.found)
        LinkCard(SaIcons.Warning, "See a test warning", "So you know what to expect", actions.onTestWarning)
    }
}

// ---- normal (canvas Home) ----------------------------------------------------------------

@Composable
private fun NormalHome(state: HomeState, actions: HomeActions) {
    HomeFrame(actions.onSettings, top = 16.dp, bottom = { GuardianStrip(state, actions) }) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusLine(Protection.On, start = true)
                ScreenTitle(if (state.foundToday) "We found a scam today." else "All good today.", style = SaType.TitleSmall)
            }
            SmallShield()
        }
        Notices(state, actions)
        WeekCard(state.checked, state.found)
        if (state.quietApp != null) QuietCard(state.quietApp, actions.onCoveredApps)
        if (state.recent.isEmpty()) {
            EmptyFinds(state.watchingApps)
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SaText("SCAMS WE FOUND", Modifier.weight(1f), style = SectionLabel, color = SaColors.Muted2)
                SaText(
                    "SEE ALL",
                    Modifier.clip(RoundedCornerShape(SaShapes.Pill)).clickable(role = Role.Button, onClick = actions.onHistory).padding(vertical = 4.dp, horizontal = 2.dp),
                    style = SectionLabel, color = SaColors.Blue,
                )
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = 16.dp)) {
                val rows = state.recent.take(3)
                rows.forEachIndexed { i, item ->
                    HomeScamRow(item) { actions.onOpen(item) }
                    if (i < rows.lastIndex) HorizontalDivider(color = SaColors.Line, thickness = 1.dp)
                }
            }
        }
        LinkCard(SaIcons.Warning, "See a test warning", "So you know what to expect", actions.onTestWarning)
    }
}

/** "Viber is quiet · Notifications off? · Check". */
@Composable
fun QuietCard(app: String, onCheck: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.AmberPill)
            .clickable(role = Role.Button, onClick = onCheck).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(SaIcons.Warning, SaColors.AmberPill, SaColors.Amber)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SaText("$app is quiet", style = SaType.RowTitle.copy(lineHeight = TextUnit.Unspecified))
            SaText("Notifications off?", style = SaType.Small.copy(fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified), color = Color(0xFF7A2E0E))
        }
        PillButton("Check", onCheck, small = true)
    }
}

@Composable
private fun HomeScamRow(item: HistoryItem, onOpen: () -> Unit) {
    val colour = item.risk.color
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(role = Role.Button, onClickLabel = "See why", onClick = onOpen).padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = "${item.risk.word.lowercase()} risk, ${item.appLabel}, ${item.time}: ${item.preview}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconTile(SaIcons.Phone, item.risk.pill, colour)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SaText("\"${item.preview}\"", style = SaType.CardTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            SaText("${item.appLabel} · ${item.time}", style = SaType.Small.copy(fontWeight = FontWeight.Bold, lineHeight = 17.55.sp))
        }
        SaText("Why ›", style = SaType.Small.copy(fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified), color = colour)
    }
}

/** Spec, states: "No scams found yet. Scam Alarm is watching 6 apps." */
@Composable
private fun EmptyFinds(apps: Int) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = 16.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(SaShapes.Pill)).background(SaColors.GreenTile), contentAlignment = Alignment.Center) {
            Icon(SaIcons.TickSmall, null, Modifier.size(24.dp), tint = SaColors.Green)
        }
        SaText("No scams found yet.", style = SaType.CardTitle.copy(fontSize = 17.sp, lineHeight = TextUnit.Unspecified))
        SaText(
            if (apps > 0) "Scam Alarm is watching $apps ${if (apps == 1) "app" else "apps"}." else "If one turns up, it will show here.",
            style = SaType.BodyMuted.copy(lineHeight = 19.6.sp), textAlign = TextAlign.Center,
        )
    }
}

// ---- protection off (canvas HomeOff) -----------------------------------------------------

@Composable
private fun OffHome(state: HomeState, actions: HomeActions) {
    HomeFrame(actions.onSettings, top = 16.dp, bottom = {}) {
        StatusLine(Protection.Off)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreenTitle("Scam Alarm is off.", style = SaType.TitleSmall, center = true)
            SaText("We can't warn you about scams right now.", style = SaType.BodyMuted.copy(lineHeight = 19.6.sp), textAlign = TextAlign.Center)
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { OffIllustration() }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.RedPill)
                .border(1.dp, Color(0xFFFDA29B), RoundedCornerShape(SaShapes.Card)).padding(16.dp),
        ) { PillButton("Turn back on", actions.onTurnBackOn, Modifier.fillMaxWidth().heightIn(min = 56.dp)) }
        if (state.guardianName != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconTile(SaIcons.People, SaColors.BlueTile, SaColors.Blue)
                SaText("${state.guardianName} is told if it stays off", Modifier.weight(1f), style = SaType.CardTitle)
            }
        }
        SaText(
            HomeLogic.offLine(state.lastChecked, state.checked, state.found), Modifier.fillMaxWidth(),
            style = SaType.Small.copy(fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified), color = SaColors.Muted2, textAlign = TextAlign.Center,
        )
    }
}
