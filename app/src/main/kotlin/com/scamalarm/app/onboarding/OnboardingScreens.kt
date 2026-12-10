@file:OptIn(ExperimentalLayoutApi::class)

package com.scamalarm.app.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.scamalarm.app.links.Browser
import com.scamalarm.app.settings.PersonType
import com.scamalarm.app.ui.components.ButtonKind
import com.scamalarm.app.ui.components.IconTile
import com.scamalarm.app.ui.components.NotificationsIllustration
import com.scamalarm.app.ui.components.Pill
import com.scamalarm.app.ui.components.PillButton
import com.scamalarm.app.ui.components.PlanRow
import com.scamalarm.app.ui.components.RadioDot
import com.scamalarm.app.ui.components.SaIcons
import com.scamalarm.app.ui.components.ScreenTitle
import com.scamalarm.app.ui.components.StepDots
import com.scamalarm.app.ui.components.TaskCard
import com.scamalarm.app.ui.components.TopBar
import com.scamalarm.app.ui.components.WebLinkIllustration
import com.scamalarm.app.ui.components.selectedOutline
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.SaShapes
import com.scamalarm.app.ui.theme.SaText
import com.scamalarm.app.ui.theme.SaType

/** Text styles only the onboarding screens use (canvas Onboard*). */
private object OnType {
    val Option = SaType.Body.copy(fontSize = 18.sp, lineHeight = TextUnit.Unspecified, fontWeight = FontWeight.Bold)
    val OptionSub = SaType.Label.copy(fontWeight = FontWeight.Normal, lineHeight = TextUnit.Unspecified)
    val Section = SaType.Label.copy(letterSpacing = 0.06.em, lineHeight = TextUnit.Unspecified)
    val Item = SaType.Body.copy(lineHeight = 21.sp)
    val ItemBig = SaType.Body.copy(fontSize = 16.sp, lineHeight = 22.4.sp)
    val Note = SaType.BodyMuted.copy(lineHeight = 20.3.sp)
    val Lead = SaType.Body.copy(lineHeight = 21.75.sp, color = SaColors.Text2)
    val Sub = SaType.BodyMuted.copy(lineHeight = 19.6.sp)
    val TextLink = SaType.LabelWide.copy(letterSpacing = 0.04.em, lineHeight = TextUnit.Unspecified)
    val Chip = SaType.Body.copy(fontWeight = FontWeight.Bold, lineHeight = TextUnit.Unspecified)
    val Input = SaType.Body.copy(fontSize = 18.sp, lineHeight = TextUnit.Unspecified)
    val CardTitle = SaType.CardTitle
    val DoneTitle = SaType.Title.copy(fontSize = 34.sp, lineHeight = 37.4.sp)
    val DoneBody = SaType.Body.copy(fontSize = 16.sp, lineHeight = 23.2.sp, color = SaColors.Text2)
}

// ---- frame and small parts --------------------------------------------------------------

/**
 * An onboarding screen: top bar, then the content at the top and the buttons at the bottom.
 * Scrolls when the phone's text is large or the keyboard is up.
 */
@Composable
fun OnboardFrame(
    onBack: (() -> Unit)?,
    top: Dp,
    gap: Dp,
    bottom: Dp = 28.dp,
    footerGap: Dp = 14.dp,
    footer: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(SaColors.Background).systemBarsPadding().imePadding()) {
        TopBar(onBack = onBack)
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val min = maxHeight
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = min)
                    .padding(start = 20.dp, end = 20.dp, top = top, bottom = bottom),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(gap), content = content)
                Column(
                    Modifier.fillMaxWidth().padding(top = gap),
                    verticalArrangement = Arrangement.spacedBy(footerGap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = footer,
                )
            }
        }
    }
}

