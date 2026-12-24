package id.praytimer.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Official month-start overrides (e.g. from SIHAT/Kemenag sidang isbat).
 * Empty in v1.1.0: the SIHAT developer API requires an approved token
 * (verified HTTP 401 without one), so the calendar runs on the tabular
 * civil conversion and labels itself accordingly. The override hooks
 * stay so bundled official starts can be dropped in later without UI
 * changes.
 */
data class HijriOverrides(
    val monthStarts: Map<Pair<Int, Int>, LocalDate> = emptyMap(),
    val events: Map<Hijri.HijriDate, String> = emptyMap()
) {
    companion object {
        val EMPTY = HijriOverrides()
    }
}

/**
 * Tabular (civil) Hijri calendar generation and conversion, built on
 * top of [Hijri.fromGregorian] so every view stays consistent with the
 * date shown on Beranda. The inverse conversion uses the standard
 * civil Julian-day formula, verified against `fromGregorian` by
 * round-trip unit tests (e.g. 1 Ramadan 1448 = 8 Feb 2027 tabular).
 */
object HijriCalendar {

    data class Cell(
        val gregorian: LocalDate,
        val hijri: Hijri.HijriDate,
        val officialStart: Boolean = false
    )

    private fun hijriToJdn(year: Int, month: Int, day: Int): Long =
        day.toLong() +
            ((month - 1) * 295L + 9L) / 10L +
            (year - 1) * 354L +
            (3L + 11L * year) / 30L +
            1948439L

    private fun tabularToGregorian(h: Hijri.HijriDate): LocalDate =
        LocalDate.ofEpochDay(hijriToJdn(h.year, h.month, h.day) - 2440588L)

    fun toGregorian(h: Hijri.HijriDate, overrides: HijriOverrides = HijriOverrides.EMPTY): LocalDate {
        val start = overrides.monthStarts[h.year to h.month]
        return if (start != null) start.plusDays((h.day - 1).toLong()) else tabularToGregorian(h)
    }

    fun fromGregorian(date: LocalDate, overrides: HijriOverrides = HijriOverrides.EMPTY): Hijri.HijriDate {
        if (overrides.monthStarts.isEmpty()) return Hijri.fromGregorian(date)
        val sorted = overrides.monthStarts.entries.sortedBy { it.value }
        for ((index, entry) in sorted.withIndex()) {
            val start = entry.value
            val nextStart = sorted.getOrNull(index + 1)?.value
            if (!date.isBefore(start) && (nextStart == null || date.isBefore(nextStart))) {
                val day = ChronoUnit.DAYS.between(start, date).toInt() + 1
                if (day in 1..30) {
                    return Hijri.HijriDate(entry.key.first, entry.key.second, day)
                }
            }
        }
        return Hijri.fromGregorian(date)
    }

    fun nextMonth(year: Int, month: Int): Pair<Int, Int> =
        if (month >= 12) (year + 1) to 1 else year to (month + 1)

    fun previousMonth(year: Int, month: Int): Pair<Int, Int> =
        if (month <= 1) (year - 1) to 12 else year to (month - 1)

    /** One Hijri month as consecutive Gregorian dates starting on its 1st. */
    fun monthGrid(
        hijriYear: Int,
        hijriMonth: Int,
        overrides: HijriOverrides = HijriOverrides.EMPTY
    ): List<Cell> {
        val start = toGregorian(Hijri.HijriDate(hijriYear, hijriMonth, 1), overrides)
        val (ny, nm) = nextMonth(hijriYear, hijriMonth)
        val nextStart = overrides.monthStarts[ny to nm] ?: tabularToGregorian(Hijri.HijriDate(ny, nm, 1))
        var length = ChronoUnit.DAYS.between(start, nextStart).toInt()
        if (length !in 28..30) {
            val tabularLength = ChronoUnit.DAYS.between(
                tabularToGregorian(Hijri.HijriDate(hijriYear, hijriMonth, 1)),
                tabularToGregorian(Hijri.HijriDate(ny, nm, 1))
            ).toInt()
            length = tabularLength.coerceIn(28, 30)
        }
        val official = overrides.monthStarts.containsKey(hijriYear to hijriMonth)
        return (0 until length).map { offset ->
            Cell(
                gregorian = start.plusDays(offset.toLong()),
                hijri = Hijri.HijriDate(hijriYear, hijriMonth, offset + 1),
                officialStart = official
            )
        }
    }

    fun monthLength(
        hijriYear: Int,
        hijriMonth: Int,
        overrides: HijriOverrides = HijriOverrides.EMPTY
    ): Int = monthGrid(hijriYear, hijriMonth, overrides).size

    /** Fixed-date Islamic observances on the tabular calendar (approximate vs isbat). */
    fun tabularEvent(h: Hijri.HijriDate): String? = when (h.month to h.day) {
        1 to 1 -> "Tahun Baru Hijriah"
        3 to 12 -> "Maulid Nabi"
        7 to 27 -> "Isra Mikraj"
        8 to 15 -> "Nisfu Syakban"
        9 to 1 -> "Awal Ramadan"
        9 to 17 -> "Nuzulul Quran"
        10 to 1 -> "Idulfitri"
        12 to 9 -> "Wukuf Arafah"
        12 to 10 -> "Iduladha"
        else -> null
    }

    fun eventLabel(h: Hijri.HijriDate, overrides: HijriOverrides = HijriOverrides.EMPTY): String? =
        overrides.events[h] ?: tabularEvent(h)
}
