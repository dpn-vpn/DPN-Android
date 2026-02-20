package com.oklookat.spectra.service

// ... imports ...
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.net.TrafficStats
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.oklookat.spectra.MainActivity
import com.oklookat.spectra.R
import com.oklookat.spectra.util.LogManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.delay
import libv2ray.CoreCallbackHandler
import libv2ray.CoreController
import libv2ray.Libv2ray
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

class DPNrayVpnService : VpnService() {

    inner class ServiceBinder : Binder() {
        fun getService(): DPNrayVpnService = this@DPNrayVpnService
    }

    private val binder = ServiceBinder()
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private val lifecycleLock = ReentrantLock()

    companion object {
        private const val TAG = "DPNrayVpnService"
        private const val NOTIFICATION_ID = 1
        private const val NOTIFICATION_CHANNEL_ID = "DPNrayVpnServiceChannel"
        const val ACTION_STOP = "com.oklookat.spectra.STOP_VPN"

        private val _isRunning = MutableStateFlow(false)
        val isRunning = _isRunning.asStateFlow()
        private val _trafficStats = MutableStateFlow(TrafficSnapshot())
        val trafficStats = _trafficStats.asStateFlow()

        val isServiceRunning: Boolean get() = _isRunning.value

        @Volatile
        var runningProfileId: String? = null
            private set

        fun startOrRestart(
            context: Context,
            configJson: String,
            rawProfileContent: String?,
            profileId: String?,
            enableIpv6: Boolean,
            vpnAddress: String,
            vpnDns: String,
            vpnAddressIpv6: String,
            vpnDnsIpv6: String,
            vpnMtu: Int,
            appRoutingEnabled: Boolean,
            appRoutingPackages: List<String>
        ) {
            val intent = Intent(context, DPNrayVpnService::class.java).apply {
                putExtra("CONFIG_JSON", configJson)
                putExtra("PROFILE_RAW_CONTENT", rawProfileContent)
                putExtra("PROFILE_ID", profileId)
                putExtra("ENABLE_IPV6", enableIpv6)
                putExtra("VPN_ADDRESS", vpnAddress)
                putExtra("VPN_DNS", vpnDns)
                putExtra("VPN_ADDRESS_IPV6", vpnAddressIpv6)
                putExtra("VPN_DNS_IPV6", vpnDnsIpv6)
                putExtra("VPN_MTU", vpnMtu)
                putExtra("APP_ROUTING_ENABLED", appRoutingEnabled)
                putStringArrayListExtra("APP_ROUTING_PACKAGES", ArrayList(appRoutingPackages))
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }

    data class TrafficSnapshot(
        val uploadBytes: Long = 0L,
        val downloadBytes: Long = 0L
    )

    private var vpnInterface: ParcelFileDescriptor? = null

    @Volatile
    private var coreController: CoreController? = null

    @Volatile
    private var logcatProcess: Process? = null
    private var trafficMonitorJob: kotlinx.coroutines.Job? = null
    private var coreWatchdogJob: kotlinx.coroutines.Job? = null
    private val stopping = AtomicBoolean(false)

    private var connectivityManager: ConnectivityManager? = null

    // Network Callback
    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            super.onAvailable(network)
            runCatching { setUnderlyingNetworks(arrayOf(network)) }
        }

        override fun onLost(network: Network) {
            super.onLost(network)
            runCatching { setUnderlyingNetworks(null) }
            if (_isRunning.value) {
                LogManager.addLog("[Service] Network lost. Waiting for reconnection...")
            }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            super.onCapabilitiesChanged(network, networkCapabilities)
            runCatching { setUnderlyingNetworks(arrayOf(network)) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action == VpnService.SERVICE_INTERFACE) {
            return super.onBind(intent)
        }
        return binder
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        
        serviceScope.launch {
            withContext(Dispatchers.IO) {
                copyAssetsToFilesDir()
                try {
                    val key = generateRandom32ByteKey()
                    Libv2ray.initCoreEnv(filesDir.absolutePath, key)
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to init core env", e)
                    LogManager.addLog("[Service] Failed to init core environment: ${e.message}")
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopVpn()
            return START_STICKY
        }

        val configJson = intent?.getStringExtra("CONFIG_JSON") ?: ""
        val profileId = intent?.getStringExtra("PROFILE_ID")

        serviceScope.launch {
            val config = configJson

            if (config.isBlank()) {
                Log.e(TAG, "No config found, stopping service")
                LogManager.addLog("[Service] Stopping: No DPNray configuration provided in start intent")
                stopVpn()
                return@launch
            }

            val enableIpv6 = intent?.getBooleanExtra("ENABLE_IPV6", false) ?: false
            val vpnAddress = intent?.getStringExtra("VPN_ADDRESS") ?: "10.0.0.1"
            val vpnDns = intent?.getStringExtra("VPN_DNS") ?: "1.1.1.1"
            val vpnAddressIpv6 = intent?.getStringExtra("VPN_ADDRESS_IPV6") ?: "fd00::1"
            val vpnDnsIpv6 = intent?.getStringExtra("VPN_DNS_IPV6") ?: "2606:4700:4700::1111"
            val vpnMtu = intent?.getIntExtra("VPN_MTU", 1500) ?: 1500
            val appRoutingEnabled = intent?.getBooleanExtra("APP_ROUTING_ENABLED", false) ?: false
            val appRoutingPackages = intent?.getStringArrayListExtra("APP_ROUTING_PACKAGES") ?: emptyList()

            val vpnParams = VpnParams(
                enableIpv6 = enableIpv6,
                vpnAddress = vpnAddress,
                vpnDns = vpnDns,
                vpnAddressIpv6 = vpnAddressIpv6,
                vpnDnsIpv6 = vpnDnsIpv6,
                vpnMtu = vpnMtu,
                appRoutingEnabled = appRoutingEnabled,
                appRoutingPackages = appRoutingPackages
            )

            withContext(Dispatchers.IO) {
                lifecycleLock.withLock {
                    runningProfileId = profileId
                    startVpnLocked(config, vpnParams)
                }
            }
            
            // Register network callback for stability and base-network pinning
            try {
                runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
                val builder = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    builder.addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
                }
                connectivityManager?.registerNetworkCallback(builder.build(), networkCallback)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to register network callback", e)
            }
        }

        return START_STICKY
    }

    private data class VpnParams(
        val enableIpv6: Boolean,
        val vpnAddress: String,
        val vpnDns: String,
        val vpnAddressIpv6: String,
        val vpnDnsIpv6: String,
        val vpnMtu: Int,
        val appRoutingEnabled: Boolean,
        val appRoutingPackages: List<String>
    )

    private fun startVpnLocked(configJson: String, params: VpnParams) {
        stopping.set(false)
        LogManager.addLog("[Service] Mode: DPNray/Xray")
        stopCoreLocked()
        closeVpnInterfaceLocked()

        try {
            val safeMtu = params.vpnMtu.coerceIn(1280, 1500)
            val builder = Builder()
                .addAddress(params.vpnAddress, 30)
                .addRoute("0.0.0.0", 0)
                .addDnsServer(params.vpnDns)
                .setMtu(safeMtu)
                .setSession("DPN")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { builder.setMetered(false) }
            }

            // Keep tunnel global for connection stability; per-app routing can unintentionally
            // exclude target apps and look like "VPN connected but no traffic".
            runCatching { builder.addDisallowedApplication(packageName) }
            if (params.appRoutingEnabled) {
                LogManager.addLog("[Service] App routing is enabled in settings but bypassed in runtime for stability.")
            }

            if (params.enableIpv6) {
                builder.addAddress(params.vpnAddressIpv6, 126)
                builder.addRoute("::", 0)
                builder.addDnsServer(params.vpnDnsIpv6)
            }

            vpnInterface = builder.establish()

            val pfd = vpnInterface
            if (pfd == null) {
                val errorMsg = "Failed to establish VPN interface: Permission denied or system busy"
                Log.e(TAG, errorMsg)
                LogManager.addLog("[Service] $errorMsg")
                return
            }

            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }

            val vpnFd = pfd.fd
            startXrayCoreLocked(configJson, vpnFd)

            if (!waitForCoreRunning(timeoutMs = 10_000L)) {
                LogManager.addLog("[Service] Core did not reach running state in time.")
                throw IllegalStateException("core startup timeout")
            }
            _isRunning.value = true
            startTrafficMonitor()
            startCoreWatchdog()
        } catch (e: Exception) {
            val errorMsg = "VPN setup failed: ${e.message}"
            Log.e(TAG, errorMsg, e)
            LogManager.addLog("[Service] $errorMsg")
            lifecycleLock.withLock {
                stopCoreLocked()
                closeVpnInterfaceLocked()
            }
            _isRunning.value = false
            stopTrafficMonitor()
            stopSelf()
        }
    }

