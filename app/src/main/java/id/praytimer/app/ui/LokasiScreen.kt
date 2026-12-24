package id.praytimer.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import id.praytimer.app.data.DesaLoader
import id.praytimer.app.data.LocationContext
import id.praytimer.app.data.Prefs
import id.praytimer.app.domain.Desa
import id.praytimer.app.domain.DesaIndex
import id.praytimer.app.domain.DesaSearch
import id.praytimer.app.domain.Region
import id.praytimer.app.domain.RegionSearch
import id.praytimer.app.domain.Waktu
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.Executors

private data class TzOption(val id: String, val label: String)

private val TZ_OPTIONS = listOf(
    TzOption("Asia/Jakarta", "WIB (UTC+7)"),
    TzOption("Asia/Makassar", "WITA (UTC+8)"),
    TzOption("Asia/Jayapura", "WIT (UTC+9)")
)

@Composable
fun LokasiScreen(
    modifier: Modifier = Modifier,
    prefs: Prefs,
    regions: List<Region>,
    loc: LocationContext?,
    onOpenMap: () -> Unit,
    onChanged: () -> Unit
) {
    var mode by remember(prefs.mode) { mutableStateOf(prefs.mode) }

    Column(modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(8.dp))
        Text("Lokasi", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(
            "Jadwal dihitung untuk lokasi ini. Jadwal resmi Kemenag dipakai bila wilayah terpilih tersedia.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("Lokasi aktif", style = MaterialTheme.typography.labelMedium)
                Text(
                    loc?.label ?: "Belum dipilih",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (loc?.lat != null && loc?.lng != null) {
                    Text(
                        "${fmtCoord(loc.lat!!)}, ${fmtCoord(loc.lng!!)} • ${loc.tz}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            ModeChip("Kabupaten/Kota", mode == "region") {
                mode = "region"; prefs.mode = "region"; onChanged()
            }
            ModeChip("Desa", mode == "desa") {
                mode = "desa"; prefs.mode = "desa"; onChanged()
            }
            ModeChip("Koordinat", mode == "manual") {
                mode = "manual"; prefs.mode = "manual"; onChanged()
            }
            ModeChip("GPS", mode == "gps") {
                mode = "gps"; prefs.mode = "gps"; onChanged()
            }
        }
        Spacer(Modifier.height(12.dp))

        when (mode) {
            "manual" -> ManualCoordinates(prefs, onOpenMap, onChanged)
            "gps" -> GpsMode(prefs, regions, onChanged)
            "desa" -> DesaMode(prefs, regions, onChanged)
            else -> RegionMode(prefs, regions, onChanged)
        }
    }
}

private fun fmtCoord(v: Double): String = String.format(Locale.US, "%.4f", v)

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

// ---- Shared GPS helper (also used by the map picker) ------------------------

internal fun hasGpsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

internal fun fetchGpsLocation(
    context: Context,
    onLocation: (Location) -> Unit,
    onFail: () -> Unit
) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val executor = Executors.newSingleThreadExecutor()
    fun request(provider: String, fallback: Boolean) {
        runCatching {
            LocationManagerCompat.getCurrentLocation(
                lm, provider, CancellationSignal(),
                { r -> r.run() }
            ) { location ->
                if (location != null) {
                    onLocation(location)
                } else if (fallback) {
                    request(LocationManager.NETWORK_PROVIDER, fallback = false)
                } else {
                    onFail()
                }
            }
        }.onFailure { if (fallback) request(LocationManager.NETWORK_PROVIDER, false) else onFail() }
    }
    request(LocationManager.GPS_PROVIDER, fallback = true)
}

// ---- Kabupaten/Kota mode -----------------------------------------------------

@Composable
private fun RegionMode(prefs: Prefs, regions: List<Region>, onChanged: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val results = remember(query, regions) { RegionSearch.search(regions, query, limit = 60) }

    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Cari kabupaten/kota") },
            placeholder = { Text("Contoh: Bandung, Sleman, Medan") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "${regions.size} wilayah. Ketuk untuk memakai jadwal resmi Kemenag wilayah itu.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(results) { region ->
                val selected = prefs.regionId == region.id && prefs.mode == "region"
                Card(
                    Modifier.fillMaxWidth().clickable {
                        prefs.regionId = region.id
                        prefs.regionName = region.name
                        prefs.regionProvince = region.province
                        prefs.regionTz = region.tz
                        prefs.regionLat = region.lat
                        prefs.regionLng = region.lng
                        prefs.mode = "region"
                        query = ""
                        onChanged()
                    }
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                region.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                region.displayName.substringAfter("•").trim().ifBlank { "—" } +
                                    if (region.hasCoords) "" else " • koordinat belum tersedia",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) Text("Aktif", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

// ---- Desa mode ----------------------------------------------------------------

@Composable
private fun DesaMode(prefs: Prefs, regions: List<Region>, onChanged: () -> Unit) {
    val context = LocalContext.current
    var desaIndex by remember { mutableStateOf<DesaIndex?>(null) }
    var results by remember { mutableStateOf<List<Desa>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var loadError by remember { mutableStateOf<String?>(null) }
    var retryKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(regions, retryKey) {
        if (desaIndex == null && regions.isNotEmpty()) {
            try {
                desaIndex = withContext(Dispatchers.IO) { DesaLoader.load(context, regions) }
                loadError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Never crash the screen over the bundled index: surface
                // the failure in-app (and keep the stacktrace in logcat).
                Log.e("DesaMode", "Gagal memuat indeks desa", e)
                loadError = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            }
        }
    }

    // Search off the UI thread, debounced: typing must never block a frame.
    // A newer keystroke cancels/restarts this effect, so stale results
    // cannot overwrite fresher ones.
    LaunchedEffect(query, desaIndex) {
        val index = desaIndex ?: return@LaunchedEffect
        val q = query
        if (q.isBlank()) {
            results = index.villages.take(60)
            return@LaunchedEffect
        }
        delay(120)
        val started = System.nanoTime()
        val found = withContext(Dispatchers.Default) { DesaSearch.search(index, q, limit = 60) }
        val ms = (System.nanoTime() - started) / 1_000_000
        Log.d("DesaMode", "search '$q' ${ms}ms -> ${found.size}")
        ensureActive()
        results = found
    }

    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Cari desa / kelurahan") },
            placeholder = { Text("Contoh: Sukamaju, atau Sukamaju Kuningan") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))
        val loaded = desaIndex
        if (loaded == null) {
            val error = loadError
            if (error != null) {
                Text(
                    "Indeks desa gagal dimuat: $error",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = { loadError = null; retryKey++ }) { Text("Coba lagi") }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(" Memuat indeks desa…", Modifier.padding(start = 12.dp))
                }
            }
            return@Column
        }
        Text(
            "${loaded.villages.size} desa/kelurahan. Jadwal dihitung Rust dari titik desa terpilih; jadwal resmi kabupaten induk tampil sebagai pembanding di Pengaturan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(results, key = { i, _ -> i }) { _, desa ->
                val selected = prefs.mode == "desa" && prefs.desaName == desa.fullLabel
                Card(
                    Modifier.fillMaxWidth().clickable {
                        prefs.desaName = desa.fullLabel
                        prefs.desaLat = desa.lat
                        prefs.desaLng = desa.lng
                        prefs.desaTz = desa.tz
                        prefs.desaRegionId = desa.region?.id
                        prefs.desaRegionName = desa.region?.name ?: desa.kabupaten
                        prefs.mode = "desa"
                        query = ""
                        onChanged()
                    }
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                desa.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                "Kec. ${desa.kecamatan} • ${desa.kabupaten}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "${fmtCoord(desa.lat)}, ${fmtCoord(desa.lng)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

// ---- Manual coordinates mode ---------------------------------------------------

@Composable
private fun ManualCoordinates(prefs: Prefs, onOpenMap: () -> Unit, onChanged: () -> Unit) {
    var latText by remember { mutableStateOf(prefs.manualLat?.toString() ?: "") }
    var lngText by remember { mutableStateOf(prefs.manualLng?.toString() ?: "") }
    var tz by remember { mutableStateOf(prefs.manualTz) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "Masukkan koordinat lokasi salat, atau ketuk titiknya langsung di peta. Jadwal dihitung Rust dengan sudut Kemenag (Fajr 20°, Isya 18°). Format desimal atau DMS diterima.",
            style = MaterialTheme.typography.bodyMedium
        )
        OutlinedButton(onClick = onOpenMap, modifier = Modifier.fillMaxWidth()) {
            Text("Pilih di Peta")
        }
        OutlinedTextField(
            value = latText, onValueChange = { latText = it },
            label = { Text("Lintang (latitude)") },
            placeholder = { Text("-6.9218 atau 6°55'18\"S") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        OutlinedTextField(
            value = lngText, onValueChange = { lngText = it },
            label = { Text("Bujur (longitude)") },
            placeholder = { Text("107.6071 atau 107°36'E") },
            modifier = Modifier.fillMaxWidth(), singleLine = true
        )
        Text("Zona waktu", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TZ_OPTIONS.forEach { opt ->
                FilterChip(
                    selected = tz == opt.id,
                    onClick = { tz = opt.id },
                    label = { Text(opt.label) }
                )
            }
        }
        if (error != null) {
            Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Button(onClick = {
            val lat = Waktu.parseCoordinate(latText)
            val lng = Waktu.parseCoordinate(lngText)
            when {
                lat == null || lng == null ->
                    error = "Koordinat tidak terbaca. Gunakan contoh: -6.9218 atau 6°55'18\"S."
                lat !in -90.0..90.0 -> error = "Lintang harus antara -90 dan 90."
                lng !in -180.0..180.0 -> error = "Bujur harus antara -180 dan 180."
                else -> {
                    error = null
                    prefs.manualLat = lat
                    prefs.manualLng = lng
                    prefs.manualTz = tz
                    prefs.mode = "manual"
                    onChanged()
                }
            }
        }) { Text("Simpan Koordinat Manual") }
        if (prefs.gpsLat != null && prefs.gpsLng != null) {
            Button(onClick = {
                latText = prefs.gpsLat.toString()
                lngText = prefs.gpsLng.toString()
            }) { Text("Isi dari GPS Terakhir") }
        }
    }
}

// ---- GPS mode ------------------------------------------------------------------

@Composable
private fun GpsMode(prefs: Prefs, regions: List<Region>, onChanged: () -> Unit) {
    val context = LocalContext.current
    var status by remember {
        mutableStateOf(
            if (prefs.gpsLat != null) {
                "GPS tersimpan: ${prefs.gpsLat}, ${prefs.gpsLng}"
            } else {
                "Tekan tombol untuk mengambil lokasi perangkat. Lokasi hanya dipakai di perangkat ini."
            }
        )
    }
    var fetchPending by remember { mutableStateOf(false) }

    fun handleFix(location: Location) {
        val lat = location.latitude
        val lng = location.longitude
        prefs.gpsLat = lat
        prefs.gpsLng = lng
        val nearest = RegionSearch.nearest(regions, lat, lng)
        val geoName = runCatching {
            @Suppress("DEPRECATION")
            Geocoder(context).getFromLocation(lat, lng, 1)?.firstOrNull()
                ?.let { it.subAdminArea ?: it.locality ?: it.adminArea }
        }.getOrNull()
        if (nearest != null) {
            val (region, distKm) = nearest
            prefs.gpsRegionId = region.id
            prefs.gpsRegionName = region.name
            prefs.gpsRegionTz = region.tz
            prefs.gpsUseOfficial = distKm <= 30.0
            status = "Lokasi GPS: ${fmtCoord(lat)}, ${fmtCoord(lng)}\n" +
                "Wilayah terdekat: ${region.displayName} (${"%.0f".format(distKm)} km)" +
                if (distKm <= 30.0) " — jadwal resmi Kemenag wilayah itu dipakai." else " — memakai hitung Rust dari koordinat GPS."
        } else {
            prefs.gpsRegionId = null
            prefs.gpsRegionName = geoName
            prefs.gpsRegionTz = prefs.manualTz
            prefs.gpsUseOfficial = false
            status = "Lokasi GPS: ${fmtCoord(lat)}, ${fmtCoord(lng)}" +
                (geoName?.let { "\nArea: $it" } ?: "") + " — memakai hitung Rust."
        }
        prefs.mode = "gps"
        onChanged()
    }

    fun fetchGps() {
        fetchGpsLocation(
            context,
            onLocation = { handleFix(it) },
            onFail = { status = "Gagal mendapatkan fix GPS. Aktifkan Lokasi perangkat, lalu coba lagi." }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        if (granted && fetchPending) {
            status = "Mengambil lokasi…"
            fetchGps()
        } else if (!granted) {
            status = "Izin lokasi ditolak. Kamu tetap bisa memakai mode Kabupaten/Kota, Desa, atau Koordinat Manual."
        }
        fetchPending = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "GPS: jadwal resmi Kemenag dipakai bila kamu berada dalam ±30 km dari pusat kabupaten/kota terdekat; selain itu jadwal dihitung Rust dari koordinat GPS.",
            style = MaterialTheme.typography.bodyMedium
        )
        Text(status, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = {
            if (hasGpsPermission(context)) {
                status = "Mengambil lokasi…"
                fetchGps()
            } else {
                fetchPending = true
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }) { Text("Ambil Lokasi Saya") }
    }
}
