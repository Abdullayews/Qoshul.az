package az.qoshul.app.backend

import az.qoshul.app.features.people.parsePeopleCards
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-203 (Loop 15): hostile-parse testləri — sahib direktivi:
 * „mesajlar bölməsinə girdikdə və ya sənə uyğun insanlar yerində
 * proqramın çökməsi problemini həll et“.
 *
 * Serverdən gələn İSTƏR İSTƏNILƏN formasız/corrupted JSON siyahısı
 * parsePeopleCards-u çökdürməməlidir (22023 dərsi: jsonb-null/skalyar
 * dəyərlər client-i öldürürdü). Hər test 22023-un konkret variantıdır.
 */
class PeopleHostileParseTest {

    private fun parse(raw: String) =
        parsePeopleCards(Json.parseToJsonElement(raw) as kotlinx.serialization.json.JsonArray)

    @Test
    fun `boş siyahı — çökmə yox, boş nəticə`() {
        assertEquals(emptyList<az.qoshul.app.features.people.PeopleCardData>(), parse("[]"))
    }

    @Test
    fun `massiv elementi obyekt deyil (skalyar və ya null) — skip, crash YOX`() {
        // 22023-un kökü: skalyar element üzərində açar axtarışı partlayırdı
        val r = parse("""[1, "text", null, {"id":"u1","first_name":"A"}]""")
        assertEquals(1, r.size)
        assertEquals("A", r[0].firstName)
    }

    @Test
    fun `bütün sahələr null və ya yoxdur — default dəyərlər`() {
        val r = parse("""[{"id":"u2"}]""")
        assertEquals(1, r.size)
        assertEquals("u2", r[0].id)
        assertEquals("", r[0].username)
        assertEquals("", r[0].city)
        assertEquals(0, r[0].age)
        assertEquals(0, r[0].matchPercent)
        assertEquals(null, r[0].distanceM)
        assertTrue(r[0].interests.isEmpty())
    }

    @Test
    fun `yanlış tip (string əvəzinə obyekt və ya massiv) — default, crash YOX`() {
        val r = parse("""[{"id":123,"first_name":{"nested":1},"age":"yox","match_percent":"90","distance_m":"yaxın","interests":"futbol"}]""")
        // id skalyar ədəddir → contentOrNull string kimi oxunmur → skip (id boş)
        assertTrue(r.isEmpty() || r[0].age == 0)
    }

    @Test
    fun `interests massivi qarışıq elementlərlə — yalnız string-lər`() {
        val r = parse("""[{"id":"u3","interests":["futbol", 5, null, "voleybol"]}]""")
        assertEquals(listOf("futbol", "voleybol"), r[0].interests)
    }

    @Test
    fun `full valid cavab — bütün sahələr doğru oxunur`() {
        val r = parse("""[{"id":"u4","username":"ali.veli","first_name":"Ali","last_name":"Veli",
            "age":27,"city":"Bakı","status":"tələbə","bio":"Salam","photo_url":"https://x/y.jpg",
            "interests":["futbol"],"common_interests":["futbol","voleybol"],
            "distance_m":1500.5,"match_percent":87}]""")
        assertEquals(1, r.size)
        val p = r[0]
        assertEquals("ali.veli", p.username)
        assertEquals(27, p.age)
        assertEquals("Bakı", p.city)
        assertEquals(1500.5, p.distanceM!!, 0.01)
        assertEquals(87, p.matchPercent)
        assertEquals(2, p.commonInterests.size)
        assertEquals("https://x/y.jpg", p.photoUrl)
    }

    @Test
    fun `match_percent həddindən artıq — clamp (0-99)`() {
        val r = parse("""[{"id":"u5","match_percent":500}]""")
        assertEquals(99, r[0].matchPercent)
    }

    @Test
    fun `id yoxdur — kart atılır (key crash qarşısı)`() {
        val r = parse("""[{"first_name":"Adsız"}]""")
        assertTrue(r.isEmpty())
    }
}
