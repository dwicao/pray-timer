package id.praytimer.app.data

import android.content.Context
import id.praytimer.app.domain.Region
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Loads the bundled region dataset (`assets/regions.json`): the 517
 * MyQuran/Kemenag regency-city ids merged with administrative-division
 * coordinates/provinces. Works fully offline.
 */
object RegionLoader {

    @Volatile
    private var cached: List<Region>? = null

    fun load(context: Context): List<Region> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val text = context.assets.open("regions.json").bufferedReader().use { it.readText() }
            val arr = Json.parseToJsonElement(text).jsonArray
            val regions = arr.map { el ->
                val o = el.jsonObject
                Region(
                    id = o["id"]!!.jsonPrimitive.content,
                    name = o["name"]!!.jsonPrimitive.content,
                    province = o["province"]?.jsonPrimitive?.contentOrNull,
                    lat = o["lat"]?.jsonPrimitive?.doubleOrNull,
                    lng = o["lng"]?.jsonPrimitive?.doubleOrNull,
                    tz = o["tz"]?.jsonPrimitive?.content ?: "Asia/Jakarta"
                )
            }
            cached = regions
            return regions
        }
    }
}
