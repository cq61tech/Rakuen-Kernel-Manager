package io.github.cq61tech.rkm

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.topjohnwu.superuser.Shell
import io.github.cq61tech.rkm.data.AppSettings
import io.github.cq61tech.rkm.data.PrefsManager
import io.github.cq61tech.rkm.data.resolveStrings
import io.github.cq61tech.rkm.root.KernelBridge
import io.github.cq61tech.rkm.root.KernelCheckResult
import io.github.cq61tech.rkm.ui.components.CqStoreDialog
import io.github.cq61tech.rkm.ui.components.FloatingPillDock
import io.github.cq61tech.rkm.ui.components.MainTab
import io.github.cq61tech.rkm.ui.components.NoKernelScreen
import io.github.cq61tech.rkm.ui.components.NoRootScreen
import io.github.cq61tech.rkm.ui.screens.HomeScreen
import io.github.cq61tech.rkm.ui.screens.KernelScreen
import io.github.cq61tech.rkm.ui.screens.SettingsScreen
import io.github.cq61tech.rkm.ui.theme.RakuenTheme
import kotlinx.coroutines.launch

private enum class GateState { CHECKING, NO_ROOT, NO_KERNEL, READY }

class MainActivity : ComponentActivity() {

    companion object {
        init {
            Shell.setDefaultBuilder(
                Shell.Builder.create().setTimeout(10)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = PrefsManager(this)

        setContent {
            var settings by remember { mutableStateOf(prefs.load()) }
            val strings = remember(settings.language) { resolveStrings(settings.language) }

            var gateState by remember { mutableStateOf(GateState.CHECKING) }
            var kernelCheck by remember { mutableStateOf(KernelCheckResult(false, "Unknown")) }
            var checkTrigger by remember { mutableIntStateOf(0) }
            var selectedTab by remember { mutableStateOf(MainTab.HOME) }
            var showCqDialog by remember { mutableStateOf(!settings.hideCqStorePrompt) }
            var dockVisible by remember { mutableStateOf(true) }

            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            val context = LocalContext.current

            fun updateSettings(next: AppSettings) {
                settings = next
                prefs.save(next)
            }

            LaunchedEffect(checkTrigger) {
                gateState = GateState.CHECKING
                val hasRoot = KernelBridge.checkRoot()
                if (!hasRoot) {
                    gateState = GateState.NO_ROOT
                } else {
                    val result = KernelBridge.checkKernel()
                    kernelCheck = result
                    gateState = if (result.isRakuen || settings.susfsBypassKernelCheck) GateState.READY else GateState.NO_KERNEL
                }
            }

            val scrollConnection = remember(settings.floatingDock, settings.dockHideOnScroll) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        if (settings.floatingDock && settings.dockHideOnScroll) {
                            if (available.y < -10f) dockVisible = false
                            else if (available.y > 10f) dockVisible = true
                        } else {
                            dockVisible = true
                        }
                        return Offset.Zero
                    }
                }
            }

            RakuenTheme(
                themeMode = settings.themeMode,
                useMonet = settings.useMonet,
                pureBlack = settings.pureBlack
            ) {
                Crossfade(
                    targetState = gateState,
                    animationSpec = tween(260),
                    label = "gateCrossfade"
                ) { state ->
                    when (state) {
                        GateState.CHECKING -> {
                            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        CircularProgressIndicator()
                                        Spacer(Modifier.height(14.dp))
                                        Text(strings.checkingEnvironment, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }

                        GateState.NO_ROOT -> {
                            NoRootScreen(
                                strings = strings,
                                onRetry = { checkTrigger++ }
                            )
                        }

                        GateState.NO_KERNEL -> {
                            NoKernelScreen(
                                strings = strings,
                                detectedKernel = kernelCheck.detectedVersion,
                                onRetry = { checkTrigger++ },
                                onDownloadKernel = {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://github.com/cq61tech/rakuen-9810-kernel/releases")
                                        )
                                    )
                                },
                                onSusfsBypass = {
                                    updateSettings(settings.copy(susfsBypassKernelCheck = true))
                                    gateState = GateState.READY
                                }
                            )
                        }

                        GateState.READY -> {
                            if (showCqDialog) {
                                CqStoreDialog(
                                    strings = strings,
                                    onGetStore = {
                                        showCqDialog = false
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/cq61tech"))
                                        )
                                    },
                                    onDontShowAgain = {
                                        showCqDialog = false
                                        updateSettings(settings.copy(hideCqStorePrompt = true))
                                    },
                                    onLater = { showCqDialog = false }
                                )
                            }

                            Scaffold(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .nestedScroll(scrollConnection),
                                snackbarHost = {
                                    SnackbarHost(
                                        hostState = snackbarHostState,
                                        modifier = Modifier.padding(
                                            bottom = if (settings.floatingDock) {
                                                (settings.dockHeightDp + settings.dockBottomOffsetDp + 14).dp
                                            } else {
                                                0.dp
                                            }
                                        )
                                    ) { data ->
                                        Snackbar(
                                            snackbarData = data,
                                            shape = RoundedCornerShape(18.dp),
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                },
                                bottomBar = {
                                    if (!settings.floatingDock) {
                                        NavigationBar {
                                            MainTab.entries.forEach { tab ->
                                                val label = when (tab) {
                                                    MainTab.HOME -> strings.navHome
                                                    MainTab.KERNEL -> strings.navKernel
                                                    MainTab.SETTINGS -> strings.navSettings
                                                }
                                                NavigationBarItem(
                                                    selected = selectedTab == tab,
                                                    onClick = { selectedTab = tab },
                                                    icon = { Icon(tab.icon, contentDescription = label) },
                                                    label = { Text(label) }
                                                )
                                            }
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                Box(Modifier.fillMaxSize()) {
                                    val bottomPad = if (settings.floatingDock) {
                                        (settings.dockHeightDp + settings.dockBottomOffsetDp + 40).dp
                                    } else {
                                        innerPadding.calculateBottomPadding() + 16.dp
                                    }

                                    AnimatedContent(
                                        targetState = selectedTab,
                                        transitionSpec = {
                                            val forward = targetState.ordinal > initialState.ordinal
                                            val slideSpring = spring<IntOffset>(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                            val scaleSpring = spring<Float>(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                            (slideInHorizontally(slideSpring) { if (forward) it / 6 else -it / 6 } +
                                                fadeIn(tween(220)) +
                                                scaleIn(initialScale = 0.97f, animationSpec = scaleSpring)) togetherWith
                                                (slideOutHorizontally(slideSpring) { if (forward) -it / 8 else it / 8 } +
                                                    fadeOut(tween(160)) +
                                                    scaleOut(targetScale = 0.97f, animationSpec = tween(160)))
                                        },
                                        label = "mainTabTransition"
                                    ) { tab ->
                                        when (tab) {
                                            MainTab.HOME -> HomeScreen(
                                                strings = strings,
                                                bottomPadding = bottomPad,
                                                onShowMessage = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )

                                            MainTab.KERNEL -> KernelScreen(
                                                settings = settings,
                                                onUpdateSettings = ::updateSettings,
                                                strings = strings,
                                                bottomPadding = bottomPad,
                                                onShowMessage = { msg ->
                                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                                }
                                            )

                                            MainTab.SETTINGS -> SettingsScreen(
                                                settings = settings,
                                                onUpdate = ::updateSettings,
                                                strings = strings,
                                                bottomPadding = bottomPad
                                            )
                                        }
                                    }

                                    if (settings.floatingDock) {
                                        val dockSpring = spring<IntOffset>(
                                            dampingRatio = 0.82f,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                        AnimatedVisibility(
                                            visible = dockVisible,
                                            enter = slideInVertically(dockSpring) { it } + fadeIn(tween(180)),
                                            exit = slideOutVertically(dockSpring) { it } + fadeOut(tween(150)),
                                            modifier = Modifier.align(Alignment.BottomCenter)
                                        ) {
                                            FloatingPillDock(
                                                selectedTab = selectedTab,
                                                onSelect = { selectedTab = it },
                                                settings = settings,
                                                strings = strings
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
