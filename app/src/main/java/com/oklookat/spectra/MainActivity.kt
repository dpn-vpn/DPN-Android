package com.oklookat.spectra

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.oklookat.spectra.model.Screen
import com.oklookat.spectra.service.DPNrayVpnService
import com.oklookat.spectra.ui.DpnApp
import com.oklookat.spectra.ui.theme.DpnTheme
import com.oklookat.spectra.ui.viewmodel.MainUiEvent
import com.oklookat.spectra.ui.viewmodel.MainViewModel
import com.oklookat.spectra.util.DeepLinkHandler
import com.oklookat.spectra.util.LocaleHelper
import com.oklookat.spectra.util.ProfileUpdateWorker
import com.oklookat.spectra.util.TvUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var isBound = false
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(className: ComponentName, service: IBinder) {
            isBound = true
        }

        override fun onServiceDisconnected(arg0: ComponentName) {
            isBound = false
        }
    }

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) tryStartVpn()
    }

    private val prepareVpn = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startVpnService()
        } else {
            Toast.makeText(this, getString(R.string.vpn_permission_denied), Toast.LENGTH_SHORT).show()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.getSharedPreferences("dpn_prefs", Context.MODE_PRIVATE)
        val lang = prefs.getString("language", "en") ?: "en"
        super.attachBaseContext(LocaleHelper.setLocale(newBase, lang))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        ProfileUpdateWorker.setupPeriodicWork(this)
        handleIntent(intent)
        handleQuickToggle(intent)

        setContent {
            val introPrefs = remember { getSharedPreferences("dpn_intro", MODE_PRIVATE) }
            var showPermissionsIntro by remember {
                mutableStateOf(!introPrefs.getBoolean("permissions_intro_seen", false))
            }
            
            val settings = viewModel.uiState.settings
            val isSystemDark = isSystemInDarkTheme()
            val useDarkTheme = remember(settings.appTheme, isSystemDark) {
                when (settings.appTheme) {
                    "light" -> false
                    "dark" -> true
                    else -> isSystemDark
                }
            }

            DpnTheme(darkTheme = useDarkTheme) {
                LaunchedEffect(viewModel.uiState.settings.appLanguage) {
                    val currentLang = resources.configuration.locales[0].language
                    val newLang = when(viewModel.uiState.settings.appLanguage) {
                         "zh" -> "zh"
                         "fa" -> "fa"
                         else -> "en"
                    }
                    if (currentLang != newLang) {
                         getSharedPreferences("dpn_prefs", Context.MODE_PRIVATE)
                             .edit().putString("language", newLang).apply()
                        recreate()
                    }
                }

                LaunchedEffect(Unit) {
                    viewModel.events.collect { event ->
                        handleUiEvent(event)
                    }
                }

                DpnApp(
                    onToggleVpn = { enabled ->
                        if (enabled) tryStartVpn() else stopVpnService()
                    }
                )

                if (showPermissionsIntro) {
                    AlertDialog(
                        onDismissRequest = { },
                        title = { Text(getString(R.string.permissions_intro_title)) },
                        text = {
                            Text(
                                "${getString(R.string.permissions_intro_body)}\n\n" +
                                    "${getString(R.string.permissions_required)}\n" +
                                    getString(R.string.permissions_optional)
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                introPrefs.edit().putBoolean("permissions_intro_seen", true).apply()
                                showPermissionsIntro = false
                            }) { Text(getString(R.string.accept)) }
                        }
                    )
                }
            }
        }
    }
// ... rest same ...
    private fun handleUiEvent(event: MainUiEvent) {
        when (event) {
            is MainUiEvent.ShowToast -> {
                val message = event.messageResId?.let { getString(it, *event.formatArgs.toTypedArray()) } 
                    ?: event.message ?: ""
                Toast.makeText(this, message, if (event.isLong) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
            }
            is MainUiEvent.RestartVpn -> startVpnService()
            is MainUiEvent.OpenDeepLinkSettings -> openDeepLinkSettings()
        }
    }

    private fun openDeepLinkSettings() {
        if (TvUtils.isTv(this)) {
            Toast.makeText(this, getString(R.string.deep_link_settings_not_available), Toast.LENGTH_SHORT).show()
            return
        }
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                "package:$packageName".toUri()
            )
            try {
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(this, getString(R.string.could_not_open_settings), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
        handleQuickToggle(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("show_update_dialog", false) == true) {
            viewModel.checkForUpdatesManually()
        }

        when (val result = DeepLinkHandler.handle(intent)) {
            is DeepLinkHandler.DeepLinkResult.Profile -> {
                viewModel.setDeepLinkProfile(result.pending)
                viewModel.setScreen(Screen.Profiles)
            }
            is DeepLinkHandler.DeepLinkResult.Group -> {
                viewModel.setDeepLinkGroup(result.pending)
                viewModel.setScreen(Screen.Profiles)
            }
            is DeepLinkHandler.DeepLinkResult.Invalid -> {
                Toast.makeText(this, getString(R.string.invalid_link), Toast.LENGTH_SHORT).show()
            }
            else -> {}
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.checkDeepLinkStatus()
    }

    private fun tryStartVpn() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }

        val vpnIntent = VpnService.prepare(this)
        if (vpnIntent != null) prepareVpn.launch(vpnIntent) else startVpnService()
    }

    private fun startVpnService() {
        lifecycleScope.launch {
            viewModel.selectBestProfileForAutoConnect()
            val config = viewModel.prepareVpnConfig()
            val rawProfileContent = viewModel.getSelectedProfileRawContent()
            val uiState = viewModel.uiState
            val settings = uiState.settings
            val effectiveAppRoutingEnabled = settings.appRoutingEnabled &&
                !settings.hotspotShareEnabled &&
                !settings.usbProxyShareEnabled

            if (config.isEmpty()) {
                Toast.makeText(this@MainActivity, getString(R.string.no_profiles_yet), Toast.LENGTH_LONG).show()
                return@launch
            }

            DPNrayVpnService.startOrRestart(
                this@MainActivity,
                config,
                rawProfileContent,
                uiState.selectedProfileId,
                settings.isIpv6Enabled,
                settings.vpnAddress,
                settings.vpnDns,
                settings.vpnAddressIpv6,
                settings.vpnDnsIpv6,
                settings.vpnMtu,
                effectiveAppRoutingEnabled,
                settings.appRoutingPackages.toList()
            )
            
            val bindIntent = Intent(this@MainActivity, DPNrayVpnService::class.java)
            bindService(bindIntent, connection, BIND_AUTO_CREATE)
        }
    }

    private fun stopVpnService() {
        if (isBound) {
            unbindService(connection)
            isBound = false
        }
        val intent = Intent(this, DPNrayVpnService::class.java).apply {
            action = DPNrayVpnService.ACTION_STOP
        }
        startService(intent)
    }

    private fun handleQuickToggle(intent: Intent?) {
        if (intent?.getBooleanExtra("quick_toggle", false) != true) return
        intent.removeExtra("quick_toggle")
        if (DPNrayVpnService.isServiceRunning) {
            stopVpnService()
        } else {
            tryStartVpn()
        }
    }

    override fun onDestroy() {
        if (isBound) {
            unbindService(connection)
            isBound = false
        }
        super.onDestroy()
    }
}
