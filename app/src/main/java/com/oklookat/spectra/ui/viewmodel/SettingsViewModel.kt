package com.oklookat.spectra.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oklookat.spectra.domain.usecase.settings.GetSettingsUseCase
import com.oklookat.spectra.domain.usecase.settings.SetAppRoutingEnabledUseCase
import com.oklookat.spectra.domain.usecase.settings.SetAppRoutingPackagesUseCase
import com.oklookat.spectra.domain.usecase.settings.SetAppLanguageUseCase
import com.oklookat.spectra.domain.usecase.settings.SetAutoConnectBestUseCase
import com.oklookat.spectra.domain.usecase.settings.SetConnectionNetworkUseCase
import com.oklookat.spectra.domain.usecase.settings.SetHotspotShareEnabledUseCase
import com.oklookat.spectra.domain.usecase.settings.SetIpv6EnabledUseCase
import com.oklookat.spectra.domain.usecase.settings.SetUsbProxyShareEnabledUseCase
import com.oklookat.spectra.domain.usecase.settings.SetVpnSettingsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val getSettingsUseCase: GetSettingsUseCase,
    private val setIpv6EnabledUseCase: SetIpv6EnabledUseCase,
    private val setVpnSettingsUseCase: SetVpnSettingsUseCase,
    private val setAppLanguageUseCase: SetAppLanguageUseCase,
    private val setConnectionNetworkUseCase: SetConnectionNetworkUseCase,
    private val setAutoConnectBestUseCase: SetAutoConnectBestUseCase,
    private val setHotspotShareEnabledUseCase: SetHotspotShareEnabledUseCase,
    private val setUsbProxyShareEnabledUseCase: SetUsbProxyShareEnabledUseCase,
    private val setAppRoutingEnabledUseCase: SetAppRoutingEnabledUseCase,
    private val setAppRoutingPackagesUseCase: SetAppRoutingPackagesUseCase,
    private val setAppThemeUseCase: com.oklookat.spectra.domain.usecase.settings.SetAppThemeUseCase
) : ViewModel() {

    var uiState by mutableStateOf(SettingsState())
        private set

    init {
        getSettingsUseCase()
            .onEach { settings ->
                uiState = SettingsState(
                    isIpv6Enabled = settings.isIpv6Enabled,
                    vpnAddress = settings.vpnAddress,
                    vpnDns = settings.vpnDns,
                    vpnAddressIpv6 = settings.vpnAddressIpv6,
                    vpnDnsIpv6 = settings.vpnDnsIpv6,
                    vpnMtu = settings.vpnMtu,
                    appLanguage = settings.appLanguage,
                    appTheme = settings.appTheme,
                    connectionNetwork = settings.connectionNetwork,
                    autoConnectBest = settings.autoConnectBest,
                    onboardingDone = settings.onboardingDone,
                    hotspotShareEnabled = settings.hotspotShareEnabled,
                    usbProxyShareEnabled = settings.usbProxyShareEnabled,
                    appRoutingEnabled = settings.appRoutingEnabled,
                    appRoutingPackages = settings.appRoutingPackages
                )
            }
            .launchIn(viewModelScope)
    }

    fun updateTunnelSettings(address: String, dns: String, address6: String, dns6: String, mtu: Int) {
        viewModelScope.launch {
            setVpnSettingsUseCase(address, dns, address6, dns6, mtu)
        }
    }

    fun toggleIpv6(enabled: Boolean) {
        viewModelScope.launch {
            setIpv6EnabledUseCase(enabled)
        }
    }

    fun setLanguage(langCode: String) {
        viewModelScope.launch {
            setAppLanguageUseCase(langCode)
        }
    }

    fun setConnectionNetwork(mode: String) {
        viewModelScope.launch {
            setConnectionNetworkUseCase(mode)
        }
    }

    fun setAutoConnectBest(enabled: Boolean) {
        viewModelScope.launch {
            setAutoConnectBestUseCase(enabled)
        }
    }

    fun setHotspotShareEnabled(enabled: Boolean) {
        viewModelScope.launch {
            setHotspotShareEnabledUseCase(enabled)
        }
    }

    fun setUsbProxyShareEnabled(enabled: Boolean) {
        viewModelScope.launch {
            setUsbProxyShareEnabledUseCase(enabled)
        }
    }

    fun setAppRoutingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            setAppRoutingEnabledUseCase(enabled)
        }
    }

    fun setAppRoutingPackages(packages: Set<String>) {
        viewModelScope.launch {
            setAppRoutingPackagesUseCase(packages)
        }
    }

    fun setAppTheme(themeMode: String) {
        viewModelScope.launch {
            setAppThemeUseCase(themeMode)
        }
    }
}
