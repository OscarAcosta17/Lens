package com.oscar.lens.domain.policy

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TrashRetentionPolicyTest {

    @Test
    fun `document deleted 29 days ago is not expired and has 1 day remaining`() {
        val now = 1_800_000_000_000L
        val deleted29DaysAgo = now - (29L * TrashRetentionPolicy.MILLIS_PER_DAY)

        assertThat(TrashRetentionPolicy.isExpired(deleted29DaysAgo, now)).isFalse()
        assertThat(TrashRetentionPolicy.daysRemaining(deleted29DaysAgo, now)).isEqualTo(1)
    }

    @Test
    fun `document deleted 30 days ago is expired and has 0 days remaining`() {
        val now = 1_800_000_000_000L
        val deleted30DaysAgo = now - (30L * TrashRetentionPolicy.MILLIS_PER_DAY)

        assertThat(TrashRetentionPolicy.isExpired(deleted30DaysAgo, now)).isTrue()
        assertThat(TrashRetentionPolicy.daysRemaining(deleted30DaysAgo, now)).isEqualTo(0)
    }

    @Test
    fun `null deletedAt is never expired`() {
        assertThat(TrashRetentionPolicy.isExpired(null, 1_800_000_000_000L)).isFalse()
    }
}
