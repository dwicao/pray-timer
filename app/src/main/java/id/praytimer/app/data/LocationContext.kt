package id.praytimer.app.data

import java.util.Locale

/**
 * Resolved "where is the user" for jadwal purposes: cache key, display
 * label, coordinates (nullable), time zone id, and the official-table
 * region id to sync from (null in pure calculation mode).
 */
data class LocationContext(
    val key: String,
    val label: String,
    val lat: Double?,
    val lng: Double?,
    val tz: String,
    val officialRegionId: String?,
    val officialName: String?
)

object LocationContextFactory {

    private fun fmt(v: Double): String = String.format(Locale.US, "%.4f", v)

    fun build(prefs: Prefs): LocationContext? {
        return when (prefs.mode) {
            "manual" -> {
                val lat = prefs.manualLat ?: return null
                val lng = prefs.manualLng ?: return null
                LocationContext(
                    key = "calc:${fmt(lat)},${fmt(lng)},${prefs.manualTz},${if (prefs.hanafiAsr) "hanafi" else "syafii"}",
                    label = "Manual ${fmt(lat)}, ${fmt(lng)}",
                    lat = lat, lng = lng, tz = prefs.manualTz,
                    officialRegionId = null, officialName = null
                )
            }
            "gps" -> {
                val lat = prefs.gpsLat ?: return null
                val lng = prefs.gpsLng ?: return null
                val useOfficial = prefs.gpsUseOfficial && prefs.gpsRegionId != null
                LocationContext(
                    key = if (useOfficial) {
                        "region:${prefs.gpsRegionId}"
                    } else {
                        "calc:${fmt(lat)},${fmt(lng)},${prefs.manualTz},${if (prefs.hanafiAsr) "hanafi" else "syafii"}"
                    },
                    label = prefs.gpsRegionName?.let { "GPS • $it" } ?: "GPS • ${fmt(lat)}, ${fmt(lng)}",
                    lat = lat, lng = lng,
                    tz = prefs.gpsRegionTz ?: prefs.manualTz,
                    officialRegionId = if (useOfficial) prefs.gpsRegionId else null,
                    officialName = prefs.gpsRegionName
                )
            }
            else -> {
                val id = prefs.regionId ?: return null
                LocationContext(
                    key = "region:$id",
                    label = listOfNotNull(prefs.regionName, prefs.regionProvince).joinToString(" • "),
                    lat = prefs.regionLat, lng = prefs.regionLng, tz = prefs.regionTz,
                    officialRegionId = id, officialName = prefs.regionName
                )
            }
        }
    }
}
