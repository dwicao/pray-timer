package id.praytimer.app

import id.praytimer.app.domain.Desa
import id.praytimer.app.domain.DesaIndex
import id.praytimer.app.domain.DesaSearch
import id.praytimer.app.domain.Hijri
import id.praytimer.app.domain.HijriCalendar
import id.praytimer.app.domain.HijriOverrides
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class KalenderDesaTest {

    @Test
    fun hijriRoundTripTabular() {
        val dates = listOf(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 24),
            LocalDate.of(2027, 2, 8),
            LocalDate.of(2024, 2, 29),
            LocalDate.of(2026, 6, 16)
        )
        for (d in dates) {
            val h = HijriCalendar.fromGregorian(d)
            assertEquals("roundtrip $d", d, HijriCalendar.toGregorian(h))
        }
    }

    @Test
    fun hijriKnownAnchor() {
        // Tabular civil: 1 Ramadan 1448 = 8 Feb 2027.
        assertEquals(LocalDate.of(2027, 2, 8), HijriCalendar.toGregorian(Hijri.HijriDate(1448, 9, 1)))
        assertEquals(Hijri.HijriDate(1448, 9, 1), HijriCalendar.fromGregorian(LocalDate.of(2027, 2, 8)))
    }

    @Test
    fun monthGridConsistency() {
        val grid = HijriCalendar.monthGrid(1448, 7)
        assertEquals(HijriCalendar.toGregorian(Hijri.HijriDate(1448, 7, 1)), grid.first().gregorian)
        assertTrue(grid.size in 29..30)
        assertEquals(grid.size, grid.last().hijri.day)
        for (i in 1 until grid.size) {
            assertEquals(grid[i - 1].gregorian.plusDays(1), grid[i].gregorian)
            assertEquals(grid[i - 1].hijri.day + 1, grid[i].hijri.day)
        }
    }

    @Test
    fun overridesShiftMonthStart() {
        // SIHAT Rajab 1448 starts 10 Dec 2026 (tabular starts a day later).
        val overrides = HijriOverrides(
            monthStarts = mapOf((1448 to 7) to LocalDate.of(2026, 12, 10))
        )
        assertEquals(
            Hijri.HijriDate(1448, 7, 15),
            HijriCalendar.fromGregorian(LocalDate.of(2026, 12, 24), overrides)
        )
        assertEquals(
            LocalDate.of(2026, 12, 24),
            HijriCalendar.toGregorian(Hijri.HijriDate(1448, 7, 15), overrides)
        )
        assertEquals(
            LocalDate.of(2026, 12, 10),
            HijriCalendar.monthGrid(1448, 7, overrides).first().gregorian
        )
    }

    private fun desa(name: String, kec: String, kab: String) =
        Desa(name, kec, kab, null, -6.9, 108.5, "Asia/Jakarta")

    private val villages = listOf(
        desa("Sukamaju", "Cilimus", "Kuningan"),
        desa("Sukamaju", "Sukasari", "Bandung"),
        desa("Sukagalih", "Sukasari", "Bandung")
    )

    @Test
    fun desaSearchDisambiguatesByPath() {
        val index = DesaIndex.build(villages)
        val results = DesaSearch.search(index, "sukamaju")
        assertEquals(2, results.size)
        assertEquals(setOf("Kuningan", "Bandung"), results.map { it.kabupaten }.toSet())

        val narrowed = DesaSearch.search(index, "sukamaju kuningan")
        assertEquals(listOf("Kuningan"), narrowed.map { it.kabupaten })

        val byDistrict = DesaSearch.search(index, "cilimus")
        assertTrue(byDistrict.any { it.kabupaten == "Kuningan" })
    }
}
