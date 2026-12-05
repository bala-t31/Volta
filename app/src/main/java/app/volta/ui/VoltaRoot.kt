package app.volta.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.volta.AppContainer
import app.volta.R
import app.volta.ui.components.AmbientBackground
import app.volta.ui.components.GlassTabBar
import app.volta.ui.components.TabItem
import app.volta.ui.screens.AlarmsScreen
import app.volta.ui.screens.HealthScreen
import app.volta.ui.screens.HistoryScreen
import app.volta.ui.screens.NowScreen
import app.volta.ui.screens.StandbyScreen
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
    val updateState by container.updater.state.collectAsStateWithLifecycle()
    val sessionsFlow = remember { container.database.sessions().observeRecent(200) }
    val sessions by sessionsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var standby by rememberSaveable { mutableStateOf(false) }

    // Live updates once a second while Volta is on screen.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                container.monitor.refresh()
                delay(1000)
            }
        }
    }

    // Signature double-tap when a charger is connected with the app open.
    val plugged = snapshot?.isPluggedIn
    var lastPlugged by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(plugged) {
        if (lastPlugged == false && plugged == true) haptics.chargerConnected()
        if (plugged != null) lastPlugged = plugged
    }

    BackHandler(enabled = standby) { standby = false }
    BackHandler(enabled = !standby && tab != 0) { tab = 0 }

    val glow = stateColor(snapshot, c)

    AmbientBackground(glow = glow, modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 40)) + scaleIn(VoltaMotion.smooth(), initialScale = 0.985f)) togetherWith
                    fadeOut(tween(110))
            },
            label = "tabs",
        ) { page ->
            when (page) {
                0 -> NowScreen(snapshot, watts, updateState) {
                    haptics.confirm()
                    if (updateState is UpdateState.Ready) container.updater.install() else container.updater.download()
                }
                1 -> HistoryScreen(sessions)
                2 -> HealthScreen(snapshot, sessions)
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
            visible = standby,
            enter = fadeIn(tween(380)),
            exit = fadeOut(tween(260)),
        ) {
            StandbyScreen(snapshot, c.accent) { standby = false }
        }
    }
}