/** Upper-case text button under the main button ("I DON'T AGREE", "SKIP FOR NOW"). 48dp tall to be easy to tap. */
@Composable
private fun TextLink(text: String, onClick: () -> Unit, underline: Boolean = true) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(SaShapes.Pill)).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { SaText(text, style = if (underline) OnType.TextLink.copy(textDecoration = TextDecoration.Underline) else OnType.TextLink, textAlign = TextAlign.Center) }
}

/** Ticked line in a list. */
@Composable
private fun TickLine(text: String, style: androidx.compose.ui.text.TextStyle = OnType.Item, icon: ImageVector = SaIcons.TickSmall, tint: Color = SaColors.Blue, iconSize: Dp = 18.dp, gap: Dp = 12.dp, iconTop: Dp = 2.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.padding(top = iconTop).size(iconSize), tint = tint)
        SaText(text, Modifier.weight(1f), style = style)
    }
}

@Composable
private fun WhiteCard(modifier: Modifier = Modifier, padH: Dp = 16.dp, padV: Dp = 16.dp, gap: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = padH, vertical = padV),
        verticalArrangement = Arrangement.spacedBy(gap),
        content = content,
    )
}

/** "STEP 2 OF 5" and the title under it. */
@Composable
private fun StepHeader(step: Int, title: String, lead: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        StepDots(step, OnboardingFlow.STEPS)
        ScreenTitle(title)
        if (lead != null) SaText(lead, style = OnType.Lead)
    }
}

/** Centred title and line, under an illustration (steps 3 and 4). */
@Composable
private fun CentredTitle(title: String, line: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ScreenTitle(title, style = SaType.TitleSmall, center = true)
        SaText(line, style = OnType.Sub, textAlign = TextAlign.Center)
    }
}

/** Text box styled like the canvas: 60dp tall, grey border that turns dark while typing. */
@Composable
fun SaTextField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value, onChange,
        modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
        textStyle = OnType.Input,
        singleLine = true,
        keyboardOptions = keyboard,
        cursorBrush = SolidColor(SaColors.Text),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp)).background(SaColors.Card)
                    .border(2.dp, if (focused) SaColors.Text else SaColors.Border, RoundedCornerShape(16.dp)).padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) { inner() }
        },
    )
}

@Composable
private fun LabelledField(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardOptions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SaText(label, style = OnType.Section)
        SaTextField(value, onChange, label.lowercase().replaceFirstChar { it.uppercase() }, keyboard = keyboard)
    }
}

// ---- 1 Who uses this phone --------------------------------------------------------------

/** What step 1 shows. [relative] is a chip ("Mum") or, when [typing], the typed name. */
data class WhoState(
    val person: PersonType? = null,
    val relative: String? = null,
    val typing: Boolean = false,
    val typedName: String = "",
) {
    val relativeName: String? get() = if (typing) typedName.trim().ifBlank { null } else relative
    val complete: Boolean get() = OnboardingFlow.whoComplete(person, relativeName)
}

@Composable
private fun OptionCard(title: String, sub: String?, selected: Boolean, onClick: () -> Unit, extra: (@Composable ColumnScope.() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).selectedOutline(selected)
            .padding(horizontal = 20.dp, vertical = if (extra != null) 18.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Row(
            Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SaText(title, style = OnType.Option)
                if (sub != null) SaText(sub, style = OnType.OptionSub)
            }
            RadioDot(selected)
        }
        if (extra != null) extra()
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(SaShapes.Pill)).background(if (selected) SaColors.Text else SaColors.Card)
            .border(2.dp, if (selected) SaColors.Text else SaColors.Border, RoundedCornerShape(SaShapes.Pill))
            .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) { SaText(text, style = OnType.Chip, color = if (selected) SaColors.Card else SaColors.Text) }
}

