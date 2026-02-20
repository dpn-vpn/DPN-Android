package com.oklookat.spectra.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private fun sanitizeMtu(raw: Int): Int = raw.coerceIn(1280, 1500)
    private fun sanitizeDns4(raw: String): String {
        val value = raw.trim()
        return when {
            value.isBlank() -> "1.1.1.1"
            value == "10.0.0.2" -> "1.1.1.1"
            else -> value
        }
    }
    private fun sanitizeDns6(raw: String): String {
        val value = raw.trim()
        return when {
            value.isBlank() -> "2606:4700:4700::1111"
            value.equals("fd00::2", ignoreCase = true) -> "2606:4700:4700::1111"
            else -> value
        }
    }

    private object PreferencesKeys {
        val ENABLE_IPV6 = booleanPreferencesKey("enable_ipv6")
        val VPN_ADDRESS = stringPreferencesKey("vpn_address")
        val VPN_DNS = stringPreferencesKey("vpn_dns")
        val VPN_ADDRESS_IPV6 = stringPreferencesKey("vpn_address_ipv6")
        val VPN_DNS_IPV6 = stringPreferencesKey("vpn_dns_ipv6")
        val VPN_MTU = intPreferencesKey("vpn_mtu")
        val SELECTED_PROFILE_ID = stringPreferencesKey("selected_profile_id")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val AUTO_CONNECT_BEST = booleanPreferencesKey("auto_connect_best")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val HOTSPOT_SHARE_ENABLED = booleanPreferencesKey("hotspot_share_enabled")
        val USB_PROXY_SHARE_ENABLED = booleanPreferencesKey("usb_proxy_share_enabled")
        val APP_ROUTING_ENABLED = booleanPreferencesKey("app_routing_enabled")
        val APP_ROUTING_PACKAGES = stringSetPreferencesKey("app_routing_packages")
        val APP_THEME = stringPreferencesKey("app_theme")
        val CONNECTION_NETWORK = stringPreferencesKey("connection_network")
    }

    val settingsFlow: Flow<SettingsData> = context.dataStore.data.map { preferences ->
        val rawMtu = preferences[PreferencesKeys.VPN_MTU] ?: 1500
        val rawDns4 = preferences[PreferencesKeys.VPN_DNS] ?: "1.1.1.1"
        val rawDns6 = preferences[PreferencesKeys.VPN_DNS_IPV6] ?: "2606:4700:4700::1111"
        SettingsData(
            isIpv6Enabled = preferences[PreferencesKeys.ENABLE_IPV6] ?: false,
            vpnAddress = preferences[PreferencesKeys.VPN_ADDRESS] ?: "10.0.0.1",
            vpnDns = sanitizeDns4(rawDns4),
            vpnAddressIpv6 = preferences[PreferencesKeys.VPN_ADDRESS_IPV6] ?: "fd00::1",
            vpnDnsIpv6 = sanitizeDns6(rawDns6),
            vpnMtu = sanitizeMtu(rawMtu),
            selectedProfileId = preferences[PreferencesKeys.SELECTED_PROFILE_ID],
            appLanguage = when (preferences[PreferencesKeys.APP_LANGUAGE]) {
                "fa" -> "fa"
                "zh" -> "zh"
                else -> "en"
            },
            appTheme = preferences[PreferencesKeys.APP_THEME] ?: "system",
            connectionNetwork = "xray",
            autoConnectBest = preferences[PreferencesKeys.AUTO_CONNECT_BEST] ?: false,
            onboardingDone = preferences[PreferencesKeys.ONBOARDING_DONE] ?: false,
            hotspotShareEnabled = preferences[PreferencesKeys.HOTSPOT_SHARE_ENABLED] ?: false,
            usbProxyShareEnabled = preferences[PreferencesKeys.USB_PROXY_SHARE_ENABLED] ?: false,
            appRoutingEnabled = preferences[PreferencesKeys.APP_ROUTING_ENABLED] ?: false,
            appRoutingPackages = preferences[PreferencesKeys.APP_ROUTING_PACKAGES]?.toSet() ?: emptySet()
        )
    }

    suspend fun setIpv6Enabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.ENABLE_IPV6] = enabled }
    }

    suspend fun setVpnSettings(address: String, dns: String, address6: String, dns6: String, mtu: Int) {
        context.dataStore.edit {
            it[PreferencesKeys.VPN_ADDRESS] = address
            it[PreferencesKeys.VPN_DNS] = sanitizeDns4(dns)
            it[PreferencesKeys.VPN_ADDRESS_IPV6] = address6
            it[PreferencesKeys.VPN_DNS_IPV6] = sanitizeDns6(dns6)
            it[PreferencesKeys.VPN_MTU] = sanitizeMtu(mtu)
        }
    }

    suspend fun setSelectedProfileId(id: String?) {
        context.dataStore.edit {
            if (id == null) it.remove(PreferencesKeys.SELECTED_PROFILE_ID)
            else it[PreferencesKeys.SELECTED_PROFILE_ID] = id
        }
    }

    suspend fun setAppLanguage(langCode: String) {
        context.dataStore.edit { it[PreferencesKeys.APP_LANGUAGE] = langCode }
    }

    suspend fun setAppTheme(themeMode: String) {
        context.dataStore.edit { it[PreferencesKeys.APP_THEME] = themeMode }
    }

    suspend fun setConnectionNetwork(mode: String) {
        context.dataStore.edit { it[PreferencesKeys.CONNECTION_NETWORK] = "xray" }
    }

    suspend fun setAutoConnectBest(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.AUTO_CONNECT_BEST] = enabled }
    }

    suspend fun setOnboardingDone(done: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.ONBOARDING_DONE] = done }
    }

    suspend fun setHotspotShareEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.HOTSPOT_SHARE_ENABLED] = enabled }
    }

    suspend fun setUsbProxyShareEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.USB_PROXY_SHARE_ENABLED] = enabled }
    }

    suspend fun setAppRoutingEnabled(enabled: Boolean) {
        context.dataStore.edit { it[PreferencesKeys.APP_ROUTING_ENABLED] = enabled }
    }

    suspend fun setAppRoutingPackages(packages: Set<String>) {
        context.dataStore.edit { it[PreferencesKeys.APP_ROUTING_PACKAGES] = packages }
    }
}

data class SettingsData(
    val isIpv6Enabled: Boolean,
    val vpnAddress: String,
    val vpnDns: String,
    val vpnAddressIpv6: String,
    val vpnDnsIpv6: String,
    val vpnMtu: Int,
    val selectedProfileId: String?,
    val appLanguage: String,
    val appTheme: String,
    val connectionNetwork: String,
    val autoConnectBest: Boolean,
    val onboardingDone: Boolean,
    val hotspotShareEnabled: Boolean,
    val usbProxyShareEnabled: Boolean,
    val appRoutingEnabled: Boolean,
    val appRoutingPackages: Set<String>
)
