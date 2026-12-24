package id.praytimer.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.praytimer.app.domain.DaySchedule
import id.praytimer.app.domain.Prayer
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthTitle = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("id"))
private val dayTitle = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.forLanguageTag("id"))

@Composable
fun JadwalScreen(
    modifier: Modifier = Modifier,
    yearMonth: YearMonth,
    onMonthChange: (YearMonth) -> Unit,
    days: List<DaySchedule>,
    sourceLabel: String,
    stale: Boolean,
    error: String?,
    loading: Boolean,
    hasLocation: Boolean,
    onRefresh: () -> Unit,
    onGoLocation: () -> Unit
) {
    val today = LocalDate.now()
    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onMonthChange(yearMonth.minusMonths(1)) }) {
                    Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Bulan sebelumnya")
                }
                Text(
                    monthTitle.format(yearMonth.atDay(1)),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Sinkronkan ulang")
                }
                IconButton(onClick = { onMonthChange(yearMonth.plusMonths(1)) }) {
                    Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Bulan berikutnya")
                }
            }
            if (sourceLabel.isNotBlank()) {
                Text(
                    "Sumber: $sourceLabel" + if (stale) " (cache terakhir)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (error != null) {
                Text(error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }

        if (!hasLocation) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Belum ada lokasi dipilih.", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onGoLocation) { Text("Pilih Lokasi") }
                    }
                }
            }
        } else if (loading && days.isEmpty()) {
            item {
                Row(Modifier.padding(vertical = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(" Memuat jadwal…", Modifier.padding(start = 12.dp))
                }
            }
        }

        items(days) { day ->
            val isToday = day.date == today.toString()
            Card(
                Modifier.fillMaxWidth(),
                colors = if (isToday) {
                    CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                } else {
                    CardDefaults.cardColors()
                }
            ) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        dayTitle.format(day.localDate()) + if (isToday) " • Hari ini" else "",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Prayer.values().toList().chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { prayer ->
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        prayer.indo,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        prayer.timeIn(day),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
    }
}
