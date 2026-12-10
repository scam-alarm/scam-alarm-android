package com.scamalarm.app.ui.shell

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.scamalarm.app.AppGraph
import com.scamalarm.app.apps.CoveredApps
import com.scamalarm.app.data.AlertEntity
import com.scamalarm.app.data.RoomPipelineStore
import com.scamalarm.app.data.TrustedSender
import com.scamalarm.app.onboarding.Onboarding
import com.scamalarm.app.onboarding.SystemAccess
import com.scamalarm.app.ui.components.Risk
import com.scamalarm.app.ui.components.SourceApp
import com.scamalarm.app.ui.theme.SaColors
import com.scamalarm.app.ui.theme.ScamAlarmTheme
import com.scamalarm.core.ReasonText
import com.scamalarm.core.ReportWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Screens after onboarding. "why:12" is the Why screen for find 12. */
object Routes {
    const val HOME = "home"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val TEST_WARNING = "test-warning"
    const val COVERED_APPS = "covered-apps"
    fun why(id: Long) = "why:$id"
    fun whyId(route: String): Long? = route.removePrefix("why:").takeIf { route.startsWith("why:") }?.toLongOrNull()
}

/** Turns a stored find into what the Why screen shows. */
fun whyData(a: AlertEntity, now: Long, zone: ZoneId): WhyData = WhyData(
    risk = if (a.level == "HIGH") Risk.High else Risk.Medium,
    time = HistoryData.time(a.createdAt, Instant.ofEpochMilli(now).atZone(zone).toLocalDate(), zone),
    app = SourceApp.of(a.packageName),
    appLabel = a.appLabel,
    sender = a.sender,
    preview = a.preview,
    linkDomains = a.linkDomains.split(",").filter { it.isNotBlank() },
    reasons = ReasonText.list(a.reasons.split(",").filter { it.isNotBlank() }),
    maybeCutOff = a.maybeCutOff,
)

/**
 * The app shell: onboarding until it's done, then Home and the screens it opens, with Back.
 * [openAlert] opens the Why screen for a find (a warning's Why? button).
 */
