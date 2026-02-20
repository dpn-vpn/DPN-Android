package com.oklookat.spectra.data.repository

import android.content.Context
import android.util.Base64
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.oklookat.spectra.data.ProfileDao
import com.oklookat.spectra.model.Group
import com.oklookat.spectra.model.Profile
import com.oklookat.spectra.model.ShareLinkParser
import com.oklookat.spectra.model.DPNrayConfigBuild
import com.oklookat.spectra.util.ConfigUtils
import com.oklookat.spectra.util.CountryUtils
import com.oklookat.spectra.util.LogManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import libv2ray.Libv2ray
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.charset.Charset
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProfileRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dao: ProfileDao
) {
    private val sharedPreferences = context.getSharedPreferences("profiles_prefs", Context.MODE_PRIVATE)
    private val client = OkHttpClient()

    private val profilesDir = File(context.filesDir, "profiles").apply {
        if (!exists()) mkdirs()
    }

    private var isEnvInitialized = false
    private val pingCache = ConcurrentHashMap<String, Pair<Long, Long>>()
    private val endpointCountryCache = ConcurrentHashMap<String, Pair<Long, Pair<String, String>>>()

    companion object {
        const val DEFAULT_PING_URL = "http://1.1.1.1/cdn-cgi/trace"
        private val SUPPORTED_SCHEMES = listOf("vless://", "vmess://", "ss://", "trojan://")
    }

    // --- Env Initialization ---

    private suspend fun ensureEnvInitialized() = withContext(Dispatchers.IO) {
        if (isEnvInitialized) return@withContext

        arrayOf("geoip.dat", "geosite.dat").forEach { fileName ->
            val file = File(context.filesDir, fileName)
            if (!file.exists()) {
                try {
                    context.assets.open(fileName).use { input ->
                        FileOutputStream(file).use { output -> input.copyTo(output) }
                    }
                } catch (e: Exception) {
                    LogManager.addLog("[ProfileRepo] Asset error: $fileName - ${e.message}")
                }
            }
        }

        try {
            val bytes = ByteArray(32)
            SecureRandom().nextBytes(bytes)
            val key = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            Libv2ray.initCoreEnv(context.filesDir.absolutePath, key)
            isEnvInitialized = true
        } catch (e: Exception) {
            LogManager.addLog("[ProfileRepo] Failed to init core env: ${e.message}")
        }
    }

    // --- Groups Logic ---

    fun getGroupsFlow(): Flow<List<Group>> = dao.getAllGroupsFlow()

    suspend fun getGroups(): List<Group> = withContext(Dispatchers.IO) {
        val groups = dao.getAllGroups()
        // Ensure Default group always exists in DB
        if (groups.none { it.id == Group.DEFAULT_GROUP_ID }) {
            val default = createDefaultGroup()
            dao.insertGroup(default)
            dao.getAllGroups()
        } else {
            groups
        }
    }

    private fun createDefaultGroup() = Group(id = Group.DEFAULT_GROUP_ID, name = "Default")

    suspend fun saveGroup(group: Group) = withContext(Dispatchers.IO) {
        dao.insertGroup(group)
    }

    suspend fun addRemoteGroup(
        name: String,
        url: String,
        autoUpdate: Boolean,
        interval: Int
    ): Result<Group> = withContext(Dispatchers.IO) {
        val groups = dao.getAllGroups()
        if (groups.any { it.name == name }) {
            return@withContext Result.failure(Exception("Group with this name already exists"))
        }

        val groupId = UUID.randomUUID().toString()
        val newGroup = Group(
            id = groupId,
            name = name,
            url = url,
            isRemote = true,
            autoUpdateEnabled = autoUpdate,
            autoUpdateIntervalMinutes = interval,
            lastUpdated = System.currentTimeMillis()
        )

        try {
            updateGroupProfiles(newGroup)
            dao.insertGroup(newGroup)
            Result.success(newGroup)
        } catch (e: Exception) {
            LogManager.addLog("[ProfileRepo] Failed to add remote group '$name': ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updateGroupProfiles(group: Group) = withContext(Dispatchers.IO) {
        val url = group.url ?: return@withContext
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "DPN/1.0")
            .build()
        
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw Exception("Failed to fetch group: ${response.code}")
                val body = response.body?.string() ?: throw Exception("Empty response body")
                
                val decodedBody = decodeSubscriptionBody(body)
                val links = extractSubscriptionLinks(decodedBody)

                if (links.isEmpty()) {
                    LogManager.addLog("[ProfileRepo] No valid links found in group '${group.name}'")
                    return@withContext
                }

                val currentProfiles = dao.getProfilesByGroup(group.id)
                currentProfiles.forEach { profile ->
                    profile.fileName?.let { File(profilesDir, it).delete() }
                }
                dao.deleteProfilesByGroup(group.id)

                val newProfiles = links.mapNotNull { link ->
                    runCatching {
                        val profileId = UUID.randomUUID().toString()
                        val fileName = "$profileId.txt"
                        File(profilesDir, fileName).writeText(link)

                        val name = ShareLinkParser.parse(link).getDisplayName()
                        val countryCode = CountryUtils.normalizeCountryCode("", "$name $link")

                        Profile(
                            id = profileId,
                            groupId = group.id,
                            name = name,
                            url = link,
                            isRemote = true,
                            isImported = true,
                            fileName = fileName,
                            lastUpdated = System.currentTimeMillis(),
                            countryCode = countryCode,
                            countryName = CountryUtils.normalizeCountryName(countryCode)
                        )
                    }.getOrElse { e ->
                        LogManager.addLog("[ProfileRepo] Skipped invalid subscription item: ${e.message}")
                        null
                    }
                }
                if (newProfiles.isEmpty()) {
                    LogManager.addLog("[ProfileRepo] No supported configs were parsed for group '${group.name}'")
                    return@withContext
                }
                dao.insertProfiles(newProfiles)
                LogManager.addLog("[ProfileRepo] Updated group '${group.name}' with ${newProfiles.size} profiles")
            }
        } catch (e: Exception) {
            LogManager.addLog("[ProfileRepo] Error updating group '${group.name}': ${e.message}")
            throw e
        }
    }

    suspend fun deleteGroup(groupId: String) = withContext(Dispatchers.IO) {
        if (groupId == Group.DEFAULT_GROUP_ID) return@withContext
        
        val profilesToDelete = dao.getProfilesByGroup(groupId)
        profilesToDelete.forEach { profile ->
            profile.fileName?.let { File(profilesDir, it).delete() }
        }
        
        dao.deleteProfilesByGroup(groupId)
        dao.deleteGroup(groupId)
    }

    // --- Profiles Logic ---

    fun getProfilesFlow(): Flow<List<Profile>> = dao.getAllProfilesFlow()

    suspend fun getProfiles(): List<Profile> = dao.getAllProfiles()

    fun getSelectedProfileId(): String? {
        return sharedPreferences.getString("selected_profile_id", null)
    }

    fun setSelectedProfileId(id: String?) {
        sharedPreferences.edit().putString("selected_profile_id", id).apply()
    }

    suspend fun addRemoteProfile(
        name: String,
        url: String,
        autoUpdate: Boolean,
        interval: Int,
        groupId: String = Group.DEFAULT_GROUP_ID,
        description: String = ""
    ): Result<Profile> = withContext(Dispatchers.IO) {
        val profiles = dao.getAllProfiles()
        if (profiles.any { it.name == name }) {
            return@withContext Result.failure(Exception("Profile with this name already exists"))
        }

        val profileId = UUID.randomUUID().toString()
        val fileName = "$profileId.json"
        
        try {
            downloadProfile(url, fileName)
            val newProfile = Profile(
                id = profileId,
                groupId = groupId,
                name = name,
                url = url,
                isRemote = true,
                autoUpdateEnabled = autoUpdate,
                autoUpdateIntervalMinutes = interval,
                lastUpdated = System.currentTimeMillis(),
                fileName = fileName,
                description = description,
                countryCode = CountryUtils.normalizeCountryCode("", "$name $url $description"),
                countryName = CountryUtils.normalizeCountryName("", "$name $url $description")
            )
            dao.insertProfile(newProfile)
            LogManager.addLog("[ProfileRepo] Added remote profile '$name'")
            Result.success(newProfile)
        } catch (e: Exception) {
            LogManager.addLog("[ProfileRepo] Failed to add remote profile '$name': ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(updatedProfile: Profile) = withContext(Dispatchers.IO) {
        dao.updateProfile(updatedProfile)
    }

    suspend fun downloadProfile(url: String, fileName: String): Boolean = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        val file = File(profilesDir, fileName)
        val oldContent = if (file.exists()) file.readText() else null
        
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw Exception("Failed to download: ${response.code}")
            val newBytes = response.body?.bytes() ?: throw Exception("Empty response body")
            val newContent = String(newBytes)
            
            if (oldContent == newContent) {
                return@withContext false
            }
            
            FileOutputStream(file).use { output ->
                output.write(newBytes)
            }
            return@withContext true
        }
    }

    suspend fun deleteProfiles(ids: Set<String>) = withContext(Dispatchers.IO) {
        val allProfiles = dao.getAllProfiles()
        val toDelete = allProfiles.filter { it.id in ids }
        
        toDelete.forEach { profile ->
            profile.fileName?.let {
                File(profilesDir, it).delete()
            }
        }
        
        dao.deleteProfiles(ids)
        
        val selectedId = getSelectedProfileId()
        if (selectedId in ids) {
            setSelectedProfileId(null)
        }
    }
    
    fun getProfileFile(profile: Profile): File? {
        return profile.fileName?.let { File(profilesDir, it) }
    }

    fun getProfileContent(profile: Profile): String? {
        val file = getProfileFile(profile) ?: return null
        if (!file.exists()) return null
        val content = file.readText(Charset.defaultCharset()).trim()
        
        if (content.startsWith("vless://") || content.startsWith("vmess://") || 
            content.startsWith("ss://") || content.startsWith("trojan://")) {
            return try {
                val shareLink = ShareLinkParser.parse(content)
                val outbound = DPNrayConfigBuild.fromShareLink(shareLink)
                if (outbound != null) {
                    DPNrayConfigBuild.buildFullConfig(outbound)
                } else {
                    content
                }
            } catch (e: Exception) {
                LogManager.addLog("[ProfileRepo] Error parsing share link for '${profile.name}': ${e.message}")
                content
            }
        }
        
        return content
    }

    suspend fun saveLocalProfile(
        name: String,
        content: String,
        groupId: String = Group.DEFAULT_GROUP_ID,
        description: String = "",
        isImported: Boolean = false
    ): Profile = withContext(Dispatchers.IO) {
        val profileId = UUID.randomUUID().toString()
        val fileName = "$profileId.json"
        
        val file = File(profilesDir, fileName)
        file.writeText(content)

        val newProfile = Profile(
            id = profileId,
            groupId = groupId,
            name = name,
            isRemote = false,
            fileName = fileName,
            isImported = isImported,
            description = description,
            countryCode = CountryUtils.normalizeCountryCode("", "$name $content $description"),
            countryName = CountryUtils.normalizeCountryName("", "$name $content $description")
        )
        dao.insertProfile(newProfile)
        newProfile
    }

    fun updateLocalProfileContent(profile: Profile, content: String): Boolean {
        val file = getProfileFile(profile) ?: return false
        val oldContent = if (file.exists()) file.readText() else null
        if (oldContent == content) return false
        file.writeText(content)
        return true
    }

    private fun decodeSubscriptionBody(rawBody: String): String {
        val trimmed = rawBody.trim()
        if (SUPPORTED_SCHEMES.any { trimmed.contains(it, ignoreCase = true) }) return trimmed
        val normalized = trimmed.replace("-", "+").replace("_", "/")
        val padded = normalized.padEnd(((normalized.length + 3) / 4) * 4, '=')
        val onceDecoded = runCatching { String(Base64.decode(padded, Base64.DEFAULT)) }
            .getOrElse { rawBody }
        if (SUPPORTED_SCHEMES.any { onceDecoded.contains(it, ignoreCase = true) }) return onceDecoded

        val normalized2 = onceDecoded.trim().replace("-", "+").replace("_", "/")
        val padded2 = normalized2.padEnd(((normalized2.length + 3) / 4) * 4, '=')
        return runCatching { String(Base64.decode(padded2, Base64.DEFAULT)) }
            .getOrElse { onceDecoded }
    }

    private fun extractSubscriptionLinks(text: String): List<String> {
        val tokenized = text
            .replace("\r", "\n")
            .replace(",", "\n")
            .split(Regex("\\s+"))
            .map { it.trim().trim('"', '\'', ',', ';') }
            .filter { token -> SUPPORTED_SCHEMES.any { token.startsWith(it, ignoreCase = true) } }

        if (tokenized.isNotEmpty()) return tokenized

        val regex = Regex("(?i)(vless|vmess|trojan|ss)://[^\\s\"'<>]+")
        return regex.findAll(text)
            .map { it.value.trim().trim('"', '\'', ',', ';') }
            .toList()
    }

    // --- Ping ---

    private fun normalizeForDelayTest(configJson: String): String {
        if (!configJson.trimStart().startsWith("{")) return configJson
        return runCatching {
            val root = JsonParser.parseString(configJson).asJsonObject

            val socksInbound = JsonObject().apply {
                addProperty("tag", "socks")
                addProperty("listen", "127.0.0.1")
                addProperty("port", 0)
                addProperty("protocol", "socks")
                add("settings", JsonObject().apply {
                    addProperty("auth", "noauth")
                    addProperty("udp", true)
                    addProperty("userLevel", 8)
                })
                add("sniffing", JsonObject().apply {
                    addProperty("enabled", true)
                    add("destOverride", JsonArray().apply {
                        add("http")
                        add("tls")
                    })
                })
            }
            root.add("inbounds", JsonArray().apply { add(socksInbound) })

            val routing = root.getAsJsonObject("routing") ?: JsonObject().also { root.add("routing", it) }
            val newRules = JsonArray()
            routing.getAsJsonArray("rules")?.forEach { ruleElem ->
                val rule = ruleElem.asJsonObject
                val inboundTags = rule.getAsJsonArray("inboundTag")
                val hasTunInbound = inboundTags?.any {
                    val tag = it.asString
                    tag.equals("tun", true) || tag.equals("tun-in", true)
                } == true
                if (!hasTunInbound) newRules.add(rule)
            }
            routing.add("rules", newRules)

            root.toString()
        }.getOrDefault(configJson)
    }

    private fun extractEndpointForFallback(raw: String, configJson: String): Pair<String, Int>? {
        return runCatching {
            if (raw.startsWith("vless://", true) ||
                raw.startsWith("vmess://", true) ||
                raw.startsWith("ss://", true) ||
                raw.startsWith("trojan://", true)
            ) {
                val share = ShareLinkParser.parse(raw)
                return share.host to share.port
            }
            val root = JsonParser.parseString(configJson).asJsonObject
            val outbounds = root.getAsJsonArray("outbounds") ?: return null
            for (i in 0 until outbounds.size()) {
                val outbound = outbounds[i].asJsonObject
                val protocol = outbound.get("protocol")?.asString?.lowercase() ?: continue
                val settings = outbound.getAsJsonObject("settings") ?: continue
                when (protocol) {
                    "vless", "vmess" -> {
                        val vnext = settings.getAsJsonArray("vnext") ?: continue
                        if (vnext.size() > 0) {
                            val n = vnext[0].asJsonObject
                            val host = n.get("address")?.asString ?: continue
                            val port = n.get("port")?.asInt ?: continue
                            return host to port
                        }
                    }
                    "trojan", "shadowsocks", "socks" -> {
                        val servers = settings.getAsJsonArray("servers") ?: continue
                        if (servers.size() > 0) {
                            val s = servers[0].asJsonObject
                            val host = s.get("address")?.asString ?: continue
                            val port = s.get("port")?.asInt ?: continue
                            return host to port
                        }
                    }
                }
            }
            null
        }.getOrNull()
    }

    private fun tcpConnectLatency(host: String, port: Int, timeoutMs: Int = 2000): Long {
        val start = System.nanoTime()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
        }
        return ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
    }

    private fun measureDelayMedian(configJson: String, probe: String, attempts: Int): Long {
        val samples = mutableListOf<Long>()
        repeat(attempts) {
            runCatching { Libv2ray.measureOutboundDelay(configJson, probe) }
                .getOrNull()
                ?.takeIf { it >= 0L }
                ?.let { samples.add(it) }
        }
        if (samples.isEmpty()) return -1L
        val sorted = samples.sorted()
        return sorted[sorted.size / 2]
    }

    suspend fun measurePing(
        profile: Profile,
        url: String = DEFAULT_PING_URL,
        forceRefresh: Boolean = false,
        accurate: Boolean = false
    ): Long = withContext(Dispatchers.IO) {
        ensureEnvInitialized()
        val cached = pingCache[profile.id]
        val now = System.currentTimeMillis()
        if (!forceRefresh && cached != null && now - cached.first < 45_000L && cached.second >= 0L) {
            return@withContext cached.second
        }
        val file = getProfileFile(profile)
        val raw = file?.takeIf { it.exists() }?.readText(Charset.defaultCharset())?.trim().orEmpty()

        val configJson = try {
            if (raw.startsWith("vless://", true) ||
                raw.startsWith("vmess://", true) ||
                raw.startsWith("ss://", true) ||
                raw.startsWith("trojan://", true)
            ) {
                val shareLink = ShareLinkParser.parse(raw)
                val outbound = DPNrayConfigBuild.fromShareLink(shareLink)
                if (outbound != null) DPNrayConfigBuild.buildDelayTestConfig(outbound) else getProfileContent(profile)
            } else {
                getProfileContent(profile)
            }
        } catch (_: Exception) {
            getProfileContent(profile)
        } ?: return@withContext -1L
        val delayConfigJson = normalizeForDelayTest(configJson)

        val probeUrls = listOf(
            url,
            "https://www.gstatic.com/generate_204",
            "http://1.1.1.1/cdn-cgi/trace"
        ).distinct()
        var lastError: Throwable? = null
        val attempts = if (accurate) 3 else 2
        for (probe in probeUrls) {
            try {
                val delayValue = measureDelayMedian(delayConfigJson, probe, attempts)
                if (delayValue >= 0) {
                    val updatedProfile = profile.copy(lastPing = delayValue)
                    dao.updateProfile(updatedProfile)
                    pingCache[profile.id] = System.currentTimeMillis() to delayValue
                    return@withContext delayValue
                }
            } catch (e: Exception) {
                val cause = e.cause?.message ?: e.message
                LogManager.addLog("[ProfileRepo] Core ping failed on probe $probe: $cause")
                lastError = e
            }
        }

        val endpoint = extractEndpointForFallback(raw, configJson)
        if (endpoint != null) {
            val (host, port) = endpoint
            runCatching { tcpConnectLatency(host, port) }.onSuccess { latency ->
                val updatedProfile = profile.copy(lastPing = latency)
                dao.updateProfile(updatedProfile)
                pingCache[profile.id] = System.currentTimeMillis() to latency
                LogManager.addLog("[ProfileRepo] Ping fallback (tcp connect) for '${profile.name}': ${latency}ms")
                return@withContext latency
            }.onFailure { lastError = it }
        }

        LogManager.addLog("[ProfileRepo] Ping failed for '${profile.name}': ${lastError?.message ?: "all probes failed"}")
        val updatedProfile = profile.copy(lastPing = -1L)
        dao.updateProfile(updatedProfile)
        pingCache[profile.id] = System.currentTimeMillis() to -1L
        -1L
    }

    suspend fun refreshCountry(profile: Profile): Profile = withContext(Dispatchers.IO) {
        val content = getProfileContent(profile).orEmpty()
        val detected = CountryUtils.normalizeCountryCode("", "${profile.name} ${profile.url.orEmpty()} $content ${profile.description}")
        if (detected.isNotBlank()) {
            val updated = profile.copy(
                countryCode = detected,
                countryName = CountryUtils.normalizeCountryName(detected)
            )
            dao.updateProfile(updated)
            return@withContext updated
        }

        val endpoint = extractEndpointForFallback(content, content) ?: return@withContext profile
        val ip = runCatching { InetAddress.getByName(endpoint.first).hostAddress }.getOrNull() ?: return@withContext profile
        val cacheHit = endpointCountryCache[ip]
        val now = System.currentTimeMillis()
        if (cacheHit != null && now - cacheHit.first < 24 * 60 * 60 * 1000L) {
            val (cc, cn) = cacheHit.second
            if (cc.isNotBlank()) {
                val updated = profile.copy(countryCode = cc, countryName = cn)
                dao.updateProfile(updated)
                return@withContext updated
            }
            return@withContext profile
        }

        val candidates = listOf(
            "http://ip-api.com/json/$ip?fields=status,country,countryCode",
            "https://ipapi.co/$ip/json/"
        )
        for (geoUrl in candidates) {
            runCatching {
                val request = Request.Builder().url(geoUrl).header("User-Agent", "DPN/1.0").build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@use
                    val obj = JsonParser.parseString(body).asJsonObject
                    val code = when {
                        obj.has("countryCode") -> obj.get("countryCode").asString
                        obj.has("country_code") -> obj.get("country_code").asString
                        else -> ""
                    }.uppercase()
                    val name = when {
                        obj.has("country") -> obj.get("country").asString
                        obj.has("country_name") -> obj.get("country_name").asString
                        else -> CountryUtils.normalizeCountryName(code)
                    }
                    val normalizedCode = CountryUtils.normalizeCountryCode(code)
                    val normalizedName = CountryUtils.normalizeCountryName(normalizedCode)
                    endpointCountryCache[ip] = System.currentTimeMillis() to (normalizedCode to if (normalizedName == "Unknown") name else normalizedName)
                    if (normalizedCode.isNotBlank()) {
                        val updated = profile.copy(
                            countryCode = normalizedCode,
                            countryName = if (normalizedName == "Unknown") name else normalizedName
                        )
                        dao.updateProfile(updated)
                        return@withContext updated
                    }
                }
            }
        }
        profile
    }

    suspend fun refreshProfileDiagnostics(profile: Profile): Profile = withContext(Dispatchers.IO) {
        val refreshed = refreshCountry(profile)
        val ping = measurePing(refreshed, forceRefresh = true, accurate = true)
        refreshed.copy(lastPing = ping)
    }

    suspend fun measurePings(profiles: List<Profile>, url: String = DEFAULT_PING_URL) = withContext(Dispatchers.IO) {
        val limiter = Semaphore(permits = 6)
        profiles.map { profile ->
            async {
                limiter.withPermit {
                    measurePing(profile, url)
                }
            }
        }.awaitAll()
    }
}
