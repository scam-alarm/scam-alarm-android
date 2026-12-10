package com.scamalarm.app.ui.components

import com.scamalarm.app.ui.theme.SaText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.SaShapes
import com.scamalarm.app.ui.theme.SaType

// ---- status and counts ------------------------------------------------------------------

enum class Protection { On, Off }

/** "● PROTECTING THIS PHONE" (green) or "● NOT PROTECTING" (red). */
@Composable
fun StatusLine(state: Protection, modifier: Modifier = Modifier, start: Boolean = false) {
    val (color, dot, text) = when (state) {
        Protection.On -> Triple(SaColors.Green, SaColors.GreenDot, "PROTECTING THIS PHONE")
        Protection.Off -> Triple(SaColors.Red, SaColors.Red, "NOT PROTECTING THIS PHONE")
    }
    Row(
        modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(10.dp, if (start) Alignment.Start else Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(SaShapes.Pill)).background(dot))
        SaText(text, style = SaType.LabelWide.copy(letterSpacing = SaType.Label.letterSpacing), color = color)
    }
}

/** Two big numbers: messages checked and scams found (this week). */
@Composable
fun WeekCard(checked: Int, found: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        for ((n, label) in listOf(checked to "MESSAGES CHECKED", found to "SCAMS FOUND")) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SaText("%,d".format(n), style = SaType.Number)
                SaText(label, style = SaType.Label)
            }
        }
    }
}

// ---- apps and messages ------------------------------------------------------------------

/** The apps the canvas shows, with placeholder tiles (real app icons need licensing). */
enum class SourceApp(val label: String, val tile: Color, val icon: ImageVector) {
    WhatsApp("WHATSAPP", SaColors.WhatsApp, SaIcons.Chat),
    Sms("SMS", SaColors.Messages, SaIcons.Chat),
    Gmail("GMAIL", SaColors.Gmail, SaIcons.Mail),
    Messenger("MESSENGER", SaColors.Messenger, SaIcons.Chat),
    Telegram("TELEGRAM", SaColors.Telegram, SaIcons.Send),
    Viber("VIBER", Color(0xFF7360F2), SaIcons.Chat),
    /** Any other app: grey tile; rows show the app's own name. */
    Other("APP", SaColors.Muted2, SaIcons.Chat);

    companion object {
        fun of(packageName: String): SourceApp = when {
            packageName == "com.whatsapp" || packageName == "com.whatsapp.w4b" -> WhatsApp
            packageName == "com.google.android.gm" -> Gmail
            packageName == "com.facebook.orca" -> Messenger
            packageName.startsWith("org.telegram") -> Telegram
            packageName == "com.viber.voip" -> Viber
            packageName == "com.google.android.apps.messaging" || packageName == "com.samsung.android.messaging" ||
                packageName == "com.android.mms" || packageName == "com.android.messaging" -> Sms
            else -> Other
        }
    }
}

enum class Risk(val word: String, val color: Color, val pill: Color) {
    High("HIGH", SaColors.Red, SaColors.RedPill),
    Medium("MEDIUM", SaColors.Amber, SaColors.AmberPill),
}

/** One row in History: app tile, the start of the message, app and time, risk pill. */
@Composable
fun ScamRow(app: SourceApp, preview: String, `when`: String, risk: Risk, onClick: () -> Unit, divider: Boolean = true, appLabel: String = app.label) {
    Column {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp)
                .semantics(mergeDescendants = true) { contentDescription = "${risk.word.lowercase()} risk, ${appLabel.lowercase()}, ${`when`}: $preview" },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconTile(app.icon, app.tile, Color.White, size = 36.dp, corner = SaShapes.SmallTile, iconSize = 20.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                SaText("\"$preview\"", style = SaType.RowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                SaText("${appLabel.uppercase()} · ${`when`.uppercase()}", style = SaType.Label.copy(fontWeight = null))
            }
            Pill(risk.word, risk.pill, risk.color)
        }
        if (divider) HorizontalDivider(color = SaColors.Line, thickness = 1.dp)
    }
}

