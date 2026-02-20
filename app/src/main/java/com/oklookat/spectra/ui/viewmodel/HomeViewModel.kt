package com.oklookat.spectra.ui.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.oklookat.spectra.data.repository.ProfileRepository
import com.oklookat.spectra.domain.usecase.profile.GetProfileContentUseCase
import com.oklookat.spectra.domain.usecase.profile.GetProfilesUseCase
import com.oklookat.spectra.domain.usecase.settings.GetSettingsUseCase
import com.oklookat.spectra.domain.usecase.settings.SetAutoConnectBestUseCase
import com.oklookat.spectra.domain.usecase.settings.SetSelectedProfileIdUseCase
import com.oklookat.spectra.model.Profile
import com.oklookat.spectra.service.DPNrayVpnService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getProfilesUseCase: GetProfilesUseCase,
    private val getSettingsUseCase: GetSettingsUseCase,
    private val setSelectedProfileIdUseCase: SetSelectedProfileIdUseCase,
    private val getProfileContentUseCase: GetProfileContentUseCase,
    private val profileRepository: ProfileRepository,
    private val setAutoConnectBestUseCase: SetAutoConnectBestUseCase
) : ViewModel() {

    var uiState by mutableStateOf(HomeUiState())
        private set
    private var autoConnectJob: Job? = null
    private var backgroundScanJob: Job? = null

    init {
        // Observe VPN status
        DPNrayVpnService.isRunning
            .onEach { isRunning ->
                uiState = uiState.copy(isVpnEnabled = isRunning)
            }
            .launchIn(viewModelScope)
        DPNrayVpnService.trafficStats
            .onEach { stats ->
                uiState = uiState.copy(
                    uploadBytes = stats.uploadBytes,
                    downloadBytes = stats.downloadBytes
                )
            }
            .launchIn(viewModelScope)

        // Combine profiles and settings
        combine(
            getProfilesUseCase(),
            getSettingsUseCase()
        ) { profiles, settings ->
            uiState = uiState.copy(
                profiles = profiles,
                selectedProfileId = settings.selectedProfileId,
                connectionNetwork = settings.connectionNetwork,
                autoConnectBest = settings.autoConnectBest
            )
        }.launchIn(viewModelScope)
    }

    fun selectProfile(id: String?) {
        viewModelScope.launch {
            setSelectedProfileIdUseCase(id)
        }
    }

    fun getSelectedProfileContent(): String? {
        val profile = uiState.profiles.find { it.id == uiState.selectedProfileId } ?: return null
        return getProfileContentUseCase(profile)
    }

    fun updateVpnStatus() {
        uiState = uiState.copy(isVpnEnabled = DPNrayVpnService.isServiceRunning)
    }

    fun measureSelectedPing() {
        val profile = uiState.profiles.find { it.id == uiState.selectedProfileId } ?: return
        viewModelScope.launch {
            profileRepository.measurePing(profile)
        }
    }

    fun refreshSelectedConnectionInfo() {
        val profile = uiState.profiles.find { it.id == uiState.selectedProfileId } ?: return
        viewModelScope.launch {
            profileRepository.refreshProfileDiagnostics(profile)
        }
    }

    fun measureAllPings() {
        viewModelScope.launch {
            profileRepository.measurePings(uiState.profiles)
        }
    }

    fun setAutoConnectBest(enabled: Boolean) {
        viewModelScope.launch {
            setAutoConnectBestUseCase(enabled)
            if (!enabled) {
                cancelAutoConnectScan()
                uiState = uiState.copy(
                    isAutoConnecting = false,
                    currentTestingName = null,
                    bestProfileName = null,
                    bestPing = null,
                    testedProfiles = emptyList(),
                    scannedCount = 0,
                    totalCount = 0,
                    isBackgroundScanRunning = false
                )
            }
        }
    }

    fun cancelAutoConnectScan() {
        autoConnectJob?.cancel()
        backgroundScanJob?.cancel()
        autoConnectJob = null
        backgroundScanJob = null
        uiState = uiState.copy(
            isAutoConnecting = false,
            isBackgroundScanRunning = false,
            currentTestingName = null
        )
    }

    fun connectWithBestProfile(onToggleVpn: (Boolean) -> Unit) {
        if (!uiState.autoConnectBest) {
            onToggleVpn(true)
            return
        }

        cancelAutoConnectScan()
        autoConnectJob = viewModelScope.launch {
            val snapshot = uiState.profiles
            if (snapshot.isEmpty()) {
                onToggleVpn(true)
                return@launch
            }
            val total = snapshot.size
            val tested = mutableListOf<String>()
            uiState = uiState.copy(
                isAutoConnecting = true,
                currentTestingName = null,
                bestProfileName = null,
                bestPing = null,
                testedProfiles = emptyList(),
                scannedCount = 0,
                totalCount = total,
                isBackgroundScanRunning = false
            )

            val firstPass = mutableListOf<Pair<Profile, Long>>()
            val initialResults = coroutineScope {
                val limiter = Semaphore(permits = 6)
                snapshot.map { profile ->
                    async {
                        limiter.withPermit {
                            val ping = profileRepository.measurePing(profile, forceRefresh = true, accurate = false)
                            profile to ping
                        }
                    }
                }
            }

            var scanned = 0
            initialResults.forEach { deferred ->
                val (profile, ping) = deferred.await()
                firstPass.add(profile to ping)
                tested.add(profile.name)
                if (tested.size > 8) tested.removeFirst()
                scanned++
                val best = firstPass.filter { it.second > 0 }.minByOrNull { it.second }
                uiState = uiState.copy(
                    currentTestingName = profile.name,
                    testedProfiles = tested.toList(),
                    bestProfileName = best?.first?.name,
                    bestPing = best?.second,
                    scannedCount = scanned,
                    totalCount = total
                )
            }

            val finalists = firstPass
                .filter { it.second > 0 }
                .sortedBy { it.second }
                .take(5)
                .map { it.first }
                .ifEmpty { snapshot.take(1) }

            val refined = finalists.map { candidate ->
                candidate to profileRepository.measurePing(candidate, forceRefresh = true, accurate = true)
            }
            val bestProfile = refined
                .filter { it.second > 0 }
                .minByOrNull { it.second }
                ?.first ?: firstPass.filter { it.second > 0 }.minByOrNull { it.second }?.first ?: snapshot.first()

            setSelectedProfileIdUseCase(bestProfile.id)
            uiState = uiState.copy(
                isAutoConnecting = false,
                currentTestingName = null,
                isBackgroundScanRunning = false,
                bestProfileName = bestProfile.name,
                bestPing = refined.firstOrNull { it.first.id == bestProfile.id }?.second ?: firstPass.firstOrNull { it.first.id == bestProfile.id }?.second,
                scannedCount = scanned,
                totalCount = total
            )
            onToggleVpn(true)
        }
    }
}
