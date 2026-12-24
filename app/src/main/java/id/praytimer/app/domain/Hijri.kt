package id.praytimer.app.domain

import java.time.LocalDate

/**
 * Tabular (civil/Kuwaiti) Hijri conversion. This is a fixed arithmetic
 * calendar: it can differ by a day from rukyat-based official calendars
 * (e.g. Kemenag month starts). Displayed in the UI as such.
 */
object Hijri {

    data class HijriDate(val year: Int, val month: Int, val day: Int) {
        fun format(): String = "$day ${MONTH_NAMES.getOrElse(month) { "" }} $year H"
    }

    val MONTH_NAMES = listOf(
        "", "Muharram", "Safar", "Rabiulawal", "Rabiulakhir",
        "Jumadilawal", "Jumadilakhir", "Rajab", "Syakban",
        "Ramadan", "Syawal", "Zulkaidah", "Zulhijah"
    )

    fun fromGregorian(date: LocalDate): HijriDate {
        val jd = date.toEpochDay() + 2440588L
        var l = jd - 1948440L + 10632L
        val n = (l - 1) / 10631L
        l = l - 10631L * n + 354L
        val j = ((10985L - l) / 5316L) * ((50L * l) / 17719L) +
            (l / 5670L) * ((43L * l) / 15238L)
        l = l - ((30L - j) / 15L) * ((17719L * j) / 50L) -
            (j / 16L) * ((15238L * j) / 43L) + 29L
        val month = ((24L * l) / 709L).toInt()
        val day = (l - (709L * month) / 24L).toInt()
        val year = (30L * n + j - 30L).toInt()
        return HijriDate(year, month, day)
    }
}