/** The message inside a warning: app tile, "SMS MESSAGE · sender", first line of the text. */
@Composable
fun MessageCard(app: SourceApp, sender: String, preview: String, modifier: Modifier = Modifier, label: String = "${app.label} MESSAGE", lines: Int = 1) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SaColors.Card).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(app.icon, SaColors.Neutral, SaColors.Text2, size = 46.dp, iconSize = 24.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SaText("${label.uppercase()} · $sender", style = SaType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            SaText(preview, style = SaType.Body, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The whole message under a coloured app tile, as the canvas WhatsApp panel shows it. */
@Composable
fun FullMessageCard(app: SourceApp, sender: String, text: String, label: String, lines: Int, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(SaColors.Card).padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(app.icon, app.tile, Color.White, size = 36.dp, iconSize = 20.dp, corner = 10.dp)
            SaText("${label.uppercase()} · $sender", style = SaType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        SaText(text, style = SaType.Body, maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

// ---- warnings ---------------------------------------------------------------------------

/**
 * High risk: the coloured panel over the bottom of the screen. Red by default; the canvas
 * keeps the colour adjustable (warnColor).
 */
@Composable
fun WarningPanel(
    time: String,
    app: SourceApp,
    sender: String,
    preview: String,
    onOk: () -> Unit,
    onWhy: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = SaColors.Red,
    /** "SMS MESSAGE", "WHATSAPP" or the app's own name for other apps. */
    label: String = "${app.label} MESSAGE",
    /** The canvas shows one line for a text, the whole message for WhatsApp. */
    previewLines: Int = 1,
) {
    Column(
        // At least the canvas height (422); grows if the phone's text is large.
        modifier.fillMaxWidth().heightIn(min = 422.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(topStart = SaShapes.Sheet, topEnd = SaShapes.Sheet)).background(color)
            .semantics { liveRegion = LiveRegionMode.Assertive },
    ) {
        Row(
            Modifier.fillMaxWidth().height(68.dp).background(SaColors.Card).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Logo(height = 34.dp)
            Box(Modifier.weight(1f))
            SaText("HIGH RISK · $time", style = SaType.LabelWide, color = color)
        }
        Column(Modifier.weight(1f).padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ScreenTitle("Looks like a scam.", style = SaType.Title.copy(color = Color.White))
            if (previewLines > 1) FullMessageCard(app, sender, preview, label, previewLines)
            else MessageCard(app, sender, preview, label = label, lines = previewLines)
            Column(Modifier.padding(start = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (line in listOf("DON'T TAP LINKS", "DON'T REPLY", "DON'T PAY")) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(SaIcons.Cross, null, Modifier.size(14.dp), tint = Color.White)
                        SaText(line, style = SaType.Label.copy(fontSize = SaType.Body.fontSize, lineHeight = SaType.Body.lineHeight), color = Color.White)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("OK", onOk, Modifier.weight(1f), tall = true)
                PillButton("Why?", onWhy, kind = ButtonKind.OnColour, tall = true, trailing = SaIcons.Chevron)
            }
        }
    }
}

/** Medium risk: the heads-up card at the top of the screen. */
@Composable
fun HeadsUpWarning(time: String, title: String, body: String, onWhy: () -> Unit, onOk: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().shadow(14.dp, RoundedCornerShape(SaShapes.Banner)).clip(RoundedCornerShape(SaShapes.Banner))
            .background(SaColors.Card).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(SaIcons.Warning, SaColors.AmberTile, Color.White, size = 28.dp, corner = 8.dp, iconSize = 16.dp)
            SaText("SCAM ALARM · ${time.uppercase()}", Modifier.weight(1f), style = SaType.Label)
            SaText(Risk.Medium.word, style = SaType.Label, color = SaColors.Amber)
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SaText(title, style = SaType.CardTitle.copy(fontSize = SaType.Button.fontSize.times(1.125f)))
            SaText(body, style = SaType.BodyMuted.copy(color = SaColors.Text2))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillButton("Why?", onWhy, Modifier.weight(1f))
            PillButton("OK", onOk, Modifier.weight(1f), kind = ButtonKind.Soft)
        }
    }
}

// ---- onboarding and plans ---------------------------------------------------------------

/** One "turn this on" task: grey when done, outlined with an Open button when it's next. */
@Composable
fun TaskCard(icon: ImageVector, title: String, hint: String?, done: Boolean, current: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card)
            .then(if (current && !done) Modifier.border(2.dp, SaColors.Text, RoundedCornerShape(SaShapes.Card)).padding(2.dp) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (done) IconTile(icon, SaColors.GreenTile, SaColors.Green) else IconTile(icon, SaColors.AmberPill, SaColors.Amber)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SaText(title, style = SaType.CardTitle)
            if (!done && hint != null) SaText(hint, style = SaType.Small.copy(fontWeight = SaType.Label.fontWeight))
        }
        if (done) Pill("DONE", SaColors.GreenTile, SaColors.Green)
        else PillButton("Open", onOpen, small = true)
    }
}

/** A plan choice: Yearly / Monthly. */
@Composable
fun PlanRow(name: String, detail: String, price: String, selected: Boolean, onSelect: () -> Unit, badge: String? = null) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).selectedOutline(selected)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect).padding(horizontal = 18.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioDot(selected)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SaText(name, style = SaType.CardTitle.copy(fontSize = SaType.Button.fontSize.times(1.0625f)))
                if (badge != null) Pill(badge, SaColors.GreenPill, SaColors.Green)
            }
            SaText(detail, style = SaType.Label.copy(fontWeight = null))
        }
        SaText(price, style = SaType.CardTitle.copy(fontSize = SaType.Button.fontSize.times(1.0625f)))
    }
}

