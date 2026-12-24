package id.praytimer.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import id.praytimer.app.data.CrashTrace
import id.praytimer.app.data.JadwalRepository
import id.praytimer.app.data.LocationContextFactory
import id.praytimer.app.data.Prefs
import id.praytimer.app.data.RegionLoader
import id.praytimer.app.data.UpdateRepository
import id.praytimer.app.domain.DaySchedule
import id.praytimer.app.domain.Region
import id.praytimer.app.reminder.AlarmReceiver
import id.praytimer.app.reminder.AlarmScheduler
import id.praytimer.app.ui.BerandaScreen
import id.praytimer.app.ui.JadwalScreen
import id.praytimer.app.ui.KalenderScreen
import id.praytimer.app.ui.KiblatScreen
import id.praytimer.app.ui.LokasiScreen
import id.praytimer.app.ui.PengaturanScreen
import id.praytimer.app.ui.PetaPickerScreen
import id.praytimer.app.ui.PrayTimerTheme
import id.praytimer.app.ui.UpdateController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

private enum class Tab(val label: String) {
    BERANDA("Beranda"),
    JADWAL("Jadwal"),
    KALENDER("Kalender"),
    LOKASI("Lokasi"),
    KIBLAT("Kiblat"),
    PENGATURAN("Pengaturan")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashTrace.install(this)
        AlarmReceiver.ensureChannel(this)
        setContent { AppRoot() }
    }
}

