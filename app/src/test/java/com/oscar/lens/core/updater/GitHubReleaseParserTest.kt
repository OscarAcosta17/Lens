package com.oscar.lens.core.updater

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GitHubReleaseParserTest {

    @Test
    fun `parses release json and selects arm64 apk over universal`() {
        val sampleJson = """
            {
              "tag_name": "v1.1.0",
              "name": "Lens v1.1.0",
              "body": "Exportación PDF y Drive",
              "html_url": "https://github.com/OscarAcosta17/Lens/releases/tag/v1.1.0",
              "draft": false,
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://example.com/checksums.txt",
                  "size": 128
                },
                {
                  "name": "app-universal-release.apk",
                  "browser_download_url": "https://example.com/universal.apk",
                  "size": 200000000
                },
                {
                  "name": "app-arm64-v8a-release.apk",
                  "url": "https://api.github.com/repos/OscarAcosta17/Lens/releases/assets/99",
                  "browser_download_url": "https://example.com/arm64.apk",
                  "size": 52000000
                }
              ]
            }
        """.trimIndent()

        val release = GitHubReleaseParser.parseReleaseJson(sampleJson)
        assertThat(release).isNotNull()
        assertThat(release!!.tagName).isEqualTo("v1.1.0")
        assertThat(release.assets).hasSize(3)

        val arm64Asset = GitHubReleaseParser.selectBestApkAsset(
            assets = release.assets,
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
        )
        assertThat(arm64Asset?.name).isEqualTo("app-arm64-v8a-release.apk")
        assertThat(arm64Asset?.apiUrl).isEqualTo("https://api.github.com/repos/OscarAcosta17/Lens/releases/assets/99")

        val fallbackAsset = GitHubReleaseParser.selectBestApkAsset(
            assets = release.assets,
            supportedAbis = listOf("riscv64"),
        )
        assertThat(fallbackAsset?.name).isEqualTo("app-universal-release.apk")
    }

    @Test
    fun `ignores draft releases`() {
        val draftJson = """{"tag_name":"v1.2.0","draft":true,"assets":[]}"""
        assertThat(GitHubReleaseParser.parseReleaseJson(draftJson)).isNull()
    }
}
