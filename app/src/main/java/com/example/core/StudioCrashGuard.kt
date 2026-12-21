package com.example.core

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "StudioCrashGuard"

data class RecordedCrashDiagnostic(
    val timestampMs: Long,
    val threadName: String,
    val exceptionType: String,
    val summary: String
)

/**
 * Non-destructive global crash diagnostics recorder.
 * Captures sanitized crash metadata locally for diagnostics and always delegates to
 * the previous uncaught exception handler so Android's crash lifecycle stays intact.
 */
object StudioCrashGuard {

    private const val PREFS_NAME = "suyog_crash_diagnostics"
    private const val KEY_TS = "last_crash_ts"
    private const val KEY_THREAD = "last_crash_thread"
    private const val KEY_TYPE = "last_crash_type"
    private const val KEY_SUMMARY = "last_crash_summary"

    private val installed = AtomicBoolean(false)

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val safeSummary = (throwable.message ?: throwable.javaClass.simpleName)
                    .replace(Regex("(AIza[0-9A-Za-z_-]+|sk-[0-9A-Za-z_-]+|Bearer\\s+\\S+)"), "[REDACTED]")
                    .take(220)
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit(commit = true) {
                    putLong(KEY_TS, System.currentTimeMillis())
                    putString(KEY_THREAD, thread.name.take(64))
                    putString(KEY_TYPE, throwable.javaClass.simpleName.take(80))
                    putString(KEY_SUMMARY, safeSummary)
                }
                Log.e(TAG, "Captured diagnostic on thread=${thread.name}: ${throwable.javaClass.simpleName}")
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun getLastRecordedCrash(context: Context): RecordedCrashDiagnostic? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ts = prefs.getLong(KEY_TS, 0L)
        if (ts <= 0L) return null
        return RecordedCrashDiagnostic(
            timestampMs = ts,
            threadName = prefs.getString(KEY_THREAD, "unknown").orEmpty(),
            exceptionType = prefs.getString(KEY_TYPE, "Exception").orEmpty(),
            summary = prefs.getString(KEY_SUMMARY, "").orEmpty()
        )
    }

    fun clearLastRecordedCrash(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit {
            clear()
        }
    }
}

enum class CircuitBreakerState {
    CLOSED,
    OPEN,
    HALF_OPEN
}

/**
 * Thread-safe circuit breaker isolating failing AI services so one degraded provider
 * never cascades failures or freezes the rest of the application.
 */
class ServiceCircuitBreaker(
    private val failureThreshold: Int = 3,
    private val resetTimeoutMs: Long = 30_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()
    private var consecutiveFailures = 0
    private var openedAtMs = 0L
    private var state = CircuitBreakerState.CLOSED

    fun currentState(): CircuitBreakerState = synchronized(lock) {
        if (state == CircuitBreakerState.OPEN && (clockMs() - openedAtMs) >= resetTimeoutMs) {
            state = CircuitBreakerState.HALF_OPEN
        }
        state
    }

    fun allowRequest(): Boolean = synchronized(lock) {
        when (currentState()) {
            CircuitBreakerState.CLOSED, CircuitBreakerState.HALF_OPEN -> true
            CircuitBreakerState.OPEN -> false
        }
    }

    fun recordSuccess() = synchronized(lock) {
        consecutiveFailures = 0
        openedAtMs = 0L
        state = CircuitBreakerState.CLOSED
    }

    fun recordFailure() = synchronized(lock) {
        consecutiveFailures++
        if (consecutiveFailures >= failureThreshold) {
            state = CircuitBreakerState.OPEN
            openedAtMs = clockMs()
        }
    }
}