@Composable
fun AppShell(openAlert: Long? = null, onAlertOpened: () -> Unit = {}) {
    val context = LocalContext.current
    val graph = remember { AppGraph.from(context) }
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Android's settings can change while the app is away: read them again on every return.
    var access by remember { mutableStateOf(SystemAccess.read(context)) }
    var isChecker by remember { mutableStateOf(SystemAccess.isLinkChecker(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        now = System.currentTimeMillis()
        access = SystemAccess.read(context)
        isChecker = SystemAccess.isLinkChecker(context)
    }
    val linkCheckerPrompt = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { isChecker = SystemAccess.isLinkChecker(context) }

    val weekStart = remember(now) { AppGraph.weekStart(now, zone) }
    val lastWeekStart = remember(now) { ReportWeek.previousStart(Instant.ofEpochMilli(now), zone).toEpochMilli() }
    val todayStart = remember(now) { Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli() }
    val read = graph.db.read()
    val checked by remember(weekStart) { read.checkedInWeek(weekStart) }.collectAsState(0)
    val found by remember(weekStart) { read.foundSince(weekStart) }.collectAsState(0)
    val alerts by remember { read.alerts() }.collectAsState(emptyList())
    val seen by remember { read.appsSeen() }.collectAsState(emptyList())
    // Null until the saved settings are read (a moment at start-up).
    val settings by remember { graph.settings.flow }.collectAsState(null)

    var stack by rememberSaveable { mutableStateOf(listOf(Routes.HOME)) }
    fun go(route: String) { stack = stack + route }
    fun back() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun home() { stack = listOf(Routes.HOME) }

    ScamAlarmTheme {
        val s = settings
        if (s == null) {
            Box(Modifier.fillMaxSize().background(SaColors.Background))
            return@ScamAlarmTheme
        }
        if (!s.onboardingDone) {
            Onboarding(graph.settings, s)
            return@ScamAlarmTheme
        }
        LaunchedEffect(openAlert) {
            if (openAlert != null) {
                stack = listOf(Routes.HOME, Routes.why(openAlert))
                onAlertOpened()
            }
        }
        BackHandler(enabled = stack.size > 1) { back() }

        val seenMap = seen.associate { it.packageName to it.lastSeenAt }
        val installed = remember(seen.map { it.packageName }) { CoveredApps.installed(context, seen.map { it.packageName }) }
        val covered = CoveredApps.build(installed, seenMap, CoveredApps.defaultSms(context), now)
        val history = HistoryData.items(alerts, now, weekStart, lastWeekStart, zone)

        val route = stack.last()
        val whyId = Routes.whyId(route)
        when {
            whyId != null -> {
                val alert = alerts.firstOrNull { it.id == whyId }
                if (alert == null) {
                    // Not loaded yet, or removed after 30 days.
                    Box(Modifier.fillMaxSize().background(SaColors.Background))
                } else {
                    val key = RoomPipelineStore.senderKey(alert.sender)
                    val trusted by remember(alert.id) { if (key.isBlank()) flowOf(false) else read.isTrusted(alert.packageName, key) }.collectAsState(false)
                    WhyScreen(
                        whyData(alert, now, zone),
                        trusted = trusted,
                        onDone = ::back,
                        onTrust = {
                            scope.launch(Dispatchers.IO) { read.addTrustedSender(TrustedSender(packageName = alert.packageName, senderKey = key, addedAt = System.currentTimeMillis())) }
                        },
                        onUndoTrust = { scope.launch(Dispatchers.IO) { read.removeTrustedSender(alert.packageName, key) } },
                        onBack = ::back,
                    )
                }
            }
            route == Routes.HISTORY -> HistoryScreen(history, onBack = ::back, onOpen = { go(Routes.why(it.id)) })
            route == Routes.SETTINGS -> SettingsPlaceholder(onBack = ::back, onCoveredApps = { go(Routes.COVERED_APPS) })
            route == Routes.COVERED_APPS -> CoveredAppsScreen(covered, now, onCheck = { CoveredApps.openSettings(context, it.packageName) }, onBack = ::back)
            route == Routes.TEST_WARNING -> HighWarningOverlay(onOk = ::home, onWhy = ::home) { BlankAppBehind() }
            else -> HomeScreen(
                HomeState(
                    kind = HomeLogic.kind(access.notificationAccess, everChecked = seen.isNotEmpty(), anyFound = alerts.isNotEmpty()),
                    checked = checked,
                    found = found,
                    recent = history,
                    foundToday = alerts.any { it.createdAt >= todayStart },
                    quietApp = covered.firstOrNull { it.quiet }?.label,
                    guardianName = s.guardianName,
                    linkCheckerOff = !isChecker,
                    notice = HomeLogic.notice(access.appNotifications, access.overlay),
                    lastChecked = seen.maxOfOrNull { it.lastSeenAt }?.let { CoveredApps.lastSeenText(it, now) },
                    watchingApps = covered.size,
                ),
                HomeActions(
                    onSettings = { go(Routes.SETTINGS) },
                    onHistory = { go(Routes.HISTORY) },
                    onOpen = { go(Routes.why(it.id)) },
                    onTestWarning = { go(Routes.TEST_WARNING) },
                    onCoveredApps = { go(Routes.COVERED_APPS) },
                    onTurnBackOn = { SystemAccess.openNotificationAccess(context) },
                    onLinkChecker = {
                        val prompt = SystemAccess.linkCheckerRequest(context)
                        if (prompt != null) linkCheckerPrompt.launch(prompt) else SystemAccess.openDefaultApps(context)
                    },
                    onNotice = { notice ->
                        when (notice) {
                            HomeNotice.WarningsOff -> SystemAccess.openAppNotifications(context)
                            HomeNotice.PanelOff -> SystemAccess.openOverlay(context)
                        }
                    },
                ),
            )
        }
    }
}
