package com.oklookat.spectra.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.oklookat.spectra.R
import com.oklookat.spectra.model.Screen
import com.oklookat.spectra.ui.components.AppUpdateDialog
import com.oklookat.spectra.ui.components.LinearNavigationBar
import com.oklookat.spectra.ui.screens.*
import com.oklookat.spectra.ui.viewmodel.*
import com.oklookat.spectra.util.TvUtils

@Composable
fun DpnApp(
    viewModel: MainViewModel = hiltViewModel(),
    onToggleVpn: (Boolean) -> Unit
) {
    val uiState = viewModel.uiState
    val navController = rememberNavController()
    val isTv = TvUtils.isTv(LocalContext.current)

    // Dialogs
    uiState.availableUpdate?.let { update ->
        AppUpdateDialog(
            versionName = update.versionName,
            changelog = update.changelog,
            isDownloading = uiState.isDownloadingUpdate,
            progress = uiState.updateDownloadProgress,
            onConfirm = { viewModel.downloadAndInstallUpdate() },
            onDismiss = { viewModel.setAvailableUpdate(null) }
        )
    }

    if (isTv) {
        TvAppStructure(
            navController = navController,
            onToggleVpn = onToggleVpn
        )
    } else {
        MobileAppStructure(
            navController = navController,
            onToggleVpn = onToggleVpn
        )
    }
}

@Composable
private fun TvAppStructure(
    navController: NavHostController,
    onToggleVpn: (Boolean) -> Unit
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val currentScreen = Screen.fromRoute(currentRoute)

    Row(modifier = Modifier.fillMaxSize()) {
        NavigationRail(
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Screen.entries.filter { it.showInNav }.forEach { screen ->
                val label = stringResource(screen.labelRes)
                NavigationRailItem(
                    selected = currentScreen == screen,
                    onClick = {
                        if (currentRoute != screen.route) {
                            navController.navigate(screen.route) {
                                popUpTo(Screen.Main.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                    icon = { Icon(screen.icon, contentDescription = label) },
                    label = { Text(text = label) },
                    colors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            }
        }
        Surface(
            modifier = Modifier.fillMaxSize().weight(1f),
            color = MaterialTheme.colorScheme.background
        ) {
            Box(modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp)) {
                AppNavigation(
                    navController = navController,
                    onToggleVpn = onToggleVpn
                )
            }
        }
    }
}

@Composable
private fun MobileAppStructure(
    navController: NavHostController,
    onToggleVpn: (Boolean) -> Unit
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val currentScreen = Screen.fromRoute(currentRoute)

    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            AppNavigation(
                navController = navController,
                onToggleVpn = onToggleVpn
            )
        }
        LinearNavigationBar(
            currentScreen = currentScreen,
            onNavigate = { screen ->
                if (currentRoute != screen.route) {
                    navController.navigate(screen.route) {
                        popUpTo(Screen.Main.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }
        )
    }
}

@Composable
private fun AppNavigation(
    navController: NavHostController,
    onToggleVpn: (Boolean) -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Main.route,
        enterTransition = { fadeIn(tween(400)) },
        exitTransition = { fadeOut(tween(400)) }
    ) {
        composable(Screen.Main.route) {
            val homeViewModel: HomeViewModel = hiltViewModel()
            MainScreen(
                uiState = homeViewModel.uiState,
                onToggleVpn = { enabled ->
                    if (enabled) homeViewModel.connectWithBestProfile(onToggleVpn) else onToggleVpn(false)
                },
                onPingSelected = { homeViewModel.refreshSelectedConnectionInfo() },
                onRefreshConnectedInfo = { homeViewModel.refreshSelectedConnectionInfo() },
                onAutoConnectChange = { homeViewModel.setAutoConnectBest(it) },
                onCancelAutoConnect = { homeViewModel.cancelAutoConnectScan() }
            )
        }
        composable(Screen.Profiles.route) {
            val profilesViewModel: ProfilesViewModel = hiltViewModel()
            ProfilesScreen(viewModel = profilesViewModel)
        }
        composable(Screen.Logs.route) {
            LogsScreen()
        }
        composable(Screen.Settings.route) {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            val homeViewModel: HomeViewModel = hiltViewModel()
            val profilesViewModel: ProfilesViewModel = hiltViewModel()
            val isTv = TvUtils.isTv(LocalContext.current)
            
            SettingsScreen(
                uiState = settingsViewModel.uiState,
                isVpnEnabled = homeViewModel.uiState.isVpnEnabled,
                isDeepLinkVerified = profilesViewModel.uiState.isDeepLinkVerified,
                isTv = isTv,
                onToggleIpv6 = { settingsViewModel.toggleIpv6(it) },
                onUpdateTunnel = { addr, dns, addr6, dns6, mtu ->
                    settingsViewModel.updateTunnelSettings(addr, dns, addr6, dns6, mtu)
                },
                onChangeLanguage = { settingsViewModel.setLanguage(it) },
                onChangeConnectionNetwork = { settingsViewModel.setConnectionNetwork(it) },
                onToggleAutoConnect = { settingsViewModel.setAutoConnectBest(it) },
                onOpenHotspotGuide = { navController.navigate(Screen.ShareHotspot.route) },
                onOpenUsbGuide = { navController.navigate(Screen.ShareUsb.route) },
                onToggleHotspotShare = { settingsViewModel.setHotspotShareEnabled(it) },
                onToggleUsbShare = { settingsViewModel.setUsbProxyShareEnabled(it) },
                onChangeTheme = { settingsViewModel.setAppTheme(it) },
                onOpenResources = { navController.navigate(Screen.Resources.route) },
                onOpenLogs = { navController.navigate(Screen.Logs.route) },
                onToggleAppRouting = { settingsViewModel.setAppRoutingEnabled(it) },
                onOpenAppRouting = { navController.navigate(Screen.AppRouting.route) }
            )
        }
        composable(Screen.Resources.route) {
            val resourcesViewModel: ResourcesViewModel = hiltViewModel()
            ResourcesScreen(
                viewModel = resourcesViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(Screen.ShareHotspot.route) {
            val context = LocalContext.current
            ShareGuideScreen(
                title = stringResource(R.string.share_vpn_hotspot),
                steps = listOf(
                    stringResource(R.string.hotspot_step_1),
                    stringResource(R.string.hotspot_step_2),
                    stringResource(R.string.hotspot_step_3)
                ),
                primaryActionLabel = stringResource(R.string.open_hotspot_settings),
                onPrimaryAction = {
                    val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                secondaryActionLabel = stringResource(R.string.open_tethering_settings),
                onSecondaryAction = {
                    val intent = Intent("android.settings.TETHER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Screen.ShareUsb.route) {
            val context = LocalContext.current
            ShareGuideScreen(
                title = stringResource(R.string.share_vpn_usb),
                steps = listOf(
                    stringResource(R.string.usb_step_1),
                    stringResource(R.string.usb_step_2),
                    stringResource(R.string.usb_step_3)
                ),
                primaryActionLabel = stringResource(R.string.open_developer_options),
                onPrimaryAction = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                secondaryActionLabel = stringResource(R.string.open_tethering_settings),
                onSecondaryAction = {
                    val intent = Intent("android.settings.TETHER_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Screen.AppRouting.route) {
            val settingsViewModel: SettingsViewModel = hiltViewModel()
            AppRoutingScreen(
                initialSelection = settingsViewModel.uiState.appRoutingPackages,
                onBack = { navController.popBackStack() },
                onSaveSelection = { settingsViewModel.setAppRoutingPackages(it) }
            )
        }
    }
}
