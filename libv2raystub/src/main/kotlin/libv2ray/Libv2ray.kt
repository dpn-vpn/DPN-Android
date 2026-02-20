package libv2ray

interface CoreCallbackHandler {
    fun onEmitStatus(p0: Long, p1: String?): Long
    fun shutdown(): Long
    fun startup(): Long
}

class CoreController(private val callbackHandler: CoreCallbackHandler) {
    @Volatile
    var isRunning: Boolean = false
        private set

    fun startLoop(configJson: String, fd: Int) {
        isRunning = true
        callbackHandler.startup()
        callbackHandler.onEmitStatus(0L, "libv2ray stub active")
    }

    fun stopLoop() {
        isRunning = false
        callbackHandler.shutdown()
    }
}

object Libv2ray {
    fun initCoreEnv(path: String, key: String) {
        // Stub: no-op for local debug builds without native libv2ray.
    }

    fun newCoreController(callback: CoreCallbackHandler): CoreController = CoreController(callback)

    fun measureOutboundDelay(configJson: String, url: String): Long = 120L

    fun checkVersionX(): String = "Lib v0.0, core v0.0)"
}
