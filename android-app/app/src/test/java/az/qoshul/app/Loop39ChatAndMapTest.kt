package az.qoshul.app

import az.qoshul.app.core.theme.MapPalette
import az.qoshul.app.features.map.DarkStyle
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

/**
 * Loop 39 (sahib direktivi 2026-12-05) testləri:
 *  1. XƏRİTƏ QARA MODU (0.96 — kökdən yenidən): „DƏRİN GÖY“ semantik rol
 *     palitrası — mat qara YOX, bozumtul YOX: dərin indiqo tonu; yollar
 *     qatmanlı (minör<major<magistral), su şifer-yaşıl, mətn gümüş-göy,
 *     halo öz tünd dəyəri; alfa toxunulmaz; ifadələr toxunulmaz.
 *  2. AYARLAR/EDIT düymələri: dairə fon YOX, ikon xətləri AĞ.
 *  3. ANLIQ DB („user hansı pəncərəni açsa anlıq olaraq ordakı fielddən
 *     databaseyə info versin“): AppShell hər tab açılışında canlı sorğuşlayır,
 *     Çat tabı görünərkən 5s poll, People dest-i boşalan kimi yenidən çəkir.
 *  4. SQL 0030: chat v4 — PERSONAL ≡ DM normallaşdırması (prod INVALID_KIND
 *     bug-ının kök həlli), chat_open prod-a gəlir, hamısı idempotent.
 */
class Loop39ChatAndMapTest {

