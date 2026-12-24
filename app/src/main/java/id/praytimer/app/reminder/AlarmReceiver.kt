package id.praytimer.app.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import id.praytimer.app.MainActivity
import id.praytimer.app.R
import id.praytimer.app.data.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val prayer = intent.getStringExtra(AlarmConst.EXTRA_PRAYER) ?: "Salat"
        val time = intent.getStringExtra(AlarmConst.EXTRA_TIME) ?: ""
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                fire(ctx, prayer, time)
                AlarmScheduler.scheduleNextBlocking(ctx)
            } finally {
                pending.finish()
            }
        }
    }

    private fun fire(context: Context, prayer: String, time: String) {
        val prefs = Prefs(context)
        ensureChannel(context)
        playSound(context, prefs)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context, 7, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val label = prefs.widgetLocationLabel ?: "Waktu Salat"
        val notification = NotificationCompat.Builder(context, AlarmConst.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Waktu $prayer")
            .setContentText("$time • $label")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .setVibrate(longArrayOf(0, 300, 200, 300))
            .setSilent(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIF_ID, notification) }
    }

    private fun playSound(context: Context, prefs: Prefs) {
        val custom = prefs.audioUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
        val uri = custom ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        runCatching { RingtoneManager.getRingtone(context, uri)?.play() }
    }

    companion object {
        private const val NOTIF_ID = 4202

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(AlarmConst.CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        AlarmConst.CHANNEL_ID,
                        context.getString(R.string.alarm_channel_name),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = "Adzan dan pengingat waktu salat"
                        enableVibration(true)
                        vibrationPattern = longArrayOf(0, 300, 200, 300)
                        setSound(null, null)
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }
    }
}