private fun zoneOf(prefs: Prefs): ZoneId {
    val tz = LocationContextFactory.build(prefs)?.tz
    return tz?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val repo = remember { JadwalRepository(context) }
    val updateController = remember { UpdateController(UpdateRepository(context), prefs) }
    val composeScope = rememberCoroutineScope()

    var refreshKey by remember { mutableIntStateOf(0) }
    var loadTrigger by remember { mutableIntStateOf(0) }
    var forceNext by remember { mutableStateOf(false) }
    var showMap by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf(if (prefs.hasLocation) Tab.BERANDA else Tab.LOKASI) }
    var regions by remember { mutableStateOf<List<Region>>(emptyList()) }
    var loadingToday by remember { mutableStateOf(true) }
    var monthResult by remember { mutableStateOf<JadwalRepository.MonthResult?>(null) }
    var aroundDays by remember { mutableStateOf<List<DaySchedule>>(emptyList()) }
    var jadwalYearMonth by remember { mutableStateOf(YearMonth.now()) }
    var jadwalResult by remember { mutableStateOf<JadwalRepository.MonthResult?>(null) }
    var loadingJadwal by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalDateTime.now(zoneOf(prefs))) }

    // Subscribe recomposition to any settings change (read via keys below).
    val themeMode = prefs.themeMode
    val loc = remember(refreshKey, regions.size) { LocationContextFactory.build(prefs) }

    val onSettingsChanged: () -> Unit = {
        refreshKey++
        loadTrigger++
    }

    LaunchedEffect(Unit) {
        regions = withContext(Dispatchers.IO) { RegionLoader.load(context) }
        updateController.restoreCached(context)
        updateController.check(composeScope, force = false)
    }

    // Ticking clock for the countdown (1s).
    LaunchedEffect(loc?.key) {
        while (true) {
            now = LocalDateTime.now(zoneOf(prefs))
            delay(1_000)
        }
    }

    // Today + surrounding days + alarm chain.
    LaunchedEffect(loc?.key, loadTrigger) {
        val currentLoc = loc
        if (currentLoc == null) {
            monthResult = null
            aroundDays = emptyList()
            loadingToday = false
            return@LaunchedEffect
        }
        loadingToday = true
        val zone = runCatching { ZoneId.of(currentLoc.tz) }.getOrDefault(ZoneId.systemDefault())
        val today = LocalDate.now(zone)
        val ym = YearMonth.from(today)
        val force = forceNext
        forceNext = false
        monthResult = repo.month(currentLoc, ym, prefs.hanafiAsr, force)
        aroundDays = repo.daysAround(currentLoc, prefs.hanafiAsr, today, 2, 2)
        loadingToday = false
        AlarmScheduler.scheduleNextAsync(context)
    }

    // Full-month view for the Jadwal tab.
    LaunchedEffect(loc?.key, jadwalYearMonth, loadTrigger) {
        val currentLoc = loc ?: run { jadwalResult = null; return@LaunchedEffect }
        loadingJadwal = true
        jadwalResult = repo.month(currentLoc, jadwalYearMonth, prefs.hanafiAsr, forceRefresh = false)
        loadingJadwal = false
    }

    PrayTimerTheme(themeMode = themeMode) {
        if (showMap) {
            PetaPickerScreen(
                initialLat = prefs.manualLat ?: prefs.gpsLat ?: prefs.regionLat ?: -6.2087634,
                initialLng = prefs.manualLng ?: prefs.gpsLng ?: prefs.regionLng ?: 106.845599,
                initialTz = prefs.manualTz,
                onClose = { showMap = false },
                onSave = { lat, lng, tz ->
                    prefs.manualLat = lat
                    prefs.manualLng = lng
                    prefs.manualTz = tz
                    prefs.mode = "manual"
                    showMap = false
                    onSettingsChanged()
                }
            )
        } else {

        Scaffold(
            bottomBar = {
                NavigationBar {
                    Tab.values().forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = {
                                Icon(
                                    imageVector = when (t) {
                                        Tab.BERANDA -> Icons.Filled.Home
                                        Tab.JADWAL -> Icons.Filled.CalendarMonth
                                        Tab.KALENDER -> Icons.Filled.DateRange
                                        Tab.LOKASI -> Icons.Filled.LocationOn
                                        Tab.KIBLAT -> Icons.Filled.Explore
                                        Tab.PENGATURAN -> Icons.Filled.Settings
                                    },
                                    contentDescription = t.label
                                )
                            },
                            label = { Text(t.label, fontWeight = if (tab == t) FontWeight.Bold else FontWeight.Normal) }
                        )
                    }
                }
            }
        ) { padding ->
            val modifier = Modifier.padding(padding)
            val offsets = prefs.allOffsets()
            when (tab) {
                Tab.BERANDA -> BerandaScreen(
                    modifier = modifier,
                    now = now,
                    loc = loc,
                    days = aroundDays.map { it.adjusted(offsets) },
                    sourceLabel = monthResult?.sourceLabel ?: "",
                    stale = monthResult?.stale ?: false,
                    error = monthResult?.error,
                    loading = loadingToday,
                    hasLocation = prefs.hasLocation,
                    exactAllowed = AlarmScheduler.canScheduleExact(context),
                    updateStatus = updateController.status,
                    onDownloadUpdate = { updateController.downloadAndInstall(composeScope, context) },
                    onViewUpdate = { updateController.openReleasePage(context) },
                    onGoLocation = { tab = Tab.LOKASI },
                    onGoJadwal = { tab = Tab.JADWAL }
                )
                Tab.JADWAL -> JadwalScreen(
                    modifier = modifier,
                    yearMonth = jadwalYearMonth,
                    onMonthChange = { jadwalYearMonth = it },
                    days = (jadwalResult?.days ?: emptyList()).map { it.adjusted(offsets) },
                    sourceLabel = jadwalResult?.sourceLabel ?: "",
                    stale = jadwalResult?.stale ?: false,
                    error = jadwalResult?.error,
                    loading = loadingJadwal,
                    hasLocation = prefs.hasLocation,
                    onRefresh = {
                        forceNext = true
                        loadTrigger++
                    },
                    onGoLocation = { tab = Tab.LOKASI }
                )
                Tab.LOKASI -> LokasiScreen(
                    modifier = modifier,
                    prefs = prefs,
                    regions = regions,
                    loc = loc,
                    onOpenMap = { showMap = true },
                    onChanged = onSettingsChanged
                )
                Tab.KALENDER -> KalenderScreen(
                    modifier = modifier,
                    loc = loc,
                    repo = repo,
                    hanafiAsr = prefs.hanafiAsr,
                    offsets = offsets
                )
                Tab.KIBLAT -> KiblatScreen(
                    modifier = modifier,
                    loc = loc,
                    onGoLocation = { tab = Tab.LOKASI }
                )
                Tab.PENGATURAN -> PengaturanScreen(
                    modifier = modifier,
                    prefs = prefs,
                    loc = loc,
                    repo = repo,
                    updateController = updateController,
                    onChanged = onSettingsChanged
                )
            }
        }
        }

        if (updateController.downloading) {
            val progress = updateController.downloadProgress
            AlertDialog(
                onDismissRequest = { updateController.cancelDownload() },
                title = { Text("Mengunduh pembaruan") },
                text = {
                    Column {
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text("${(progress * 100).toInt()}%")
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { updateController.cancelDownload() }) { Text("Batal") }
                }
            )
        }

        updateController.downloadMessage?.let { message ->
            AlertDialog(
                onDismissRequest = { updateController.dismissMessage() },
                title = { Text("Pembaruan") },
                text = { Text(message) },
                confirmButton = {
                    TextButton(onClick = { updateController.dismissMessage() }) { Text("OK") }
                }
            )
        }
    }
}
