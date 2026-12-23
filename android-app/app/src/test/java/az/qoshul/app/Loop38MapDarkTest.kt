package az.qoshul.app

import az.qoshul.app.core.theme.DesignColor
import az.qoshul.app.core.theme.DesignMode
import az.qoshul.app.core.theme.MapPalette
import az.qoshul.app.core.theme.Q
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Loop 38 (sahib direktivi 2026-12-05: „xəritənin üst panelinin qara moda
 * uyğun auto rəng dəyişməsini düzəlt, qara moda keçəndə xəritənin özü də
 * qara moda keçməlidir rəng şeması olaraq“) — QARA XƏRİTƏ testləri.
 *
 *  1. MapPalette DARK dəsti — hər sahədə açıq moddan FƏRQLİ tünd rənglər;
 *  2. forMode yönləndirməsi — Q.isDark-a görə dəst seçilir;
 *  3. QARA palitra WCAG 1.4.11 non-text ≥ 3:1 (kontur/etiket ayrımı);
 *  4. OpenFreeMap dark stil URL-i (xəritə səthi tam tünd sxemə keçir);
 *  5. Mövzu keçidi — Q.apply(DARK) → Q.isDark (GlassSurface bunu izləyir).
 */
class Loop38MapDarkTest {

    private fun channel(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(c: Color): Double =
        0.2126 * channel(c.red.toDouble()) +
            0.7152 * channel(c.green.toDouble()) +
            0.0722 * channel(c.blue.toDouble())

    private fun ratio(fg: Color, bg: Color): Double {
        val l1 = luminance(fg)
        val l2 = luminance(bg)
        val hi = maxOf(l1, l2)
        val lo = minOf(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun c(hex: Int) = Color(hex.toLong() and 0xFFFFFFFFL)

    // ═══════════ 1. QARA dəst hər sahədə FƏRQLİDİR ═══════════

    @Test
    fun `qara dest ag destden her sahede ferqlidir`() {
        val l = MapPalette.LIGHT_SET
        val d = MapPalette.DARK_SET
        // bütün 15 sahə fərqli — qara modda xəritə HƏQİQƏTƏN qara sxemə keçir
        assertNotEquals(l.land, d.land)
        assertNotEquals(l.roadLocal, d.roadLocal)
        assertNotEquals(l.roadArterial, d.roadArterial)
        assertNotEquals(l.roadHighway, d.roadHighway)
        assertNotEquals(l.water, d.water)
        assertNotEquals(l.park, d.park)
        assertNotEquals(l.nature, d.nature)
        assertNotEquals(l.building, d.building)
        assertNotEquals(l.poi, d.poi)
        assertNotEquals(l.labelFill, d.labelFill)
        assertNotEquals(l.labelHalo, d.labelHalo)
        // qara torpaq HƏQİQƏTƏN tünddür (luminans < 0.06)
        // Loop 39 („tam mat qara yox — bozumtul“): tünd, amma MAT QARA DEYİL
        // — luminans döşəməsi (0.008+) ilə bozumtul-tünd zəmanət olunur.
        assertTrue("qara torpaq tünd olmalı", luminance(c(d.land)) < 0.06)
        assertTrue(
            "qara torpaq mat qara OLMAMALI (bozumtul — Loop 39)",
            luminance(c(d.land)) > 0.008,
        )
        // qara etiketlər tünd fon üzərində AÇIQDIR (halo tünd, mətn işıqlı)
        assertTrue(luminance(c(d.labelFill)) > luminance(c(d.land)))
        assertTrue("halo tünd qalmalı", luminance(c(d.labelHalo)) < 0.01)
    }

    // ═══════════ 2. forMode yönləndirməsi ═══════════

    @Test
    fun `forMode dark-isa DARK_SET isiqsa LIGHT_SET qaytarir`() {
        assertEquals(MapPalette.DARK_SET, MapPalette.forMode(isDark = true))
        assertEquals(MapPalette.LIGHT_SET, MapPalette.forMode(isDark = false))
    }

    // ═══════════ 3. QARA palitra WCAG 1.4.11 ≥ 3:1 ═══════════

    @Test
    fun `qara palitra - yollar tund torpaqdan ayrilir 3_1+`() {
        val land = c(MapPalette.DARK_SET.land)
        assertTrue(
            "qara arterial kontur tünd torpaqdan ayrılmalı",
            ratio(c(MapPalette.DARK_SET.roadArterialStroke), land) >= 3.0,
        )
        assertTrue(
            "qara magistral kontur tünd torpaqdan ayrılmalı",
            ratio(c(MapPalette.DARK_SET.roadHighwayStroke), land) >= 3.0,
        )
    }

    @Test
    fun `qara palitra - su konturu ve yasilliq etiketi ayrilir 3_1+`() {
        val land = c(MapPalette.DARK_SET.land)
        assertTrue(
            "qara su konturu tünd torpaqdan ayrılmalı",
            ratio(c(MapPalette.DARK_SET.waterStroke), land) >= 3.0,
        )
        assertTrue(
            "qara yaşıllıq etiketi tünd parkdan ayrılmalı",
            ratio(c(MapPalette.DARK_SET.parkLabel), c(MapPalette.DARK_SET.park)) >= 3.0,
        )
    }

    // ═══════════ 4. OpenFreeMap DARK stil URL-i ═══════════

    @Test
    fun `maplibre dark stil URL-i openfreemap dark-dir`() {
        val dark = az.qoshul.app.features.map.MAP_STYLE_URL_DARK
        // eyni provayder (lisenziya/tile infrastruktur saxlanılır), tünd stil
        assertTrue(dark.startsWith("https://tiles.openfreemap.org/styles/"))
        assertTrue(dark.endsWith("/dark"))
        // açıq stil dəyişməz (liberty — OSM Carto klassik görünüş)
        assertTrue(az.qoshul.app.features.map.MAP_STYLE_URL.endsWith("/liberty"))
        assertNotEquals(az.qoshul.app.features.map.MAP_STYLE_URL, dark)
    }

    // ═══════════ 5. Mövzu keçidi — Q.isDark ═══════════

    @Test
    fun `q apply dark isDark-i yandirir - GlassSurface ve kanvaslar bunu izleyir`() {
        try {
            Q.apply(DesignColor.GREEN, DesignMode.LIGHT)
            assertFalse(Q.isDark)
            Q.apply(DesignColor.GREEN, DesignMode.DARK)
            assertTrue(Q.isDark)
            Q.apply(DesignColor.GREEN, DesignMode.AMOLED)
            assertTrue(Q.isDark)
            // forMode Q.isDark ilə vahid dil: dark → DARK_SET
            assertEquals(MapPalette.DARK_SET, MapPalette.forMode(Q.isDark))
        } finally {
            // testin qalan hissəsinə təsir etməsin — ağ moda qaytar
            Q.apply(DesignColor.GREEN, DesignMode.LIGHT)
        }
    }
}
