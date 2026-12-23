package az.qoshul.app.features.people

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/*
 * Loop 21 — TINDER STİLİ insan kartları: məlumat qatı testləri.
 *
 * Böyük layihə taktikası: hostile-input testləri (D-203 dərsi) — server
 * cavabı UNTRUSTED INPUT-dur; hər qəribə forma (skalyar element, yox
 * olan sahə, dublikat id) PARSIBLE olmalı və proqramı çökdürməməlidir.
 */
class PeopleTinderTest {

    private val obj = kotlinx.serialization.json.Json.parseToJsonElement(
        """
        {
          "id": "u1", "username": "ayla.memmed", "first_name": "Ayla",
          "last_name": "Məmmədova", "age": 24, "city": "Bakı",
          "status": "tələbə", "bio": "Qəhvə və kitab",
          "photo_url": "https://example.com/a.jpg",
          "interests": ["qəhvə", "kitab"],
          "common_interests": ["qəhvə"],
          "distance_m": 420.5, "match_percent": 87
        }
        """
    ).let { it as kotlinx.serialization.json.JsonObject }

    @Test
    fun `tam kart parse — bütün sahələr`() {
        val cards = parsePeopleCards(kotlinx.serialization.json.JsonArray(listOf(obj)))
        assertEquals(1, cards.size)
        val c = cards.first()
        assertEquals("u1", c.id)
        assertEquals("ayla.memmed", c.username)
        assertEquals("Ayla", c.firstName)
        assertEquals(24, c.age)
        assertEquals("Bakı", c.city)
        assertEquals(listOf("qəhvə"), c.commonInterests)
        assertEquals(420.5, c.distanceM)
        assertEquals(87, c.matchPercent)
        assertTrue(c.displayName.isNotBlank())
    }

    @Test
    fun `hostile element — skalyar null yalnız özü drop olur`() {
        val scalar = kotlinx.serialization.json.JsonPrimitive("skalyar")
        val nullEl = kotlinx.serialization.json.JsonNull
        val cards = parsePeopleCards(
            kotlinx.serialization.json.JsonArray(listOf(scalar, nullEl, obj))
        )
        // xarab elementlər SADƏCƏ keçilir — proqram ÇÖKMÜR, sağlam kart qalır
        assertEquals(1, cards.size)
        assertEquals("u1", cards.first().id)
    }

    @Test
    fun `dublikat id — distinctBy zəmanəti (dest identikliyi)`() {
        val arr = kotlinx.serialization.json.JsonArray(listOf(obj, obj, obj))
        val cards = parsePeopleCards(arr)
        assertEquals("eyni id-li sətirlər tək karta düşməlidir", 1, cards.size)
    }

    @Test
    fun `boş id — kart drop olur`() {
        val noId = kotlinx.serialization.json.buildJsonObject { }
        val cards = parsePeopleCards(
            kotlinx.serialization.json.JsonArray(listOf(noId))
        )
        assertTrue(cards.isEmpty())
    }

    @Test
    fun `matchPercent clamp — 0-99 hüdudunda`() {
        val over = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"id":"u2","match_percent": 250}"""
        )
        val cards = parsePeopleCards(
            kotlinx.serialization.json.JsonArray(listOf(over))
        )
        assertEquals(99, cards.first().matchPercent)
    }

    @Test
    fun `interests qəribə formada — yalnız string primitive-lər`() {
        val weird = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"id":"u3","interests":[1, null, "oxu", true]}"""
        )
        val cards = parsePeopleCards(
            kotlinx.serialization.json.JsonArray(listOf(weird))
        )
        // yalnız HƏQİQİ string-lər; rəqəm/null/bool drop
        assertEquals(listOf("oxu"), cards.first().interests)
    }
}
