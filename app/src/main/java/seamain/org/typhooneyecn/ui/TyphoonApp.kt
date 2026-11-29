package seamain.org.typhooneyecn.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import seamain.org.typhooneyecn.R
import seamain.org.typhooneyecn.data.preferences.PermissionCooldown
import seamain.org.typhooneyecn.domain.model.Typhoon
import seamain.org.typhooneyecn.domain.util.typhoonIdsMatch
import seamain.org.typhooneyecn.ui.components.HyperPage
import seamain.org.typhooneyecn.ui.components.PermissionKind
import seamain.org.typhooneyecn.ui.components.PermissionRationaleDialog
import seamain.org.typhooneyecn.ui.legal.LegalDocument
import seamain.org.typhooneyecn.ui.screens.AboutScreen
import seamain.org.typhooneyecn.ui.screens.AlertsPage
import seamain.org.typhooneyecn.ui.screens.DetailScreen
import seamain.org.typhooneyecn.ui.screens.DocumentScreen
import seamain.org.typhooneyecn.ui.screens.StormListScreen
import seamain.org.typhooneyecn.ui.screens.WeatherHomeScreen
import seamain.org.typhooneyecn.ui.util.isActive
import seamain.org.typhooneyecn.ui.screens.MapScreen
import seamain.org.typhooneyecn.ui.screens.SettingsPage
import seamain.org.typhooneyecn.ui.theme.HyperEasing
import seamain.org.typhooneyecn.ui.theme.LocalImmersiveSystemBars
import seamain.org.typhooneyecn.ui.util.coordinateLabel
import seamain.org.typhooneyecn.ui.util.displayName
import seamain.org.typhooneyecn.ui.util.shareText
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.theme.MiuixTheme

private object Routes {
    const val MAIN = "main"
    const val ARG_ID = "id"
    const val ARG_DOC = "doc"
    const val DETAIL = "detail/{$ARG_ID}"
    const val MAP = "map/{$ARG_ID}"
    const val DOCUMENT = "document/{$ARG_DOC}"
    const val ABOUT = "about"
    const val ALERTS = "alerts"
    const val SETTINGS = "settings"
    const val LIST = "list"

    fun detail(id: String) = "detail/${Uri.encode(id)}"
    fun map(id: String) = "map/${Uri.encode(id)}"
    fun document(doc: LegalDocument) = "document/${doc.route}"
}

private const val TRANSITION_MS = 450

