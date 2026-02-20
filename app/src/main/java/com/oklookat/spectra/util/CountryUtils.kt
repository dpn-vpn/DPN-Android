package com.oklookat.spectra.util

import java.util.Locale

object CountryUtils {

    private val blockedCountryCodes = setOf("IR")

    private val aliases = linkedMapOf(
        "US" to listOf("united states", "usa", "america", "new york", "los angeles", "miami", "dallas"),
        "GB" to listOf("united kingdom", "uk", "england", "london", "manchester"),
        "DE" to listOf("germany", "deutschland", "berlin", "frankfurt", "munich"),
        "NL" to listOf("netherlands", "holland", "amsterdam", "rotterdam"),
        "FR" to listOf("france", "paris", "marseille"),
        "IT" to listOf("italy", "roma", "milan"),
        "ES" to listOf("spain", "madrid", "barcelona"),
        "PT" to listOf("portugal", "lisbon"),
        "CH" to listOf("switzerland", "zurich", "geneva"),
        "AT" to listOf("austria", "vienna"),
        "BE" to listOf("belgium", "brussels"),
        "SE" to listOf("sweden", "stockholm"),
        "NO" to listOf("norway", "oslo"),
        "DK" to listOf("denmark", "copenhagen"),
        "FI" to listOf("finland", "helsinki"),
        "PL" to listOf("poland", "warsaw"),
        "CZ" to listOf("czech", "prague"),
        "RO" to listOf("romania", "bucharest"),
        "HU" to listOf("hungary", "budapest"),
        "GR" to listOf("greece", "athens"),
        "TR" to listOf("turkey", "ankara", "istanbul"),
        "RU" to listOf("russia", "moscow", "saint petersburg"),
        "UA" to listOf("ukraine", "kyiv"),
        "AE" to listOf("uae", "emirates", "dubai", "abu dhabi"),
        "SA" to listOf("saudi", "riyadh", "jeddah"),
        "QA" to listOf("qatar", "doha"),
        "KW" to listOf("kuwait"),
        "BH" to listOf("bahrain"),
        "OM" to listOf("oman"),
        "IQ" to listOf("iraq", "baghdad"),
        "IL" to listOf("israel", "tel aviv", "jerusalem"),
        "EG" to listOf("egypt", "cairo"),
        "ZA" to listOf("south africa", "johannesburg"),
        "IN" to listOf("india", "mumbai", "delhi", "bangalore"),
        "PK" to listOf("pakistan", "karachi"),
        "BD" to listOf("bangladesh", "dhaka"),
        "LK" to listOf("sri lanka"),
        "TH" to listOf("thailand", "bangkok"),
        "MY" to listOf("malaysia", "kuala lumpur"),
        "SG" to listOf("singapore"),
        "ID" to listOf("indonesia", "jakarta"),
        "VN" to listOf("vietnam", "hanoi", "ho chi minh"),
        "PH" to listOf("philippines", "manila"),
        "KR" to listOf("south korea", "korea", "seoul"),
        "JP" to listOf("japan", "tokyo", "osaka"),
        "TW" to listOf("taiwan", "taipei"),
        "HK" to listOf("hong kong"),
        "MO" to listOf("macau"),
        "CN" to listOf("china", "beijing", "shanghai", "guangzhou"),
        "AU" to listOf("australia", "sydney", "melbourne"),
        "NZ" to listOf("new zealand", "auckland"),
        "CA" to listOf("canada", "toronto", "vancouver", "montreal"),
        "MX" to listOf("mexico", "mexico city"),
        "BR" to listOf("brazil", "sao paulo", "rio"),
        "AR" to listOf("argentina", "buenos aires"),
        "CL" to listOf("chile", "santiago"),
        "CO" to listOf("colombia", "bogota")
    )

    fun detectCountryCode(vararg hints: String?): String {
        val normalized = hints
            .filterNotNull()
            .joinToString(" ")
            .lowercase(Locale.ROOT)

        if (normalized.isBlank()) return ""

        detectCountryFromFlagEmoji(normalized)?.let { return it }
        detectCountryFromIsoToken(normalized)?.let { return it }
        detectCountryFromToken(normalized)?.let { return it }

        val detected = aliases.entries.firstOrNull { (_, keys) ->
            keys.any { key -> normalized.contains(key) }
        }?.key.orEmpty()
        return if (blockedCountryCodes.contains(detected)) "" else detected
    }

