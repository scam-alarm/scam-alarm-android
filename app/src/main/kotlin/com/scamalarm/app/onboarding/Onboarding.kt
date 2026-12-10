package com.scamalarm.app.onboarding

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.scamalarm.app.links.Browsers
import com.scamalarm.app.settings.AppSettings
import com.scamalarm.app.settings.PersonType
import com.scamalarm.app.settings.Settings
import kotlinx.coroutines.launch

/** Keeps step 1's choices when the phone is turned or the app is put away. */
private val WhoSaver = listSaver<WhoState, Any?>(
    save = { listOf(it.person?.name, it.relative, it.typing, it.typedName) },
    restore = { WhoState((it[0] as String?)?.let(PersonType::valueOf), it[1] as String?, it[2] as Boolean, it[3] as String) },
)

private const val PRIVACY_POLICY = "https://scam-alarm.com/privacy"

/**
 * Onboarding (handoff step 5). Choices are saved on the phone as the person goes, and
 * [Settings.onboardingDone] is set by Done on "You're all set".
 *
 * Wired later: the guardian email is sent in step 7, Get Premium buys in step 9, and web
 * links are checked in step 10 (until then they pass straight to the chosen browser).
 */
@Composable
fun Onboarding(settings: AppSettings, start: Settings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun save(change: (Settings) -> Settings) { scope.launch { settings.update(change) } }

    var page by rememberSaveable { mutableStateOf(Page.Who) }
    var who by rememberSaveable(stateSaver = WhoSaver) {
        val name = start.protectedName
        val chip = name != null && name in OnboardingFlow.RELATIVES
        mutableStateOf(WhoState(start.personType, if (chip) name else null, typing = name != null && !chip, typedName = if (chip) "" else name.orEmpty()))
    }
    var teenAgreed by rememberSaveable { mutableStateOf(start.teenConsentAt != null) }
    var guardianName by rememberSaveable { mutableStateOf(start.guardianName.orEmpty()) }
    var guardianEmail by rememberSaveable { mutableStateOf(start.guardianEmail.orEmpty()) }
    var plan by rememberSaveable { mutableStateOf(Plan.Yearly) }
    var browserPkg by rememberSaveable { mutableStateOf(start.safeLinkBrowser) }

    // Android's own settings pages: read again every time the person comes back to the app.
    var access by remember { mutableStateOf(SystemAccess.read(context)) }
    var isChecker by remember { mutableStateOf(SystemAccess.isLinkChecker(context)) }
    val browsers = remember { Browsers.installed(context) }
    fun refresh() {
        access = SystemAccess.read(context)
        isChecker = SystemAccess.isLinkChecker(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    var askedForNotifications by rememberSaveable { mutableStateOf(false) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    val linkCheckerPrompt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }

    // Save the browser picked by default, so web links have somewhere to go.
    val browser = Browsers.choose(browserPkg, browsers)
    LaunchedEffect(browser?.packageName) {
        if (browser != null && start.safeLinkBrowser == null) settings.update { it.copy(safeLinkBrowser = browser.packageName) }
    }

    fun go(to: Page) { page = to }
    OnboardingFlow.back(page, who.person)?.let { previous -> BackHandler { go(previous) } }

    when (page) {
        Page.Who -> WhoScreen(who, { who = it }) {
            val person = who.person ?: return@WhoScreen
            val name = if (person == PersonType.Relative) who.relativeName else null
            save { it.copy(personType = person, protectedName = name, teenConsentAt = if (person == PersonType.Teen) it.teenConsentAt else null) }
            go(OnboardingFlow.next(Page.Who, person))
        }
        Page.Teen -> TeenScreen(
            agreed = teenAgreed,
            onAgreedChange = { teenAgreed = it },
            onAgree = {
                val now = System.currentTimeMillis()
                save { it.copy(personType = PersonType.Teen, teenConsentAt = now) }
                go(OnboardingFlow.next(Page.Teen, PersonType.Teen))
            },
            // Canvas: back to step 1. Nothing is turned on, so the phone is not checked.
            onDisagree = {
                teenAgreed = false
                who = WhoState()
                save { it.copy(personType = null, protectedName = null, teenConsentAt = null) }
                go(Page.Who)
            },
            onBack = { go(Page.Who) },
        )
        Page.Privacy -> PrivacyScreen(
            onUnderstand = { go(OnboardingFlow.next(Page.Privacy, who.person)) },
            onPolicy = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY))) } },
            onBack = { OnboardingFlow.back(Page.Privacy, who.person)?.let(::go) },
        )
        Page.Access -> AccessScreen(
            access = access,
            showRestrictedHelp = SystemAccess.mayNeedRestrictedSettings,
            onNotificationAccess = { SystemAccess.openNotificationAccess(context) },
            onAppNotifications = {
                val canAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                if (canAsk && !askedForNotifications) {
                    askedForNotifications = true
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    SystemAccess.openAppNotifications(context)
                }
            },
            onOverlay = { SystemAccess.openOverlay(context) },
            onAppInfo = { SystemAccess.openAppInfo(context) },
            onContinue = { if (access.allOn) go(Page.Links) },
            onBack = { go(Page.Privacy) },
        )
        Page.Links -> LinksScreen(
            isChecker = isChecker,
            browser = browser,
            browsers = browsers,
            onSetDefault = {
                val prompt = SystemAccess.linkCheckerRequest(context)
                if (prompt != null) linkCheckerPrompt.launch(prompt) else SystemAccess.openDefaultApps(context)
            },
            onChooseBrowser = { b ->
                browserPkg = b.packageName
                save { it.copy(safeLinkBrowser = b.packageName) }
            },
            onContinue = { go(Page.Guardian) },
            onSkip = { go(Page.Guardian) },
            onBack = { go(Page.Access) },
        )
        Page.Guardian -> GuardianScreen(
            name = guardianName,
            email = guardianEmail,
            onName = { guardianName = it },
            onEmail = { guardianEmail = it },
            onNext = {
                if (OnboardingFlow.guardianComplete(guardianName, guardianEmail)) {
                    val name = guardianName.trim()
                    val email = guardianEmail.trim()
                    save { it.copy(guardianName = name, guardianEmail = email) }
                    go(Page.Premium)
                }
            },
            onBack = { go(Page.Links) },
        )
        // Get Premium moves on without buying until Google Play billing is built (step 9).
        Page.Premium -> PremiumScreen(guardianName.trim(), plan, { plan = it }, { go(Page.Done) }, { go(Page.Done) }, onBack = { go(Page.Guardian) })
        Page.Done -> DoneScreen(guardianName.trim(), protecting = access.notificationAccess) {
            save { it.copy(onboardingDone = true) }
        }
    }
}
