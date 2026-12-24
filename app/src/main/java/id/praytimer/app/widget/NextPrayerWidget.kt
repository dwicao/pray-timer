package id.praytimer.app.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import id.praytimer.app.data.Prefs

/** Stateless widget: renders the snapshot written by AlarmScheduler. */
class NextPrayerWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = Prefs(context)
        val name = prefs.widgetPrayerName ?: "Salat berikutnya"
        val time = prefs.widgetPrayerTime ?: "--:--"
        val loc = prefs.widgetLocationLabel ?: "Pilih lokasi di aplikasi"

        provideContent {
            GlanceTheme {
                Box(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.widgetBackground)
                        .padding(14.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Column {
                        Text(
                            text = name,
                            style = GlanceTheme.typography.titleMedium,
                            color = GlanceTheme.colors.onWidgetBackground
                        )
                        Text(
                            text = time,
                            style = GlanceTheme.typography.headlineMedium,
                            color = GlanceTheme.colors.onWidgetBackground
                        )
                        Text(
                            text = loc,
                            style = GlanceTheme.typography.labelSmall,
                            color = GlanceTheme.colors.onWidgetBackground
                        )
                    }
                }
            }
        }
    }
}

class NextPrayerWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextPrayerWidget()
}

object WidgetUpdater {
    suspend fun update(context: Context) {
        runCatching { NextPrayerWidget().updateAll(context.applicationContext) }
    }
}
