package id.praytimer.app.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.util.Log
import id.praytimer.app.domain.UpdateInfo
import id.praytimer.app.domain.UpdateRelease
import id.praytimer.app.domain.UpdateStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Sideload updater against GitHub Releases (the app is distributed as a
 * signed APK from GitHub, not via Google Play). Discovery uses the web
 * redirect from `/releases/latest` plus the release's own
 * `SHA256SUMS.txt` — never api.github.com, whose unauthenticated
 * per-IP quota made checks fail with HTTP 403 behind shared carrier
 * NAT. A release is only ever handed to the installer after SHA-256 +
 * package/version + signer verification against that checksum file.
 */
class UpdateRepository(context: Context) {

    private val appContext = context.applicationContext

    sealed interface DownloadResult {
        data class Success(val file: File) : DownloadResult
        data class Failed(val message: String) : DownloadResult
    }

    fun currentVersionName(): String =
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }
            .getOrNull() ?: "0.0.0"

    fun currentVersionCode(): Long =
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).longVersionCode }
            .getOrDefault(0L)

    suspend fun checkLatest(): UpdateStatus = withContext(Dispatchers.IO) {
        val tag = httpLatestTag()
            ?: return@withContext UpdateStatus.Failed("Tidak dapat memeriksa pembaruan. Periksa koneksi internet, lalu coba lagi.")
        val versionName = tag.removePrefix("v")
        if (!UpdateInfo.isNewer(versionName, currentVersionName())) {
            return@withContext UpdateStatus.UpToDate
        }
        val assetName = "pray-timer-$tag.apk"
        val checksums = httpGetText("$BASE_URL/releases/download/$tag/SHA256SUMS.txt")
            ?: return@withContext UpdateStatus.Failed("Berkas checksum rilis $tag tidak ditemukan. Pembaruan tidak dapat diverifikasi, jadi dibatalkan.")
        val sha256 = UpdateInfo.sha256ForApk(checksums, assetName)
            ?: return@withContext UpdateStatus.Failed("Checksum $assetName tidak ada di berkas checksum rilis $tag. Pembaruan dibatalkan demi keamanan.")
        UpdateStatus.Available(
            UpdateRelease(
                tagName = tag,
                versionName = versionName,
                assetName = assetName,
                apkUrl = "$BASE_URL/releases/download/$tag/$assetName",
                sizeBytes = 0L,
                sha256 = sha256,
                releaseUrl = "$BASE_URL/releases/tag/$tag"
            )
        )
    }

    /** Latest release tag from the `/releases/latest` redirect Location. */
    private suspend fun httpLatestTag(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$BASE_URL/releases/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                val tag = if (conn.responseCode in 300..399) {
                    UpdateInfo.tagFromLocation(conn.getHeaderField("Location"))
                } else {
                    null
                }
                if (tag == null) {
                    Log.w(TAG, "latest redirect unexpected: HTTP ${conn.responseCode}")
                }
                tag
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.w(TAG, "GET latest redirect failed", it) }.getOrNull()
    }

    suspend fun downloadAndVerify(
        release: UpdateRelease,
        onProgress: (Float?) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        val dir = File(appContext.cacheDir, "update").apply { mkdirs() }
        val out = File(dir, release.assetName)
        out.delete()

        val conn = runCatching {
            (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
            }
        }.getOrElse {
            return@withContext DownloadResult.Failed("Koneksi gagal saat mengunduh pembaruan.")
        }
        try {
            if (conn.responseCode !in 200..299) {
                val hint = if (conn.responseCode == 403) {
                    " Server kemungkinan membatasi unduhan untuk sementara — coba lagi nanti."
                } else {
                    ""
                }
                return@withContext DownloadResult.Failed("Unduhan gagal (HTTP ${conn.responseCode}).$hint")
            }
            val totalBytes = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
            var downloaded = 0L
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(
                            if (totalBytes > 0) {
                                (downloaded.toFloat() / totalBytes).coerceIn(0f, 1f)
                            } else null
                        )
                    }
                }
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            out.delete()
            throw e
        } catch (t: Throwable) {
            Log.w(TAG, "update download failed", t)
            out.delete()
            return@withContext DownloadResult.Failed("Unduhan gagal. Periksa koneksi, lalu coba lagi.")
        } finally {
            conn.disconnect()
        }

        // Size + SHA-256 must match the values published with the release.
        if (release.sizeBytes > 0 && out.length() != release.sizeBytes) {
            out.delete()
            return@withContext DownloadResult.Failed("Ukuran berkas tidak cocok dengan rilis. Unduhan dibatalkan.")
        }
        val digest = sha256Hex(out)
        if (digest == null || !digest.equals(release.sha256, ignoreCase = true)) {
            out.delete()
            return@withContext DownloadResult.Failed("Checksum SHA-256 tidak cocok. Unduhan dibatalkan demi keamanan.")
        }

        // Package identity, version, and signing certificate must continue
        // the installed app (same-signer update path).
        val pm = appContext.packageManager
        val archiveInfo = pm.getPackageArchiveInfo(
            out.absolutePath,
            PackageManager.GET_SIGNATURES or
                PackageManager.GET_SIGNING_CERTIFICATES
        ) ?: run {
            out.delete()
            return@withContext DownloadResult.Failed("Berkas yang diunduh bukan APK yang valid.")
        }
        if (archiveInfo.packageName != appContext.packageName) {
            out.delete()
            return@withContext DownloadResult.Failed("APK bukan untuk aplikasi ini. Instalasi dibatalkan.")
        }
        if (archiveInfo.longVersionCode <= currentVersionCode()) {
            out.delete()
            return@withContext DownloadResult.Failed("Versi unduhan bukan lebih baru dari yang terpasang.")
        }
        val installedInfo = pm.getPackageInfo(
            appContext.packageName,
            PackageManager.GET_SIGNATURES or PackageManager.GET_SIGNING_CERTIFICATES
        )
        val installedCert = signingCertificates(installedInfo)?.firstOrNull()
        val archiveCert = signingCertificates(archiveInfo)?.firstOrNull()
        val installedDigest = installedCert?.let { certDigest(it.toByteArray()) }
        val archiveDigest = archiveCert?.let { certDigest(it.toByteArray()) }
        if (installedDigest == null || archiveDigest == null || installedDigest != archiveDigest) {
            out.delete()
            return@withContext DownloadResult.Failed("Penandatangan APK tidak cocok dengan aplikasi terpasang. Instalasi dibatalkan.")
        }

        DownloadResult.Success(out)
    }

    @Suppress("DEPRECATION")
    private fun signingCertificates(info: PackageInfo): Array<Signature>? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }

    private fun sha256Hex(file: File): String? = runCatching {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                md.update(buffer, 0, read)
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun certDigest(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private suspend fun httpGetText(urlText: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(urlText).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.w(TAG, "GET $urlText failed", it) }.getOrNull()
    }

    companion object {
        private const val TAG = "UpdateRepository"
        private const val BASE_URL = "https://github.com/dwicao/pray-timer"
        private const val USER_AGENT = "PrayTimer-Android/1.1"
    }
}
