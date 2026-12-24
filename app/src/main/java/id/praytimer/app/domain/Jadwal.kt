package id.praytimer.app.domain

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Duration

/** Daily prayer points in chronological order, with Indonesian names. */
enum class Prayer(val indo: String) {
    IMSAK("Imsak"),
    SUBUH("Subuh"),
    TERBIT("Terbit"),
    DHUHA("Dhuha"),
    DZUHUR("Dzuhur"),
    ASHAR("Ashar"),
    MAGRIB("Maghrib"),
    ISYA("Isya");

    fun timeIn(day: DaySchedule): String = when (this) {
        IMSAK -> day.imsak
        SUBUH -> day.subuh
        TERBIT -> day.terbit
        DHUHA -> day.dhuha
        DZUHUR -> day.dzuhur
        ASHAR -> day.ashar
        MAGRIB -> day.maghrib
        ISYA -> day.isya
    }

    fun minutesIn(day: DaySchedule): Int = Waktu.parseHmToMinutes(timeIn(day)) ?: 0

    companion object {
        /** The five obligatory prayers (default adzan reminder set). */
        val FARD: List<Prayer> = listOf(SUBUH, DZUHUR, ASHAR, MAGRIB, ISYA)
    }
}

/** One day's schedule. [date] is ISO `yyyy-MM-dd`; times are local `HH:mm`. */
data class DaySchedule(
    val date: String,
    val imsak: String,
    val subuh: String,
    val terbit: String,
    val dhuha: String,
    val dzuhur: String,
    val ashar: String,
    val maghrib: String,
    val isya: String,
    val source: String = ""
) {
    fun localDate(): LocalDate = LocalDate.parse(date)

    /** This schedule shifted by per-prayer minute offsets (user calibration). */
    fun adjusted(offsets: Map<Prayer, Int>): DaySchedule {
        fun adj(p: Prayer, value: String): String {
            val m = Waktu.parseHmToMinutes(value) ?: return value
            val off = offsets[p] ?: 0
            return if (off == 0) value else Waktu.formatMinutes(m + off)
        }
        return copy(
            imsak = adj(Prayer.IMSAK, imsak),
            subuh = adj(Prayer.SUBUH, subuh),
            terbit = adj(Prayer.TERBIT, terbit),
            dhuha = adj(Prayer.DHUHA, dhuha),
            dzuhur = adj(Prayer.DZUHUR, dzuhur),
            ashar = adj(Prayer.ASHAR, ashar),
            maghrib = adj(Prayer.MAGRIB, maghrib),
            isya = adj(Prayer.ISYA, isya)
        )
    }
}

object Waktu {
    private val hmRegex = Regex("""^(\d{1,2}):(\d{2})$""")

    fun parseHmToMinutes(text: String): Int? {
        val m = hmRegex.matchEntire(text.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2].toInt()
        if (h !in 0..23 || min !in 0..59) return null
        return h * 60 + min
    }

    fun formatMinutes(totalMinutes: Int): String {
        val m = ((totalMinutes % 1440) + 1440) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }

    private val decimalRegex = Regex("""^[+-]?\d+(?:[.,]\d+)?$""")
    private val dmsRegex = Regex(
        """^([+-])?\s*(\d+(?:[.,]\d+)?)\s*(?:°|deg)?\s*(?:(\d+(?:[.,]\d+)?)\s*['′])?\s*(?:(\d+(?:[.,]\d+)?)\s*["″])?\s*([NSEW])?$""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Parses a coordinate entered by the user: plain decimal
     * (`-6.9218`, also comma-decimal `-6,9218`) or DMS
     * (`6°55'18.7"S`, `107°36'E`). Returns null when unparseable.
     */
    fun parseCoordinate(text: String): Double? {
        val t = text.trim()
        if (t.isEmpty()) return null
        if (decimalRegex.matches(t)) {
            return t.replace(',', '.').toDoubleOrNull()
        }
        val m = dmsRegex.matchEntire(t) ?: return null
        val signToken = m.groupValues[1]
        val deg = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
        val min = m.groupValues[3].takeIf { it.isNotEmpty() }?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
        val sec = m.groupValues[4].takeIf { it.isNotEmpty() }?.replace(',', '.')?.toDoubleOrNull() ?: 0.0
        if (min >= 60.0 || sec >= 60.0) return null
        val hemi = m.groupValues[5].uppercase()
        var value = deg + min / 60.0 + sec / 3600.0
        if (signToken == "-" || hemi == "S" || hemi == "W") value = -value
        return value
    }
}

object PrayerFinder {

    data class Status(
        val current: Prayer?,
        val currentSince: LocalDateTime?,
        val next: Prayer?,
        val nextAt: LocalDateTime?,
        /** 0..1 progress from current prayer start to next prayer. */
        val progress: Float = 0f,
        val remaining: Duration? = null
    )

    fun find(schedules: List<DaySchedule>, now: LocalDateTime): Status {
        val entries = schedules
            .flatMap { day ->
                val d = day.localDate()
                Prayer.values().mapNotNull { p ->
                    val mins = Waktu.parseHmToMinutes(p.timeIn(day)) ?: return@mapNotNull null
                    d.atTime(mins / 60, mins % 60) to p
                }
            }
            .sortedBy { it.first }
        if (entries.isEmpty()) return Status(null, null, null, null)

        val nextEntry = entries.firstOrNull { it.first.isAfter(now) }
        val currentEntry = entries.lastOrNull { !it.first.isAfter(now) }
        val progress = if (currentEntry != null && nextEntry != null) {
            val total = Duration.between(currentEntry.first, nextEntry.first).seconds
            val elapsed = Duration.between(currentEntry.first, now).seconds
            if (total > 0) (elapsed.toFloat() / total).coerceIn(0f, 1f) else 0f
        } else 0f
        return Status(
            current = currentEntry?.second,
            currentSince = currentEntry?.first,
            next = nextEntry?.second,
            nextAt = nextEntry?.first,
            progress = progress,
            remaining = nextEntry?.let { Duration.between(now, it.first) }
        )
    }
}
