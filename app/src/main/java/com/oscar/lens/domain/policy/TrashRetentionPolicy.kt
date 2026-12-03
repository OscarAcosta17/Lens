package com.oscar.lens.domain.policy

import kotlin.math.ceil

object TrashRetentionPolicy {
    const val TRASH_RETENTION_DAYS = 30L
    const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L
    const val TRASH_RETENTION_MILLIS = TRASH_RETENTION_DAYS * MILLIS_PER_DAY

    fun cutoffTimestamp(nowMillis: Long): Long = nowMillis - TRASH_RETENTION_MILLIS

    fun isExpired(deletedAt: Long?, nowMillis: Long): Boolean {
        if (deletedAt == null) return false
        return deletedAt <= cutoffTimestamp(nowMillis)
    }

    fun daysRemaining(deletedAt: Long?, nowMillis: Long): Int {
        if (deletedAt == null) return TRASH_RETENTION_DAYS.toInt()
        val expiresAt = deletedAt + TRASH_RETENTION_MILLIS
        val remainingMillis = (expiresAt - nowMillis).coerceAtLeast(0L)
        return ceil(remainingMillis.toDouble() / MILLIS_PER_DAY.toDouble()).toInt()
    }
}
