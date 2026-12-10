package com.scamalarm.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.scamalarm.app.ui.components.IconTile
import com.scamalarm.app.ui.components.PillButton
import com.scamalarm.app.ui.components.Risk
import com.scamalarm.app.ui.components.SaIcons
import com.scamalarm.app.ui.components.ScreenTitle
import com.scamalarm.app.ui.components.SourceApp
import com.scamalarm.app.ui.components.TopBar
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.SaShapes
import com.scamalarm.app.ui.theme.SaText
import com.scamalarm.app.ui.theme.SaType
import com.scamalarm.core.Reason
import com.scamalarm.core.ReasonKind

/** One find as the Why screen shows it: Scam Alarm's own copy, never the original message. */
data class WhyData(
    val risk: Risk,
    /** "TODAY 14:32". */
    val time: String,
    val app: SourceApp,
    val appLabel: String,
    val sender: String,
    val preview: String,
    val linkDomains: List<String>,
    val reasons: List<Reason>,
    val maybeCutOff: Boolean,
)

private val Label13 = SaType.LabelWide.copy(lineHeight = TextUnit.Unspecified)

private fun ReasonKind.icon(): ImageVector = when (this) {
    ReasonKind.WebLink -> SaIcons.WebLink
    ReasonKind.Money -> SaIcons.Spark
    ReasonKind.Person -> SaIcons.Person
    ReasonKind.Pressure, ReasonKind.Other -> SaIcons.WarningSmall
}

/** The message with its web link domains underlined (shown as text; nothing here can be tapped). */
fun underlineDomains(text: String, domains: List<String>): AnnotatedString = buildAnnotatedString {
    append(text)
    for (d in domains.filter { it.isNotBlank() }) {
        var at = text.indexOf(d, ignoreCase = true)
        while (at >= 0) {
            addStyle(SpanStyle(textDecoration = TextDecoration.Underline), at, at + d.length)
            at = text.indexOf(d, at + d.length, ignoreCase = true)
        }
    }
}

/**
 * Why this looks like a scam (canvas AlertDetail). "I know this sender" trusts the sender in that
 * app, so their messages are no longer flagged; a banner says so with Undo (spec, states).
 */
@Composable
fun WhyScreen(data: WhyData, trusted: Boolean, onDone: () -> Unit, onTrust: () -> Unit, onUndoTrust: () -> Unit, onBack: () -> Unit) {
    val colour = data.risk.color
    Column(Modifier.fillMaxSize().background(SaColors.Background).systemBarsPadding()) {
        TopBar(onBack = onBack)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val min = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = min).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SaText("${data.risk.word} RISK · ${data.time.uppercase()}", style = Label13, color = colour)
                        ScreenTitle("Why this looks like a scam.")
                    }
                    if (trusted) TrustedBanner(onUndoTrust)
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card)
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            IconTile(data.app.icon, SaColors.Neutral, SaColors.Text2, size = 36.dp, corner = SaShapes.SmallTile, iconSize = 20.dp)
                            val label = if (data.app == SourceApp.Other) data.appLabel.uppercase() else "${data.app.label} MESSAGE"
                            SaText("$label · ${data.sender}", Modifier.weight(1f), style = SaType.Label.copy(lineHeight = TextUnit.Unspecified))
                        }
                        SaText(underlineDomains(data.preview, data.linkDomains), style = SaType.Body.copy(lineHeight = 20.3.sp))
                        if (data.maybeCutOff) {
                            SaText("This may be only the start of the message.", style = SaType.Small)
                        }
                    }
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SaText("WHAT WE SPOTTED", style = Label13)
                        for (r in data.reasons) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                IconTile(r.kind.icon(), data.risk.pill, colour, iconSize = 20.dp)
                                SaText(r.text, Modifier.weight(1f), style = SaType.Body.copy(fontSize = 16.sp, lineHeight = 20.8.sp))
                            }
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PillButton("Done", onDone, Modifier.fillMaxWidth(), tall = true)
                    if (!trusted) OutlineButton("I know this sender", onTrust)
                }
            }
        }
    }
}

@Composable
private fun OutlineButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(SaShapes.Pill))
            .border(2.dp, SaColors.Border, RoundedCornerShape(SaShapes.Pill)).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { SaText(text, style = SaType.ButtonBig.copy(fontSize = 18.sp, lineHeight = 22.sp), textAlign = TextAlign.Center) }
}

/** Spec, states: "You trust this sender now", with Undo. */
@Composable
private fun TrustedBanner(onUndo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.GreenTile).padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(SaIcons.TickSmall, null, Modifier.padding(2.dp), tint = SaColors.Green)
        SaText("You trust this sender now", Modifier.weight(1f), style = SaType.RowTitle, color = SaColors.Green)
        SaText(
            "UNDO",
            Modifier.clip(RoundedCornerShape(SaShapes.Pill)).clickable(role = Role.Button, onClick = onUndo).padding(horizontal = 8.dp, vertical = 8.dp),
            style = SaType.Label.copy(letterSpacing = 0.06.em, lineHeight = TextUnit.Unspecified, fontWeight = FontWeight.Bold), color = SaColors.Green,
        )
    }
}

