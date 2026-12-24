package id.praytimer.app.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A newer release offered by the updater, from the GitHub Releases API. */
data class UpdateRelease(
    val tagName: String,
    val versionName: String,
    val assetName: String,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val releaseUrl: String
)

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data class Available(val release: UpdateRelease) : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

/**
 * Pure parsing/comparison for the GitHub "latest release" payload.
 * Expected shape (verified against this repo's own releases):
 * `{ tag_name, html_url, assets: [{ name, size, digest: "sha256:…",
 * browser_download_url }] }`.
 */
object UpdateInfo {

    fun parseLatest(jsonText: String): UpdateRelease? {
        return runCatching {
            val root = Json.parseToJsonElement(jsonText).jsonObject
            val tag = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
            val versionName = tag.removePrefix("v")
            if (parseVersion(versionName) == null) return null
            val assets = root["assets"]?.jsonArray ?: return null
            val asset = assets.firstOrNull { el ->
                val name = el.jsonObject["name"]?.jsonPrimitive?.contentOrNull ?: return@firstOrNull false
                name.startsWith("pray-timer-v") && name.endsWith(".apk")
            }?.jsonObject ?: return null
            val assetName = asset["name"]?.jsonPrimitive?.contentOrNull ?: return null
            val apkUrl = asset["browser_download_url"]?.jsonPrimitive?.contentOrNull ?: return null
            val digest = asset["digest"]?.jsonPrimitive?.contentOrNull ?: return null
            val sha256 = digest.removePrefix("sha256:").lowercase()
            if (sha256.isEmpty()) return null
            val size = asset["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull() ?: 0L
            UpdateRelease(
                tagName = tag,
                versionName = versionName,
                assetName = assetName,
                apkUrl = apkUrl,
                sizeBytes = size,
                sha256 = sha256,
                releaseUrl = root["html_url"]?.jsonPrimitive?.contentOrNull ?: ""
            )
        }.getOrNull()
    }

    /** Numeric dotted version segments, or null when not a plain dotted number. */
    fun parseVersion(name: String): List<Int>? {
        val cleaned = name.trim().removePrefix("v")
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split(".")
        if (parts.any { it.isEmpty() || !it.all { c -> c.isDigit() } }) return null
        return parts.map { it.toInt() }
    }

    /** True when [remote] is a strictly newer dotted-number version than [current]. */
    fun isNewer(remote: String, current: String): Boolean {
        val r = parseVersion(remote) ?: return false
        val c = parseVersion(current) ?: return false
        val len = maxOf(r.size, c.size)
        for (i in 0 until len) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }
}
