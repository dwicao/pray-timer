package id.praytimer.app.domain

/** A newer release offered by the updater, discovered from GitHub Releases. */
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
 * Pure parsing/comparison for updater discovery without the GitHub REST
 * API (whose unauthenticated quota is per-IP and quickly exhausted behind
 * shared carrier NAT):
 *
 * - Latest version: `GET /releases/latest` answers 302 to
 *   `/releases/tag/<tag>`; the tag is read from the Location header.
 * - Integrity: CI publishes `SHA256SUMS.txt` next to the APK in the same
 *   release; the APK's expected digest is read from that file.
 */
object UpdateInfo {

    /** Extracts a version tag from a `/releases/tag/<tag>` URL or path. */
    fun tagFromLocation(location: String?): String? {
        val loc = location?.trim() ?: return null
        val marker = "/releases/tag/"
        val idx = loc.indexOf(marker)
        if (idx < 0) return null
        val tag = loc.substring(idx + marker.length)
            .takeWhile { it != '/' && it != '?' && it != '#' && !it.isWhitespace() }
        return tag.takeIf { parseVersion(it) != null }
    }

    /**
     * Finds the SHA-256 hex digest for [assetName] in a `sha256sum`-style
     * checksums file (`<hash>  <name>` per line; a `*` binary-mode prefix
     * on the name is tolerated). Lines with a malformed hash are skipped.
     */
    fun sha256ForApk(checksumsText: String, assetName: String): String? {
        for (rawLine in checksumsText.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val parts = line.split(Regex("\\s+"))
            if (parts.size < 2) continue
            val hash = parts[0].lowercase()
            val name = parts[1].removePrefix("*")
            val validHash = hash.length == 64 && hash.all { it in '0'..'9' || it in 'a'..'f' }
            if (name == assetName && validHash) return hash
        }
        return null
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