@Composable
fun WhoScreen(state: WhoState, onChange: (WhoState) -> Unit, onNext: () -> Unit) {
    OnboardFrame(
        onBack = null, top = 28.dp, gap = 18.dp,
        footer = { PillButton("Next", onNext, Modifier.fillMaxWidth(), kind = if (state.complete) ButtonKind.Dark else ButtonKind.Disabled, tall = true) },
    ) {
        StepHeader(1, "Who uses this phone?")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OptionCard("Me", null, state.person == PersonType.Me, { onChange(state.copy(person = PersonType.Me)) })
            val relative = state.person == PersonType.Relative
            OptionCard(
                "An older relative", "MUM, DAD, GRANDPARENT", relative, { onChange(state.copy(person = PersonType.Relative)) },
                extra = if (!relative) null else {
                    {
                        HorizontalDivider(color = SaColors.Line, thickness = 1.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SaText("WHO IS IT?", style = OnType.Section)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (name in OnboardingFlow.RELATIVES) {
                                    Chip(name, !state.typing && state.relative == name) { onChange(state.copy(relative = name, typing = false)) }
                                }
                                Chip("Type a name", state.typing) { onChange(state.copy(typing = true)) }
                            }
                            if (state.typing) {
                                SaTextField(
                                    state.typedName, { onChange(state.copy(typedName = it.take(40))) }, "Their name",
                                    keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                                )
                            }
                        }
                    }
                },
            )
            OptionCard("A teenager", "13 - 17 years", state.person == PersonType.Teen, { onChange(state.copy(person = PersonType.Teen)) })
        }
    }
}

// ---- 1b Teen consent ----------------------------------------------------------------------

@Composable
fun TeenScreen(agreed: Boolean, onAgreedChange: (Boolean) -> Unit, onAgree: () -> Unit, onDisagree: () -> Unit, onBack: () -> Unit) {
    OnboardFrame(
        onBack = onBack, top = 24.dp, gap = 16.dp, bottom = 14.dp, footerGap = 0.dp,
        footer = {
            PillButton("I agree", onAgree, Modifier.fillMaxWidth(), kind = if (agreed) ButtonKind.Dark else ButtonKind.Disabled, tall = true)
            TextLink("I DON'T AGREE", onDisagree)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.clip(RoundedCornerShape(SaShapes.Pill)).background(SaColors.Text).padding(horizontal = 12.dp, vertical = 6.dp)) {
                SaText("FOR THE TEENAGER TO READ", style = OnType.Section, color = SaColors.Card)
            }
            ScreenTitle("Here's what Scam Alarm does.")
        }
        WhiteCard {
            SaText("WE DO", style = OnType.Section, color = SaColors.Muted2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TickLine("Check your messages for scams, on this phone")
                TickLine("Warn you if something looks like a scam")
                // Canvas says "your guardian"; the copy rule forbids it and no name is known yet (Jon, 10 Dec 2026).
                TickLine("Tell a family member when we find a scam")
            }
        }
        WhiteCard {
            SaText("WE NEVER", style = OnType.Section, color = SaColors.Muted2)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TickLine("Show anyone your chats", icon = SaIcons.CrossSmall, tint = SaColors.Chevron, iconTop = 3.dp)
                TickLine("Look at your photos, calls or browsing", icon = SaIcons.CrossSmall, tint = SaColors.Chevron, iconTop = 3.dp)
            }
        }
        Row(
            Modifier.fillMaxWidth().toggleable(agreed, role = Role.Checkbox, onValueChange = onAgreedChange).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(28.dp).clip(RoundedCornerShape(8.dp))
                    .then(if (agreed) Modifier.background(SaColors.Text) else Modifier.background(SaColors.Card).border(2.dp, SaColors.Chevron, RoundedCornerShape(8.dp))),
                contentAlignment = Alignment.Center,
            ) { if (agreed) Icon(SaIcons.TickSmall, null, Modifier.size(16.dp), tint = Color.White) }
            SaText("I've read this and I'm OK with it", Modifier.weight(1f), style = OnType.Item)
        }
    }
}

// ---- 2 Privacy ----------------------------------------------------------------------------

