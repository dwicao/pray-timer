package id.praytimer.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import id.praytimer.app.data.CrashTrace
import id.praytimer.app.data.JadwalRepository
import id.praytimer.app.data.LocationContext
import id.praytimer.app.data.Prefs
import id.praytimer.app.domain.Prayer
import id.praytimer.app.domain.Waktu
import id.praytimer.app.reminder.AlarmScheduler
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun PengaturanScreen(
    modifier: Modifier = Modifier,
    prefs: Prefs,
    loc: LocationContext?,
    repo: JadwalRepository,
    updateController: UpdateController,
    onChanged: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hanafi by remember { mutableStateOf(prefs.hanafiAsr) }
    var master by remember { mutableStateOf(prefs.masterReminder) }
    var enabledState by remember { mutableStateOf(Prayer.values().associateWith { prefs.prayerEnabled(it) }) }
    var lead by remember { mutableStateOf(prefs.leadMinutes) }
    var offsets by remember { mutableStateOf(prefs.allOffsets()) }
    var audioTitle by remember { mutableStateOf(prefs.audioTitle) }
    var theme by remember { mutableStateOf(prefs.themeMode) }
    var delta by remember { mutableStateOf<JadwalRepository.DeltaReport?>(null) }
    var deltaLoading by remember { mutableStateOf(false) }

    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = runCatching {
                context.contentResolver.query(uri, null, null, null)?.use { c ->
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                }
            }.getOrNull()
            prefs.audioUri = uri.toString()
            prefs.audioTitle = name ?: uri.lastPathSegment
            audioTitle = prefs.audioTitle
            onChanged()
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        onChanged()
    }
    val notifGranted = if (android.os.Build.VERSION.SDK_INT >= 33) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else true

    Column(
        modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("Pengaturan", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        SectionCard("Lokasi saat ini") {
            Text(loc?.label ?: "Belum dipilih — ubah di tab Lokasi", style = MaterialTheme.typography.bodyLarge)
            if (loc != null) {
                Text(
                    "Zona ${loc.tz}" + (loc.lat?.let { " • ${"%.4f".format(it)}, ${"%.4f".format(loc.lng ?: 0.0)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SectionCard("Sumber jadwal & selisih") {
            Text(
                "Utama: jadwal resmi Kemenag (MyQuran). Cadangan offline: hitung Rust dengan sudut Kemenag 20°/18°. Bandingkan ketiganya dengan Aladhan (metode Kemenag) untuk hari ini.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val currentLoc = loc ?: return@Button
                    val zone = runCatching { ZoneId.of(currentLoc.tz) }.getOrDefault(ZoneId.systemDefault())
                    deltaLoading = true
                    scope.launch {
                        delta = repo.deltaReport(currentLoc, LocalDate.now(zone), prefs.hanafiAsr)
                        deltaLoading = false
                    }
                },
                enabled = loc != null && !deltaLoading
            ) { Text(if (deltaLoading) "Membandingkan…" else "Bandingkan Sumber Hari Ini") }
            val d = delta
            if (d != null) {
                Spacer(Modifier.height(8.dp))
                DeltaTable(d)
            }
        }

        SectionCard("Perhitungan Ashar") {
            SettingRow(
                title = "Madhab Hanafi",
                subtitle = if (hanafi) "Aktif — waktu Ashar dihitung dengan madhab Hanafi." else "Nonaktif — Syafi'i (default umum Indonesia).",
                checked = hanafi,
                onChecked = { v ->
                    hanafi = v; prefs.hanafiAsr = v; onChanged()
                }
            )
            Text(
                "Berlaku untuk mode hitung Rust. Jadwal resmi Kemenag tidak berubah.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard("Pengingat adzan") {
            SettingRow(
                title = "Pengingat aktif",
                subtitle = "Notifikasi + suara saat waktu salat tiba.",
                checked = master,
                onChecked = { v -> master = v; prefs.masterReminder = v; onChanged() }
            )
            Prayer.values().forEach { prayer ->
                SettingRow(
                    title = prayer.indo,
                    subtitle = if (prayer in Prayer.FARD) "Salat fardhu" else "Opsional",
                    checked = enabledState[prayer] ?: false,
                    onChecked = { v ->
                        enabledState = enabledState + (prayer to v)
                        prefs.setPrayerEnabled(prayer, v)
                        onChanged()
                    }
                )
            }
            Text("Ingatkan sebelum adzan (menit):", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 2, 5, 10, 15).forEach { minutes ->
                    FilterChip(
                        selected = lead == minutes,
                        onClick = { lead = minutes; prefs.leadMinutes = minutes; onChanged() },
                        label = { Text("$minutes mnt") }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val exactOk = AlarmScheduler.canScheduleExact(context)
            Text(
                if (exactOk) "Izin alarm persis: aktif. Adzan dijadwalkan tepat waktu."
                else "Izin alarm persis: belum aktif — pengingat memakai alarm tidak persis dan bisa sedikit terlambat.",
                style = MaterialTheme.typography.bodyMedium,
                color = if (exactOk) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error
            )
            if (!exactOk) {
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
                }) { Text("Aktifkan Izin Alarm Persis") }
            }
            Text(
                if (notifGranted) "Izin notifikasi: aktif." else "Izin notifikasi: belum aktif — adzan tidak akan muncul sebagai notifikasi.",
                style = MaterialTheme.typography.bodyMedium
            )
            if (!notifGranted) {
                TextButton(onClick = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text("Minta Izin Notifikasi")
                }
            }
        }

        SectionCard("Suara adzan") {
            Text(
                audioTitle?.let { "Dipilih: $it" } ?: "Memakai suara notifikasi bawaan perangkat.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { audioLauncher.launch(arrayOf("audio/*")) }) { Text("Pilih File Suara") }
                OutlinedButton(onClick = {
                    val uri = prefs.audioUri?.let { runCatching { Uri.parse(it) }.getOrNull() }
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    runCatching { RingtoneManager.getRingtone(context, uri)?.play() }
                }) { Text("Putar Contoh") }
            }
            if (audioTitle != null) {
                TextButton(onClick = {
                    prefs.audioUri = null; prefs.audioTitle = null; audioTitle = null; onChanged()
                }) { Text("Kembalikan ke Suara Bawaan") }
            }
        }

        SectionCard("Kalibrasi menit (offset)") {
            Text(
                "Geser waktu per salat bila masjid/mushala setempat memakai jadwal sedikit berbeda. Berlaku untuk tampilan dan pengingat.",
                style = MaterialTheme.typography.bodyMedium
            )
            Prayer.values().forEach { prayer ->
                val value = offsets[prayer] ?: 0
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(prayer.indo, Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        val nv = (value - 1).coerceAtLeast(-15)
                        prefs.setOffsetMinutes(prayer, nv)
                        offsets = offsets + (prayer to nv)
                        onChanged()
                    }) { Text("−") }
                    Text(
                        when { value > 0 -> "+$value"; value < 0 -> "$value"; else -> "0" },
                        Modifier.width(36.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedButton(onClick = {
                        val nv = (value + 1).coerceAtMost(15)
                        prefs.setOffsetMinutes(prayer, nv)
                        offsets = offsets + (prayer to nv)
                        onChanged()
                    }) { Text("+") }
                }
            }
        }

        SectionCard("Tema") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("sistem" to "Sistem", "terang" to "Terang", "gelap" to "Gelap").forEach { (value, label) ->
                    FilterChip(
                        selected = theme == value,
                        onClick = { theme = value; prefs.themeMode = value; onChanged() },
                        label = { Text(label) }
                    )
                }
            }
        }

        SectionCard("Tentang") {
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "-"
            }
            Text("Waktu Salat $version", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Text("Pembaruan aplikasi", style = MaterialTheme.typography.titleSmall)
            val updateStatus = updateController.status
            val updateStatusText = when (updateStatus) {
                is id.praytimer.app.domain.UpdateStatus.Checking -> "Memeriksa pembaruan…"
                is id.praytimer.app.domain.UpdateStatus.Available ->
                    "Versi ${updateStatus.release.versionName} tersedia."
                is id.praytimer.app.domain.UpdateStatus.UpToDate -> "Aplikasi sudah versi terbaru."
                is id.praytimer.app.domain.UpdateStatus.Failed -> updateStatus.message
                else -> if (prefs.lastUpdateCheckAt > 0L) "Terakhir diperiksa otomatis." else "Belum pernah diperiksa."
            }
            Text(
                updateStatusText,
                style = MaterialTheme.typography.bodyMedium,
                color = if (updateStatus is id.praytimer.app.domain.UpdateStatus.Failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { updateController.check(scope, force = true) },
                    enabled = updateStatus !is id.praytimer.app.domain.UpdateStatus.Checking && !updateController.downloading
                ) { Text("Periksa Pembaruan") }
                if (updateStatus is id.praytimer.app.domain.UpdateStatus.Available) {
                    OutlinedButton(onClick = { updateController.openReleasePage(context) }) {
                        Text("Lihat Perubahan")
                    }
                    Button(onClick = { updateController.downloadAndInstall(scope, context) }) {
                        Text("Unduh & Pasang")
                    }
                }
            }
            Text(
                "Jadwal utama: Kementerian Agama RI (Bimas Islam) via MyQuran API. Koordinat wilayah: dataset administratif Indonesia (open-admin-data). Pembanding: Aladhan API metode Kemenag. Kalender Hijriah memakai tabel hisab sipil dan dapat berbeda ±1 hari dari rukyat resmi. Selalu verifikasi dengan jadwal masjid setempat.",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        SectionCard("Diagnostik crash") {
            var crashText by remember { mutableStateOf(CrashTrace.read(context)) }
            val trace = crashText
            val clipboard = LocalClipboardManager.current
            if (trace == null) {
                Text(
                    "Tidak ada catatan crash terakhir.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "Crash terakhir tercatat. Salin teks berikut dan kirim ke pengembang bila masalah berulang:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    trace.take(6000),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { clipboard.setText(AnnotatedString(trace.take(6000))) }) {
                        Text("Salin")
                    }
                    OutlinedButton(onClick = {
                        CrashTrace.clear(context)
                        crashText = null
                    }) { Text("Hapus") }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@Composable
private fun DeltaTable(d: JadwalRepository.DeltaReport) {
    fun diffText(base: String?, other: String?): String {
        val b = base?.let { Waktu.parseHmToMinutes(it) } ?: return "—"
        val o = other?.let { Waktu.parseHmToMinutes(it) } ?: return "—"
        val diff = o - b
        return when {
            diff > 0 -> "+$diff mnt"
            diff < 0 -> "$diff mnt"
            else -> "0 mnt"
        }
    }
    fun t(day: id.praytimer.app.domain.DaySchedule?, p: Prayer): String? = day?.let { p.timeIn(it) }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "Selisih terhadap jadwal Kemenag hari ini:",
            style = MaterialTheme.typography.labelLarge
        )
        Prayer.values().forEach { prayer ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(prayer.indo, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Rust: ${diffText(t(d.official, prayer), t(d.rust, prayer))}",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "Aladhan: ${diffText(t(d.official, prayer), t(d.aladhan, prayer))}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
        if (d.official == null) {
            Text(
                "Jadwal Kemenag tidak tersedia untuk lokasi/mode ini (mode koordinat memakai hitung Rust).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (d.aladhan == null) {
            Text(
                "Aladhan tidak terjangkau (perlu internet).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
