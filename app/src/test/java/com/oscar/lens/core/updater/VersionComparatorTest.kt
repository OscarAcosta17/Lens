package com.oscar.lens.core.updater

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VersionComparatorTest {

    @Test
    fun `detects newer semantic versions across patch minor and major`() {
        assertThat(VersionComparator.isNewer("v1.0.1", "1.0.0")).isTrue()
        assertThat(VersionComparator.isNewer("v1.10.0", "v1.2.0")).isTrue()
        assertThat(VersionComparator.isNewer("2.0.0", "1.9.9")).isTrue()
        assertThat(VersionComparator.isNewer("v1.0.0", "1.0.0")).isFalse()
        assertThat(VersionComparator.isNewer("v0.9.9", "1.0.0")).isFalse()
    }

    @Test
    fun `treats stable release as newer than pre-release with same numbers`() {
        assertThat(VersionComparator.isNewer("v1.0.0", "1.0.0-alpha1")).isTrue()
        assertThat(VersionComparator.isNewer("v1.0.0-beta1", "1.0.0")).isFalse()
    }

    @Test
    fun `returns false on invalid version tags`() {
        assertThat(VersionComparator.isNewer("invalid", "1.0.0")).isFalse()
        assertThat(VersionComparator.isNewer("", "1.0.0")).isFalse()
    }
}
