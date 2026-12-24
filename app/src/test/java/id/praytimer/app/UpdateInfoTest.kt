package id.praytimer.app

import id.praytimer.app.domain.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInfoTest {

    // Shape verified live against this repo's releases/latest response.
    private val fixture = """
        {
          "tag_name": "v1.1.1",
          "html_url": "https://github.com/dwicao/pray-timer/releases/tag/v1.1.1",
          "assets": [
            {
              "name": "pray-timer-v1.1.1.apk",
              "size": 14002288,
              "digest": "sha256:263f4a428927bb61ff81888d0182e806911f0f321bdad9141c830c2c7ee67f64",
              "browser_download_url": "https://github.com/dwicao/pray-timer/releases/download/v1.1.1/pray-timer-v1.1.1.apk"
            },
            {
              "name": "pray-timer-debug.apk",
              "size": 123,
              "digest": "sha256:00",
              "browser_download_url": "https://example.invalid/debug.apk"
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parseLatestSelectsReleaseApkAndStripsDigest() {
        val release = UpdateInfo.parseLatest(fixture)!!
        assertEquals("v1.1.1", release.tagName)
        assertEquals("1.1.1", release.versionName)
        assertEquals("pray-timer-v1.1.1.apk", release.assetName)
        assertEquals(14002288L, release.sizeBytes)
        assertEquals(
            "263f4a428927bb61ff81888d0182e806911f0f321bdad9141c830c2c7ee67f64",
            release.sha256
        )
        assertTrue(release.apkUrl.endsWith("pray-timer-v1.1.1.apk"))
    }

    @Test
    fun parseLatestRejectsMissingApkAsset() {
        val noApk = """{"tag_name":"v2.0.0","html_url":"https://example.invalid","assets":[]}"""
        assertNull(UpdateInfo.parseLatest(noApk))
        assertNull(UpdateInfo.parseLatest("bukan json"))
    }

    @Test
    fun versionCompareIsNumericPerSegment() {
        assertTrue(UpdateInfo.isNewer("1.10.0", "1.9.0"))
        assertTrue(UpdateInfo.isNewer("2.0", "1.9.9"))
        assertFalse(UpdateInfo.isNewer("1.1.0", "1.1.0"))
        assertFalse(UpdateInfo.isNewer("1.1", "1.1.0"))
        assertFalse(UpdateInfo.isNewer("1.0.9", "1.1.0"))
        assertFalse(UpdateInfo.isNewer("bukan-versi", "1.1.0"))
    }

    @Test
    fun parseVersionRejectsNonPlainVersions() {
        assertEquals(listOf(1, 1, 0), UpdateInfo.parseVersion("v1.1.0"))
        assertNull(UpdateInfo.parseVersion("1.1-beta"))
        assertNull(UpdateInfo.parseVersion(""))
    }
}
