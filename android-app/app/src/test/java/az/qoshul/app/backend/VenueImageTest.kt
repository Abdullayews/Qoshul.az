package az.qoshul.app.backend

import az.qoshul.app.core.backend.SupabaseSync
import az.qoshul.app.core.backend.SyncEvent
import az.qoshul.app.core.data.FakeQoshulDataSource
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.model.Partner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D-177/D-178 (ikinci dalğa): venue şəkli və rəy testləri.
 *  • Partner.imageUrl nullable (image_url tam URL; NULL → kateqoriya placeholder)
 *  • fallback `image ?: "friends"` SİLİNDİ — kateqoriya açarına düşür
 *  • rəy UI → add_venue_review; bir məkana bir rəy
 *  • readVenueSlots boş → RezerveSheet fallback saat siyahısı YOXDUR
 */
class VenueImageTest {

    private fun engine() = EngineGraph(dataSource = FakeQoshulDataSource)

    @Test fun `Partner imageUrl nullable default null`() {
        val p = Partner(
            id = "vX", name = "X", category = "İdman", address = "", city = "Bakı",
            hours = "", image = "padel", lat = 0.0, lng = 0.0,
        )
        assertEquals(null, p.imageUrl)
    }

    @Test fun `kateqoriya açarı fallback friends sabiti deyil`() {
        // D-177: Taxonomy.imageKeyForCategory — qrupa görə; „friends“ yalnız
        // qeyri-uyğun qruplarda (Səyahət və digər) görünür
        val t = az.qoshul.app.core.data.Taxonomy
        assertEquals("padel", t.imageKeyForCategory("Futbol"))       // İdman
        assertEquals("coffee", t.imageKeyForCategory("Qəhvə"))       // Yemək və içki
        // Kino "Mədəniyyət" qrupundadır → FRIENDS (tech YOX)
        assertEquals("friends", t.imageKeyForCategory("Kino"))
        assertEquals("friends", t.imageKeyForCategory("Naməlum"))    // fallback qrupu
    }

