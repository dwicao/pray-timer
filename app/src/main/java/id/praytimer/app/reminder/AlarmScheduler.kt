package id.praytimer.app.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import id.praytimer.app.data.JadwalRepository
import id.praytimer.app.data.LocationContextFactory
import id.praytimer.app.data.Prefs
import id.praytimer.app.domain.Prayer
import id.praytimer.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

object AlarmConst {
    const val CHANNEL_ID = "pengingat_salat"
    const val ACTION = "id.praytimer.app.ALARM_SALAT"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_TIME = "time"
    const val EXTRA_DATE = "date"
}

/**
 * Single-chain prayer alarm: always schedules the *next* enabled prayer
 * (minus the user's lead minutes), and AlarmReceiver re-schedules the
 * following one after firing. Exact alarms are used when the system
 * permits; otherwise we degrade to an inexact alarm and the UI prompts
 * the user to grant the exact-alarm permission.
 */
object AlarmScheduler {

    private const val TAG = "AlarmScheduler"
    private const val REQUEST_CODE = 4201

    fun scheduleNextAsync(context: Context) {
        val ctx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { scheduleNextBlocking(ctx) }
                .onFailure { Log.w(TAG, "scheduleNext failed", it) }
        }
    }

    fun cancel(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context, null, null, null))
    }

    suspend fun scheduleNextBlocking(context: Context) {
        val ctx = context.applicationContext
        val prefs = Prefs(ctx)
        if (!prefs.masterReminder || !prefs.hasLocation) {
            cancel(ctx)
            return
        }
        val loc = LocationContextFactory.build(prefs) ?: run { cancel(ctx); return }
        val zone = runCatching { ZoneId.of(loc.tz) }.getOrDefault(ZoneId.systemDefault())
        val now = LocalDateTime.now(zone)

        val repo = JadwalRepository(ctx)
        val offsets = prefs.allOffsets()
        val days = repo.daysAround(loc, prefs.hanafiAsr, now.toLocalDate(), 0, 2)
            .map { it.adjusted(offsets) }
        if (days.isEmpty()) return

        data class Candidate(val prayer: Prayer, val at: LocalDateTime, val alarmAt: LocalDateTime)
        val enabled = Prayer.values().filter { prefs.prayerEnabled(it) }
        val candidate = days.flatMap { day ->
            enabled.mapNotNull { prayer ->
                val mins = id.praytimer.app.domain.Waktu.parseHmToMinutes(prayer.timeIn(day))
                    ?: return@mapNotNull null
                val at = day.localDate().atTime(mins / 60, mins % 60)
                val alarmAt = at.minusMinutes(prefs.leadMinutes.toLong())
                if (alarmAt.isAfter(now)) Candidate(prayer, at, alarmAt) else null
            }
        }.minByOrNull { it.alarmAt } ?: return

        val trigger = ZonedDateTime.of(candidate.alarmAt, zone)
        val timeStr = id.praytimer.app.domain.Waktu.formatMinutes(
            candidate.at.hour * 60 + candidate.at.minute
        )
        scheduleAlarm(ctx, trigger, candidate.prayer.indo, timeStr, candidate.at.toLocalDate().toString())

        // Refresh the home-screen widget snapshot.
        prefs.widgetPrayerName = candidate.prayer.indo
        prefs.widgetPrayerTime = timeStr
        prefs.widgetLocationLabel = loc.label
        runCatching { WidgetUpdater.update(ctx) }
    }

    private fun scheduleAlarm(
        context: Context,
        trigger: ZonedDateTime,
        prayerName: String,
        timeStr: String,
        dateStr: String
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, prayerName, timeStr, dateStr)
        val triggerMillis = trigger.toInstant().toEpochMilli()
        val exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exactAllowed) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi)
                Log.i(TAG, "Exact alarm not permitted; scheduled inexact fallback")
            }
        } catch (se: SecurityException) {
            Log.w(TAG, "Exact alarm denied by system; inexact fallback", se)
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi) }
        }
    }

    private fun pendingIntent(
        context: Context,
        prayerName: String?,
        timeStr: String?,
        dateStr: String?
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmConst.ACTION
            if (prayerName != null) putExtra(AlarmConst.EXTRA_PRAYER, prayerName)
            if (timeStr != null) putExtra(AlarmConst.EXTRA_TIME, timeStr)
            if (dateStr != null) putExtra(AlarmConst.EXTRA_DATE, dateStr)
        }
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** True when the app may schedule exact alarms (always true below API 31). */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }
}