@Composable
fun PrivacyScreen(onUnderstand: () -> Unit, onPolicy: () -> Unit, onBack: () -> Unit) {
    OnboardFrame(
        onBack = onBack, top = 28.dp, gap = 18.dp, bottom = 14.dp, footerGap = 0.dp,
        footer = {
            PillButton("I understand", onUnderstand, Modifier.fillMaxWidth(), tall = true)
            TextLink("READ PRIVACY POLICY", onPolicy)
        },
    ) {
        StepHeader(2, "Your messages stay on this phone.")
        WhiteCard(padV = 18.dp, gap = 16.dp) {
            TickLine("We check messages here, on the phone.", style = OnType.ItemBig)
            TickLine("We never keep or read your messages.", style = OnType.ItemBig)
            TickLine("If we find a scam, a family member gets a short alert.", style = OnType.ItemBig)
        }
        Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(SaIcons.Info, null, Modifier.padding(top = 1.dp).size(20.dp), tint = SaColors.Muted)
            SaText("Next, Android will ask to let Scam Alarm see your notifications. That's how we spot scams.", Modifier.weight(1f), style = OnType.Note)
        }
    }
}

// ---- 3 Turn on 3 things -------------------------------------------------------------------

@Composable
fun AccessScreen(
    access: AccessState,
    showRestrictedHelp: Boolean,
    onNotificationAccess: () -> Unit,
    onAppNotifications: () -> Unit,
    onOverlay: () -> Unit,
    onAppInfo: () -> Unit,
    onContinue: () -> Unit,
    onBack: () -> Unit,
    helpOpen: Boolean = false,
) {
    var open by remember { mutableStateOf(helpOpen) }
    OnboardFrame(
        onBack = onBack, top = 16.dp, gap = 14.dp, bottom = 24.dp, footerGap = 8.dp,
        footer = {
            PillButton("Continue", onContinue, Modifier.fillMaxWidth(), kind = if (access.allOn) ButtonKind.Dark else ButtonKind.Disabled, tall = true)
            if (!access.allOn) SaText("DO ALL 3 TO CONTINUE", style = OnType.TextLink)
        },
    ) {
        StepDots(3, OnboardingFlow.STEPS)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { NotificationsIllustration() }
        CentredTitle("Turn on 3 things.", "So we can warn you the moment a scam arrives.")
        val tasks = listOf(access.notificationAccess, access.appNotifications, access.overlay)
        val current = tasks.indexOfFirst { !it }
        TaskCard(SaIcons.Bell, "See notifications", if (current == 0) "So we can spot scams in messages" else null, access.notificationAccess, current == 0, onNotificationAccess)
        if (showRestrictedHelp && !access.notificationAccess) RestrictedHelp(open, { open = !open }, onAppInfo)
        TaskCard(SaIcons.Phone, "Keep app notifications on", if (current == 1) "So our warnings reach you" else null, access.appNotifications, current == 1, onAppNotifications)
        TaskCard(SaIcons.Shield, "Show warnings over other apps", if (current == 2) "Even when you are in another app" else null, access.overlay, current == 2, onOverlay)
    }
}

/**
 * Android 13+ greys out the notification access switch for apps installed outside Google Play
 * until "Allow restricted settings" is turned on (handoff, risks). Not on the canvas: Jon chose
 * a small help line under the task (10 Dec 2026).
 */
@Composable
private fun RestrictedHelp(open: Boolean, onToggle: () -> Unit, onAppInfo: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(SaShapes.Pill)).clickable(role = Role.Button, onClick = onToggle).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(SaIcons.Info, null, Modifier.size(18.dp), tint = SaColors.Muted)
            SaText("SWITCH GREYED OUT?", style = OnType.TextLink)
        }
        if (open) {
            WhiteCard(gap = 12.dp, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                SaText("If the switch is greyed out", style = OnType.CardTitle)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((i, line) in listOf(
                        "Tap Open App info below.",
                        "Tap the three dots at the top right.",
                        "Tap Allow restricted settings.",
                        "Come back here and tap Open again.",
                    ).withIndex()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            SaText("${i + 1}.", style = OnType.Item.copy(fontWeight = FontWeight.Bold))
                            SaText(line, Modifier.weight(1f), style = OnType.Item)
                        }
                    }
                }
                PillButton("Open App info", onAppInfo, Modifier.fillMaxWidth(), kind = ButtonKind.Soft)
            }
        }
    }
}

