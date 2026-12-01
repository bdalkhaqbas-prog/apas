package com.example.ui

import android.app.Activity
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.model.CommandLogItem
import com.example.model.CustomGesture
import com.example.model.EmaaIconType
import com.example.model.EmaaSettings
import com.example.model.EngineStatus
import com.example.model.InstalledAppInfo
import com.example.model.LiveGestureFeedback
import com.example.ui.components.AnimatedLiquidBackground
import com.example.ui.components.IosInAppBannerHost
import com.example.ui.gestures.GesturesScreen
import com.example.ui.home.HomeScreen
import com.example.ui.icons.EmaaIcon
import com.example.ui.lab.LabScreen
import com.example.ui.mygestures.CustomGestureCreatorScreen
import com.example.ui.mygestures.MyGesturesScreen
import com.example.ui.onboarding.OnboardingScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.EmaaTheme
import com.example.ui.theme.LocalLiquidColors

private enum class EmaaRoute(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: EmaaIconType
) {
    HOME("home", R.string.nav_home, EmaaIconType.HOME),
    GESTURES("gestures", R.string.nav_gestures, EmaaIconType.HAND_GENERIC),
    MY_GESTURES("my_gestures", R.string.nav_my_gestures, EmaaIconType.MY_GESTURES),
    LAB("lab", R.string.nav_lab, EmaaIconType.LAB),
    SETTINGS("settings", R.string.nav_settings, EmaaIconType.SETTINGS)
}

