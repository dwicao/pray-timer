package id.praytimer.app.data

import java.util.Locale

/**
 * Resolved "where is the user" for jadwal purposes: cache key, display
 * label, coordinates (nullable), time zone id, the official-table
 * region id used as the *primary* source (null in calculation mode),
 * and an official region id used only as a *reference* for the
 * source-comparison (delta) screen.
 */
data class LocationContext(
    val key: String,
    val label: String,
    val lat: Double?,
    val lng: Double?,
    val tz: String,
    val officialRegionId: String?,
    val officialName: String?,
    val referenceRegionId: String? = officialRegionId
)

object LocationContextFactory {

    private fun fmt(v: Double): String = String.format(Locale.US, "%.4f", v)

    private fun calcKey(prefs: Prefs, lat: Double, lng: Double, tz: String): String =
        "calc:${fmt(lat)},${fmt(lng)},$tz,${if (prefs.hanafiAsr) "hanafi" else "syafii"}"

    fun build(prefs: Prefs): LocationContext? {
        return when (prefs.mode) {
            "manual" -> {
                val lat = prefs.manualLat ?: return null
                val lng = prefs.manualLng ?: return null
                LocationContext(
                    key = calcKey(prefs, lat, lng, prefs.manualTz),
                    label = "Manual ${fmt(lat)}, ${fmt(lng)}",
                    lat = lat, lng = lng, tz = prefs.manualTz,
                    officialRegionId = null, officialName = null,
                    referenceRegionId = null
                )
            }
            "desa" -> {
                val lat = prefs.desaLat ?: return null
                val lng = prefs.desaLng ?: return null
                LocationContext(
                    key = calcKey(prefs, lat, lng, prefs.desaTz),
                    label = prefs.desaName ?: "Desa ${fmt(lat)}, ${fmt(lng)}",
                    lat = lat, lng = lng, tz = prefs.desaTz,
                    officialRegionId = null,
                    officialName = prefs.desaRegionName,
                    referenceRegionId = prefs.desaRegionId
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
                        calcKey(prefs, lat, lng, prefs.gpsRegionTz ?: prefs.manualTz)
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
