package id.praytimer.app

import id.praytimer.app.domain.UpdateInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateInfoTest {

    @Test
    fun tagFromLocationExtractsReleaseTag() {
        assertEquals(
            "v1.2.3",
            UpdateInfo.tagFromLocation("https://github.com/dwicao/pray-timer/releases/tag/v1.2.3")
        )
        assertEquals(
            "v1.2.3",
            UpdateInfo.tagFromLocation("/dwicao/pray-timer/releases/tag/v1.2.3?expanded=true")
        )
        assertEquals(
            "v1.2.3",
            UpdateInfo.tagFromLocation("https://github.com/dwicao/pray-timer/releases/tag/v1.2.3#assets")
        )
    }

    @Test
    fun tagFromLocationRejectsNonTagLocations() {
        assertNull(UpdateInfo.tagFromLocation(null))
        assertNull(UpdateInfo.tagFromLocation(""))
        assertNull(UpdateInfo.tagFromLocation("https://github.com/dwicao/pray-timer/releases"))
        assertNull(UpdateInfo.tagFromLocation("https://github.com/dwicao/pray-timer/releases/tag/bukan-versi"))
        assertNull(UpdateInfo.tagFromLocation("https://example.invalid/tag/v1.2.3"))
    }

    private val apkHash = "263f4a428927bb61ff81888d0182e806911f0f321bdad9141c830c2c7ee67f64"
    private val debugHash = "0".repeat(64)

    @Test
    fun sha256ForApkFindsReleaseLine() {
        val text = "$debugHash  pray-timer-debug.apk\n$apkHash  pray-timer-v1.1.1.apk\n"
        assertEquals(apkHash, UpdateInfo.sha256ForApk(text, "pray-timer-v1.1.1.apk"))
        assertEquals(debugHash, UpdateInfo.sha256ForApk(text, "pray-timer-debug.apk"))
    }

    @Test
    fun sha256ForApkToleratesBinaryMarkerAndUppercase() {
        val text = "${apkHash.uppercase()} *pray-timer-v1.1.1.apk\n"
        assertEquals(apkHash, UpdateInfo.sha256ForApk(text, "pray-timer-v1.1.1.apk"))
    }

    @Test
    fun sha256ForApkSkipsMalformedAndMissing() {
        // A malformed first line for the same name must not shadow a valid one.
        val text = "zz-not-hex  pray-timer-v1.1.1.apk\n$apkHash  pray-timer-v1.1.1.apk\n"
        assertEquals(apkHash, UpdateInfo.sha256ForApk(text, "pray-timer-v1.1.1.apk"))

        assertNull(UpdateInfo.sha256ForApk("", "pray-timer-v1.1.1.apk"))
        assertNull(UpdateInfo.sha256ForApk("$apkHash  other.apk\n", "pray-timer-v1.1.1.apk"))
        assertNull(UpdateInfo.sha256ForApk("short  pray-timer-v1.1.1.apk\n", "pray-timer-v1.1.1.apk"))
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
