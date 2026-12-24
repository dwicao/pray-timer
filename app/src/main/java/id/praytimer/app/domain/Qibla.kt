package id.praytimer.app.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object Qibla {
    const val KAABA_LAT = 21.422487
    const val KAABA_LON = 39.826206

    /**
     * Initial great-circle bearing to the Kaaba in degrees clockwise
     * from true north, normalized to [0, 360). Mirrors the Rust
     * `qibla_bearing` export (same formula, used for live compass UI).
     */
    fun bearing(lat: Double, lon: Double): Double {
        val phi = Math.toRadians(lat)
        val delta = Math.toRadians(KAABA_LON - lon)
        val kaabaLat = Math.toRadians(KAABA_LAT)
        val y = sin(delta)
        val x = cos(phi) * tan(kaabaLat) - sin(phi) * cos(delta)
        val deg = Math.toDegrees(atan2(y, x))
        return ((deg % 360.0) + 360.0) % 360.0
    }
}
