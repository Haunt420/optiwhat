package com.example.util

import android.Manifest
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Debug
import android.os.Environment
import android.util.Log
import android.webkit.WebView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class DebugLogEntry(
    val id: Long,
    val timestampMs: Long,
    val formattedTime: String,
    val level: String,
    val tag: String,
    val threadName: String,
    val message: String
)

/**
 * Persistent crash-forensics & bridge telemetry logger.
 * Always writes synchronously to private app storage (`filesDir/logs/`) and
 * mirrors live + historical crash/session logs to `/storage/emulated/0/git/logs/`
 * whenever shared storage access is granted.
 */
object AppDebugLogger {

    const val TARGET_SHARED_LOGS_DIR = "/storage/emulated/0/git/logs"
    private const val PREFS_NAME = "optihaunt_debug_logger"
    private const val KEY_LAST_EXIT_TS = "last_recorded_exit_ts"
    private const val KEY_NATIVE_CRASH_STREAK = "native_crash_streak"
    private const val KEY_IMAGE_STAGE_ACTIVE = "image_stage_active"
    private const val MAX_RING_ENTRIES = 800
    private const val MAX_LATEST_BYTES = 1_500_000L
    private val ANSI_REGEX = Regex("\\u001B\\[[0-9;]*[A-Za-z]")

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initialized = AtomicBoolean(false)
    private val lock = Any()
    private var seqCounter = 0L

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var sessionStamp: String = "boot"
    @Volatile
    private var sessionFileName: String = "optihaunt_session_boot.log"
    @Volatile
    private var latestHeaderText: String = ""

    private val ringBuffer = ArrayDeque<DebugLogEntry>(MAX_RING_ENTRIES)

    private val _logsFlow = MutableStateFlow<List<DebugLogEntry>>(emptyList())
    val logsFlow: StateFlow<List<DebugLogEntry>> = _logsFlow.asStateFlow()

    private val _hasSharedAccessFlow = MutableStateFlow(false)
    val hasSharedAccessFlow: StateFlow<Boolean> = _hasSharedAccessFlow.asStateFlow()

    private val _sharedSyncStatusFlow = MutableStateFlow("Checking /storage/emulated/0/git/logs/…")
    val sharedSyncStatusFlow: StateFlow<String> = _sharedSyncStatusFlow.asStateFlow()

    private val _lastExitReportFlow = MutableStateFlow<String?>(null)
    val lastExitReportFlow: StateFlow<String?> = _lastExitReportFlow.asStateFlow()

    @Volatile
    var liveDiagnosticsProvider: (() -> String)? = null

    fun init(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (!initialized.compareAndSet(false, true)) {
            refreshStorageAccessAndSync()
            return
        }

        val now = Date()
        synchronized(lock) {
            sessionStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(now)
            sessionFileName = "optihaunt_session_$sessionStamp.log"
        }

        installUncaughtExceptionHandler(ctx)
        registerMemoryCallbacks(ctx)

        val header = buildEnvironmentHeader(ctx)
        latestHeaderText = header
        ensureInternalLogsDir(ctx)?.let { dir ->
            pruneOldInternalSessionLogs(dir)
            writeHeaderToFile(File(dir, sessionFileName), header)
            val latest = File(dir, "optihaunt_latest.log")
            if (latest.length() > MAX_LATEST_BYTES) {
                writeHeaderToFile(latest, header)
            } else {
                appendRawLine(latest, "\n=== NEW SESSION $sessionStamp ===\n$header\n\n", fsync = false)
            }
        }

        val detectedNativeCrash = evaluatePreviousNativeCrashSync(ctx)
        refreshStorageAccessAndSync()
        i(
            "AppDebugLogger",
            "Initialized session $sessionStamp; sharedDir=$TARGET_SHARED_LOGS_DIR accessible=${_hasSharedAccessFlow.value} " +
                "prevNativeCrash=$detectedNativeCrash ultraSafe=${shouldUseUltraSafeFallback()}"
        )
        memSnapshot("app_init", ctx)
        inspectHistoricalProcessExitsAsync(ctx)
    }

