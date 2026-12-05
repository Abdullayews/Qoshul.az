package az.qoshul.app

import az.qoshul.app.core.theme.MapPalette
import az.qoshul.app.features.map.DarkStyle
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.pow

/**
 * Loop 39 (sahib direktivi 2026-12-05) testləri:
 *  1. XƏRİTƏ „BOZUMTUL TÜND“: DarkStyle transformu — mat qara YOX (işıqlılıq
 *     döşəməsi), yolların torpaqdan ayrımı QORUNUR, doyma azalır, alfa
 *     toxunulmaz; MapPalette DARK_SET bozumtul (mat qara deyil).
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

    // ═══════════ 1. DarkStyle — BOZUMTUL TÜND transformu ═══════════

    @Test
    fun `transformColor mat qarani bozumtul tunde cevirir - isiglig döseme`() {
        // OpenFreeMap dark torpağı #0e0e0e (mat qara) → bozumtul tünd:
        // kanal dəyərləri qalxır (rgb ≥ 40), amma AÇIQ da olmur (≤ 140)
        val out = DarkStyle.transformColor("#0e0e0e")
        assertTrue("rəng formatı saxlanılır", DarkStyle.looksLikeColor(out))
        assertTrue(out.startsWith("#"))
        val mm = Regex("^#([0-9a-f]{2})([0-9a-f]{2})([0-9a-f]{2})$").find(out)
        assertTrue("6-liq hex qayıtmalı: $out", mm != null)
        val r = mm!!.groupValues[1].toInt(16)
        val g = mm.groupValues[2].toInt(16)
        val b = mm.groupValues[3].toInt(16)
        assertTrue("mat qara qalmamalı (kanallar ≥ 40): $out", r >= 40 && g >= 40 && b >= 40)
        assertTrue("açıq da olmamalı (kanallar ≤ 140): $out", r <= 140 && g <= 140 && b <= 140)
    }

    @Test
    fun `transformColor yollarin torpaqdan ayrimini qoruyur - sira saxlanilir`() {
        // road (#2a2a2a) land-dən (#0e0e0e) AÇIQDIR → transformdan SONRA da
        // açıq qalmalıdır (flattening YOX — yollar görünməyə davam edir)
        val land = DarkStyle.transformColor("#0e0e0e")
        val road = DarkStyle.transformColor("#2a2a2a")
        val lm = Regex("#([0-9a-f]{2})([0-9a-f]{2})([0-9a-f]{2})").find(land)!!
        val rm = Regex("#([0-9a-f]{2})([0-9a-f]{2})([0-9a-f]{2})").find(road)!!
        val lSum = lm.groupValues.drop(1).sumOf { it.toInt(16) }
        val rSum = rm.groupValues.drop(1).sumOf { it.toInt(16) }
        assertTrue("yol torpaqdan açıq qalmalı: $road vs $land", rSum > lSum)
    }

    @Test
    fun `transformColor doymani azaldir - bozumtul dil`() {
        // kəskin doyğun rəng (canlı yaşıl #00c853, HSL S=1.0) → doyma azalmış ton
        val out = DarkStyle.transformColor("#00c853")
        val mm = Regex("^#([0-9a-f]{2})([0-9a-f]{2})([0-9a-f]{2})$").find(out)
        assertTrue("hex qayıtmalı: $out", mm != null)
        val r = mm!!.groupValues[1].toInt(16); val g = mm.groupValues[2].toInt(16)
        val b = mm.groupValues[3].toInt(16)
        val before = DarkStyle.rgbToHsl(0x00, 0xc8, 0x53)[1]
        val after = DarkStyle.rgbToHsl(r, g, b)[1]
        assertTrue("başlanğıc doyma ~1.0 olmalı", before > 0.99f)
        assertTrue(
            "doyma azalmalı (HSL S: $before → $after)",
            after < 0.7f,
        )
    }

    @Test
    fun `transformColor alfa toxunmur ve taninmayan format deyismez`() {
        // rgba alfa saxlanılır
        val rgba = DarkStyle.transformColor("rgba(14, 14, 14, 0.55)")
        assertTrue("rgba formatı qalır: $rgba", rgba.startsWith("rgba("))
        assertTrue("alfa saxlanılır", rgba.endsWith("0.55)"))
        // tanınmayan sətir olduğu kimi qayıdır
        assertEquals("interpolate", DarkStyle.transformColor("interpolate"))
        assertEquals("#zz", DarkStyle.transformColor("#zz"))
    }

    @Test
    fun `grayify stil JSON-inin yalniz paint renglerini cevirir`() {
        val style = """
            {"version":8,"sources":{},"layers":[
              {"id":"bg","type":"background","paint":{"background-color":"#0e0e0e"}},
              {"id":"road","type":"line","paint":{"line-color":"#2a2a2a","line-width":1.5}},
              {"id":"expr","type":"fill","paint":{"fill-color":["match",["get","t"],"#111111","#222222"]}}
            ]}
        """.trimIndent()
        val out = DarkStyle.grayify(style)
        // bozumtul dəyişim baş verdi
        assertNotEquals(style, out)
        // paint rəngi transform olundu (mat qara qalmadı)
        assertTrue("bg rəngi dəyişməli", !out.contains("#0e0e0e"))
        // IFADƏ massivi toxunulmaz (massiv içindəki rənglər skip — sadəlik)
        assertTrue("ifadə massivi saxlanılır", out.contains("match"))
        // non-color sahə (line-width) saxlanılır
        assertTrue(out.contains("\"line-width\":1.5"))
        // stil strukturu etibarlı JSON qalır
        assertTrue(out.startsWith("{") && out.endsWith("}"))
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
        var d = File(System.getProperty("user.dir"))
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
        assertTrue(shell.contains("engine.refreshFromServer()"))
    }

    @Test
    fun `cat tabi gorunerken 5s ile canli siyahi yenilenir`() {
        val dir = repoDir() ?: return
        val chats = File(dir, "android-app/app/src/main/java/az/qoshul/app/features/chats/ChatsScreen.kt")
            .readText()
        // Loop 39: siyahı poll (while true + 5000ms)
        assertTrue(chats.contains("while (true)"))
        assertTrue(chats.contains("engine.refreshConversations()"))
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
