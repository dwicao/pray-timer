package id.praytimer.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.praytimer.app.data.LocationContext
import id.praytimer.app.domain.DaySchedule
import id.praytimer.app.domain.Hijri
import id.praytimer.app.domain.Prayer
import id.praytimer.app.domain.PrayerFinder
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun Duration.formatCountdown(): String {
    val total = seconds.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return "%02d:%02d:%02d".format(h, m, s)
}

private val indoDate = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id"))
private val indoShort = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.forLanguageTag("id"))

@Composable
fun BerandaScreen(
    modifier: Modifier = Modifier,
    now: LocalDateTime,
    loc: LocationContext?,
    days: List<DaySchedule>,
    sourceLabel: String,
    stale: Boolean,
    error: String?,
    loading: Boolean,
    hasLocation: Boolean,
    exactAllowed: Boolean,
    updateStatus: id.praytimer.app.domain.UpdateStatus,
    onDownloadUpdate: () -> Unit,
    onViewUpdate: () -> Unit,
    onGoLocation: () -> Unit,
    onGoJadwal: () -> Unit
) {
    val context = LocalContext.current
    val today = now.toLocalDate()
    val todaySchedule = days.firstOrNull { it.date == today.toString() }
    val status = PrayerFinder.find(days, now)

    LazyColumn(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(Modifier.height(8.dp))
            Text(
                text = loc?.label ?: "Belum ada lokasi",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${indoDate.format(today)} • ${Hijri.fromGregorian(today).format()}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (!hasLocation) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Pilih lokasi untuk memulai", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Cari kabupaten/kota, masukkan koordinat manual, atau gunakan GPS. Jadwal resmi Kemenag akan disinkronkan untuk lokasi itu.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onGoLocation) { Text("Pilih Lokasi") }
                    }
                }
            }
        }

        if (!exactAllowed) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Izin alarm persis belum aktif", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Tanpa izin ini, pengingat adzan bisa terlambat beberapa menit. Aktifkan agar adzan tepat waktu.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        TextButton(onClick = {
                            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            runCatching { context.startActivity(intent) }
                                .onFailure {
                                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    })
                                }
                        }) { Text("Aktifkan Izin Alarm") }
                    }
                }
            }
        }

        if (updateStatus is id.praytimer.app.domain.UpdateStatus.Available) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "Pembaruan versi ${updateStatus.release.versionName} tersedia",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Unduh APK resmi dari GitHub Releases untuk memperbarui aplikasi.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Row(
                            Modifier.padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(onClick = onViewUpdate) { Text("Lihat Perubahan") }
                            Button(onClick = onDownloadUpdate) { Text("Unduh & Pasang") }
                        }
                    }
                }
            }
        }

        item {
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(
                    Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (loading && days.isEmpty()) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(8.dp))
                        Text("Memuat jadwal…")
                    } else if (status.next != null) {
                        Text(
                            "SALAT BERIKUTNYA",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            status.next!!.indo,
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "${status.nextAt!!.toLocalTime()} • dalam ${status.remaining?.formatCountdown() ?: ""}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { status.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (status.current != null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Berlangsung: ${status.current!!.indo} sejak ${status.currentSince!!.toLocalTime()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    } else {
                        Text("Jadwal belum tersedia", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }

        if (error != null) {
            item {
                Card(
                    Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Text(error, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        if (todaySchedule != null) {
            item {
                Text(
                    "Jadwal hari ini • ${indoShort.format(today)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items(Prayer.values().toList()) { prayer ->
                val isNext = status.next == prayer
                val isCurrent = status.current == prayer
                Card(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            prayer.indo,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isNext || isCurrent) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )
                        if (isCurrent) AssistChip(onClick = {}, label = { Text("Berlangsung") })
                        if (isNext) AssistChip(onClick = {}, label = { Text("Berikutnya") })
                        Text(
                            prayer.timeIn(todaySchedule),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }
            }
        } else if (hasLocation && !loading) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Jadwal hari ini belum dimuat.", style = MaterialTheme.typography.bodyMedium)
                        if (error == null) {
                            Text(
                                "Periksa koneksi internet untuk menyinkronkan jadwal Kemenag, atau gunakan mode koordinat (hitung Rust).",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        if (sourceLabel.isNotBlank()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Sumber: $sourceLabel" + if (stale) " (cache)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = onGoJadwal) { Text("Jadwal sebulan") }
                }
            }
        } else {
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
