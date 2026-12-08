package com.hmaya.guard.core.security

/** Exponential lock-out after too many wrong PINs: 5 free tries, then 1, 2, 4... minutes (max 1 hour). */
object LockoutPolicy {
    const val FREE_ATTEMPTS = 5
    private const val BASE_LOCK_MS = 60_000L
    private const val MAX_LOCK_MS = 60 * 60_000L

    fun lockDurationMs(failedAttempts: Int): Long {
        if (failedAttempts < FREE_ATTEMPTS) return 0L
        val doublings = (failedAttempts - FREE_ATTEMPTS).coerceAtMost(6)
        return (BASE_LOCK_MS shl doublings).coerceAtMost(MAX_LOCK_MS)
    }
}

/**
 * A time window during which the parent can change system settings without the
 * guard closing them. Rejected if the clock is moved back before its start, or if
 * it is longer than [MAX_DURATION_MS] (protects against clock tampering).
 */
data class MaintenanceWindow(val startedAt: Long, val endsAt: Long) {

    fun isActive(now: Long): Boolean =
        endsAt - startedAt in 1..MAX_DURATION_MS && now in startedAt until endsAt

    companion object {
        const val MAX_DURATION_MS = 60 * 60_000L
        val NONE = MaintenanceWindow(0L, 0L)

        fun startingAt(now: Long, minutes: Int): MaintenanceWindow {
            val duration = (minutes * 60_000L).coerceIn(60_000L, MAX_DURATION_MS)
            return MaintenanceWindow(now, now + duration)
        }
    }
}
