package id.praytimer.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.praytimer.app.data.JadwalRepository
import id.praytimer.app.data.LocationContext
import id.praytimer.app.domain.DaySchedule
import id.praytimer.app.domain.Hijri
import id.praytimer.app.domain.HijriCalendar
import id.praytimer.app.domain.HijriOverrides
import id.praytimer.app.domain.Prayer
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val indoFull = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.forLanguageTag("id"))
private val indoDMY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.forLanguageTag("id"))
private val WEEKDAYS = listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Ahd")

@Composable
fun KalenderScreen(
    modifier: Modifier = Modifier,
    loc: LocationContext?,
    repo: JadwalRepository,
    hanafiAsr: Boolean,
    offsets: Map<Prayer, Int>,
    overrides: HijriOverrides = HijriOverrides.EMPTY
) {
    val zone = loc?.tz?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val todayHijri = remember(today, overrides) { HijriCalendar.fromGregorian(today, overrides) }

    var hijriYear by remember { mutableIntStateOf(todayHijri.year) }
    var hijriMonth by remember { mutableIntStateOf(todayHijri.month) }
    var selected by remember { mutableStateOf(today) }

    val cells = remember(hijriYear, hijriMonth, overrides) {
        HijriCalendar.monthGrid(hijriYear, hijriMonth, overrides)
    }

    var selectedSchedule by remember { mutableStateOf<DaySchedule?>(null) }
    LaunchedEffect(selected, loc?.key, hanafiAsr) {
        val currentLoc = loc
        selectedSchedule = null
        if (currentLoc != null) {
            val result = repo.month(currentLoc, YearMonth.from(selected), hanafiAsr)
            selectedSchedule = result.days.firstOrNull { it.date == selected.toString() }
                ?.adjusted(offsets)
        }
    }

    Column(
        modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Text("Kalender Hijriah", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        // Month header + navigation
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                val (y, m) = HijriCalendar.previousMonth(hijriYear, hijriMonth)
                hijriYear = y; hijriMonth = m
            }) { Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Bulan sebelumnya") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${Hijri.MONTH_NAMES[hijriMonth]} $hijriYear H",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (cells.isNotEmpty()) {
                    Text(
                        "${indoDMY.format(cells.first().gregorian)} – ${indoDMY.format(cells.last().gregorian)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = {
                val (y, m) = HijriCalendar.nextMonth(hijriYear, hijriMonth)
                hijriYear = y; hijriMonth = m
            }) { Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Bulan berikutnya") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { hijriYear -= 1 }) { Text("‹ Tahun") }
            TextButton(onClick = {
                hijriYear = todayHijri.year; hijriMonth = todayHijri.month; selected = today
            }) { Text("Hari Ini") }
            TextButton(onClick = { hijriYear += 1 }) { Text("Tahun ›") }
        }

        // Weekday header (Monday first)
        Row(Modifier.fillMaxWidth()) {
            WEEKDAYS.forEach { day ->
                Text(
                    day,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        // Month grid
        val blanks = if (cells.isEmpty()) 0 else cells.first().gregorian.dayOfWeek.value - 1
        val rows = (List(blanks) { null } + cells).chunked(7)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            rows.forEach { rowCells ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    rowCells.forEach { cell ->
                        if (cell == null) {
                            Spacer(Modifier.weight(1f).aspectRatio(0.9f))
                        } else {
                            val isToday = cell.gregorian == today
                            val isSelected = cell.gregorian == selected
                            val event = HijriCalendar.eventLabel(cell.hijri, overrides)
                            Column(
                                Modifier
                                    .weight(1f)
                                    .aspectRatio(0.9f)
                                    .clip(MaterialTheme.shapes.small)
                                    .background(
                                        when {
                                            isSelected -> MaterialTheme.colorScheme.primaryContainer
                                            isToday -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> MaterialTheme.colorScheme.surface
                                        }
                                    )
                                    .clickable { selected = cell.gregorian }
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    cell.gregorian.dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    cell.hijri.day.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                                if (event != null) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                    }
                    // Fill incomplete last row to keep 7 columns.
                    repeat(7 - rowCells.size) { Spacer(Modifier.weight(1f).aspectRatio(0.9f)) }
                }
            }
        }

        // Selected day detail
        val selectedHijri = HijriCalendar.fromGregorian(selected, overrides)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "${indoFull.format(selected)} • ${selectedHijri.format()}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                val event = HijriCalendar.eventLabel(selectedHijri, overrides)
                if (event != null) {
                    Text(event, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(8.dp))
                if (loc == null) {
                    Text(
                        "Jadwal salat tanggal ini muncul setelah lokasi dipilih di tab Lokasi.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else if (selectedSchedule == null) {
                    Text("Memuat jadwal…", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Prayer.values().forEach { prayer ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(prayer.indo, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(prayer.timeIn(selectedSchedule!!), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        }
                    }
                    Text(
                        "Sumber: ${selectedSchedule!!.source}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        ConverterCard(
            overrides = overrides,
            initialHijri = todayHijri,
            onJump = { date ->
                val h = HijriCalendar.fromGregorian(date, overrides)
                hijriYear = h.year; hijriMonth = h.month; selected = date
            }
        )

        Text(
            "Tanggal Hijriah di atas memakai hisab tabel sipil. " +
                "Penanggalan resmi Kemenag ditetapkan melalui sidang isbat (hisab yang diuji rukyat) dan dapat berbeda ±1 hari, terutama awal Ramadan, Syawal, dan Zulhijah.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 20.dp)
        )
    }
}

@Composable
private fun ConverterCard(
    overrides: HijriOverrides,
    initialHijri: Hijri.HijriDate,
    onJump: (LocalDate) -> Unit
) {
    var yearText by remember { mutableStateOf(initialHijri.year.toString()) }
    var month by remember { mutableIntStateOf(initialHijri.month) }
    var day by remember { mutableIntStateOf(initialHijri.day) }
    var result by remember { mutableStateOf<LocalDate?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Konversi Hijriah → Masehi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            OutlinedTextField(
                value = yearText,
                onValueChange = { yearText = it.filter { c -> c.isDigit() }.take(4) },
                label = { Text("Tahun Hijriah") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                (1..12).forEach { m ->
                    FilterChip(
                        selected = month == m,
                        onClick = { month = m },
                        label = { Text(Hijri.MONTH_NAMES[m]) }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tanggal", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                OutlinedButton(onClick = { day = (day - 1).coerceAtLeast(1) }) { Text("−") }
                Text(
                    day.toString(),
                    Modifier.padding(horizontal = 14.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(onClick = { day = (day + 1).coerceAtMost(30) }) { Text("+") }
            }

            if (error != null) {
                Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = {
                    val year = yearText.toIntOrNull()
                    if (year == null || year !in 1..9999) {
                        error = "Tahun Hijriah tidak valid."
                        result = null
                    } else {
                        val maxDay = HijriCalendar.monthLength(year, month, overrides)
                        if (day !in 1..maxDay) {
                            error = "Tanggal harus 1–$maxDay untuk bulan ini."
                            result = null
                        } else {
                            error = null
                            result = HijriCalendar.toGregorian(Hijri.HijriDate(year, month, day), overrides)
                        }
                    }
                }) { Text("Konversi") }

                val r = result
                if (r != null) {
                    Text(
                        indoFull.format(r),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { onJump(r) }) { Text("Lihat") }
                }
            }
        }
    }
}