@Composable
fun EmaaApp(viewModel: EmaaViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val engineStatus by viewModel.engineStatus.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val liveFeedback by viewModel.liveFeedback.collectAsStateWithLifecycle()
    val customGestures by viewModel.customGestures.collectAsStateWithLifecycle()
    val isVoiceListening by viewModel.isVoiceListening.collectAsStateWithLifecycle()
    val lastVoiceTranscript by viewModel.lastVoiceTranscript.collectAsStateWithLifecycle()
    val lastVoiceResponse by viewModel.lastVoiceResponse.collectAsStateWithLifecycle()
    val commandHistory by viewModel.commandHistory.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
    val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
    val activeBanner by viewModel.activeInAppBanner.collectAsStateWithLifecycle()

    var creatorOpen by remember { mutableStateOf(false) }
    var testingGesture by remember { mutableStateOf<CustomGesture?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndAccessibility()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    EmaaTheme(
        themeMode = settings.themeMode,
        amoledMode = settings.amoledTheme
    ) {
        val liquid = LocalLiquidColors.current
        val view = LocalView.current
        if (!view.isInEditMode) {
            SideEffect {
                val window = (view.context as? Activity)?.window
                if (window != null) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    val lightIcons = !liquid.isDark && !creatorOpen
                    controller.isAppearanceLightStatusBars = lightIcons
                    controller.isAppearanceLightNavigationBars = lightIcons
                }
            }
        }

        if (!settings.onboardingCompleted) {
            OnboardingScreen(
                permissions = permissions,
                onRefreshPermissions = { viewModel.refreshPermissionsAndAccessibility() },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                onFinish = { viewModel.completeOnboarding() }
            )
        } else {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route ?: EmaaRoute.HOME.route

            fun navigateTo(route: EmaaRoute) {
                navController.navigate(route.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            AnimatedLiquidBackground {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isExpanded = maxWidth >= 600.dp

                    if (isExpanded) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                        ) {
                            LiquidNavigationRail(
                                currentRoute = currentRoute,
                                onSelect = ::navigateTo
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                EmaaNavHost(
                                    navController = navController,
                                    viewModel = viewModel,
                                    settings = settings,
                                    engineStatus = engineStatus,
                                    permissions = permissions,
                                    liveFeedback = liveFeedback,
                                    customGestures = customGestures,
                                    isVoiceListening = isVoiceListening,
                                    lastVoiceTranscript = lastVoiceTranscript,
                                    lastVoiceResponse = lastVoiceResponse,
                                    commandHistory = commandHistory,
                                    installedApps = installedApps,
                                    isLoadingApps = isLoadingApps,
                                    onNavigate = ::navigateTo,
                                    onOpenCreator = {
                                        testingGesture = null
                                        creatorOpen = true
                                    },
                                    onTestCustomGesture = { gesture ->
                                        testingGesture = gesture
                                        creatorOpen = true
                                    }
                                )
                            }
                        }
                    } else {
                        Box(modifier = Modifier.fillMaxSize()) {
                            EmaaNavHost(
                                navController = navController,
                                viewModel = viewModel,
                                settings = settings,
                                engineStatus = engineStatus,
                                permissions = permissions,
                                liveFeedback = liveFeedback,
                                customGestures = customGestures,
                                isVoiceListening = isVoiceListening,
                                lastVoiceTranscript = lastVoiceTranscript,
                                lastVoiceResponse = lastVoiceResponse,
                                commandHistory = commandHistory,
                                installedApps = installedApps,
                                isLoadingApps = isLoadingApps,
                                onNavigate = ::navigateTo,
                                onOpenCreator = {
                                    testingGesture = null
                                    creatorOpen = true
                                },
                                onTestCustomGesture = { gesture ->
                                    testingGesture = gesture
                                    creatorOpen = true
                                }
                            )

                            LiquidGlassTabBar(
                                currentRoute = currentRoute,
                                onSelect = ::navigateTo,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Full-screen Custom Gesture Creator / Live Tester overlay
                AnimatedVisibility(
                    visible = creatorOpen,
                    enter = slideInVertically(
                        initialOffsetY = { it / 2 },
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f)
                    ) + fadeIn(),
                    exit = slideOutVertically(
                        targetOffsetY = { it / 2 },
                        animationSpec = spring(dampingRatio = 0.9f, stiffness = 420f)
                    ) + fadeOut()
                ) {
                    CustomGestureCreatorScreen(
                        permissions = permissions,
                        installedApps = installedApps,
                        existingGestures = customGestures,
                        testingGesture = testingGesture,
                        onSetCameraUiActive = { viewModel.setCameraForegroundUiActive(it) },
                        onRefreshPermissions = { viewModel.refreshPermissionsAndAccessibility() },
                        onSaveGesture = { viewModel.saveCustomGesture(it) },
                        onClose = {
                            creatorOpen = false
                            testingGesture = null
                        }
                    )
                }

                // Global iPhone-style translucent in-app notification banner (hidden when creator has its own banner)
                if (!creatorOpen) {
                    IosInAppBannerHost(
                        event = activeBanner,
                        onDismiss = { viewModel.dismissBanner() },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmaaNavHost(
    navController: NavHostController,
    viewModel: EmaaViewModel,
    settings: EmaaSettings,
    engineStatus: EngineStatus,
    permissions: PermissionsSnapshot,
    liveFeedback: LiveGestureFeedback,
    customGestures: List<CustomGesture>,
    isVoiceListening: Boolean,
    lastVoiceTranscript: String,
    lastVoiceResponse: String,
    commandHistory: List<CommandLogItem>,
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    onNavigate: (EmaaRoute) -> Unit,
    onOpenCreator: () -> Unit,
    onTestCustomGesture: (CustomGesture) -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = EmaaRoute.HOME.route,
        enterTransition = { fadeIn() },
        exitTransition = { fadeOut() }
    ) {
        composable(EmaaRoute.HOME.route) {
            HomeScreen(
                settings = settings,
                engineStatus = engineStatus,
                permissions = permissions,
                liveFeedback = liveFeedback,
                customGesturesCount = customGestures.size,
                isVoiceListening = isVoiceListening,
                lastVoiceTranscript = lastVoiceTranscript,
                lastVoiceResponse = lastVoiceResponse,
                commandHistory = commandHistory,
                onToggleEngine = { viewModel.toggleEngineFromHome() },
                onTogglePause = { viewModel.togglePauseEngine() },
                onTriggerVoice = { viewModel.triggerVoiceCommand() },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                onRefreshPermissions = { viewModel.refreshPermissionsAndAccessibility() },
                onNavigateToGestures = { onNavigate(EmaaRoute.GESTURES) },
                onNavigateToMyGestures = { onNavigate(EmaaRoute.MY_GESTURES) },
                onNavigateToLab = { onNavigate(EmaaRoute.LAB) }
            )
        }
        composable(EmaaRoute.GESTURES.route) {
            GesturesScreen(
                settings = settings,
                installedApps = installedApps,
                onBindGesture = { gesture, binding -> viewModel.setGestureBinding(gesture, binding) },
                onResetDefaults = { viewModel.resetGestureMappings() },
                onTriggerVoice = { viewModel.triggerVoiceCommand() }
            )
        }
        composable(EmaaRoute.MY_GESTURES.route) {
            MyGesturesScreen(
                customGestures = customGestures,
                installedApps = installedApps,
                onOpenCreator = onOpenCreator,
                onTestGesture = onTestCustomGesture,
                onToggleGesture = { id, enabled -> viewModel.toggleCustomGesture(id, enabled) },
                onRenameGesture = { id, name -> viewModel.renameCustomGesture(id, name) },
                onUpdateBinding = { id, binding -> viewModel.updateCustomGestureBinding(id, binding) },
                onDeleteGesture = { id -> viewModel.deleteCustomGesture(id) }
            )
        }
        composable(EmaaRoute.LAB.route) {
            LabScreen(
                settings = settings,
                permissions = permissions,
                customGestures = customGestures,
                isVoiceListening = isVoiceListening,
                lastVoiceTranscript = lastVoiceTranscript,
                lastVoiceResponse = lastVoiceResponse,
                onSetCameraUiActive = { viewModel.setCameraForegroundUiActive(it) },
                onRefreshPermissions = { viewModel.refreshPermissionsAndAccessibility() },
                onTriggerVoice = { viewModel.triggerVoiceCommand() },
                onSampleActionTriggered = { binding, label ->
                    viewModel.executeSampleActionInLab(binding, label)
                }
            )
        }
        composable(EmaaRoute.SETTINGS.route) {
            SettingsScreen(
                settings = settings,
                permissions = permissions,
                installedApps = installedApps,
                isLoadingApps = isLoadingApps,
                onSetThemeMode = { viewModel.setThemeMode(it) },
                onSetSensitivity = { viewModel.setSensitivity(it) },
                onSetCooldownMs = { viewModel.setCooldownMs(it) },
                onSetHapticEnabled = { viewModel.setHapticEnabled(it) },
                onSetSoundFeedbackEnabled = { viewModel.setSoundFeedbackEnabled(it) },
                onSetAmoledTheme = { viewModel.setAmoledTheme(it) },
                onSetAppFilterEnabled = { viewModel.setAppFilterEnabled(it) },
                onToggleAllowedPackage = { viewModel.toggleAllowedPackage(it) },
                onRefreshApps = { viewModel.loadInstalledApps() },
                onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
                onReplayOnboarding = { viewModel.replayOnboarding() }
            )
        }
    }
}

/**
 * Apple Liquid Glass Floating Bottom Tab Bar with spring-animated sliding pill indicator.
 */
@Composable
private fun LiquidGlassTabBar(
    currentRoute: String,
    onSelect: (EmaaRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val liquid = LocalLiquidColors.current
    val haptic = LocalHapticFeedback.current
    val tabs = EmaaRoute.entries
    val selectedIndex = tabs.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    val barShape = RoundedCornerShape(28.dp)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(barShape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        liquid.glassFillStrong.copy(alpha = if (liquid.isDark) 0.92f else 0.94f),
                        liquid.glassFill.copy(alpha = if (liquid.isDark) 0.88f else 0.90f)
                    )
                )
            )
            .border(
                width = 0.75.dp,
                brush = Brush.linearGradient(
                    listOf(
                        liquid.glassHighlight.copy(alpha = if (liquid.isDark) 0.36f else 0.95f),
                        liquid.hairlineBorder
                    )
                ),
                shape = barShape
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)
    ) {
        val tabWidth = maxWidth / tabs.size
        val pillOffset by animateDpAsState(
            targetValue = tabWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.74f,
                stiffness = Spring.StiffnessMedium
            ),
            label = "liquid_tab_pill_offset"
        )

        // Sliding Glass Capsule Pill
        Box(
            modifier = Modifier
                .offset(x = pillOffset)
                .width(tabWidth)
                .height(54.dp)
                .padding(horizontal = 2.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            liquid.accentPrimary.copy(alpha = if (liquid.isDark) 0.24f else 0.16f),
                            liquid.accentViolet.copy(alpha = if (liquid.isDark) 0.20f else 0.12f)
                        )
                    )
                )
                .border(
                    width = 0.75.dp,
                    color = liquid.accentPrimary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(22.dp)
                )
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val selected = tab.route == currentRoute
                val tint = if (selected) liquid.accentPrimary else liquid.textSecondary
                val label = stringResource(tab.labelRes)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(tab)
                        }
                        .testTag("nav_tab_${tab.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    EmaaIcon(
                        type = tab.icon,
                        size = 21.dp,
                        tint = tint,
                        useGradientAccent = selected,
                        contentDescription = label
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = tint,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LiquidNavigationRail(
    currentRoute: String,
    onSelect: (EmaaRoute) -> Unit
) {
    val liquid = LocalLiquidColors.current
    NavigationRail(
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding(),
        containerColor = liquid.glassFillStrong
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        EmaaRoute.entries.forEach { tab ->
            val selected = currentRoute == tab.route
            val label = stringResource(tab.labelRes)
            NavigationRailItem(
                selected = selected,
                onClick = { onSelect(tab) },
                icon = {
                    EmaaIcon(
                        type = tab.icon,
                        size = 22.dp,
                        tint = if (selected) liquid.accentPrimary else liquid.textSecondary,
                        useGradientAccent = selected,
                        contentDescription = label
                    )
                },
                label = { Text(label, maxLines = 1) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = liquid.accentPrimary,
                    selectedTextColor = liquid.accentPrimary,
                    indicatorColor = liquid.accentPrimary.copy(alpha = 0.16f)
                ),
                modifier = Modifier.testTag("rail_tab_${tab.route}")
            )
        }
    }
}
