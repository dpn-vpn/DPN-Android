package com.oklookat.spectra.util

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

object LogManager {
    private const val MAX_LOGS = 1200
    private const val MAX_FILE_LINES = 3000
    private const val LOG_FILE_NAME = "dpn_dev_logs.txt"
    private const val CRASH_FILE_NAME = "dpn_last_crash.txt"
    val logs = mutableStateListOf<String>()
    var isPaused by mutableStateOf(false)
    private val initialized = AtomicBoolean(false)
    @Volatile
    private var logFile: File? = null
    @Volatile
    private var crashFile: File? = null
    private val tsFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        logFile = File(appContext.filesDir, LOG_FILE_NAME)
        crashFile = File(appContext.filesDir, CRASH_FILE_NAME)

        loadPersistedLogs()
        loadLastCrashIfExists()
        installCrashHandler()
        addLog("[LogManager] Dev logging initialized")
    }

    fun addLog(log: String?) {
        if (log == null) return
        val stamped = "[${tsFormat.format(Date())}] $log"
        synchronized(this) {
            if (logs.size >= MAX_LOGS) {
                logs.removeAt(0)
            }
            logs.add(stamped)
            appendToFile(stamped)
        }
    }

    fun clear() {
        synchronized(this) {
            logs.clear()
            runCatching { logFile?.writeText("") }
        }
    }

    private fun loadPersistedLogs() {
        val file = logFile ?: return
        val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
        if (lines.isEmpty()) return
        val tail = if (lines.size > MAX_LOGS) lines.takeLast(MAX_LOGS) else lines
        logs.addAll(tail)
    }

    private fun appendToFile(line: String) {
        val file = logFile ?: return
        runCatching {
            file.appendText(line + "\n")
            trimFileIfNeeded(file)
        }
    }

    private fun trimFileIfNeeded(file: File) {
        val lines = runCatching { file.readLines() }.getOrDefault(emptyList())
        if (lines.size <= MAX_FILE_LINES) return
        val tail = lines.takeLast(MAX_FILE_LINES)
        runCatching { file.writeText(tail.joinToString("\n") + "\n") }
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val stack = throwable.stackTraceToString()
            val payload = buildString {
                appendLine("[${tsFormat.format(Date())}] FATAL CRASH")
                appendLine("Thread: ${thread.name}")
                appendLine("Exception: ${throwable::class.java.name}: ${throwable.message}")
                appendLine(stack)
            }
            runCatching { crashFile?.writeText(payload) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun loadLastCrashIfExists() {
        val file = crashFile ?: return
        val payload = runCatching { file.takeIf { it.exists() }?.readText() }.getOrNull()
        if (payload.isNullOrBlank()) return
        val header = "[CRASH-REPORT] Previous app crash detected. Details below:"
        synchronized(this) {
            if (logs.size >= MAX_LOGS) logs.removeAt(0)
            logs.add(header)
            payload.lineSequence()
                .filter { it.isNotBlank() }
                .take(350)
                .forEach { line ->
                    if (logs.size >= MAX_LOGS) logs.removeAt(0)
                    logs.add(line)
                }
            appendToFile(header)
            payload.lineSequence().take(350).forEach { appendToFile(it) }
        }
        runCatching { file.delete() }
    }
}