// ---- 4 Web link checker -------------------------------------------------------------------

@Composable
fun LinksScreen(
    isChecker: Boolean,
    browser: Browser?,
    browsers: List<Browser>,
    onSetDefault: () -> Unit,
    onChooseBrowser: (Browser) -> Unit,
    onContinue: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    OnboardFrame(
        onBack = onBack, top = 16.dp, gap = 14.dp, bottom = 20.dp, footerGap = 2.dp,
        footer = {
            PillButton("Continue", onContinue, Modifier.fillMaxWidth(), tall = true)
            if (!isChecker) TextLink("SKIP FOR NOW", onSkip, underline = false)
        },
    ) {
        StepDots(4, OnboardingFlow.STEPS)
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { WebLinkIllustration() }
        CentredTitle("Check web links before they open.", "Safe web links open as normal.")
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card)
                .then(if (!isChecker) Modifier.border(2.dp, SaColors.Text, RoundedCornerShape(SaShapes.Card)).padding(2.dp) else Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(SaIcons.WebLink, SaColors.BlueTile, SaColors.Blue)
                SaText("Make Scam Alarm your web link checker", Modifier.weight(1f), style = OnType.CardTitle)
                if (isChecker) Pill("DONE", SaColors.GreenTile, SaColors.Green)
            }
            if (!isChecker) {
                PillButton("Set as default", onSetDefault, Modifier.fillMaxWidth().heightIn(min = 52.dp))
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Choose a browser", onClick = { picking = !picking }).padding(vertical = 10.dp).heightIn(min = 64.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconTile(SaIcons.Compass, SaColors.BlueTile, SaColors.Blue)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SaText("Open safe web links in", style = OnType.CardTitle)
                    SaText(browser?.label ?: "No browser found", style = SaType.Small.copy(fontWeight = FontWeight.Bold, lineHeight = 17.55.sp))
                }
                Icon(SaIcons.Chevron, null, Modifier.size(18.dp), tint = SaColors.Chevron)
            }
            if (picking) {
                for (b in browsers) {
                    HorizontalDivider(color = SaColors.Line, thickness = 1.dp)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .selectable(b == browser, role = Role.RadioButton, onClick = { onChooseBrowser(b); picking = false }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SaText(b.label, Modifier.weight(1f), style = SaType.Body)
                        RadioDot(b == browser)
                    }
                }
            }
        }
    }
}

// ---- 5 Guardian -----------------------------------------------------------------------------

@Composable
fun GuardianScreen(name: String, email: String, onName: (String) -> Unit, onEmail: (String) -> Unit, onNext: () -> Unit, onBack: () -> Unit) {
    val ready = OnboardingFlow.guardianComplete(name, email)
    OnboardFrame(
        onBack = onBack, top = 24.dp, gap = 18.dp,
        footer = { PillButton("Next", onNext, Modifier.fillMaxWidth(), kind = if (ready) ButtonKind.Dark else ButtonKind.Disabled, tall = true) },
    ) {
        StepHeader(5, "Who should we tell?", "Someone you trust can keep an eye out too.")
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            LabelledField("THEIR NAME", name, { onName(it.take(40)) }, KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next))
            LabelledField("THEIR EMAIL", email, { onEmail(it.take(120).trim()) }, KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false, imeAction = ImeAction.Done))
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(horizontal = 16.dp, vertical = 6.dp)) {
            FeatureRow(SaIcons.TickSmall, SaColors.Blue, "Weekly scam summary", "FREE", SaColors.Green)
            HorizontalDivider(color = SaColors.Line, thickness = 1.dp)
            FeatureRow(SaIcons.Lock, SaColors.Amber, "Instant scam alerts", "PREMIUM", SaColors.Amber)
        }
    }
}