    private fun channel(c: Double): Double =
        if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)

    private fun luminance(c: Color): Double =
        0.2126 * channel(c.red.toDouble()) +
            0.7152 * channel(c.green.toDouble()) +
            0.0722 * channel(c.blue.toDouble())

    private fun c(hex: Int) = Color(hex.toLong() and 0xFFFFFFFFL)

    // ═══════════ 1. DarkStyle — „DƏRİN GÖY“ semantik palitrası (0.96) ═══════════
    // İstifadəçi direktivi: qara modun rəng sistemi KÖKDƏN dəyişdi —
    // HSL transformu ləğv, rol əsaslı dizayn olunmuş palitra.

    @Test
    fun `roleFor layer id-sinden semantik rolu teyin edir`() {
        assertEquals(DarkStyle.Role.LAND, DarkStyle.roleFor("background"))
        assertEquals(DarkStyle.Role.LAND, DarkStyle.roleFor("landcover_ice"))
        assertEquals(DarkStyle.Role.WATER, DarkStyle.roleFor("water"))
        assertEquals(DarkStyle.Role.WATER, DarkStyle.roleFor("waterway_tunnel"))
        assertEquals(DarkStyle.Role.ROAD_HIGHWAY, DarkStyle.roleFor("highway-primary"))
        assertEquals(DarkStyle.Role.ROAD_MAJOR, DarkStyle.roleFor("road-street"))
        assertEquals(DarkStyle.Role.ROAD_MINOR, DarkStyle.roleFor("path-pedestrian"))
        assertEquals(DarkStyle.Role.BUILDING, DarkStyle.roleFor("building-top"))
        assertEquals(DarkStyle.Role.BOUNDARY, DarkStyle.roleFor("admin-boundary"))
        assertEquals(DarkStyle.Role.TEXT, DarkStyle.roleFor("place-label-city"))
        assertEquals(DarkStyle.Role.TRANSIT, DarkStyle.roleFor("rail-line"))
        // tanınmayan rol → null (qat toxunulmaz)
        assertNull(DarkStyle.roleFor("mystery-layer"))
    }

    @Test
    fun `paletteFor rolun oz rengini verir - halo ayridilir`() {
        // hər rol ÖZ dizayn rəngini alır (hesab YOX — palitra VAR)
        assertEquals("#12151D", DarkStyle.paletteFor(DarkStyle.Role.LAND, "background-color"))
        assertEquals("#0F1B26", DarkStyle.paletteFor(DarkStyle.Role.WATER, "fill-color"))
        // magistral minördən AÇIQDIR — yol iyerarxiyası görünür
        val minor = DarkStyle.PALETTE.getValue(DarkStyle.Role.ROAD_MINOR)
        val major = DarkStyle.PALETTE.getValue(DarkStyle.Role.ROAD_MAJOR)
        val highway = DarkStyle.PALETTE.getValue(DarkStyle.Role.ROAD_HIGHWAY)
        assertTrue(minor < major && major < highway)
        // mətn halosu öz tünd dəyərini alır
        assertEquals(DarkStyle.TEXT_HALO, DarkStyle.paletteFor(DarkStyle.Role.TEXT, "text-halo-color"))
        assertNotEquals(DarkStyle.TEXT_HALO, DarkStyle.paletteFor(DarkStyle.Role.TEXT, "text-color"))
    }

    @Test
    fun `derin goy palet qarasi mat-qara ve bozumtul DEYIL - indiqo tonu`() {
        // LAND tonu: kanallar ≥ 0x10 (mat qara yox) və GÖY üstünlüyü
        // (b > r — indiqo xarakteri; bozumtulda b ≈ r)
        val land = DarkStyle.PALETTE.getValue(DarkStyle.Role.LAND)
        val r = land.substring(1, 3).toInt(16)
        val g = land.substring(3, 5).toInt(16)
        val b = land.substring(5, 7).toInt(16)
        assertTrue("mat qara yox (kanallar ≥ 16)", r >= 16 && g >= 16 && b >= 16)
        assertTrue("açıq da deyil (kanallar ≤ 40)", r <= 40 && g <= 40 && b <= 40)
        assertTrue("indiqo tonu — göy qırmızıdan üstün", b > r)
    }

    @Test
    fun `grayify rolun paint rengini palitra ile evezleyir - alfa saxlanilir`() {
        val style = """
            {"version":8,"sources":{},"layers":[
              {"id":"background","type":"background","paint":{"background-color":"#0e0e0e"}},
              {"id":"water","type":"fill","paint":{"fill-color":"#123456","fill-opacity":0.8}},
              {"id":"road-street","type":"line","paint":{"line-color":"#2a2a2a","line-width":1.5}},
              {"id":"place-label","type":"symbol","paint":{"text-color":"#cccccc","text-halo-color":"#000000"}},
              {"id":"expr","type":"fill","paint":{"fill-color":["match",["get","t"],"#111111","#222222"]}}
            ]}
        """.trimIndent()
        val out = DarkStyle.grayify(style)
        // LAND fonu öz palitrasına keçdi
        assertTrue("background → LAND palitra", out.contains("#12151D"))
        // WATER öz palitrasına
        assertTrue("water → WATER palitra", out.contains("#0F1B26"))
        // yol — MAJOR qatmanı
        assertTrue("road-street → ROAD_MAJOR", out.contains("#39445E"))
        // mətn + halo ayrı-ayrı
        assertTrue("label → TEXT", out.contains("#C9D4E8"))
        assertTrue("halo → TEXT_HALO", out.contains("#0B0E15"))
        // IFADƏ massivi toxunulmaz
        assertTrue("ifadə saxlanılır", out.contains("match"))
        // non-color sahə saxlanılır
        assertTrue(out.contains("1.5"))
        // struktur etibarlı JSON
        assertTrue(out.startsWith("{") && out.endsWith("}"))
    }

    @Test
    fun `withAlpha orijinal alfa deyerini yeni rengin uzerine dasiyir`() {
        // α=1 → qısa hex
        assertEquals("#12151D", DarkStyle.withAlpha("#12151D", null))
        assertEquals("#12151D", DarkStyle.withAlpha("#12151D", 1f))
        // α<1 → rgba və α SAXLANILIR
        val rgba = DarkStyle.withAlpha("#12151D", 0.55f)
        assertTrue("rgba formatı: $rgba", rgba.startsWith("rgba("))
        assertTrue("alfa saxlanılır", rgba.endsWith("0.55)"))
    }

    @Test
    fun `DARK_SET bozumtuldur - mat qara yox`() {
        val land = c(MapPalette.DARK_SET.land)
        // Loop 39: tünd — amma MAT QARA DEYİL (bozumtul)
        assertTrue(luminance(land) < 0.06)
        assertTrue("mat qara olmamalı", luminance(land) > 0.008)
        // yollar torpaqdan açıq (ayrım görünür)
        val road = c(MapPalette.DARK_SET.roadLocal)
        assertTrue(luminance(road) > luminance(land))
    }

    // ═══════════ 2. Ayarlar/edit düymələri — dairə YOX, ikon AĞ ═══════════

    private fun repoDir(): File? {
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "android-app/app/src/main").isDirectory) d = d.parentFile
        return d
    }

    @Test
    fun `profilde ayarlar ve edit duymeleri daire yox ag ikondur`() {
        val dir = repoDir() ?: return
        val src = File(dir, "android-app/app/src/main/java/az/qoshul/app/features/profile/ProfileScreen.kt")
            .readText()
        // Loop 39 (sahib direktivi): dairə fon LƏĞV edildi
        assertTrue(
            "dairə fon olmamalıdır",
            !src.contains("background(Q.foreground.copy(alpha = 0.85f), CircleShape)"),
        )
        // ikon xətləri AĞ (hər iki düymə — redaktə + ayarlar; Loop 39:
        // Q.iconOnPhoto tokeni — U1 „rənglər Q-dan“ qaydası ilə)
        assertTrue(src.contains("Icons.Filled.Edit"))
        assertTrue(src.contains("Icons.Filled.Settings"))
        assertEquals(
            "iki ağ ikon tint",
            2,
            Regex("tint = Q\\.iconOnPhoto").findAll(src).count(),
        )
        // token ÖZÜ hər modda ağdır (Color.kt)
        val color = File(dir, "android-app/app/src/main/java/az/qoshul/app/core/theme/Color.kt").readText()
        assertTrue(color.contains("val iconOnPhoto = Color(0xFFFFFFFF)"))
    }

    // ═══════════ 3. ANLIQ DB — hər pəncərə açılışında canlı məlumat ═══════════

    @Test
    fun `appshell hər tab acilisinda serverden canli yenileyir`() {
        val dir = repoDir() ?: return
        val shell = File(dir, "android-app/app/src/main/java/az/qoshul/app/features/shell/AppShell.kt")
            .readText()
        // Loop 39: LaunchedEffect(index) → refreshFromServer (keş→canlı)
        assertTrue(shell.contains("LaunchedEffect(index)"))
        assertTrue(shell.contains("eng.sync.refreshFromServer()"))
    }

    @Test
    fun `cat tabi gorunerken 5s ile canli siyahi yenilenir`() {
        val dir = repoDir() ?: return
        val chats = File(dir, "android-app/app/src/main/java/az/qoshul/app/features/chats/ChatsScreen.kt")
            .readText()
        // Loop 39: siyahı poll (while true + 5000ms)
        assertTrue(chats.contains("while (true)"))
        assertTrue(chats.contains("chat.refreshConversations()"))
        assertTrue(chats.contains("delay(5000)"))
    }

    @Test
    fun `people dest-i bosalan kimi serverden yeniden cekilir`() {
        val dir = repoDir() ?: return
        val people = File(dir, "android-app/app/src/main/java/az/qoshul/app/features/people/PeopleScreen.kt")
            .readText()
        // Loop 39: avto-yeniləmə (bir dəfə — sonsuz dövr qorunması ilə)
        assertTrue(people.contains("autoReloaded"))
        assertTrue(people.contains("deck.isEmpty() && !loading && !autoReloaded"))
    }

    // ═══════════ 4. SQL 0030 — chat v4 (PERSONAL ≡ DM + chat_open) ═══════════

    @Test
    fun `0030 personal dm normallasdirmasi ve chat_open saxlayir`() {
        val dir = repoDir() ?: return
        val sqlFile = File(dir, "supabase/migrations/0030_chat_v4_personalkind_fix.sql")
        assertTrue("0030 mövcuddur", sqlFile.exists())
        val sql = sqlFile.readText()
        // KÖK DÜZƏLİŞ: 'PERSONAL' → 'DM' normallaşdırma (prod INVALID_KIND)
        assertTrue(sql.contains("case p_kind when 'PERSONAL' then 'DM'"))
        // chat_open (prod-da yox idi) — REAL id qaytarır
        assertTrue(sql.contains("FUNCTION public.chat_open(p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)"))
        assertTrue(sql.contains("'conversation_id'"))
        // chat_send: PERSONAL/DM hər ikisi qəbul olunur
        assertTrue(sql.contains("p_kind not in ('EVENT', 'DM', 'PERSONAL', 'GROUP')"))
        // idempotentlik (hər DB vəziyyətində təhlükəsiz)
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS public.conversations"))
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.chat_send"))
        assertTrue(sql.contains("CREATE OR REPLACE FUNCTION public.recontact_person"))
        // DISTINCT ON dedup (tarixçə üç qatından biri)
        assertTrue(sql.contains("distinct on (s.target_id)"))
        // reys qorunması (DM + EVENT/GROUP unikallıq)
        assertTrue(sql.contains("on conflict (dm_key) do nothing"))
        assertTrue(sql.contains("conversations_event_uidx"))
    }
}
