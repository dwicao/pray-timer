package id.praytimer.app.widget

import android.content.Context
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import id.praytimer.app.data.Prefs

/** Stateless widget: renders the snapshot written by AlarmScheduler. */
class NextPrayerWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = Prefs(context)
        val name = prefs.widgetPrayerName ?: "Salat berikutnya"
        val time = prefs.widgetPrayerTime ?: "--:--"
        val loc = prefs.widgetLocationLabel ?: "Pilih lokasi di aplikasi"

        provideContent {
            Box(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .background(GlanceTheme.colors.widgetBackground)
                    .padding(14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Column {
                    Text(text = name)
                    Text(
                        text = time,
                        style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(text = loc, style = TextStyle(fontSize = 12.sp))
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
