package com.oscar.lens.core.updater

object VersionComparator {

    private data class ParsedVersion(
        val segments: List<Int>,
        val isPreRelease: Boolean,
    )

    fun isNewer(remoteTag: String, currentVersion: String): Boolean {
        val remote = parse(remoteTag) ?: return false
        val current = parse(currentVersion) ?: return false

        val maxLen = maxOf(remote.segments.size, current.segments.size)
        for (i in 0 until maxLen) {
            val r = remote.segments.getOrElse(i) { 0 }
            val c = current.segments.getOrElse(i) { 0 }
            if (r != c) return r > c
        }

        // Same numeric segments: stable (false) > pre-release (true)
        if (remote.isPreRelease != current.isPreRelease) {
            return !remote.isPreRelease && current.isPreRelease
        }
        return false
    }

    private fun parse(raw: String): ParsedVersion? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split('-', limit = 2)
        val numericParts = parts[0].split('.')
        if (numericParts.isEmpty()) return null

        val nums = numericParts.map { seg ->
            seg.toIntOrNull() ?: return null
        }
        val isPre = parts.size > 1 && parts[1].isNotBlank()
        return ParsedVersion(segments = nums, isPreRelease = isPre)
    }
}