    @Test fun `reader-də sabit friends fallback silinib (grep-paritet)`() {
        val src = java.io.File(
            "src/main/java/az/qoshul/app/core/backend/SupabaseReader.kt",
        ).readText()
        assertFalse(src.contains("""?: "friends""""))
    }

    @Test fun `AddVenueReviewIntent add_venue_review RPC-sinə xəritələnir`() {
        val call = SupabaseSync.mapEvent(
            SyncEvent.AddVenueReviewIntent("v1", 5, "Əla meydanlar"),
        )
        require(call != null)
        assertEquals("add_venue_review", call.fn)
        assertTrue(call.params.containsKey("p_venue_id"))
        assertTrue(call.params.containsKey("p_stars"))
        assertTrue(call.params.containsKey("p_body"))
    }

    @Test fun `addVenueReview validasiya və tək-rəy qaydası`() {
        val e = engine()
        // ulduz aralığı xarici → rədd
        assertFalse(e.venue.addVenueReview("v1", 0, "x"))
        assertFalse(e.venue.addVenueReview("v1", 6, "x"))
        // birinci rəy → qəbul, ikinci → rədd (server myVenueReviews-dən gəlir)
        assertTrue(e.venue.addVenueReview("v1", 4, "Yaxşı"))
        assertFalse(e.venue.addVenueReview("v1", 5, "İkinci"))
        assertTrue(e.venue.venueReviewedByMe("v1"))
        assertFalse(e.venue.venueReviewedByMe("v2"))
    }

    @Test fun `slot siyahısı boş olanda fallback siyahı YOXDUR (engine səviyyəsi)`() {
        val e = engine()
        // ServerDataSource boş slot xəritəsi ilə → venueSlots BOŞ qayıdır
        // (əvvəl uydurma 09:00-21:00 toru yox idi, UI-da da EmptyState var)
        val slots = e.venue.venueSlots("naməlum-venue")
        assertTrue(slots.isEmpty())
    }

    @Test fun `0004+0001 migration server-avtoritet RPC-ləri (SQL mətn paritesi)`() {
        // Təməl zənciri: cədvəllər 0001-də, RPC-lər 0004-də (public sxem)
        fun m(name: String): String = sequenceOf(
            java.io.File("supabase/migrations/$name"),
            java.io.File("../../supabase/migrations/$name"),
            java.io.File("../../../supabase/migrations/$name"),
        ).firstOrNull { it.exists() }?.readText()
            ?: error("$name tapılmadı (repo kökünü axtar)")
        val fns = m("0004_functions.sql")
        val schema = m("0001_schema.sql")
        // D-200: 0004 tarixi mənbədir (fn_ adları ilə); yeni adlar 0009 RENAME-də.
        // Burada hər ikisi yoxlanılır: tarixi tərif + 0009-dakı yeni ad.
        val m9 = m("0009_rename_rpc_and_columns.sql")
        assertTrue("venues.image_url sütunu", schema.contains("image_url text"))
        assertTrue("assistant_reply (0004, tarixi)", fns.contains("public.fn_assistant_reply"))
        assertTrue("recommend_events (0004, tarixi)", fns.contains("public.fn_recommend_events"))
        assertTrue("request_friend (0004, tarixi)", fns.contains("public.fn_request_friend"))
        assertTrue("respond_friend (0004, tarixi)", fns.contains("public.fn_respond_friend"))
        assertTrue("add_venue_review (0004, tarixi)", fns.contains("public.fn_add_venue_review"))
        assertTrue("read_swipes (0004, tarixi)", fns.contains("public.fn_read_swipes"))
        // D-200: yeni adlar (fel_isim, prefiks YOX)
        assertTrue("D-200 assistant_reply rename", m9.contains("RENAME TO assistant_reply;"))
        assertTrue("D-200 read_swipes rename", m9.contains("RENAME TO read_swipes;"))
    }

    @Test fun `0001+0003 login-profil bərpası + xəritə koordinatı (SQL mətn paritesi)`() {
        fun m(name: String): String = sequenceOf(
            java.io.File("supabase/migrations/$name"),
            java.io.File("../../supabase/migrations/$name"),
            java.io.File("../../../supabase/migrations/$name"),
        ).firstOrNull { it.exists() }?.readText()
            ?: error("$name tapılmadı (repo kökünü axtar)")
        val schema = m("0001_schema.sql")
        val views = m("0003_views.sql")
        // D-180 (1): trigger INSERT+UPDATE — login-də profil bərpası
        assertTrue(schema.contains(
            "AFTER INSERT OR UPDATE OF raw_user_meta_data, email ON auth.users"))
        // D-180 (1): ad boşdursa metadata-dan doldurulur (klient win qorunur)
        assertTrue(schema.contains("case when btrim(first_name) = ''"))
        // D-180 (3): bir dəfəlik bərpa (0013) tarixdə icra olunub — təməl
        // zəncirində yalnız QURUM qalır: INSERT+UPDATE trigger + metadata doldurma
        assertTrue(schema.contains("raw_user_meta_data"))
        // D-180 (4): profile_cards view — yuvarlaqlaşdırılmış koordinat
        // (schema-qualified extensions.st_* — SECURITY pin-i ilə uyğun)
        assertTrue(views.contains("round((extensions.st_y((last_location)::extensions.geometry))::numeric, 2)"))
        assertTrue(views.contains("round((extensions.st_x((last_location)::extensions.geometry))::numeric, 2)"))
        // privacy: OFF → null; ROL I (dəqiq koordinat YOX) qorunur
        assertTrue(views.contains("WHEN ((map_visibility = 'OFF'::text) OR (last_location IS NULL))"))
    }

    @Test fun `0014 migration maraq FK guard (SQL mətn paritesi)`() {
        val sql = sequenceOf(
            java.io.File("supabase/migrations/0004_functions.sql"),
            java.io.File("../../supabase/migrations/0004_functions.sql"),
            java.io.File("../../../supabase/migrations/0004_functions.sql"),
        ).firstOrNull { it.exists() }?.readText()
            ?: error("0004 migration faylı tapılmadı (repo kökünü axtar)")
        // D-181: insert yalnız categories-də MÖVCUD slüqlarla (join filtri)
        assertTrue(sql.contains("join public.categories c on c.slug = ui.category_slug"))
        // zərərli tarixi qalıqların təmizliyi
        assertTrue(sql.contains("delete from public.user_interests where profile_id = me"))
        // zərərli slüq artıq əməliyyatı partlatmır — FK guard filtri buna görədir
    }
}