@Composable
private fun FeatureRow(icon: ImageVector, tint: Color, text: String, tag: String, tagColor: Color) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, Modifier.size(16.dp), tint = tint)
        SaText(text, Modifier.weight(1f), style = SaType.Body.copy(lineHeight = TextUnit.Unspecified))
        SaText(tag, style = OnType.Section, color = tagColor)
    }
}

// ---- Premium ------------------------------------------------------------------------------

enum class Plan { Yearly, Monthly }

@Composable
fun PremiumScreen(guardianName: String, plan: Plan, onPlan: (Plan) -> Unit, onGetPremium: () -> Unit, onNotNow: () -> Unit, onBack: () -> Unit) {
    OnboardFrame(
        onBack = onBack, top = 24.dp, gap = 16.dp, bottom = 14.dp, footerGap = 0.dp,
        footer = {
            PillButton("Get Premium", onGetPremium, Modifier.fillMaxWidth(), tall = true)
            TextLink("NOT NOW, WEEKLY SUMMARY ONLY", onNotNow)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SaText("PREMIUM", style = SaType.LabelWide.copy(lineHeight = TextUnit.Unspecified), color = SaColors.Amber)
            ScreenTitle("Alert $guardianName the moment we find a scam.")
        }
        Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val item = OnType.Item.copy(color = SaColors.Text2)
            TickLine("Instant alert by phone notification and email", item, iconSize = 16.dp, gap = 10.dp)
            TickLine("$guardianName can step in before money is lost", item, iconSize = 16.dp, gap = 10.dp)
            // Canvas: "Scam links". Copy rule: say "web link".
            TickLine("Scam web links wait for $guardianName's OK", item, iconSize = 16.dp, gap = 10.dp)
            TickLine("Weekly summary included", item, iconSize = 16.dp, gap = 10.dp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PlanRow("Yearly", "£2.92 A MONTH", "£34.99", plan == Plan.Yearly, { onPlan(Plan.Yearly) }, badge = "SAVE 27%")
            PlanRow("Monthly", "CANCEL ANY TIME", "£3.99", plan == Plan.Monthly, { onPlan(Plan.Monthly) })
        }
    }
}

// ---- All set ------------------------------------------------------------------------------

@Composable
fun DoneScreen(guardianName: String, protecting: Boolean, onDone: () -> Unit) {
    OnboardFrame(
        onBack = null, top = 40.dp, gap = 18.dp,
        footer = { PillButton("Done", onDone, Modifier.fillMaxWidth(), tall = true) },
    ) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(SaShapes.Pill)).background(SaColors.GreenDot), contentAlignment = Alignment.Center) {
            Icon(SaIcons.TickSmall, null, Modifier.size(36.dp), tint = Color.White)
        }
        Row(
            Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(SaShapes.Pill)).background(if (protecting) SaColors.GreenDot else SaColors.Red))
            SaText(
                if (protecting) "PROTECTING THIS PHONE" else "NOT PROTECTING THIS PHONE",
                style = OnType.TextLink, color = if (protecting) SaColors.Green else SaColors.Red,
            )
        }
        ScreenTitle("You're all set.", style = OnType.DoneTitle)
        SaText("Use your phone as normal. We'll warn you if a message looks like a scam.", style = OnType.DoneBody)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(SaShapes.Card)).background(SaColors.Card).padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            IconTile(SaIcons.Envelope, SaColors.BlueSoft, SaColors.Blue, iconSize = 20.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SaText("WAITING FOR ${guardianName.uppercase()}", style = OnType.Section, color = SaColors.Amber)
                // Canvas: "Ask her". The guardian may not be a woman, so "them".
                SaText("We've emailed $guardianName. Ask them to tap the link to confirm.", style = OnType.Item)
            }
        }
    }
}
