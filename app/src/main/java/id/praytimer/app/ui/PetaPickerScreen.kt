package id.praytimer.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.util.Locale

private val PICKER_TZ_OPTIONS = listOf(
    "Asia/Jakarta" to "WIB",
    "Asia/Makassar" to "WITA",
    "Asia/Jayapura" to "WIT"
)

private fun fmtCoord(v: Double): String = String.format(Locale.US, "%.6f", v)

/**
 * Full-screen OpenStreetMap picker: tap (or long-press) moves the marker,
 * "Pakai Titik Ini" saves the picked point as manual coordinates. Tile
 * usage follows the OSM Tile Usage Policy: clear application User-Agent,
 * visible attribution, default tile caching, no bulk prefetch.
 */
@Composable
fun PetaPickerScreen(
    initialLat: Double,
    initialLng: Double,
    initialTz: String,
    onClose: () -> Unit,
    onSave: (lat: Double, lng: Double, tz: String) -> Unit
) {
    val context = LocalContext.current
    var pickedLat by remember { mutableStateOf(initialLat) }
    var pickedLng by remember { mutableStateOf(initialLng) }
    var tz by remember { mutableStateOf(initialTz) }
    var gpsStatus by remember { mutableStateOf<String?>(null) }
    var fetchPending by remember { mutableStateOf(false) }

    val mapView = remember {
        Configuration.getInstance().userAgentValue =
            "PrayTimer/1.1.0 (+https://github.com/dwicao/pray-timer)"
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(15.0)
            controller.setCenter(GeoPoint(initialLat, initialLng))
        }
    }

    fun pick(lat: Double, lng: Double, marker: Marker) {
        pickedLat = lat
        pickedLng = lng
        marker.position = GeoPoint(lat, lng)
        mapView.invalidate()
    }

    val marker = remember(mapView) {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            position = GeoPoint(initialLat, initialLng)
        }
    }

    remember(mapView, marker) {
        val eventsOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                pick(p.latitude, p.longitude, marker)
                return true
            }

            override fun longPressHelper(p: GeoPoint): Boolean {
                pick(p.latitude, p.longitude, marker)
                return true
            }
        })
        mapView.overlays.add(eventsOverlay)
        mapView.overlays.add(marker)
        mapView.invalidate()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(mapView, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    fun fetchGps() {
        gpsStatus = "Mengambil lokasi…"
        fetchGpsLocation(
            context,
            onLocation = { loc ->
                mapView.controller.animateTo(GeoPoint(loc.latitude, loc.longitude))
                pick(loc.latitude, loc.longitude, marker)
                gpsStatus = null
            },
            onFail = { gpsStatus = "Gagal mendapatkan GPS. Aktifkan Lokasi perangkat, lalu coba lagi." }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        if (granted && fetchPending) {
            fetchGps()
        } else if (!granted) {
            gpsStatus = "Izin lokasi ditolak. Ketuk peta untuk memilih titik secara manual."
        }
        fetchPending = false
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .background(MaterialTheme.colorScheme.surface, CircleShape)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
        }

        Text(
            "© OpenStreetMap contributors",
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                .padding(horizontal = 6.dp, vertical = 2.dp)
        )

        Card(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("TITIK TERPILIH", style = MaterialTheme.typography.labelMedium)
                Text(
                    "${fmtCoord(pickedLat)}, ${fmtCoord(pickedLng)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Ketuk atau tekan lama peta untuk memindahkan titik.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PICKER_TZ_OPTIONS.forEach { (id, label) ->
                        FilterChip(
                            selected = tz == id,
                            onClick = { tz = id },
                            label = { Text(label) }
                        )
                    }
                }
                if (gpsStatus != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(gpsStatus!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = {
                        if (hasGpsPermission(context)) {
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
                    }) {
                        Icon(Icons.Filled.MyLocation, contentDescription = null)
                        Text("Lokasiku")
                    }
                    Button(onClick = { onSave(pickedLat, pickedLng, tz) }) {
                        Text("Pakai Titik Ini")
                    }
                }
            }
        }
    }
}
