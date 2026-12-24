package id.praytimer.app

import id.praytimer.app.domain.DaySchedule
import id.praytimer.app.domain.Hijri
import id.praytimer.app.domain.Prayer
import id.praytimer.app.domain.PrayerFinder
import id.praytimer.app.domain.Qibla
import id.praytimer.app.domain.Region
import id.praytimer.app.domain.RegionSearch
import id.praytimer.app.domain.Waktu
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class DomainTest {

    private fun day(date: String) = DaySchedule(
        date = date,
        imsak = "04:00", subuh = "04:10", terbit = "05:25", dhuha = "05:59",
        dzuhur = "11:52", ashar = "15:19", maghrib = "18:12", isya = "19:24"
    )

    @Test
    fun parseCoordinateDecimalAndComma() {
        assertEquals(-6.9218, Waktu.parseCoordinate("-6.9218")!!, 1e-9)
        assertEquals(-6.9218, Waktu.parseCoordinate("-6,9218")!!, 1e-9)
        assertEquals(107.6071, Waktu.parseCoordinate(" 107.6071 ")!!, 1e-9)
    }

    @Test
    fun parseCoordinateDms() {
        val lat = Waktu.parseCoordinate("6°55'18.7\"S")!!
        assertEquals(-(6 + 55 / 60.0 + 18.7 / 3600.0), lat, 1e-9)
        val lng = Waktu.parseCoordinate("107°36'E")!!
        assertEquals(107.6, lng, 1e-9)
        assertNull(Waktu.parseCoordinate("bukan koordinat"))
        assertNull(Waktu.parseCoordinate("6°75'"))
    }

    @Test
    fun hmParseFormat() {
        assertEquals(250, Waktu.parseHmToMinutes("04:10"))
        assertNull(Waktu.parseHmToMinutes("25:00"))
        assertNull(Waktu.parseHmToMinutes("4:5"))
        assertEquals("00:03", Waktu.formatMinutes(23 * 60 + 58 + 5))
    }

    @Test
    fun adjustedOffsetsWrapMidnight() {
        val d = day("2026-12-24").copy(isya = "23:58")
        val adjusted = d.adjusted(mapOf(Prayer.ISYA to 5, Prayer.SUBUH to -2))
        assertEquals("00:03", adjusted.isya)
        assertEquals("04:08", adjusted.subuh)
        assertEquals("11:52", adjusted.dzuhur)
    }

    @Test
    fun prayerFinderCurrentAndNext() {
        val days = listOf(day("2026-12-24"), day("2026-12-25"))
        val status = PrayerFinder.find(days, LocalDateTime.of(2026, 12, 24, 13, 0))
        assertEquals(Prayer.DZUHUR, status.current)
        assertEquals(Prayer.ASHAR, status.next)
        assertTrue(status.progress in 0.3f..0.45f)

        val early = PrayerFinder.find(days, LocalDateTime.of(2026, 12, 24, 3, 0))
        assertNull(early.current)
        assertEquals(Prayer.IMSAK, early.next)
    }

    @Test
    fun hijriTabularConversion() {
        val h = Hijri.fromGregorian(LocalDate.of(2026, 12, 24))
        assertEquals(1448, h.year)
        assertTrue(h.day in 12..17)
        assertTrue(h.format().endsWith("1448 H"))
    }

    @Test
    fun qiblaJakarta() {
        val b = Qibla.bearing(-6.2087634, 106.845599)
        assertTrue(b in 294.0..296.5)
    }

    private val regions = listOf(
        Region("1", "Kota Bandung", "Jawa Barat", -6.9218, 107.6071, "Asia/Jakarta"),
        Region("2", "Kabupaten Bandung", "Jawa Barat", -7.022, 107.528, "Asia/Jakarta"),
        Region("3", "Kabupaten Bandung Barat", "Jawa Barat", -6.9, 107.4, "Asia/Jakarta"),
        Region("4", "Kota Medan", "Sumatera Utara", 3.5853, 98.6677, "Asia/Jakarta")
    )

    @Test
    fun regionSearchTolerant() {
        val results = RegionSearch.search(regions, "bandung")
        assertEquals(3, results.size)
        assertTrue(results.any { it.name == "Kota Bandung" })
        val byProvince = RegionSearch.search(regions, "sumatera utara")
        assertEquals(listOf("Kota Medan"), byProvince.map { it.name })
    }

    @Test
    fun nearestRegion() {
        val (region, distKm) = RegionSearch.nearest(regions, -6.92, 107.60)!!
        assertEquals("Kota Bandung", region.name)
        assertTrue(distKm < 2.0)
        assertNotNull(RegionSearch.distanceKm(0.0, 0.0, 0.0, 1.0))
    }
}