    private fun detectCountryFromFlagEmoji(text: String): String? {
        return when {
            text.contains("\uD83C\uDDFA\uD83C\uDDF8") -> "US"
            text.contains("\uD83C\uDDEC\uD83C\uDDE7") -> "GB"
            text.contains("\uD83C\uDDE9\uD83C\uDDEA") -> "DE"
            text.contains("\uD83C\uDDF3\uD83C\uDDF1") -> "NL"
            text.contains("\uD83C\uDDEB\uD83C\uDDF7") -> "FR"
            text.contains("\uD83C\uDDEF\uD83C\uDDF5") -> "JP"
            text.contains("\uD83C\uDDF0\uD83C\uDDF7") -> "KR"
            text.contains("\uD83C\uDDE8\uD83C\uDDF3") -> "CN"
            text.contains("\uD83C\uDDE8\uD83C\uDDE6") -> "CA"
            text.contains("\uD83C\uDDE6\uD83C\uDDFA") -> "AU"
            else -> null
        }
    }

    private fun detectCountryFromIsoToken(text: String): String? {
        val regex = Regex("(^|[^a-z])([a-z]{2})([^a-z]|$)")
        return regex.findAll(text)
            .map { it.groupValues[2].uppercase(Locale.ROOT) }
            .firstOrNull { aliases.containsKey(it) && !blockedCountryCodes.contains(it) }
    }

    private fun detectCountryFromToken(text: String): String? {
        val patterns = mapOf(
            "US" to listOf("(us)", "[us]", " us ", "-us-", " us-"),
            "GB" to listOf("(uk)", "[uk]", "(gb)", "[gb]", " uk ", " gb "),
            "DE" to listOf("(de)", "[de]", " de ", "-de-", " de-"),
            "NL" to listOf("(nl)", "[nl]", " nl ", "-nl-", " nl-"),
            "FR" to listOf("(fr)", "[fr]", " fr ", "-fr-", " fr-"),
            "JP" to listOf("(jp)", "[jp]", " jp "),
            "KR" to listOf("(kr)", "[kr]", " kr "),
            "SG" to listOf("(sg)", "[sg]", " sg "),
            "TR" to listOf("(tr)", "[tr]", " tr "),
            "AE" to listOf("(ae)", "[ae]", " ae ")
        )
        val detected = patterns.entries.firstOrNull { (_, keys) -> keys.any { text.contains(it) } }?.key
        return if (detected != null && blockedCountryCodes.contains(detected)) null else detected
    }

    fun getCountryName(code: String): String {
        val normalized = code.uppercase(Locale.ROOT)
        if (normalized.isBlank() || blockedCountryCodes.contains(normalized)) return "Unknown"
        return runCatching {
            Locale("", normalized).getDisplayCountry(Locale.ENGLISH).ifBlank { "Unknown" }
        }.getOrDefault("Unknown")
    }

    fun getFlagEmoji(countryCode: String, fallbackName: String = ""): String? {
        val code = countryCode.ifBlank { detectCountryCode(fallbackName) }.uppercase(Locale.ROOT)
        if (code.length != 2 || blockedCountryCodes.contains(code)) return null
        if (!code.all { it in 'A'..'Z' }) return null
        val first = Character.toChars(0x1F1E6 + (code[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (code[1] - 'A'))
        return String(first) + String(second)
    }

    fun normalizeCountryCode(countryCode: String, fallbackName: String = ""): String {
        val code = countryCode.ifBlank { detectCountryCode(fallbackName) }.uppercase(Locale.ROOT)
        return if (blockedCountryCodes.contains(code)) "" else code
    }

    fun normalizeCountryName(countryCode: String, fallbackName: String = ""): String {
        return getCountryName(normalizeCountryCode(countryCode, fallbackName))
    }

    // Kept for compatibility with existing call sites; preferred UI path is getFlagEmoji().
    fun getFlagDrawableRes(countryCode: String, fallbackName: String = ""): Int {
        return when (normalizeCountryCode(countryCode, fallbackName)) {
            "US" -> com.oklookat.spectra.R.drawable.flag_us
            "GB" -> com.oklookat.spectra.R.drawable.flag_gb
            "DE" -> com.oklookat.spectra.R.drawable.flag_de
            "NL" -> com.oklookat.spectra.R.drawable.flag_nl
            else -> com.oklookat.spectra.R.drawable.ic_globe
        }
    }
}
