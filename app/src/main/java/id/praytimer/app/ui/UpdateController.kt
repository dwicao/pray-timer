package id.praytimer.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import id.praytimer.app.data.ApkInstaller
import id.praytimer.app.data.Prefs
import id.praytimer.app.data.UpdateRepository
import id.praytimer.app.domain.UpdateInfo
import id.praytimer.app.domain.UpdateStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Shared updater state for the Beranda banner, the Pengaturan check, and
 * the download dialog. Checks are throttled to once per 24h unless
 * forced by the user; downloads are cancellable and verified before
 * any install intent is fired.
 */
class UpdateController(
    private val repository: UpdateRepository,
    private val prefs: Prefs
) {
    var status by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
        private set
    var downloading by mutableStateOf(false)
        private set
    var downloadProgress by mutableStateOf<Float?>(null)
        private set
    var downloadMessage by mutableStateOf<String?>(null)
        private set

    private var job: Job? = null

    fun restoreCached(context: Context) {
        val known = prefs.knownUpdate() ?: return
        if (UpdateInfo.isNewer(known.versionName, repository.currentVersionName())) {
            status = UpdateStatus.Available(known)
        }
    }

    fun check(scope: CoroutineScope, force: Boolean) {
        if (status is UpdateStatus.Checking || downloading) return
        val now = System.currentTimeMillis()
        if (!force && prefs.lastUpdateCheckAt > 0 && now - prefs.lastUpdateCheckAt < CHECK_INTERVAL_MS) {
            return
        }
        job?.cancel()
        job = scope.launch {
            status = UpdateStatus.Checking
            downloadMessage = null
            val result = repository.checkLatest()
            prefs.lastUpdateCheckAt = System.currentTimeMillis()
            when (result) {
                is UpdateStatus.Available -> prefs.saveKnownUpdate(result.release)
                UpdateStatus.UpToDate -> prefs.saveKnownUpdate(null)
                else -> Unit
            }
            status = result
        }
    }

    fun downloadAndInstall(scope: CoroutineScope, context: Context) {
        val release = (status as? UpdateStatus.Available)?.release ?: return
        if (downloading) return
        job?.cancel()
        downloading = true
        downloadProgress = null
        downloadMessage = null
        job = scope.launch {
            try {
                when (val result = repository.downloadAndVerify(release) { fraction ->
                    downloadProgress = fraction
                }) {
                    is UpdateRepository.DownloadResult.Success -> {
                        downloading = false
                        downloadProgress = null
                        val opened = ApkInstaller.install(context, result.file)
                        if (!opened) {
                            downloadMessage =
                                "Izin instal belum diberikan. Aktifkan \"Instal aplikasi tidak dikenal\" untuk Waktu Salat, lalu coba lagi."
                        }
                    }
                    is UpdateRepository.DownloadResult.Failed -> {
                        downloading = false
                        downloadProgress = null
                        downloadMessage = result.message
                    }
                }
            } finally {
                if (downloading) {
                    downloading = false
                    downloadProgress = null
                }
            }
        }
    }

    fun cancelDownload() {
        job?.cancel()
        downloading = false
        downloadProgress = null
    }

    fun dismissMessage() {
        downloadMessage = null
        if (status is UpdateStatus.Failed) status = UpdateStatus.Idle
    }

    fun openReleasePage(context: Context) {
        val url = (status as? UpdateStatus.Available)?.release?.releaseUrl ?: return
        if (url.isBlank()) return
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }

    companion object {
        const val CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
    }
}
