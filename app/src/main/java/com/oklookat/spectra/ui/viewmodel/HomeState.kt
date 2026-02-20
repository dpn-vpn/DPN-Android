package com.oklookat.spectra.ui.viewmodel

import com.oklookat.spectra.model.Profile
import com.oklookat.spectra.service.DPNrayVpnService

data class HomeUiState(
    val isVpnEnabled: Boolean = DPNrayVpnService.isServiceRunning,
    val profiles: List<Profile> = emptyList(),
    val selectedProfileId: String? = null,
    val connectionNetwork: String = "xray",
    val uploadBytes: Long = 0L,
    val downloadBytes: Long = 0L,
    val autoConnectBest: Boolean = false,
    val isAutoConnecting: Boolean = false,
    val currentTestingName: String? = null,
    val bestProfileName: String? = null,
    val bestPing: Long? = null,
    val testedProfiles: List<String> = emptyList(),
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val isBackgroundScanRunning: Boolean = false
)
