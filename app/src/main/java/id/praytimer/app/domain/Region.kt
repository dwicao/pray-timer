package id.praytimer.app.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One Indonesian regency/city from the bundled dataset
 * (MyQuran/Kemenag region list merged with administrative-division
 * coordinates). [lat]/[lng] are null for a handful of island/special
 * regions; official jadwal by [id] still works for those.
 */
data class Region(
    val id: String,
    val name: String,
    val province: String?,
    val lat: Double?,
    val lng: Double?,
    val tz: String
) {
    val hasCoords: Boolean get() = lat != null && lng != null
    val displayName: String
        get() = if (province.isNullOrBlank()) name else "$name • $province"
}

object RegionSearch {

    private val typeTokens = setOf("KABUPATEN", "KAB", "KOTA", "ADM")

    fun normalize(text: String): String = text.uppercase()
        .replace(Regex("[^A-Z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** Name without the Kabupaten/Kota prefix, for tolerant matching. */
    fun nameKey(name: String): String =
        normalize(name).split(" ").filter { it !in typeTokens }.joinToString(" ")

    fun search(regions: List<Region>, query: String, limit: Int = 30): List<Region> {
        val q = normalize(query)
        if (q.isEmpty()) return regions.take(limit)
        val qKey = nameKey(query)
        val qTokens = q.split(" ").filter { it.isNotEmpty() }
        fun score(r: Region): Int? {
            val key = nameKey(r.name)
            if (key.startsWith(qKey) || normalize(r.name).startsWith(q)) return 0
            if (key.contains(qKey)) return 1
            val allTokens = qTokens.all { tok ->
                key.split(" ").contains(tok) || (r.province ?: "").uppercase().contains(tok)
            }
            if (allTokens) return 2
            return null
        }
        return regions.mapNotNull { r -> score(r)?.let { it to r } }
            .sortedWith(compareBy<Pair<Int, Region>> { it.first }.thenBy { it.second.name })
            .take(limit)
            .map { it.second }
    }

    /** Standard haversine distance in kilometers. */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return 6371.0 * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    fun nearest(regions: List<Region>, lat: Double, lon: Double): Pair<Region, Double>? =
        regions.filter { it.hasCoords }
            .minByOrNull { distanceKm(lat, lon, it.lat!!, it.lng!!) }
            ?.let { it to distanceKm(lat, lon, it.lat!!, it.lng!!) }
}