@Composable
fun TyphoonApp(
    pendingTyphoonId: MutableStateFlow<String?>,
    pendingOpenAlerts: MutableStateFlow<Boolean>,
    onExitApp: () -> Unit
) {
    val viewModel: TyphoonViewModel = viewModel(factory = TyphoonViewModel.Factory)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val dataMode by viewModel.dataMode.collectAsStateWithLifecycle()
    val lastUpdated by viewModel.lastUpdatedAtMs.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val selected by viewModel.selectedTyphoon.collectAsStateWithLifecycle()
    val detailLoading by viewModel.detailLoading.collectAsStateWithLifecycle()
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    val deepLinkId by pendingTyphoonId.collectAsStateWithLifecycle()
    val openAlerts by pendingOpenAlerts.collectAsStateWithLifecycle()

    /** Typhoon id the home pager should scroll to (picked in the typhoon list). */
    var homePageRequest by rememberSaveable { mutableStateOf<String?>(null) }
    var notificationsGranted by remember { mutableStateOf(viewModel.canPostNotifications()) }
    var locationGranted by remember { mutableStateOf(viewModel.hasLocationPermission()) }

    // ---- Permission flow: rationale dialog → system prompt (or system settings during cooldown) ----
    var asking by remember { mutableStateOf<PermissionKind?>(null) }
    var onGranted by remember { mutableStateOf<(() -> Unit)?>(null) }
    var awaitingSettings by remember { mutableStateOf<PermissionKind?>(null) }

    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsGranted = viewModel.canPostNotifications()
        if (granted && notificationsGranted) onGranted?.invoke() else if (!granted) viewModel.markNotificationDenied()
        onGranted = null
    }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        locationGranted = viewModel.hasLocationPermission()
        if (result.values.any { it }) onGranted?.invoke() else viewModel.markLocationDenied()
        onGranted = null
    }

    fun notificationSettingsOnly(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            PermissionCooldown.inCooldown(settings.notificationDeniedAtMs)

    fun requestNotifications(then: () -> Unit) {
        if (viewModel.canPostNotifications()) {
            notificationsGranted = true
            then()
            return
        }
        onGranted = then
        asking = PermissionKind.Notification
    }

    fun requestLocation(then: () -> Unit) {
        if (viewModel.hasLocationPermission()) {
            locationGranted = true
            then()
            return
        }
        onGranted = then
        asking = PermissionKind.Location
    }

    // Back from system settings: pick up a permission the user granted there.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsGranted = viewModel.canPostNotifications()
        locationGranted = viewModel.hasLocationPermission()
        when (awaitingSettings) {
            PermissionKind.Notification -> if (notificationsGranted) onGranted?.invoke()
            PermissionKind.Location -> if (locationGranted) onGranted?.invoke()
            null -> Unit
        }
        if (awaitingSettings != null) {
            awaitingSettings = null
            onGranted = null
        }
        if (locationGranted) viewModel.refreshUserLocation()
    }

    // White status-bar icons while the weather home (drawn on a dark sky) is the current page.
    val immersiveBars = LocalImmersiveSystemBars.current
    val currentEntry by navController.currentBackStackEntryAsState()
    LaunchedEffect(currentEntry?.destination?.route) {
        immersiveBars?.value = currentEntry?.destination?.route == Routes.MAIN
    }

    // ---- Notification taps ----
    LaunchedEffect(deepLinkId) {
        val id = deepLinkId ?: return@LaunchedEffect
        viewModel.selectTyphoonById(id)
        navController.navigate(Routes.detail(id)) { launchSingleTop = true }
        pendingTyphoonId.value = null
    }
    LaunchedEffect(openAlerts) {
        if (!openAlerts) return@LaunchedEffect
        navController.popBackStack(Routes.MAIN, inclusive = false)
        navController.navigate(Routes.ALERTS) { launchSingleTop = true }
        viewModel.refreshAlertsNow()
        pendingOpenAlerts.value = false
    }

    fun openTyphoon(typhoon: Typhoon) {
        viewModel.selectTyphoon(typhoon)
        navController.navigate(Routes.detail(typhoon.id)) { launchSingleTop = true }
    }

    fun shareTyphoon(typhoon: Typhoon) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "台风「${typhoon.displayName()}」最新信息")
            putExtra(Intent.EXTRA_TEXT, typhoon.shareText(userLocation))
        }
        runCatching { context.startActivity(Intent.createChooser(send, "分享台风信息")) }
    }

    // Root scaffold hosts the dialogs so they cover the whole window.
    Scaffold { _ ->
        PermissionRationaleDialog(
            kind = asking,
            settingsOnly = when (asking) {
                PermissionKind.Notification -> notificationSettingsOnly()
                PermissionKind.Location -> PermissionCooldown.inCooldown(settings.locationDeniedAtMs)
                null -> false
            },
            onConfirm = {
                when (asking) {
                    PermissionKind.Notification -> if (notificationSettingsOnly()) {
                        awaitingSettings = PermissionKind.Notification
                        context.openNotificationSettings()
                    } else {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    PermissionKind.Location -> if (PermissionCooldown.inCooldown(settings.locationDeniedAtMs)) {
                        awaitingSettings = PermissionKind.Location
                        context.openAppDetails()
                    } else {
                        locationLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
                        )
                    }
                    null -> Unit
                }
                asking = null
            },
            onDismiss = {
                asking = null
                onGranted = null
            }
        )

        NavHost(
            navController = navController,
            startDestination = Routes.MAIN,
            modifier = Modifier.fillMaxSize(),
            // HyperOS 转场：新页面自右滑入，旧页面向左轻移并淡出。
            enterTransition = { slideInHorizontally(tween(TRANSITION_MS, easing = HyperEasing)) { it } },
            exitTransition = {
                slideOutHorizontally(tween(TRANSITION_MS, easing = HyperEasing)) { -it / 4 } +
                    fadeOut(tween(TRANSITION_MS), targetAlpha = 0.6f)
            },
            popEnterTransition = {
                slideInHorizontally(tween(TRANSITION_MS, easing = HyperEasing)) { -it / 4 } +
                    fadeIn(tween(TRANSITION_MS), initialAlpha = 0.6f)
            },
            popExitTransition = { slideOutHorizontally(tween(TRANSITION_MS, easing = HyperEasing)) { it } }
        ) {
            composable(Routes.MAIN) {
                WeatherHomeScreen(
                    uiState = uiState,
                    isRefreshing = isRefreshing,
                    dataMode = dataMode,
                    lastUpdatedAtMs = lastUpdated,
                    userLocation = userLocation,
                    alerts = alerts.alerts,
                    showNotificationCard = !settings.notificationCardDismissed &&
                        !settings.liveActivityEnabled && !settings.emergencyAlertsEnabled,
                    pageRequest = homePageRequest,
                    onPageRequestConsumed = { homePageRequest = null },
                    onRefresh = viewModel::refresh,
                    onLoadDemo = viewModel::loadDemoData,
                    onEnableNotifications = { requestNotifications { viewModel.enableTyphoonNotifications() } },
                    onDismissNotificationCard = viewModel::dismissNotificationCard,
                    onEnableLocation = { requestLocation { viewModel.setLocationAlertsEnabled(true) } },
                    onOpenDetail = ::openTyphoon,
                    onOpenMap = { typhoon ->
                        viewModel.selectTyphoon(typhoon)
                        navController.navigate(Routes.map(typhoon.id)) { launchSingleTop = true }
                    },
                    onOpenList = { navController.navigate(Routes.LIST) { launchSingleTop = true } },
                    onOpenAlerts = {
                        viewModel.refreshAlertsNow()
                        navController.navigate(Routes.ALERTS) { launchSingleTop = true }
                    },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) { launchSingleTop = true } }
                )
            }

            composable(Routes.LIST) {
                StormListScreen(
                    typhoons = (uiState as? TyphoonUiState.Success)?.typhoons.orEmpty(),
                    onBack = { navController.popBackStack() },
                    onSelect = { typhoon ->
                        if (typhoon.isActive) {
                            homePageRequest = typhoon.id
                            navController.popBackStack(Routes.MAIN, inclusive = false)
                        } else {
                            openTyphoon(typhoon)
                        }
                    }
                )
            }

            composable(Routes.ALERTS) {
                AlertsPage(
                    state = alerts,
                    hasOfficialSource = viewModel.hasOfficialWarnings,
                    locationAlertsEnabled = settings.locationAlertsEnabled && locationGranted,
                    locationLabel = userLocation?.coordinateLabel(),
                    onBack = { navController.popBackStack() },
                    onRefresh = viewModel::refreshAlertsNow,
                    onEnableLocationAlerts = { requestLocation { viewModel.setLocationAlertsEnabled(true) } },
                    onOpenTyphoon = { id ->
                        viewModel.selectTyphoonById(id)
                        navController.navigate(Routes.detail(id)) { launchSingleTop = true }
                    }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsPage(
                    settings = settings,
                    notificationsGranted = notificationsGranted,
                    locationGranted = locationGranted,
                    dataMode = dataMode,
                    hasLiveDataSource = viewModel.hasLiveDataSource,
                    hasOfficialWarnings = viewModel.hasOfficialWarnings,
                    onBack = { navController.popBackStack() },
                    onLiveChange = { on ->
                        if (on) requestNotifications { viewModel.setLiveActivityEnabled(true) }
                        else viewModel.setLiveActivityEnabled(false)
                    },
                    onAlertsChange = { on ->
                        if (on) requestNotifications { viewModel.setEmergencyAlertsEnabled(true) }
                        else viewModel.setEmergencyAlertsEnabled(false)
                    },
                    onLocationChange = { on ->
                        if (on) requestLocation { viewModel.setLocationAlertsEnabled(true) }
                        else viewModel.setLocationAlertsEnabled(false)
                    },
                    onThemeModeChange = viewModel::setThemeMode,
                    onOpenNotificationSettings = { context.openNotificationSettings() },
                    onOpenBackgroundSettings = { context.openBackgroundSettings() },
                    onOpenAppSettings = { context.openAppDetails() },
                    onLoadDemo = {
                        viewModel.loadDemoData()
                        navController.popBackStack(Routes.MAIN, inclusive = false)
                    },
                    onSendDemoAlerts = {
                        if (viewModel.canPostNotifications()) viewModel.sendDemoAlerts()
                        else requestNotifications { viewModel.sendDemoAlerts() }
                    },
                    onBackToLive = {
                        viewModel.refresh()
                        navController.popBackStack(Routes.MAIN, inclusive = false)
                    },
                    onOpenDocument = { navController.navigate(Routes.document(it)) },
                    onWithdrawConsent = {
                        scope.launch {
                            viewModel.withdrawConsent()
                            onExitApp()
                        }
                    },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    onCheckUpdate = { context.openAppStore() }
                )
            }

            composable(
                Routes.DETAIL,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString(Routes.ARG_ID).orEmpty()
                val typhoon = rememberStickyTyphoon(id, selected)
                LaunchedEffect(id) {
                    if (!typhoonIdsMatch(selected?.id, id)) viewModel.selectTyphoonById(id)
                }
                val back = { navController.popBackStack(); Unit }
                BackHandler(onBack = back)
                if (typhoon == null) {
                    LoadingPage(title = if (detailLoading) "正在加载" else "暂无该台风数据", loading = detailLoading, onBack = back)
                } else {
                    DetailScreen(
                        typhoon = typhoon,
                        loading = detailLoading,
                        userLocation = userLocation,
                        onBack = back,
                        onShare = { shareTyphoon(typhoon) },
                        onOpenMap = { navController.navigate(Routes.map(id)) { launchSingleTop = true } }
                    )
                }
            }

            composable(
                Routes.MAP,
                arguments = listOf(navArgument(Routes.ARG_ID) { type = NavType.StringType })
            ) { entry ->
                val id = entry.arguments?.getString(Routes.ARG_ID).orEmpty()
                val typhoon = rememberStickyTyphoon(id, selected)
                val back = { navController.popBackStack(); Unit }
                if (typhoon == null) {
                    LoadingPage(title = "台风路径", loading = true, onBack = back)
                } else {
                    MapScreen(typhoon = typhoon, userLocation = userLocation, onBack = back)
                }
            }

            composable(
                Routes.DOCUMENT,
                arguments = listOf(navArgument(Routes.ARG_DOC) { type = NavType.StringType })
            ) { entry ->
                DocumentScreen(
                    document = LegalDocument.fromRoute(entry.arguments?.getString(Routes.ARG_DOC)),
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navController.popBackStack() })
            }
        }
    }
}

