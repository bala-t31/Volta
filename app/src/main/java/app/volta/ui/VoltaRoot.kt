package app.volta.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.volta.AppContainer
import app.volta.BuildConfig
import app.volta.R
import app.volta.data.db.ChargeSession
import app.volta.ui.components.AmbientBackground
import app.volta.ui.components.GlassTabBar
import app.volta.ui.components.TabItem
import app.volta.ui.screens.AlarmsScreen
import app.volta.ui.screens.HealthScreen
import app.volta.ui.screens.HistoryScreen
import app.volta.ui.screens.NowScreen
import app.volta.ui.screens.SessionSheet
import app.volta.ui.screens.SettingsScreen
import app.volta.ui.screens.StandbyScreen
import app.volta.ui.screens.UpdateDialog
import app.volta.ui.screens.ChargingRipple
import app.volta.ui.screens.WhatsNewSheet
import app.volta.ui.screens.stateColor
import app.volta.ui.theme.Volta
import app.volta.ui.theme.VoltaMotion
import app.volta.update.UpdateState
import app.volta.util.rememberHaptics
import kotlinx.coroutines.delay

private val Tabs = listOf(
    TabItem("Now", R.drawable.ic_bolt),
    TabItem("History", R.drawable.ic_history),
    TabItem("Health", R.drawable.ic_health),
    TabItem("Alarms", R.drawable.ic_bell),
)

