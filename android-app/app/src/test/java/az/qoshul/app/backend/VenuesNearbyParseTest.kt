package az.qoshul.app.backend

import az.qoshul.app.features.venues.formatDistanceKm
import az.qoshul.app.features.venues.parseVenueNearby
import az.qoshul.app.features.venues.venueDistanceM
import az.qoshul.app.core.model.Partner
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-205 (Loop 16): venues_nearby hostile-parse testləri — D-203 dərsinin
 * davamı. Sahib direktivindəki „məkan kartında məsafə mütləq göstərilməlidir"
 * üçün formatDistanceKm + venueDistanceM də dəstəklənir.
 *
 * Serverdən gələn İSTƏR İSTƏNILƏN formasız/corrupted JSON siyahısı
 * parseVenueNearby-u çökdürməməlidir (22023 dərsi).
 */
class VenuesNearbyParseTest {

    private fun parse(raw: String) =
        parseVenueNearby(Json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonArray)

    @Test
    fun `boş siyahı — çökmə yox, boş nəticə`() {
        assertEquals(emptyList<az.qoshul.app.features.venues.VenueNearbyData>(), parse("[]"))
    }

    @Test
    fun `massiv elementi obyekt deyil (skalyar və ya null) — skip, crash YOX`() {
        val r = parse("""[1, "text", null, {"id":"v1","name":"Padel Arena"}]""")
        assertEquals(1, r.size)
        assertEquals("Padel Arena", r[0].name)
    }

    @Test
    fun `bütün sahələr yoxdur — default dəyərlər`() {
        val r = parse("""[{"id":"v2"}]""")
        assertEquals(1, r.size)
        assertEquals("v2", r[0].id)
        assertEquals("", r[0].name)
        assertEquals("₼₼", r[0].priceRange)
        assertEquals(4.6, r[0].rating, 0.001)
        assertNull(r[0].distanceM)
        assertTrue(r[0].photoUrls.isEmpty())
    }

    @Test
    fun `photo_urls qarışıq elementlərlə — yalnız string-lər (D-203 dərsi)`() {
        val r = parse("""[{"id":"v3","photo_urls":["http://x/y.jpg", 5, null, "padel", ""]}]""")
        assertEquals(1, r.size)
        assertEquals(listOf("http://x/y.jpg", "padel"), r[0].photoUrls)
    }

    @Test
    fun `distance_m string kimi gəlsə — çökmə yox (null)`() {
        val r = parse("""[{"id":"v4","distance_m":"yaxın"}]""")
        assertEquals(1, r.size)
        assertNull(r[0].distanceM)
    }

    @Test
    fun `distance_m rəqəm kimi — saxlanılır`() {
        val r = parse("""[{"id":"v5","distance_m":2100.5,"lat":40.4,"lng":49.8}]""")
        assertEquals(2100.5, r[0].distanceM!!, 0.001)
        assertEquals(40.4, r[0].lat, 0.001)
    }

    // ── D-205: məsafə formatı — insan kartları ilə EYNİ dil ──

    @Test
    fun `məsafə formatı — 1000m-dən aşağı metr`() {
        assertEquals("850 m", formatDistanceKm(850.4))
        assertEquals("0 m", formatDistanceKm(0.0))
        assertEquals("999 m", formatDistanceKm(999.9))
    }

    @Test
    fun `məsafə formatı — 1000m və üzəri km (1 onluq)`() {
        assertEquals("1.0 km", formatDistanceKm(1000.0))
        assertEquals("2.1 km", formatDistanceKm(2100.5))
        assertEquals("12.4 km", formatDistanceKm(12400.0))
    }

    @Test
    fun `venueDistanceM — koordinat yoxdursa null (etiket gizli)`() {
        val v = Partner(
            id = "v6", name = "Kokaltı Kafesi", category = "Kafe", address = "",
            city = "Bakı", hours = "10-22", image = "coffee",
            lat = 40.3781, lng = 49.8469,
        )
        assertNull(venueDistanceM(null, null, v))
        val d = venueDistanceM(40.4093, 49.8671, v)
        assertTrue("Haversine > 0 olmalıdır", d != null && d > 0)
    }
}
