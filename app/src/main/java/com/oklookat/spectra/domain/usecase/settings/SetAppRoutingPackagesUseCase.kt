package com.oklookat.spectra.domain.usecase.settings

import com.oklookat.spectra.data.repository.SettingsRepository
import javax.inject.Inject

class SetAppRoutingPackagesUseCase @Inject constructor(
    private val repository: SettingsRepository
) {
    suspend operator fun invoke(packages: Set<String>) = repository.setAppRoutingPackages(packages)
}