    fun markImagePipelineActive() {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_IMAGE_STAGE_ACTIVE, true)
            .commit()
    }

    fun markImagePipelineHealthy() {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_IMAGE_STAGE_ACTIVE, false)
            .putInt(KEY_NATIVE_CRASH_STREAK, 0)
            .apply()
    }

    fun shouldUseUltraSafeFallback(): Boolean {
        val ctx = appContext ?: return false
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_NATIVE_CRASH_STREAK, 0) >= 2
    }

    fun nativeCrashStreak(): Int {
        val ctx = appContext ?: return 0
        return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_NATIVE_CRASH_STREAK, 0)
    }

    private fun evaluatePreviousNativeCrashSync(ctx: Context): Boolean {
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val wasInImageStage = prefs.getBoolean(KEY_IMAGE_STAGE_ACTIVE, false)
        var detectedNative = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val exits = am?.getHistoricalProcessExitReasons(ctx.packageName, 0, 5).orEmpty()
                val lastTs = prefs.getLong(KEY_LAST_EXIT_TS, 0L)
                val latestAppExit = exits.firstOrNull {
                    it.reason != ApplicationExitInfo.REASON_EXIT_SELF &&
                        it.reason != ApplicationExitInfo.REASON_USER_REQUESTED &&
                        !(it.reason == ApplicationExitInfo.REASON_OTHER && it.description?.contains("isolated", ignoreCase = true) == true)
                }
                if (latestAppExit != null &&
                    latestAppExit.timestamp > lastTs &&
                    latestAppExit.reason == ApplicationExitInfo.REASON_CRASH_NATIVE
                ) {
                    detectedNative = true
                }
            }
        } else if (wasInImageStage) {
            detectedNative = true
        }
        val editor = prefs.edit().putBoolean(KEY_IMAGE_STAGE_ACTIVE, false)
        if (detectedNative) {
            val nextStreak = (prefs.getInt(KEY_NATIVE_CRASH_STREAK, 0) + 1).coerceAtMost(10)
            editor.putInt(KEY_NATIVE_CRASH_STREAK, nextStreak)
        }
        editor.apply()
        return detectedNative
    }

    fun hasDirectSharedLogAccess(context: Context? = appContext): Boolean {
        val ctx = context ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun refreshStorageAccessAndSync(): Boolean {
        val ctx = appContext ?: return false
        val granted = hasDirectSharedLogAccess(ctx)
        _hasSharedAccessFlow.value = granted
        if (!granted) {
            _sharedSyncStatusFlow.value = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                "Waiting for All Files Access permission to write $TARGET_SHARED_LOGS_DIR"
            } else {
                "Waiting for Storage permission to write $TARGET_SHARED_LOGS_DIR"
            }
            return false
        }

        val targetDir = File(TARGET_SHARED_LOGS_DIR)
        val ok = runCatching {
            if (!targetDir.exists()) targetDir.mkdirs()
            check(targetDir.exists() && targetDir.isDirectory) {
                "Could not create $TARGET_SHARED_LOGS_DIR"
            }
            val internalDir = ensureInternalLogsDir(ctx)
            synchronized(lock) {
                if (internalDir != null && internalDir.exists()) {
                    internalDir.listFiles()
                        ?.filter { it.isFile && (it.name.endsWith(".log") || it.name.endsWith(".txt")) }
                        ?.sortedBy { it.lastModified() }
                        ?.takeLast(12)
                        ?.forEach { src ->
                            val dst = File(targetDir, src.name)
                            if (src.name == "optihaunt_latest.log" || src.name == sessionFileName ||
                                !dst.exists() || dst.length() != src.length()
                            ) {
                                src.copyTo(dst, overwrite = true)
                            }
                        }
                }
            }
            true
        }.onFailure { err ->
            _sharedSyncStatusFlow.value = "Write failed for $TARGET_SHARED_LOGS_DIR: ${err.message}"
            Log.w("OptiHauntDebug", "Failed syncing to $TARGET_SHARED_LOGS_DIR", err)
        }.getOrNull() ?: false

        if (ok) {
            _sharedSyncStatusFlow.value = "Live writing to $TARGET_SHARED_LOGS_DIR/$sessionFileName"
        }
        return ok
    }

    fun d(tag: String, message: String) = log("D", tag, message, null)
    fun i(tag: String, message: String) = log("I", tag, message, null)
    fun w(tag: String, message: String, throwable: Throwable? = null) = log("W", tag, message, throwable)
    fun e(tag: String, message: String, throwable: Throwable? = null) = log("E", tag, message, throwable)
    fun bridge(tag: String, message: String) = log("B", tag, message, null)

    fun log(level: String, tag: String, message: String, throwable: Throwable? = null, fsync: Boolean = false) {
        val nowMs = System.currentTimeMillis()
        val thread = Thread.currentThread().name
        val sanitized = message
            .replace("\u0000", "")
            .replace(ANSI_REGEX, "")
            .take(2_500)
        val cleanMsg = buildString {
            append(sanitized)
            if (throwable != null) {
                append('\n')
                append(stackTraceString(throwable).take(6_000))
            }
        }

        val androidLogMsg = "[$tag] ($thread) $cleanMsg"
        when (level) {
            "E", "F" -> Log.e("OptiHaunt", androidLogMsg)
            "W" -> Log.w("OptiHaunt", androidLogMsg)
            "I", "B" -> Log.i("OptiHaunt", androidLogMsg)
            else -> Log.d("OptiHaunt", androidLogMsg)
        }

        val ctx = appContext
        synchronized(lock) {
            val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
            val formattedTime = timeFmt.format(Date(nowMs))
            val entry = DebugLogEntry(
                id = ++seqCounter,
                timestampMs = nowMs,
                formattedTime = formattedTime,
                level = level,
                tag = tag,
                threadName = thread,
                message = cleanMsg
            )
            if (ringBuffer.size >= MAX_RING_ENTRIES) {
                ringBuffer.removeFirst()
            }
            ringBuffer.addLast(entry)
            _logsFlow.value = ringBuffer.toList()

            val line = "$formattedTime [$level/$tag] ($thread) $cleanMsg\n"
            if (ctx != null) {
                ensureInternalLogsDir(ctx)?.let { dir ->
                    appendRawLine(File(dir, sessionFileName), line, fsync = fsync)
                    appendRawLine(File(dir, "optihaunt_latest.log"), line, fsync = fsync)
                }
                if (_hasSharedAccessFlow.value) {
                    val sharedDir = File(TARGET_SHARED_LOGS_DIR)
                    runCatching {
                        if (!sharedDir.exists()) sharedDir.mkdirs()
                        if (sharedDir.exists()) {
                            appendRawLine(File(sharedDir, sessionFileName), line, fsync = fsync)
                            appendRawLine(File(sharedDir, "optihaunt_latest.log"), line, fsync = fsync)
                        }
                    }
                }
            }
        }
    }

    fun memSnapshot(reason: String, context: Context? = appContext) {
        val ctx = context ?: appContext
        val rt = Runtime.getRuntime()
        val maxMb = rt.maxMemory() / (1024 * 1024)
        val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024)
        val nativeMb = Debug.getNativeHeapAllocatedSize() / (1024 * 1024)
        val sysInfo = if (ctx != null) {
            runCatching {
                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                val mi = ActivityManager.MemoryInfo()
                am?.getMemoryInfo(mi)
                val availMb = mi.availMem / (1024 * 1024)
                val totalMb = mi.totalMem / (1024 * 1024)
                "sysAvail=${availMb}MB/${totalMb}MB lowMem=${mi.lowMemory}"
            }.getOrDefault("sysMem=n/a")
        } else "sysMem=n/a"
        log("M", "Memory", "[$reason] jvm=${usedMb}MB/${maxMb}MB native=${nativeMb}MB $sysInfo")
    }

    fun clearLogs() {
        val ctx = appContext
        synchronized(lock) {
            ringBuffer.clear()
            _logsFlow.value = emptyList()
            if (ctx != null) {
                ensureInternalLogsDir(ctx)?.let { dir ->
                    writeHeaderToFile(File(dir, sessionFileName), latestHeaderText)
                    writeHeaderToFile(File(dir, "optihaunt_latest.log"), latestHeaderText)
                }
            }
        }
        i("AppDebugLogger", "Log buffer cleared by user")
    }

    fun buildShareableReport(extraState: String = ""): String {
        val ctx = appContext
        val header = if (ctx != null) buildEnvironmentHeader(ctx) else latestHeaderText
        val exitReport = _lastExitReportFlow.value
        val stateSnapshot = extraState.ifBlank { liveDiagnosticsProvider?.invoke().orEmpty() }
        val entries = _logsFlow.value
        return buildString {
            appendLine("=== OPTIHAUNT DEBUG DIAGNOSTICS REPORT ===")
            appendLine(header)
            if (stateSnapshot.isNotBlank()) {
                appendLine("=== LIVE STUDIO / BRIDGE STATE ===")
                appendLine(stateSnapshot)
                appendLine()
            }
            if (!exitReport.isNullOrBlank()) {
                appendLine("=== PREVIOUS PROCESS EXIT / CRASH FORENSICS ===")
                appendLine(exitReport)
                appendLine()
            }
            appendLine("=== RECENT LOGS (${entries.size} lines) ===")
            entries.forEach { e ->
                appendLine("${e.formattedTime} [${e.level}/${e.tag}] (${e.threadName}) ${e.message}")
            }
        }
    }

    fun currentSessionFileName(): String = sessionFileName

    fun internalLogsPath(): String {
        val ctx = appContext ?: return "files/logs"
        return ensureInternalLogsDir(ctx)?.absolutePath ?: "files/logs"
    }

    private fun installUncaughtExceptionHandler(ctx: Context) {
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                memSnapshot("FATAL_CRASH", ctx)
                val stateSnap = liveDiagnosticsProvider?.invoke().orEmpty()
                val crashText = buildString {
                    appendLine("=== UNCAUGHT JVM EXCEPTION ===")
                    appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())}")
                    appendLine("Thread: ${thread.name} (id=${thread.id})")
                    if (stateSnap.isNotBlank()) {
                        appendLine("LiveState: $stateSnap")
                    }
                    appendLine(stackTraceString(throwable))
                }
                log("F", "UncaughtCrash", crashText, throwable = null, fsync = true)

                val crashName = "optihaunt_crash_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.log"
                val fullReport = buildShareableReport(stateSnap)
                ensureInternalLogsDir(ctx)?.let { dir ->
                    writeRawTextSync(File(dir, crashName), fullReport)
                }
                if (hasDirectSharedLogAccess(ctx)) {
                    val sharedDir = File(TARGET_SHARED_LOGS_DIR)
                    if (!sharedDir.exists()) sharedDir.mkdirs()
                    if (sharedDir.exists()) {
                        writeRawTextSync(File(sharedDir, crashName), fullReport)
                        writeRawTextSync(File(sharedDir, "optihaunt_last_crash.log"), fullReport)
                    }
                }
            }
            prevHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun registerMemoryCallbacks(ctx: Context) {
        ctx.registerComponentCallbacks(object : ComponentCallbacks2 {
            override fun onTrimMemory(level: Int) {
                val label = when (level) {
                    ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> "RUNNING_CRITICAL"
                    ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> "RUNNING_LOW"
                    ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> "RUNNING_MODERATE"
                    ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> "UI_HIDDEN"
                    ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> "BACKGROUND"
                    ComponentCallbacks2.TRIM_MEMORY_COMPLETE -> "COMPLETE"
                    else -> "LEVEL_$level"
                }
                memSnapshot("trim:$label", ctx)
            }

            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() {
                memSnapshot("ON_LOW_MEMORY", ctx)
            }
        })
    }

    private fun inspectHistoricalProcessExitsAsync(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        ioScope.launch {
            runCatching {
                val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@launch
                val exits = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 5)
                if (exits.isEmpty()) return@launch

                val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val lastRecordedTs = prefs.getLong(KEY_LAST_EXIT_TS, 0L)
                val latestCrashOrKill = exits.firstOrNull { info ->
                    info.reason != ApplicationExitInfo.REASON_EXIT_SELF &&
                        info.reason != ApplicationExitInfo.REASON_USER_REQUESTED
                } ?: exits.first()

                val summary = formatExitReport(exits)
                _lastExitReportFlow.value = summary

                if (latestCrashOrKill.timestamp > lastRecordedTs &&
                    latestCrashOrKill.reason != ApplicationExitInfo.REASON_EXIT_SELF &&
                    latestCrashOrKill.reason != ApplicationExitInfo.REASON_USER_REQUESTED
                ) {
                    prefs.edit().putLong(KEY_LAST_EXIT_TS, latestCrashOrKill.timestamp).apply()
                    w("ExitForensics", "Previous process terminated abnormally!\n$summary")
                    ensureInternalLogsDir(ctx)?.let { dir ->
                        writeRawTextSync(File(dir, "optihaunt_last_exit_forensics.log"), summary)
                    }
                    refreshStorageAccessAndSync()
                } else {
                    i("ExitForensics", "Last exit info: reason=${reasonName(latestCrashOrKill.reason)} status=${latestCrashOrKill.status}")
                }
            }.onFailure { err ->
                w("ExitForensics", "Unable to query ApplicationExitInfo: ${err.message}")
            }
        }
    }

    private fun formatExitReport(exits: List<ApplicationExitInfo>): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        return buildString {
            exits.forEachIndexed { idx, info ->
                appendLine("#$idx time=${fmt.format(Date(info.timestamp))} reason=${reasonName(info.reason)} status=${info.status} pss=${info.pss}KB rss=${info.rss}KB importance=${info.importance}")
                if (!info.description.isNullOrBlank()) {
                    appendLine("   desc=${info.description}")
                }
                if (idx == 0) {
                    runCatching {
                        info.traceInputStream?.use { inp ->
                            val trace = inp.bufferedReader().readText().take(8_000)
                            if (trace.isNotBlank()) {
                                appendLine("--- System Exit Trace (head 8KB) ---")
                                appendLine(trace)
                                appendLine("--- End Trace ---")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun reasonName(reason: Int): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return reason.toString()
        return when (reason) {
            ApplicationExitInfo.REASON_UNKNOWN -> "UNKNOWN"
            ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
            ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY(LMKD)"
            ApplicationExitInfo.REASON_CRASH -> "JVM_CRASH"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE_CRASH(SIGSEGV/SIGABRT)"
            ApplicationExitInfo.REASON_ANR -> "ANR"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
            ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE_USAGE"
            ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
            ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
            ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
            ApplicationExitInfo.REASON_OTHER -> "OTHER"
            else -> "REASON_$reason"
        }
    }

    private fun buildEnvironmentHeader(ctx: Context): String {
        val pkgInfo: PackageInfo? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            }
        }.getOrNull()
        val wvPkg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()
        } else null
        val am = runCatching { ctx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
        return buildString {
            appendLine("App: ${ctx.packageName} v${pkgInfo?.versionName ?: "?"} (${if (Build.VERSION.SDK_INT >= 28) pkgInfo?.longVersionCode else "?"})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}, hw=${Build.HARDWARE}, abis=${Build.SUPPORTED_ABIS.joinToString()})")
            appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
            appendLine("MemoryClass: standard=${am?.memoryClass ?: "?"}MB large=${am?.largeMemoryClass ?: "?"}MB")
            appendLine("WebViewPkg: ${wvPkg?.packageName ?: "?"} ${wvPkg?.versionName ?: "?"}")
            appendLine("TargetLogsDir: $TARGET_SHARED_LOGS_DIR (granted=${hasDirectSharedLogAccess(ctx)})")
            appendLine("InternalLogsDir: ${ensureInternalLogsDir(ctx)?.absolutePath ?: "n/a"}")
        }.trimEnd()
    }

    private fun ensureInternalLogsDir(ctx: Context): File? {
        return runCatching {
            File(ctx.filesDir, "logs").apply { if (!exists()) mkdirs() }
        }.getOrNull()
    }

    private fun pruneOldInternalSessionLogs(dir: File) {
        runCatching {
            dir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("optihaunt_session_") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(10)
                ?.forEach { it.delete() }
        }
    }

    private fun writeHeaderToFile(file: File, header: String) {
        runCatching {
            FileOutputStream(file, false).use { out ->
                out.write((header + "\n\n").toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    private fun appendRawLine(file: File, text: String, fsync: Boolean) {
        runCatching {
            FileOutputStream(file, true).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                if (fsync) out.fd.sync()
            }
        }
    }

    private fun writeRawTextSync(file: File, text: String) {
        runCatching {
            FileOutputStream(file, false).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
                out.fd.sync()
            }
        }
    }

    private fun stackTraceString(t: Throwable): String {
        val sw = StringWriter()
        t.printStackTrace(PrintWriter(sw))
        return sw.toString()
    }
}