@Composable
fun VoltaRoot(container: AppContainer) {
    val c = Volta.colors
    val haptics = rememberHaptics()

    val snapshot by container.monitor.snapshot.collectAsStateWithLifecycle()
    val watts by container.monitor.wattHistory.collectAsStateWithLifecycle()
    val alarmSettings by container.alarms.settings.collectAsStateWithLifecycle()
    val appSettings by container.settings.settings.collectAsStateWithLifecycle()
    val updateState by container.updater.state.collectAsStateWithLifecycle()
    val screenOn by container.usage.screenOnMs.collectAsStateWithLifecycle()
    val lastCycle by container.usage.lastCycleScreenOnMs.collectAsStateWithLifecycle()

    val sessionsFlow = remember { container.database.sessions().observeRecent(200) }
    val sessions by sessionsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val healthFlow = remember { container.database.samples().observeHealth() }
    val health by healthFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    var chartNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val levelsFlow = remember(chartNow / 600_000L) { container.database.samples().observeLevels(chartNow - 24 * 3_600_000L) }
    val levels by levelsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var standby by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var openSessionId by rememberSaveable { mutableStateOf<Long?>(null) }
    val openSession: ChargeSession? = sessions.firstOrNull { it.id == openSessionId }

    // Live updates once a second while Volta is on screen.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                container.monitor.refresh()
                chartNow = System.currentTimeMillis()
                delay(1000)
            }
        }
    }

    // Signature double-tap when a charger is connected with the app open.
    val plugged = snapshot?.isPluggedIn
    var lastPlugged by remember { mutableStateOf<Boolean?>(null) }
    var showRipple by remember { mutableStateOf(false) }
    LaunchedEffect(plugged) {
        if (lastPlugged == false && plugged == true) {
            haptics.chargerConnected()
            showRipple = true
        }
        if (plugged != null) lastPlugged = plugged
    }

    // "What's new" once after an update (not on a fresh install).
    val context = LocalContext.current
    var showWhatsNew by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val version = BuildConfig.VERSION_NAME
        val seen = container.settings.settings.value.lastSeenVersion
        val upgraded = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime != info.lastUpdateTime
        }.getOrDefault(false)
        if (seen != version) {
            if (seen.isNotEmpty() || upgraded) showWhatsNew = true
            else container.settings.update { it.copy(lastSeenVersion = version) }
        }
    }

    BackHandler(enabled = standby) { standby = false }
    BackHandler(enabled = !standby && openSessionId != null) { openSessionId = null }
    BackHandler(enabled = !standby && openSessionId == null && showSettings) { showSettings = false }
    BackHandler(enabled = !standby && openSessionId == null && !showSettings && tab != 0) { tab = 0 }

    AmbientBackground(glow = stateColor(snapshot, c), modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 40)) + scaleIn(VoltaMotion.smooth(), initialScale = 0.985f)) togetherWith
                    fadeOut(tween(110))
            },
            label = "tabs",
        ) { page ->
            when (page) {
                0 -> NowScreen(
                    s = snapshot,
                    watts = watts,
                    update = updateState,
                    onUpdate = {
                        haptics.confirm()
                        if (updateState is UpdateState.Ready) container.updater.install() else container.updater.download()
                    },
                    screenOnMs = screenOn,
                    lastCycleScreenOnMs = lastCycle,
                    chargeLimitOn = alarmSettings.chargeLimitOn,
                    chargeLimit = alarmSettings.chargeLimit,
                    onToggleLimit = { container.alarms.update { it.copy(chargeLimitOn = !it.chargeLimitOn) } },
                    onStandby = { standby = true },
                    onSettings = { showSettings = true },
                )
                1 -> HistoryScreen(sessions, levels, chartNow) { openSessionId = it.id }
                2 -> HealthScreen(snapshot, sessions, health)
                else -> AlarmsScreen(alarmSettings) { transform -> container.alarms.update(transform) }
            }
        }

        GlassTabBar(
            tabs = Tabs,
            selected = tab,
            onSelect = { tab = it },
            sideIcon = R.drawable.ic_moon,
            onSide = { standby = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(VoltaMotion.snappy<IntOffset>()) { it } + fadeIn(tween(200)),
            exit = slideOutHorizontally(VoltaMotion.snappy<IntOffset>()) { it } + fadeOut(tween(180)),
        ) {
            SettingsScreen(
                settings = appSettings,
                level = snapshot?.level ?: 57,
                onChange = { container.settings.update(it) },
                onBack = { showSettings = false },
            )
        }

        AnimatedVisibility(
            visible = openSession != null,
            enter = fadeIn(tween(200)) + slideInVertically(VoltaMotion.snappy<IntOffset>()) { it / 3 },
            exit = fadeOut(tween(180)) + slideOutVertically(VoltaMotion.snappy<IntOffset>()) { it / 3 },
        ) {
            // Keep showing the last opened session while the sheet animates out.
            val last = remember { mutableStateOf<ChargeSession?>(null) }
            if (openSession != null) last.value = openSession
            last.value?.let { SessionSheet(it) { openSessionId = null } }
        }

        // In-app update pop-up (once per version; the Now banner stays until updated).
        val available = (updateState as? UpdateState.Available)?.update
        var popupHidden by remember(available?.version) {
            mutableStateOf(available == null || container.updater.popupDismissed(available.version))
        }
        AnimatedVisibility(
            visible = available != null && !popupHidden && !standby,
            enter = fadeIn(tween(220)) + scaleIn(VoltaMotion.lively(), initialScale = 0.9f),
            exit = fadeOut(tween(160)),
        ) {
            val shown = remember { mutableStateOf(available) }
            if (available != null) shown.value = available
            shown.value?.let { u ->
                UpdateDialog(
                    update = u,
                    onUpdate = {
                        popupHidden = true
                        container.updater.download()
                    },
                    onLater = {
                        popupHidden = true
                        container.updater.dismissPopup(u.version)
                    },
                )
            }
        }

        AnimatedVisibility(
            visible = showWhatsNew && !standby,
            enter = fadeIn(tween(200)) + slideInVertically(VoltaMotion.snappy<IntOffset>()) { it / 3 },
            exit = fadeOut(tween(180)) + slideOutVertically(VoltaMotion.snappy<IntOffset>()) { it / 3 },
        ) {
            WhatsNewSheet(BuildConfig.VERSION_NAME) {
                showWhatsNew = false
                container.settings.update { it.copy(lastSeenVersion = BuildConfig.VERSION_NAME) }
            }
        }

        AnimatedVisibility(
            visible = standby,
            enter = fadeIn(tween(380)),
            exit = fadeOut(tween(260)),
        ) {
            StandbyScreen(snapshot, appSettings, c.accent) { standby = false }
        }

        if (showRipple) {
            ChargingRipple(level = snapshot?.level ?: 0, accent = c.accent) {
                showRipple = false
                if (appSettings.autoStandby) standby = true
            }
        }
    }
}
