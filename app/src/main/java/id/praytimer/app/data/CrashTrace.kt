package id.praytimer.app.data

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Persists the last uncaught exception's stacktrace to
 * `cacheDir/last_crash.txt` so a crash that only shows Android's generic
 * "unexpectedly stopped" dialog still leaves a diagnosable trace the user
 * can copy from Pengaturan. The previously installed handler always runs
 * afterwards (the process still terminates as usual).
 */
object CrashTrace {

    private const val FILE = "last_crash.txt"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val stamp = LocalDateTime.now()
                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                File(appContext.cacheDir, FILE).writeText(
                    "Waktu: $stamp\nThread: ${thread.name}\n\n${error.stackTraceToString()}"
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? = runCatching {
        File(context.cacheDir, FILE)
            .takeIf { it.exists() }
            ?.readText()
            ?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.cacheDir, FILE).delete() }
    }
}
