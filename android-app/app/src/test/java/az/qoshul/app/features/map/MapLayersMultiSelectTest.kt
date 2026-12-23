package az.qoshul.app.features.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-206 (Loop 16, sahib direktivi): „İnsanlar, Hadisələr və Məkanlar
 * filtrlərini çoxseçimli et — istifadəçi eyni anda hər üçünü aktivləşdirə
 * bilsin" (Organic Maps/OsmAnd POI multi-select patterni — Loop 16 araşdırması).
 *
 * toggleLayer / layerActive — çip məntiqinin TƏMİZ funksiyaları;
 * boş dəst = hamısı görünür (köhnə MapLayer.ALL mənası).
 */
class MapLayersMultiSelectTest {

    @Test
    fun `boş dəst — hamısı (bütün laylar aktiv)`() {
        assertTrue(layerActive(emptySet(), MapLayer.PEOPLE))
        assertTrue(layerActive(emptySet(), MapLayer.EVENTS))
        assertTrue(layerActive(emptySet(), MapLayer.VENUES))
    }

    @Test
    fun `çip klik — lay əlavə olunur`() {
        val s = toggleLayer(emptySet(), MapLayer.PEOPLE)
        assertEquals(setOf(MapLayer.PEOPLE), s)
    }

    @Test
    fun `çip klik — eyni lay təkrar klikdə çıxarılır (toggle)`() {
        val s = toggleLayer(toggleLayer(emptySet(), MapLayer.EVENTS), MapLayer.EVENTS)
        assertEquals(emptySet<MapLayer>(), s)
    }

    @Test
    fun `üç lay eyni anda seçilə bilər (D-206 əsas tələbi)`() {
        var s = emptySet<MapLayer>()
        s = toggleLayer(s, MapLayer.PEOPLE)
        s = toggleLayer(s, MapLayer.EVENTS)
        s = toggleLayer(s, MapLayer.VENUES)
        assertEquals(setOf(MapLayer.PEOPLE, MapLayer.EVENTS, MapLayer.VENUES), s)
        // hamısı seçilib → hər lay aktiv
        assertTrue(layerActive(s, MapLayer.PEOPLE))
        assertTrue(layerActive(s, MapLayer.EVENTS))
        assertTrue(layerActive(s, MapLayer.VENUES))
    }

    @Test
    fun `iki lay seçilib — seçilməyən lay gizli`() {
        val s = setOf(MapLayer.PEOPLE, MapLayer.VENUES)
        assertTrue(layerActive(s, MapLayer.PEOPLE))
        assertTrue(layerActive(s, MapLayer.VENUES))
        assertFalse(layerActive(s, MapLayer.EVENTS))
    }

    @Test
    fun `bir lay çıxarılanda qalanlar qalır`() {
        val s = toggleLayer(setOf(MapLayer.PEOPLE, MapLayer.EVENTS, MapLayer.VENUES), MapLayer.EVENTS)
        assertEquals(setOf(MapLayer.PEOPLE, MapLayer.VENUES), s)
    }
}
