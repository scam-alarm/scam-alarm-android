package com.scamalarm.app.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scamalarm.app.apps.CoveredApp
import com.scamalarm.app.apps.CoveredApps
import com.scamalarm.app.ui.components.CoveredIllustration
import com.scamalarm.app.ui.components.IconTile
import com.scamalarm.app.ui.components.Pill
import com.scamalarm.app.ui.components.PillButton
import com.scamalarm.app.ui.components.SaIcons
import com.scamalarm.app.ui.components.ScreenTitle
import com.scamalarm.app.ui.components.SourceApp
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.SaShapes
import com.scamalarm.app.ui.theme.SaText
import com.scamalarm.app.ui.theme.SaType

/**
 * Covered apps (canvas CoveredApps). Every app's notifications are checked; this shows the main
 * ones and flags any that has been silent for about 2 weeks. Check opens that app's settings.
 */
@Composable
fun CoveredAppsScreen(apps: List<CoveredApp>, now: Long, onCheck: (CoveredApp) -> Unit, onBack: () -> Unit) {
    ScreenFrame(onBack = onBack) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CoveredIllustration() }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ScreenTitle("Covered apps.", style = SaType.TitleSmall, center = true)
            SaText("We check any app with notifications on.", style = SaType.BodyMuted.copy(lineHeight = 19.6.sp), textAlign = TextAlign.Center)
        }
        apps.firstOrNull { it.quiet }?.let { quiet ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.AmberPill)
                    .border(1.dp, Color(0xFFFEC84B), RoundedCornerShape(SaShapes.Card)).padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(SaIcons.Warning, SaColors.AmberPill, SaColors.Amber)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SaText("${quiet.label} is quiet", style = SaType.CardTitle.copy(lineHeight = TextUnit.Unspecified))
                        val days = CoveredApps.quietDays(quiet, now)
                        SaText("Nothing for $days days. Notifications off?", style = SaType.Small.copy(fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified), color = Color(0xFF7A2E0E))
                    }
                }
                PillButton("Open ${quiet.label} settings", { onCheck(quiet) }, Modifier.fillMaxWidth(), trailing = null)
            }
        }
        if (apps.isEmpty()) {
            SaText("We'll list apps here once they show a message.", Modifier.fillMaxWidth(), style = SaType.BodyMuted, textAlign = TextAlign.Center)
        } else {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = 16.dp)) {
                apps.forEachIndexed { i, app ->
                    AppRow(app, now) { onCheck(app) }
                    if (i < apps.lastIndex) HorizontalDivider(color = SaColors.Line, thickness = 1.dp)
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: CoveredApp, now: Long, onCheck: () -> Unit) {
    val tile = SourceApp.of(app.packageName).tile
    Row(
        Modifier.fillMaxWidth().then(if (app.quiet) Modifier.clickable(role = Role.Button, onClickLabel = "Check ${app.label}", onClick = onCheck) else Modifier)
            .padding(vertical = 8.dp).heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Placeholder tiles until real app icons are licensed (canvas).
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(SaShapes.Tile)).background(tile))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SaText(app.label, style = SaType.CardTitle.copy(lineHeight = TextUnit.Unspecified))
            SaText(CoveredApps.lastSeenText(app.lastSeenAt, now), style = SaType.Small.copy(fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified))
        }
        when {
            app.quiet -> Pill("CHECK", SaColors.AmberPill, SaColors.Amber)
            app.lastSeenAt != null -> Pill("OK", SaColors.GreenTile, SaColors.Green)
        }
    }
}