/** "Sarah gets a weekly summary · ALERT HER INSTANTLY →". Names the guardian, never "your guardian". */
@Composable
fun GuardianCard(name: String, line: String, action: String?, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(SaShapes.Pill)).background(SaColors.BlueSoft), contentAlignment = Alignment.Center) {
            SaText(name.take(1).uppercase(), style = SaType.CardTitle.copy(fontSize = SaType.Button.fontSize.times(1.0625f)), color = SaColors.Blue)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SaText(line, style = SaType.RowTitle.copy(fontSize = SaType.BodyMuted.fontSize))
            if (action != null) SaText("$action →", Modifier.clickable(role = Role.Button, onClick = onAction), style = SaType.Label, color = SaColors.Amber)
        }
    }
}

// ---- spot illustration ------------------------------------------------------------------

/** The calm shield with a tick over a phone (Home). Drawn, so it stays sharp at any size. */
@Composable
fun ShieldIllustration(modifier: Modifier = Modifier, ok: Boolean = true) {
    Canvas(modifier.width(240.dp).height(150.dp).semantics { contentDescription = "A calm shield with a tick watching over a phone" }) {
        val s = size.height / 300f
        val ox = (size.width - 480f * s) / 2f
        fun p(x: Float, y: Float) = Offset(ox + x * s, y * s)
        val line = Stroke(width = 3f * s, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val ink = SaColors.Text
        drawCircle(SaColors.IllustrationBg, 128f * s, p(240f, 150f))
        // phone
        val phone = androidx.compose.ui.geometry.RoundRect(ox + 108f * s, 96f * s, ox + 192f * s, 226f * s, androidx.compose.ui.geometry.CornerRadius(14f * s))
        drawPath(Path().apply { addRoundRect(phone) }, Color.White)
        drawPath(Path().apply { addRoundRect(phone) }, ink, style = line)
        drawCircle(ink, 4f * s, p(150f, 206f))
        // shield
        val shield = Path().apply {
            moveTo(p(240f, 56f).x, p(240f, 56f).y); lineTo(p(318f, 84f).x, p(318f, 84f).y); lineTo(p(318f, 150f).x, p(318f, 150f).y)
            cubicTo(p(318f, 200f).x, p(318f, 200f).y, p(284f, 228f).x, p(284f, 228f).y, p(240f, 246f).x, p(240f, 246f).y)
            cubicTo(p(196f, 228f).x, p(196f, 228f).y, p(162f, 200f).x, p(162f, 200f).y, p(162f, 150f).x, p(162f, 150f).y)
            lineTo(p(162f, 84f).x, p(162f, 84f).y); close()
        }
        drawPath(shield, if (ok) SaColors.Shield else SaColors.Border)
        drawPath(shield, ink, style = line)
        val tick = Path().apply { moveTo(p(208f, 150f).x, p(208f, 150f).y); lineTo(p(230f, 172f).x, p(230f, 172f).y); lineTo(p(270f, 126f).x, p(270f, 126f).y) }
        drawPath(tick, ink, style = Stroke(6f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        // sparkles and the status dot
        for ((a, b) in listOf(p(340f, 70f) to p(352f, 60f), p(350f, 110f) to p(366f, 110f), p(332f, 44f) to p(336f, 30f))) {
            drawLine(ink, a, b, 2.5f * s, StrokeCap.Round)
        }
        drawCircle(if (ok) SaColors.GreenDot else SaColors.Red, 12f * s, p(108f, 96f))
    }
}
