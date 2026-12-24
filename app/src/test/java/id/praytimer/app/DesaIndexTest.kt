package id.praytimer.app

import id.praytimer.app.data.DesaIndexParser
import id.praytimer.app.domain.Desa
import id.praytimer.app.domain.DesaIndex
import id.praytimer.app.domain.DesaSearch
import id.praytimer.app.domain.Region
import id.praytimer.app.domain.RegionSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesaIndexTest {

    private fun fakeRegions(count: Int = 516): List<Region> =
        (0 until count).map { Region("$it", "Region $it", null, null, null, "Asia/Jakarta") }

    private fun bundledText(): String {
        val candidates = listOf(
            File("src/main/assets/desa.json"),
            File("app/src/main/assets/desa.json")
        )
        val file = candidates.firstOrNull { it.exists() }
            ?: error("desa.json asset not found from ${File("").absolutePath}")
        return file.readText()
    }

    @Test
    fun parsesBundledAsset() {
        val villages = DesaIndexParser.parse(bundledText(), fakeRegions())
        assertEquals(80252, villages.size)

        val first = villages.first()
        assertEquals("Latiung", first.name)
        assertEquals("Teupah Selatan", first.kecamatan)
        assertEquals("Kabupaten Simeulue", first.kabupaten)
        assertEquals(2.361, first.lat, 1e-9)
        assertEquals(96.456, first.lng, 1e-9)
        assertTrue(first.region != null)

        val last = villages.last()
        assertEquals("Karangwaru", last.name)
        assertEquals("Tegalrejo", last.kecamatan)
        assertEquals("Kota Yogyakarta", last.kabupaten)
        assertEquals(-7.774, last.lat, 1e-9)
        assertEquals(110.364, last.lng, 1e-9)

        // Source data has a handful (~34) of mis-geocoded rows; nearly all
        // villages must land inside Indonesia's bounding box.
        val inRange = villages.count { it.lat in -11.0..6.5 && it.lng in 94.5..141.5 }
        assertTrue("in-range $inRange/${villages.size}", inRange >= villages.size * 0.999)
        // Some regencies have no official-region match (r = -1): their
        // villages keep the asset tz and a null region instead of crashing.
        assertTrue(villages.any { it.region == null })
    }

    @Test
    fun malformedRowsSkippedNotThrown() {
        val text = """{"districts":["Kec A"],"regencies":[{"n":"Kab B","r":0,"tz":"Asia/Jakarta"},{"n":"Kab C","r":-1,"tz":"Asia/Makassar"}],"villages":[["Good",0,0,-6.9,107.6],["Short",0,0],["BadRegency",0,9,-6.9,107.6],["BadCoord","x",0,-6.9,107.6],["BadLat",0,0,"abc",107.6],["Esc \"Q\"",0,1,-1.5,120.5]]}"""
        val villages = DesaIndexParser.parse(text, fakeRegions(1))
        assertEquals(2, villages.size)
        assertEquals("Good", villages[0].name)
        assertEquals("Kec A", villages[0].kecamatan)
        assertEquals("Kab B", villages[0].kabupaten)

        val escaped = villages[1]
        assertEquals("Esc \"Q\"", escaped.name)
        assertEquals("Kab C", escaped.kabupaten)
        assertNull(escaped.region)
        assertEquals("Asia/Makassar", escaped.tz)
    }

    @Test
    fun villagesKeyOutOfOrderStillResolves() {
        val text = """{"villages":[["Good",0,0,-6.9,107.6]],"districts":["Kec A"],"regencies":[{"n":"Kab B","r":0,"tz":"Asia/Jakarta"}]}"""
        val villages = DesaIndexParser.parse(text, fakeRegions(1))
        assertEquals(1, villages.size)
        assertEquals("Kec A", villages[0].kecamatan)
        assertEquals("Kab B", villages[0].kabupaten)
    }

    /**
     * Reference implementation of the pre-index search (keys rebuilt per
     * village per call), used as the parity oracle for [DesaSearch].
     */
    private fun legacySearch(villages: List<Desa>, query: String, limit: Int = 60): List<Desa> {
        val q = RegionSearch.normalize(query)
        if (q.isEmpty()) return villages.take(limit)
        val qKey = RegionSearch.nameKey(query)
        val qTokens = q.split(" ").filter { it.isNotEmpty() }

        fun score(d: Desa): Int? {
            val key = RegionSearch.nameKey(d.name)
            if (key.startsWith(qKey)) return 0
            if (key.contains(qKey)) return 1
            val path = RegionSearch.normalize("${d.name} ${d.kecamatan} ${d.kabupaten}")
            if (qTokens.all { path.contains(it) }) return 2
            return null
        }

        return villages.mapNotNull { d -> score(d)?.let { it to d } }
            .sortedWith(
                compareBy<Pair<Int, Desa>> { it.first }
                    .thenBy { it.second.name }
                    .thenBy { it.second.kecamatan }
                    .thenBy { it.second.kabupaten }
            )
            .take(limit)
            .map { it.second }
    }

    @Test
    fun indexedSearchMatchesLegacyOnRealAsset() {
        val villages = DesaIndexParser.parse(bundledText(), fakeRegions())
        val index = DesaIndex.build(villages)
        assertEquals(villages.size, index.nameKeys.size)
        assertEquals(villages.size, index.pathKeys.size)
        for (query in listOf("sukamaju", "sukamaju kuningan", "teluk dalam", "zzz", "")) {
            val expected = legacySearch(villages, query).map { it.fullLabel }
            val actual = DesaSearch.search(index, query).map { it.fullLabel }
            assertEquals("query='$query'", expected, actual)
        }
    }

    @Test
    fun normalizeMatchesPreviousRegexSemantics() {
        assertEquals("KOTA ADM JAKARTA", RegionSearch.normalize("Kota Adm. Jakarta"))
        assertEquals("SUKAMAJU KUNINGAN", RegionSearch.normalize("  sukAmaju-kuningan  "))
        assertEquals("D I YOGYAKARTA", RegionSearch.normalize("D.I. Yogyakarta"))
        assertEquals("A B C", RegionSearch.normalize("A  B\tC"))
        assertEquals("", RegionSearch.normalize(""))
        assertEquals("", RegionSearch.normalize("   "))
        assertEquals("SUKAMAJU 2024", RegionSearch.normalize("Sukamaju—2024"))
    }
}
