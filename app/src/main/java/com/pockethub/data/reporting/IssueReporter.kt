package com.pockethub.data.reporting

import android.content.Context
import android.os.Build
import android.os.Looper
import com.pockethub.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

private val reporterScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Severe-issue recorder for PocketHub.
 *
 * Captures ONLY the three things a developer can act on:
 *  - JVM uncaught exceptions (crash)
 *  - ANR-class main-thread stalls detected by the heartbeat watch-dog
 *  - explicitly flagged fatal state from app code (rare; `reportError(..., severe = true)`)
 *
 * Everything cheaper than a crash is logged to logcat only — this is a quality
 * alarm, not a usage log. Events are appended as JSON lines to [logFile]
 * (ring-capped at [MAX_EVENTS]) and every event carries a *durable* identity
 * ([IssueEvent.signature], [IssueEvent.fingerprint]) so the report can collapse
 * 200 copies of the same failure into one entry.
 */
@Singleton
class IssueReporter @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _events = MutableSharedFlow<IssueEvent>(extraBufferCapacity = 32)

    /** Observers can subscribe to live severe events (rarely useful for UI, mainly for tests). */
    val events: SharedFlow<IssueEvent> = _events.asSharedFlow()

    private val mutex = Mutex()
    private val installedCrashHook = AtomicBoolean(false)
    private val watchDogRunning = AtomicBoolean(false)

    /** Current main-thread heartbeat runnable; null once the watchdog stops. */
    @Volatile private var anrTicker: Runnable? = null

    /** Timestamp of the last heartbeat the main thread managed to post. */
    private val heartbeatMs = AtomicLong(System.currentTimeMillis())

    /** Last ANR-emitted fingerprint + time, so one stall never emits twice in a row. */
    @Volatile private var lastAnrFingerprint: String? = null
    @Volatile private var lastAnrAt: Long = 0L

    /** Breadcrumb ring: screens visited + API calls made, in memory only. */
    private val breadcrumbs = java.util.concurrent.CopyOnWriteArrayList<String>()

    private val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US)

    private val logFile: File get() = File(context.filesDir, "issue_log.jsonl")

    /** Record a breadcrumb (screen visit / API response). Cheap; in-memory ring. */
    fun breadcrumb(message: String) {
        val ts = formatter.format(Date())
        breadcrumbs.add("$ts $message")
        while (breadcrumbs.size > MAX_BREADCRUMBS) {
            breadcrumbs.removeAt(0)
        }
    }

    private fun breadcrumbsSnapshot(): String = breadcrumbs.joinToString("\n")

    /** Install the crash hook + ANR watch-dog. Idempotent; call from Application.onCreate. */
    fun install() {
        pruneLegacyErrors()
        installCrashHook()
        installAnrWatchDog()
    }

    /**
     * Catch-block hook. Default is a no-op (logcat only) — the digest is reserved
     * for crashes/ANRs. Pass [severe] = true only for state-corrupting failures
     * the user cannot surface themselves.
     */
    fun reportError(
        screen: String,
        where: String,
        error: Throwable?,
        extra: Map<String, String> = emptyMap(),
        severe: Boolean = false,
    ) {
        if (!severe) {
            android.util.Log.d("IssueReporter", "non-severe $screen/$where: $error")
            return
        }
        reporterScope.launch {
            runCatching {
                report(
                    kind = IssueKind.ERROR,
                    subject = "[$screen] $where: ${error?.javaClass?.simpleName ?: "Error"}${error?.message?.let { ": $it" } ?: ""}",
                    stackTrace = error?.stackTraceToString() ?: "",
                    extra = extra,
                )
            }
        }
    }

    /** Emit a custom severe event. */
    suspend fun report(
        kind: IssueKind,
        subject: String,
        stackTrace: String = "",
        threadName: String = Thread.currentThread().name,
        extra: Map<String, String> = emptyMap(),
    ) {
        val now = System.currentTimeMillis()
        val event = buildEvent(
            kind = kind,
            ts = now,
            subject = subject,
            stackTrace = stackTrace,
            threadName = threadName,
            extra = extra,
        )
        appendToLogFile(event)
        _events.tryEmit(event)
    }

    /** Build a fully populated [IssueEvent] (size caps + identity fields applied). */
    private fun buildEvent(
        kind: IssueKind,
        ts: Long,
        subject: String,
        stackTrace: String,
        threadName: String,
        extra: Map<String, String>,
    ): IssueEvent {
        val trimmedSubject = subject.take(MAX_SUBJECT)
        val trimmedStack = stackTrace.take(MAX_STACK)
        val signature = IssueIdentity.signature(kind, trimmedSubject, trimmedStack)
        return IssueEvent(
            kind = kind,
            ts = ts,
            isoTs = formatter.format(Date(ts)),
            appVersionName = BuildConfig.VERSION_NAME,
            appVersionCode = BuildConfig.VERSION_CODE,
            appVariant = BuildConfig.BUILD_TYPE,
            sdkInt = Build.VERSION.SDK_INT,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}",
            subject = trimmedSubject,
            stackTrace = trimmedStack,
            threadName = threadName,
            signature = signature,
            fingerprint = IssueIdentity.fingerprint(kind, signature, trimmedStack),
            extra = extra,
        )
    }

    /** Read all persisted events, oldest first. */
    suspend fun readLog(): List<IssueEvent> = mutex.withLock { readLogLocked() }

    private fun readLogLocked(): List<IssueEvent> {
        if (!logFile.exists()) return emptyList()
        return runCatching {
            logFile.readLines()
                .filter { it.isNotBlank() }
                .mapNotNull { line -> parseEvent(line) }
        }.getOrDefault(emptyList())
    }

    /** Parse one persisted JSON line; tolerant of old lines missing the identity fields. */
    private fun parseEvent(line: String): IssueEvent? = runCatching {
        val obj = JSONObject(line)
        val kind = IssueKind.from(obj.optString("kind"))
        val subject = obj.optString("subject")
        val stack = obj.optString("stackTrace")
        val signature = obj.optString("signature").ifBlank {
            IssueIdentity.signature(kind, subject, stack)
        }
        val fingerprint = obj.optString("fingerprint").ifBlank {
            IssueIdentity.fingerprint(kind, signature, stack)
        }
        IssueEvent(
            kind = kind,
            ts = obj.optLong("ts"),
            isoTs = obj.optString("isoTs"),
            appVersionName = obj.optString("appVersionName"),
            appVersionCode = obj.optInt("appVersionCode"),
            appVariant = obj.optString("appVariant"),
            sdkInt = obj.optInt("sdkInt"),
            deviceModel = obj.optString("deviceModel"),
            subject = subject,
            stackTrace = stack,
            threadName = obj.optString("threadName"),
            signature = signature,
            fingerprint = fingerprint,
            extra = runCatching {
                val arr = obj.optJSONArray("extra")
                if (arr != null && arr.length() > 0) {
                    (0 until arr.length()).associate {
                        arr.getJSONObject(it).optString("k") to arr.getJSONObject(it).optString("v")
                    }
                } else emptyMap()
            }.getOrDefault(emptyMap()),
        )
    }.getOrNull()

    /** Wipe the persisted log. */
    suspend fun clearLog() = mutex.withLock {
        runCatching { logFile.delete() }
        Unit
    }

    private fun installCrashHook() {
        if (!installedCrashHook.compareAndSet(false, true)) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            // Persist synchronously — process is about to die.
            val stack = runCatching {
                val sw = java.io.StringWriter()
                e.printStackTrace(java.io.PrintWriter(sw))
                sw.toString()
            }.getOrDefault(e.toString())
            try {
                val event = buildEvent(
                    kind = IssueKind.CRASH,
                    ts = System.currentTimeMillis(),
                    subject = "${e.javaClass.name}: ${e.message ?: "<no message>"}",
                    stackTrace = stack,
                    threadName = t.name,
                    extra = mapOf(BKEY_BREADCRUMBS to breadcrumbsSnapshot()),
                )
                appendToFileSync(event)
            } catch (_: Throwable) { /* never let the hook throw while already crashing */ }
            previous?.uncaughtException(t, e)
        }
    }

    private fun installAnrWatchDog() {
        if (!watchDogRunning.compareAndSet(false, true)) return
        val mainThread = Looper.getMainLooper().thread
        reporterScope.launch {
            val ticker = object : Runnable {
                override fun run() {
                    heartbeatMs.set(System.currentTimeMillis())
                    anrTicker?.let { mainThreadHandler.postDelayed(it, HEARTBEAT_TICK_MS) }
                }
            }
            anrTicker = ticker
            mainThreadHandler.postDelayed(ticker, HEARTBEAT_TICK_MS)
            try {
                while (true) {
                    kotlinx.coroutines.delay(HEARTBEAT_TICK_MS)
                    val last = heartbeatMs.get()
                    val lag = System.currentTimeMillis() - last
                    if (lag > ANR_THRESHOLD_MS) {
                        // Snapshot the blocked main-thread stack before deciding anything.
                        val mainStack = mainThread.stackTrace.joinToString("\n").take(MAX_STACK)
                        val now = System.currentTimeMillis()
                        // Identity: same stall (same stack head + same call path) that
                        // recurs inside the cooldown window is the same ANR, not a new one.
                        val signature = IssueIdentity.signature(IssueKind.ANR, "main thread blocked", mainStack)
                        val fingerprint = IssueIdentity.fingerprint(IssueKind.ANR, signature, mainStack)
                        val isDuplicate = fingerprint == lastAnrFingerprint && now - lastAnrAt < ANR_COOLDOWN_MS
                        if (!isDuplicate) {
                            lastAnrFingerprint = fingerprint
                            lastAnrAt = now
                            report(
                                kind = IssueKind.ANR,
                                subject = "Main thread blocked for ${lag}ms (threshold ${ANR_THRESHOLD_MS}ms)",
                                stackTrace = mainStack,
                                threadName = mainThread.name,
                                extra = mapOf(
                                    "threadState" to mainThread.state.name,
                                    "lagMs" to lag.toString(),
                                    BKEY_BREADCRUMBS to breadcrumbsSnapshot(),
                                ),
                            )
                        }
                        // Regardless of duplicate: reset the heartbeat so the same stall
                        // is not re-reported from leftover stale ticks, and back off.
                        heartbeatMs.set(System.currentTimeMillis())
                        kotlinx.coroutines.delay(ANR_COOLDOWN_MS)
                    }
                }
            } finally {
                anrTicker = null
                mainThreadHandler.removeCallbacks(ticker)
                watchDogRunning.set(false)
            }
        }
    }

    private val mainThreadHandler by lazy {
        android.os.Handler(Looper.getMainLooper())
    }

    /**
     * Drop pre-policy `error` entries so the digest is crash/ANR-only.
     * Runs ONCE per install — without the gate it wiped severe entries
     * written by a previous session on every process start.
     */
    private fun pruneLegacyErrors() {
        val prefs = context.getSharedPreferences("issue_reporter", Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_LEGACY_ERRORS_PRUNED, false)) return
        reporterScope.launch {
            runCatching {
                mutex.withLock {
                    if (logFile.exists()) {
                        val lines = logFile.readLines()
                        val kept = lines.filter { line ->
                            line.isBlank() || runCatching {
                                JSONObject(line).optString("kind") != IssueKind.ERROR.id
                            }.getOrDefault(true)
                        }
                        when {
                            kept.isEmpty() -> logFile.delete()
                            kept.size != lines.size -> logFile.writeText(kept.joinToString("\n") + "\n")
                        }
                    }
                    prefs.edit().putBoolean(KEY_LEGACY_ERRORS_PRUNED, true).apply()
                }
            }
        }
    }

    private suspend fun appendToLogFile(event: IssueEvent) = mutex.withLock {
        appendToFileSync(event)
    }

    @Synchronized
    private fun appendToFileSync(event: IssueEvent) {
        if (!logFile.parentFile.exists()) logFile.parentFile.mkdirs()
        val jsonObject = JSONObject().apply {
            put("kind", event.kind.id)
            put("ts", event.ts)
            put("isoTs", event.isoTs)
            put("appVersionName", event.appVersionName)
            put("appVersionCode", event.appVersionCode)
            put("appVariant", event.appVariant)
            put("sdkInt", event.sdkInt)
            put("deviceModel", event.deviceModel)
            put("subject", event.subject)
            put("stackTrace", event.stackTrace)
            put("threadName", event.threadName)
            put("signature", event.signature)
            put("fingerprint", event.fingerprint)
            if (event.extra.isNotEmpty()) {
                val arr = JSONArray()
                event.extra.forEach { (k, v) -> arr.put(JSONObject().put("k", k).put("v", v)) }
                put("extra", arr)
            }
        }
        logFile.appendText(jsonObject.toString() + "\n")
        trimRingBuffer()
    }

    /** Trim oldest lines until we're at [MAX_EVENTS], preferring to keep recent distinct fingerprints. */
    private fun trimRingBuffer() {
        val events = readLogLocked()
        if (events.size <= MAX_EVENTS) return
        val keep = events.takeLast(MAX_EVENTS)
        logFile.writeText(keep.joinToString("\n") { eventToJson(it).toString() } + "\n")
    }

    private fun eventToJson(event: IssueEvent): JSONObject = JSONObject().apply {
        put("kind", event.kind.id)
        put("ts", event.ts)
        put("isoTs", event.isoTs)
        put("appVersionName", event.appVersionName)
        put("appVersionCode", event.appVersionCode)
        put("appVariant", event.appVariant)
        put("sdkInt", event.sdkInt)
        put("deviceModel", event.deviceModel)
        put("subject", event.subject)
        put("stackTrace", event.stackTrace)
        put("threadName", event.threadName)
        put("signature", event.signature)
        put("fingerprint", event.fingerprint)
        if (event.extra.isNotEmpty()) {
            val arr = JSONArray()
            event.extra.forEach { (k, v) -> arr.put(JSONObject().put("k", k).put("v", v)) }
            put("extra", arr)
        }
    }

    companion object {
        /** extra[] key carrying the breadcrumb trail of a crash/ANR event. */
        const val BKEY_BREADCRUMBS = "breadcrumbs"
        private const val MAX_BREADCRUMBS = 20
        private const val MAX_EVENTS = 200
        private const val MAX_SUBJECT = 400
        private const val MAX_STACK = 8_000
        private const val HEARTBEAT_TICK_MS = 2_000L
        private const val ANR_THRESHOLD_MS = 5_000L
        private const val ANR_COOLDOWN_MS = 30_000L
        private const val KEY_LEGACY_ERRORS_PRUNED = "legacy_errors_pruned"
    }
}

/** Issue type. [id] is the value stored in the JSON log line. */
enum class IssueKind(val id: String) {
    CRASH("crash"),
    ANR("anr"),
    ERROR("error");

    companion object {
        fun from(id: String?): IssueKind = entries.firstOrNull { it.id == id } ?: ERROR
    }
}

/** Persistent record of one severe event. */
@Serializable
data class IssueEvent(
    @SerialName("kind") val kind: IssueKind,
    @SerialName("ts") val ts: Long,
    @SerialName("isoTs") val isoTs: String,
    @SerialName("appVersionName") val appVersionName: String,
    @SerialName("appVersionCode") val appVersionCode: Int,
    @SerialName("appVariant") val appVariant: String,
    @SerialName("sdkInt") val sdkInt: Int,
    @SerialName("deviceModel") val deviceModel: String,
    @SerialName("subject") val subject: String,
    @SerialName("stackTrace") val stackTrace: String,
    @SerialName("threadName") val threadName: String,
    @SerialName("signature") val signature: String = "",
    @SerialName("fingerprint") val fingerprint: String = "",
    @SerialName("extra") val extra: Map<String, String> = emptyMap(),
)