/** Keeps showing the last matching snapshot while the detail reloads, so the page never flashes empty. */
@Composable
private fun rememberStickyTyphoon(id: String, selected: Typhoon?): Typhoon? {
    // Plain holder, not state: recomposition is already driven by [selected].
    val last = remember(id) { arrayOfNulls<Typhoon>(1) }
    val matched = selected?.takeIf { typhoonIdsMatch(it.id, id) }
    if (matched != null) last[0] = matched
    return matched ?: last[0]
}

@Composable
private fun LoadingPage(title: String, loading: Boolean, onBack: () -> Unit) {
    HyperPage(title = title, onBack = onBack) {
        item {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (loading) {
                    InfiniteProgressIndicator(
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(top = 120.dp)
                    )
                }
            }
        }
    }
}

// ---- System intents ----

private fun Context.openAppDetails() {
    runCatching {
        startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun Context.openNotificationSettings() {
    try {
        startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: ActivityNotFoundException) {
        openAppDetails()
    }
}

/** HyperOS / MIUI「省电策略」页，其他系统回退到应用详情。 */
private fun Context.openBackgroundSettings() {
    val miui = Intent()
        .setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
        .putExtra("package_name", packageName)
        .putExtra("package_label", getString(R.string.app_name))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        startActivity(miui)
    } catch (_: Exception) {
        openAppDetails()
    }
}

/** 国内版不做应用内自更新：跳转应用商店详情页。 */
private fun Context.openAppStore() {
    try {
        startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "未找到应用商店，请前往应用商店搜索「台风眼」", Toast.LENGTH_LONG).show()
    }
}
