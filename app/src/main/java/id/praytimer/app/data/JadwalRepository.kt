package id.praytimer.app.data

import android.content.Context
import android.util.Log
import id.praytimer.app.domain.DaySchedule
import id.praytimer.app.domain.Waktu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Jadwal data flow (offline-first):
 * 1. Room cache for the requested month.
 * 2. Official Kemenag tables via the MyQuran API v3 mirror
 *    (region mode, or GPS resolved to a nearby region).
 * 3. Rust calculation (coordinates mode / offline fallback).
 *
 * Raw times are cached; user per-prayer offsets are applied by callers.
 */
class JadwalRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dao = AppDb.get(appContext).dao()

    data class MonthResult(
        val days: List<DaySchedule>,
        val sourceLabel: String,
        val fromCache: Boolean,
        val stale: Boolean = false,
        val error: String? = null
    )

    data class DeltaReport(
        val official: DaySchedule?,
        val rust: DaySchedule?,
        val aladhan: DaySchedule?
    )

    private fun ymString(yearMonth: YearMonth): String =
        "%04d-%02d".format(yearMonth.year, yearMonth.monthValue)

    private fun entityToDay(e: JadwalEntity): DaySchedule = DaySchedule(
        date = e.date, imsak = e.imsak, subuh = e.subuh, terbit = e.terbit,
        dhuha = e.dhuha, dzuhur = e.dzuhur, ashar = e.ashar,
        maghrib = e.maghrib, isya = e.isya, source = e.source
    )

    private fun dayToEntity(d: DaySchedule, regionKey: String): JadwalEntity = JadwalEntity(
        date = d.date, regionKey = regionKey,
        imsak = d.imsak, subuh = d.subuh, terbit = d.terbit, dhuha = d.dhuha,
        dzuhur = d.dzuhur, ashar = d.ashar, maghrib = d.maghrib, isya = d.isya,
        source = d.source, fetchedAt = System.currentTimeMillis()
    )

    fun utcOffsetMinutes(tz: String, yearMonth: YearMonth): Int {
        val zone = runCatching { ZoneId.of(tz) }.getOrDefault(ZoneId.systemDefault())
        val zdt = ZonedDateTime.of(yearMonth.atDay(15), LocalTime.NOON, zone)
        return zdt.offset.totalSeconds / 60
    }

    suspend fun month(
        loc: LocationContext,
        yearMonth: YearMonth,
        hanafiAsr: Boolean,
        forceRefresh: Boolean = false
    ): MonthResult {
        val ym = ymString(yearMonth)
        val cached = dao.month(loc.key, ym)
        if (!forceRefresh && cached.size == yearMonth.lengthOfMonth()) {
            return MonthResult(
                days = cached.map(::entityToDay),
                sourceLabel = cached.firstOrNull()?.source ?: "",
                fromCache = true
            )
        }

        // 1) Official Kemenag table via MyQuran mirror.
        val regionId = loc.officialRegionId
        if (regionId != null) {
            val fetched = fetchOfficialMonth(regionId, ym)
            if (!fetched.isNullOrEmpty()) {
                dao.deleteMonth(loc.key, ym)
                dao.insertAll(fetched.map { dayToEntity(it, loc.key) })
                return MonthResult(
                    days = fetched,
                    sourceLabel = fetched.firstOrNull()?.source ?: "Kemenag",
                    fromCache = false
                )
            }
        }

        // 2) Rust calculation fallback.
        val lat = loc.lat
        val lng = loc.lng
        if (lat != null && lng != null) {
            val calc = withContext(Dispatchers.IO) {
                RustEngine.month(
                    lat, lng, yearMonth,
                    utcOffsetMinutes(loc.tz, yearMonth),
                    hanafiAsr
                )
            }
            if (!calc.isNullOrEmpty()) {
                dao.deleteMonth(loc.key, ym)
                dao.insertAll(calc.map { dayToEntity(it, loc.key) })
                return MonthResult(
                    days = calc,
                    sourceLabel = calc.firstOrNull()?.source ?: "Hitung Rust",
                    fromCache = false
                )
            }
        }

        // 3) Stale cache beats a blank screen.
        if (cached.isNotEmpty()) {
            return MonthResult(
                days = cached.map(::entityToDay),
                sourceLabel = cached.firstOrNull()?.source ?: "",
                fromCache = true,
                stale = true,
                error = "Belum bisa menyegarkan data. Menampilkan cache terakhir."
            )
        }
        return MonthResult(
            days = emptyList(),
            sourceLabel = "",
            fromCache = false,
            error = "Jadwal belum dapat dimuat. Periksa koneksi internet, lalu coba lagi."
        )
    }

    /** Days around [center] (previous/current/next months as needed), for countdown + alarms. */
    suspend fun daysAround(
        loc: LocationContext,
        hanafiAsr: Boolean,
        center: LocalDate,
        daysBefore: Int,
        daysAfter: Int
    ): List<DaySchedule> {
        val from = center.minusDays(daysBefore.toLong())
        val to = center.plusDays(daysAfter.toLong())
        val months = mutableSetOf<YearMonth>()
        var cursor = YearMonth.from(from)
        val endYm = YearMonth.from(to)
        while (!cursor.isAfter(endYm)) {
            months += cursor
            cursor = cursor.plusMonths(1)
        }
        val all = mutableMapOf<String, DaySchedule>()
        for (m in months) {
            month(loc, m, hanafiAsr).days.forEach { all[it.date] = it }
        }
        return all.values
            .filter { d -> val ld = d.localDate(); !ld.isBefore(from) && !ld.isAfter(to) }
            .sortedBy { it.date }
    }

    suspend fun clearMonth(loc: LocationContext, yearMonth: YearMonth) {
        dao.deleteMonth(loc.key, ymString(yearMonth))
    }

    /** Today from Kemenag vs Rust calc vs Aladhan (method 20 = Kemenag), for the transparency screen. */
    suspend fun deltaReport(loc: LocationContext, date: LocalDate, hanafiAsr: Boolean): DeltaReport {
        val yearMonth = YearMonth.from(date)
        val referenceId = loc.referenceRegionId ?: loc.officialRegionId
        val official = if (referenceId != null) {
            val refLoc = loc.copy(key = "region:$referenceId", officialRegionId = referenceId)
            month(refLoc, yearMonth, hanafiAsr).days.firstOrNull { it.date == date.toString() }
        } else null
        val lat = loc.lat
        val lng = loc.lng
        val rust = if (lat != null && lng != null) {
            withContext(Dispatchers.IO) {
                RustEngine.month(lat, lng, yearMonth, utcOffsetMinutes(loc.tz, yearMonth), hanafiAsr)
            }?.firstOrNull { it.date == date.toString() }
        } else null
        val aladhan = if (lat != null && lng != null) fetchAladhanDay(lat, lng, date) else null
        return DeltaReport(official, rust, aladhan)
    }

    // ---- Network (verified endpoint shapes) --------------------------------

    private suspend fun httpGet(urlText: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL(urlText).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", "PrayTimer/1.0 (Android)")
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.w(TAG, "GET $urlText failed", it) }.getOrNull()
    }

    private fun JsonObject.str(key: String): String? =
        this[key]?.jsonPrimitive?.contentOrNull

    private fun parseJadwalMap(jadwal: JsonObject): List<DaySchedule> =
        jadwal.entries.sortedBy { it.key }.mapNotNull { (date, el) ->
            val o = el.jsonObject
            val imsak = o.str("imsak") ?: return@mapNotNull null
            val subuh = o.str("subuh") ?: return@mapNotNull null
            val terbit = o.str("terbit") ?: return@mapNotNull null
            val dhuha = o.str("dhuha") ?: return@mapNotNull null
            val dzuhur = o.str("dzuhur") ?: return@mapNotNull null
            val ashar = o.str("ashar") ?: return@mapNotNull null
            val maghrib = o.str("maghrib") ?: return@mapNotNull null
            val isya = o.str("isya") ?: return@mapNotNull null
            DaySchedule(
                date = date, imsak = imsak, subuh = subuh, terbit = terbit, dhuha = dhuha,
                dzuhur = dzuhur, ashar = ashar, maghrib = maghrib, isya = isya,
                source = "Kemenag • MyQuran"
            )
        }

    /** GET /v3/sholat/jadwal/{id}/{yyyy-MM} — verified shape. */
    private suspend fun fetchOfficialMonth(regionId: String, yearMonth: String): List<DaySchedule>? {
        val text = httpGet("https://api.myquran.com/v3/sholat/jadwal/$regionId/$yearMonth")
            ?: return null
        return runCatching {
            val root = Json.parseToJsonElement(text).jsonObject
            val jadwal = root["data"]?.jsonObject?.get("jadwal")?.jsonObject ?: return null
            parseJadwalMap(jadwal)
        }.onFailure { Log.w(TAG, "parse official month failed", it) }.getOrNull()
    }

    /** GET Aladhan timings with method=20 (Kementerian Agama Republik Indonesia). */
    private suspend fun fetchAladhanDay(lat: Double, lng: Double, date: LocalDate): DaySchedule? {
        val dateStr = date.format(DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.US))
        val url = "https://api.aladhan.com/v1/timings/$dateStr" +
            "?latitude=$lat&longitude=$lng&method=20"
        val text = httpGet(url) ?: return null
        return runCatching {
            val timings = Json.parseToJsonElement(text).jsonObject["data"]
                ?.jsonObject?.get("timings")?.jsonObject ?: return null
            fun hm(key: String): String? = timings.str(key)?.substringBefore(" ")?.trim()
            val fajr = hm("Fajr") ?: return null
            val sunrise = hm("Sunrise") ?: return null
            val fajrMin = Waktu.parseHmToMinutes(fajr) ?: return null
            val sunriseMin = Waktu.parseHmToMinutes(sunrise) ?: return null
            DaySchedule(
                date = date.toString(),
                imsak = Waktu.formatMinutes(fajrMin - 10),
                subuh = fajr,
                terbit = sunrise,
                dhuha = Waktu.formatMinutes(sunriseMin + 32),
                dzuhur = hm("Dhuhr") ?: return null,
                ashar = hm("Asr") ?: return null,
                maghrib = hm("Maghrib") ?: return null,
                isya = hm("Isha") ?: return null,
                source = "Aladhan • Kemenag (20°/18°)"
            )
        }.onFailure { Log.w(TAG, "parse aladhan failed", it) }.getOrNull()
    }

    companion object {
        private const val TAG = "JadwalRepository"
    }
}
