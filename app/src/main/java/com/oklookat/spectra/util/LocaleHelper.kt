package com.oklookat.spectra.util

import android.content.Context
import android.os.Build
import android.os.LocaleList
import androidx.appcompat.app.AppCompatDelegate
import java.util.Locale

object LocaleHelper {

    fun setLocale(context: Context, language: String): Context {
        // Persist language choice (usually in prefs, but assuming passed 'language' is correct)
        // Set for AppCompat
        @Suppress("DEPRECATION")
        val locale = if (language == "zh") Locale.SIMPLIFIED_CHINESE else Locale(language)
        Locale.setDefault(locale)

        val config = context.resources.configuration
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        
        return context.createConfigurationContext(config)
    }

    fun onAttach(context: Context): Context {
        // Read from prefs -> defaulted to "en" for now in logic, 
        // but typically should read from DataStore.
        // For now, this is a helper.
        return context
    }
}
