package com.example.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogLevel(val tag: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR"),
    CRASH("CRASH")
}

data class AppLogEntry(
    val timestampMs: Long,
    val level: LogLevel,
    val source: String,
    val message: String
) {
    fun formatLine(): String {
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timestampMs))
        return "[$ts] [${level.tag}] [$source] $message"
    }
}

data class AppLogSummary(
    val totalEntries: Int = 0,
    val errorCount: Int = 0,
    val lastErrorPreview: String? = null
)

/**
 * Lightweight, zero-battery-overhead local App Error & Event Log.
 * Captures crashes (via default uncaught exception handler), Bluetooth/Wi-Fi disconnects,
 * polling stalls, failed OBD commands, report export failures, and lifecycle events.
 * Stored inside app filesDir with automatic rotation (~300 KB / 1,200 lines).
 */
object AppLogger {

    private const val FILE_NAME = "apexobd_error_log.txt"
    private const val MAX_LINES = 1200
    private const val MAX_IN_MEMORY = 150

    private val lock = Any()
    private var logFile: File? = null
    private var initialized = false
    private val recentEntries = ArrayDeque<AppLogEntry>()
    private var totalCount = 0
    private var errorCount = 0
    private var lastError: String? = null

    private val _summary = MutableStateFlow(AppLogSummary())
    val summary: StateFlow<AppLogSummary> = _summary.asStateFlow()

    fun init(context: Context) {
        synchronized(lock) {
            if (initialized) return
            initialized = true
            val dir = context.applicationContext.filesDir
            val file = File(dir, FILE_NAME)
            logFile = file
            loadSummaryLocked(file)
            installCrashHandler()
        }
        info("APP", "ApexOBD started (Android ${Build.VERSION.RELEASE}, SDK ${Build.VERSION.SDK_INT}, ${Build.MANUFACTURER} ${Build.MODEL})")
    }

    private fun installCrashHandler() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val stack = sw.toString().lineSequence().take(18).joinToString(" | ")
                writeEntrySync(
                    AppLogEntry(
                        timestampMs = System.currentTimeMillis(),
                        level = LogLevel.CRASH,
                        source = "CRASH/${thread.name}",
                        message = "${throwable.javaClass.simpleName}: ${throwable.message ?: "no message"} :: $stack"
                    )
                )
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun info(source: String, message: String) = log(LogLevel.INFO, source, message)
    fun warn(source: String, message: String) = log(LogLevel.WARN, source, message)
    fun error(source: String, message: String, throwable: Throwable? = null) {
        val full = if (throwable != null) {
            "$message (${throwable.javaClass.simpleName}: ${throwable.message ?: "unknown"})"
        } else {
            message
        }
        log(LogLevel.ERROR, source, full)
    }

    fun log(level: LogLevel, source: String, message: String) {
        val clean = message.replace('\n', ' ').replace('\r', ' ').take(900)
        writeEntrySync(AppLogEntry(System.currentTimeMillis(), level, source, clean))
    }

    private fun writeEntrySync(entry: AppLogEntry) {
        synchronized(lock) {
            recentEntries.addLast(entry)
            while (recentEntries.size > MAX_IN_MEMORY) recentEntries.removeFirst()
            totalCount++
            if (entry.level == LogLevel.ERROR || entry.level == LogLevel.CRASH) {
                errorCount++
                lastError = "[${entry.source}] ${entry.message.take(120)}"
            }
            val file = logFile
            if (file != null) {
                runCatching {
                    file.appendText(entry.formatLine() + "\n")
                    if (totalCount % 100 == 0 || file.length() > 320_000L) {
                        rotateLocked(file)
                    }
                }
            }
            _summary.value = AppLogSummary(
                totalEntries = totalCount,
                errorCount = errorCount,
                lastErrorPreview = lastError
            )
        }
    }

    private fun loadSummaryLocked(file: File) {
        if (!file.exists()) return
        runCatching {
            val lines = file.readLines()
            totalCount = lines.size
            errorCount = lines.count { it.contains("] [ERR]") || it.contains("] [CRASH]") }
            lastError = lines.lastOrNull { it.contains("] [ERR]") || it.contains("] [CRASH]") }
                ?.take(140)
            recentEntries.clear()
            lines.takeLast(MAX_IN_MEMORY).forEach { line ->
                val lvl = when {
                    line.contains("] [CRASH]") -> LogLevel.CRASH
                    line.contains("] [ERR]") -> LogLevel.ERROR
                    line.contains("] [WARN]") -> LogLevel.WARN
                    else -> LogLevel.INFO
                }
                val parsedTs = parseTimestampMs(line) ?: System.currentTimeMillis()
                recentEntries.addLast(AppLogEntry(parsedTs, lvl, "LOG", line))
            }
            _summary.value = AppLogSummary(
                totalEntries = totalCount,
                errorCount = errorCount,
                lastErrorPreview = lastError
            )
        }
    }

    private fun rotateLocked(file: File) {
        val lines = runCatching { file.readLines() }.getOrNull() ?: return
        if (lines.size > MAX_LINES) {
            val kept = lines.takeLast(MAX_LINES - 200)
            file.writeText(kept.joinToString("\n") + "\n")
            totalCount = kept.size
            errorCount = kept.count { it.contains("] [ERR]") || it.contains("] [CRASH]") }
        }
    }

    fun getRecentLines(limit: Int = 80): List<String> {
        synchronized(lock) {
            return recentEntries.toList().takeLast(limit).map { entry ->
                if (entry.source == "LOG") entry.message else entry.formatLine()
            }.reversed()
        }
    }

    /** Returns up to [limit] persisted/in-memory APP log entries with real timestamps, oldest first. */
    fun getEntriesChronological(limit: Int = MAX_LINES): List<Pair<Long, String>> {
        synchronized(lock) {
            val fileLines = runCatching {
                logFile?.takeIf { it.exists() }?.readLines()?.takeLast(limit)
            }.getOrNull()
            val lines = if (!fileLines.isNullOrEmpty()) {
                fileLines
            } else {
                recentEntries.toList().takeLast(limit).map { entry ->
                    if (entry.source == "LOG") entry.message else entry.formatLine()
                }
            }
            var fallbackTs = 0L
            return lines.map { line ->
                val ts = parseTimestampMs(line) ?: fallbackTs
                fallbackTs = ts
                ts to line
            }
        }
    }

    fun parseTimestampMs(line: String): Long? {
        if (line.length < 25 || line[0] != '[') return null
        val endIdx = line.indexOf(']')
        if (endIdx < 20) return null
        val tsPart = line.substring(1, endIdx)
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).parse(tsPart)?.time
        }.getOrNull()
    }

    fun clear() {
        synchronized(lock) {
            runCatching { logFile?.writeText("") }
            recentEntries.clear()
            totalCount = 0
            errorCount = 0
            lastError = null
            _summary.value = AppLogSummary()
        }
        info("APP", "Error log cleared by user")
    }

    fun exportLogFile(context: Context): File {
        val exportDir = File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
        val slug = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(exportDir, "apexobd_error_log_$slug.txt")
        val header = buildString {
            appendLine("=== ApexOBD App Error & Event Log ===")
            appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("Total entries: $totalCount · Errors/Crashes: $errorCount")
            appendLine("======================================")
            appendLine()
        }
        val body = synchronized(lock) {
            runCatching { logFile?.takeIf { it.exists() }?.readText() }.getOrNull().orEmpty()
        }
        outFile.writeText(header + body.ifBlank { "(No log entries recorded yet.)\n" })
        return outFile
    }
}
