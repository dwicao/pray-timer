package id.praytimer.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import java.io.File

/** Subclassed per FileProvider guidance (direct use crashes on some devices). */
class UpdateFileProvider : FileProvider()

/**
 * Hands a verified downloaded APK to the system installer. Normal apps
 * still get the system confirmation dialog; there is no silent install
 * path outside device-owner provisioning, by platform design.
 */
object ApkInstaller {

    private const val TAG = "ApkInstaller"

    fun canRequestInstalls(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { Log.w(TAG, "open install settings failed", it) }
    }

    /**
     * @return true when the installer was launched; false when the
     * unknown-sources permission is missing (settings screen opened).
     */
    fun install(context: Context, apkFile: File): Boolean {
        if (!canRequestInstalls(context)) {
            openInstallPermissionSettings(context)
            return false
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.onFailure { Log.w(TAG, "launch installer failed", it) }.getOrDefault(false)
    }
}
