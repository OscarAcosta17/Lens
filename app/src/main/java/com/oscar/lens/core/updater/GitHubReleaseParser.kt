package com.oscar.lens.core.updater

import org.json.JSONObject

data class ReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long,
    val apiUrl: String = "",
)

data class ReleaseInfo(
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val assets: List<ReleaseAsset>,
)

object GitHubReleaseParser {

    fun parseReleaseJson(jsonString: String): ReleaseInfo? {
        return try {
            val root = JSONObject(jsonString)
            if (root.optBoolean("draft", false)) return null
            val tagName = root.optString("tag_name").takeIf { it.isNotBlank() } ?: return null
            val title = root.optString("name").ifBlank { tagName }
            val notes = root.optString("body").orEmpty()
            val htmlUrl = root.optString("html_url").orEmpty()

            val assetsJson = root.optJSONArray("assets")
            val assets = buildList {
                if (assetsJson != null) {
                    for (i in 0 until assetsJson.length()) {
                        val obj = assetsJson.optJSONObject(i) ?: continue
                        val name = obj.optString("name")
                        val url = obj.optString("browser_download_url")
                        val apiUrl = obj.optString("url")
                        val size = obj.optLong("size", 0L)
                        if (name.isNotBlank() && url.isNotBlank()) {
                            add(
                                ReleaseAsset(
                                    name = name,
                                    downloadUrl = url,
                                    sizeBytes = size,
                                    apiUrl = apiUrl,
                                ),
                            )
                        }
                    }
                }
            }

            ReleaseInfo(
                tagName = tagName,
                title = title,
                notes = notes,
                htmlUrl = htmlUrl,
                assets = assets,
            )
        } catch (_: Exception) {
            null
        }
    }

    fun selectBestApkAsset(
        assets: List<ReleaseAsset>,
        supportedAbis: List<String>,
    ): ReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null

        for (abi in supportedAbis) {
            val matched = apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }
            if (matched != null) return matched
        }
        return apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
            ?: apks.first()
    }
}
