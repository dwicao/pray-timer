package id.praytimer.app.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.praytimer.app.data.LocationContext
import id.praytimer.app.data.RustEngine
import id.praytimer.app.domain.Qibla
import id.praytimer.app.domain.RegionSearch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private fun normalize360(v: Float): Float = ((v % 360f) + 360f) % 360f
private fun normalize180(v: Float): Float {
    val n = normalize360(v)
    return if (n > 180f) n - 360f else n
}

@Composable
fun KiblatScreen(
    modifier: Modifier = Modifier,
    loc: LocationContext?,
    onGoLocation: () -> Unit
) {
    val lat = loc?.lat
    val lng = loc?.lng
    Column(
        modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(8.dp))
        Text("Arah Kiblat", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))

        if (lat == null || lng == null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Koordinat lokasi diperlukan untuk menghitung arah kiblat. Pilih kabupaten/kota, masukkan koordinat manual, atau ambil GPS.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = onGoLocation) { Text("Pilih Lokasi") }
                }
            }
            return@Column
        }

        val bearing = remember(lat, lng) {
            RustEngine.qiblaBearing(lat, lng) ?: Qibla.bearing(lat, lng)
        }
        var azimuth by remember { mutableStateOf<Float?>(null) }
        CompassSensor { azimuth = it }

        val needleRotation = if (azimuth != null) {
            bearing.toFloat() - azimuth!!
        } else {
            bearing.toFloat()
        }
        val diff = azimuth?.let { normalize180(bearing.toFloat() - it) }

        Spacer(Modifier.height(16.dp))
        val primary = MaterialTheme.colorScheme.primary
        val onSurface = MaterialTheme.colorScheme.onSurface
        Canvas(Modifier.size(280.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = size.minDimension / 2f * 0.92f
            drawCircle(color = primary, radius = radius, center = center, style = Stroke(width = 3f))
            drawCircle(color = primary, radius = 6f, center = center)
            // Degree ticks.
            for (deg in 0 until 360 step 30) {
                val rad = Math.toRadians(deg.toDouble())
                val inner = radius * 0.88f
                val outer = radius * if (deg % 90 == 0) 1.0f else 0.94f
                drawLine(
                    color = onSurface,
                    start = Offset(center.x + (inner * sin(rad)).toFloat(), center.y - (inner * cos(rad)).toFloat()),
                    end = Offset(center.x + (outer * sin(rad)).toFloat(), center.y - (outer * cos(rad)).toFloat()),
                    strokeWidth = 3f
                )
            }
            // Kiblat needle (rotates relative to device heading when compass works).
            withTransform({ rotate(needleRotation, center) }) {
                val tip = Offset(center.x, center.y - radius * 0.82f)
                val left = Offset(center.x - 14f, center.y - radius * 0.55f)
                val right = Offset(center.x + 14f, center.y - radius * 0.55f)
                val path = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(left.x, left.y)
                    lineTo(right.x, right.y)
                    close()
                }
                drawPath(path, color = primary)
                drawLine(
                    color = primary,
                    start = center,
                    end = Offset(center.x, center.y - radius * 0.55f),
                    strokeWidth = 4f
                )
            }
            // North marker.
            drawLine(
                color = onSurface,
                start = center,
                end = Offset(center.x, center.y - radius * 0.7f),
                strokeWidth = 2f
            )
        }

        Spacer(Modifier.height(12.dp))
        Text(
            "Kiblat ${"%.1f".format(bearing)}° dari utara sejati",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "${loc.label} • ${"%.4f".format(lat)}, ${"%.4f".format(lng)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (diff != null) {
            Text(
                if (abs(diff) <= 2f) "Sedang menghadap kiblat. Selisih ${"%.0f".format(diff)}°."
                else "Putar ponsel. Selisih ke kiblat: ${"%.0f".format(abs(diff))}° (${if (diff > 0) "kanan" else "kiri"}).",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        } else {
            Text(
                "Sensor kompas belum tersedia di perangkat ini. Jarum menunjukkan arah utara sejati (tanpa mengikuti gerakan ponsel).",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        val distKm = RegionSearch.distanceKm(lat, lng, Qibla.KAABA_LAT, Qibla.KAABA_LON)
        Text(
            "Jarak ke Kaaba ±${"%,d".format(distKm.toInt())} km • Kompas magnetik (belum koreksi deklinasi).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun CompassSensor(onAzimuth: (Float) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetic = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        if (sm == null || accel == null || magnetic == null) {
            onDispose { }
        } else {
            val gravity = FloatArray(3)
            val geomagnetic = FloatArray(3)
            var hasGravity = false
            var hasGeomagnetic = false
            val rotation = FloatArray(9)
            val orientation = FloatArray(3)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    when (event.sensor.type) {
                        Sensor.TYPE_ACCELEROMETER -> {
                            System.arraycopy(event.values, 0, gravity, 0, 3)
                            hasGravity = true
                        }
                        Sensor.TYPE_MAGNETIC_FIELD -> {
                            System.arraycopy(event.values, 0, geomagnetic, 0, 3)
                            hasGeomagnetic = true
                        }
                    }
                    if (hasGravity && hasGeomagnetic &&
                        SensorManager.getRotationMatrix(rotation, null, gravity, geomagnetic)
                    ) {
                        SensorManager.getOrientation(rotation, orientation)
                        onAzimuth(normalize360(Math.toDegrees(orientation[0].toDouble()).toFloat()))
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
            sm.registerListener(listener, magnetic, SensorManager.SENSOR_DELAY_GAME)
            onDispose { sm.unregisterListener(listener) }
        }
    }
}