    private fun startXrayCoreLocked(configJson: String, vpnFd: Int) {
        val callback = object : CoreCallbackHandler {
            override fun onEmitStatus(p0: Long, p1: String?): Long {
                if (!p1.isNullOrBlank()) {
                    LogManager.addLog("[Core] $p1")
                }
                return 0
            }
            override fun shutdown(): Long {
                LogManager.addLog("[Core] Shutdown callback received")
                return 0
            }
            override fun startup(): Long = 0
        }

        coreController = Libv2ray.newCoreController(callback)
        thread(start = true, name = "DPNrayCoreThread") {
            try {
                LogManager.addLog("[Service] Starting DPNray core...")
                coreController?.startLoop(configJson, vpnFd)
            } catch (e: Exception) {
                val errorMsg = "Core loop error: ${e.message}"
                Log.e(TAG, errorMsg, e)
                LogManager.addLog("[Service] $errorMsg")
            } finally {
                if (_isRunning.value && !stopping.get()) {
                    LogManager.addLog("[Service] Core loop exited unexpectedly. Disconnecting.")
                    stopVpn()
                }
            }
        }
    }

    private fun stopCoreLocked() {
        try {
            coreController?.stopLoop()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping core loop", e)
        }
        coreController = null
    }

    private fun waitForCoreRunning(timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val running = runCatching { coreController?.isRunning ?: false }.getOrDefault(false)
            if (running) return true
            Thread.sleep(200)
        }
        return false
    }

    private fun closeVpnInterfaceLocked() {
        try {
            vpnInterface?.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing VPN interface", e)
        }
        vpnInterface = null
    }

    private fun stopVpn() {
        if (!stopping.compareAndSet(false, true)) return
        LogManager.addLog("[Service] stopVpn invoked")
        serviceScope.launch {
            try {
                connectivityManager?.unregisterNetworkCallback(networkCallback)
            } catch (_: Exception) {}
            
            withContext(Dispatchers.IO) {
                lifecycleLock.withLock {
                    runningProfileId = null
                    runCatching { logcatProcess?.destroy() }
                    logcatProcess = null
                    runCatching { stopCoreLocked() }
                    runCatching { closeVpnInterfaceLocked() }
                }
            }
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Exception) {}
            _isRunning.value = false
            stopTrafficMonitor()
            stopCoreWatchdog()
            stopSelf()
        }
    }

    private fun startTrafficMonitor() {
        stopTrafficMonitor()
        val baselineRx = TrafficStats.getTotalRxBytes().coerceAtLeast(0L)
        val baselineTx = TrafficStats.getTotalTxBytes().coerceAtLeast(0L)
        _trafficStats.value = TrafficSnapshot()

        trafficMonitorJob = serviceScope.launch(Dispatchers.IO) {
            while (isActive && _isRunning.value) {
                // Read VPN interface stats if possible, or total device delta
                // Using total device delta often acts as a good enough proxy for VPN usage when VPN is global
                val rx = (TrafficStats.getTotalRxBytes().coerceAtLeast(0L) - baselineRx).coerceAtLeast(0L)
                val tx = (TrafficStats.getTotalTxBytes().coerceAtLeast(0L) - baselineTx).coerceAtLeast(0L)
                _trafficStats.value = TrafficSnapshot(uploadBytes = tx, downloadBytes = rx)
                delay(5000)
            }
        }
    }

    private fun stopTrafficMonitor() {
        trafficMonitorJob?.cancel()
        trafficMonitorJob = null
        _trafficStats.value = TrafficSnapshot()
    }

    private fun startCoreWatchdog() {
        stopCoreWatchdog()
        coreWatchdogJob = serviceScope.launch(Dispatchers.IO) {
            val startAt = System.currentTimeMillis()
            var seenRunning = false
            while (isActive && _isRunning.value) {
                val running = runCatching { coreController?.isRunning ?: false }.getOrDefault(false)
                if (running) {
                    seenRunning = true
                } else if (!stopping.get()) {
                    val elapsed = System.currentTimeMillis() - startAt
                    // Give core some time to fully transition to running state.
                    if (!seenRunning && elapsed < 15000L) {
                        delay(500)
                        continue
                    }
                    LogManager.addLog("[Service] Core watchdog detected stopped core. Disconnecting.")
                    stopVpn()
                    break
                }
                delay(3000)
            }
        }
    }

    private fun stopCoreWatchdog() {
        coreWatchdogJob?.cancel()
        coreWatchdogJob = null
    }
    
    // ... Notifications, util methods (same as before) ...
    override fun onRevoke() {
        LogManager.addLog("[Service] VPN permission revoked by system")
        stopVpn()
        super.onRevoke()
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, DPNrayVpnService::class.java).apply { action = ACTION_STOP }
        val pendingStopIntent = PendingIntent.getService(this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notification_content_active))
            .setSmallIcon(R.drawable.notification)
            .setOngoing(true)
            .setContentIntent(contentIntent)
            .addAction(
                R.drawable.notification,
                getString(R.string.notification_action_stop),
                pendingStopIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun generateRandom32ByteKey(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun copyAssetsToFilesDir() {
        arrayOf("geoip.dat", "geosite.dat").forEach { fileName ->
            val file = File(filesDir, fileName)
            if (!file.exists()) {
                try {
                    assets.open(fileName).use { input ->
                        FileOutputStream(file).use { output -> input.copyTo(output) }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Asset error: $fileName", e)
                }
            }
        }
    }

    override fun onDestroy() {
        lifecycleLock.withLock {
            runCatching { stopCoreLocked() }
            runCatching { closeVpnInterfaceLocked() }
        }
        serviceScope.cancel()
        _isRunning.value = false
        stopTrafficMonitor()
        stopCoreWatchdog()
        super.onDestroy()
    }
}
