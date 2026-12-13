package az.qoshul.app

/*
 * ══════════════════════════════════════════════════════════════════════
 * LOOP 37 AUDİT TESTİ — sahib direktivi 2026-12-05 („Kompleks UI/UX
 * Yenilənməsi, Xətaların Həlledilməsi və Biznes Panelləri Spesifikasiyası“,
 * 6 bölmə + 2 texniki tələb). Mənbə-audit (Loop33 patterni): hər iddia
 * REAL fayl məzmununa toxunur — geriyə dönüş regressiyasını tutur.
 * ══════════════════════════════════════════════════════════════════════
 */

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class Loop37AuditTest {

    private fun repoDir(): File {
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "supabase/migrations").isDirectory) d = d.parentFile
        return d ?: File(".")
    }

    private fun src(rel: String) = File(repoDir(), rel).readText()

    private val main = "android-app/app/src/main/java/az/qoshul/app"

    // ── 1) Profil: şəxsiyyət testi kartı (1.1) + Bio (1.2) + „+“ ləğvi (2.1)
    //    + dil FlowRow (3.1) ──

    @Test
    fun `personaliyyet neticesi vahid kartda iyerarxiya ile gorsenir`() {
        val f = src("$main/features/profile/ProfileScreen.kt")
        // 1.1: vahid nəticə KARTI (banner+xam TraitBars qarışığı ləğv)
        assertTrue(f.contains("PersonalityResultCard"))
        assertTrue(f.contains("Şəxsiyyət testi — nəticə"))
        // 2.1: kənar „+“/şəkil cover düyməsi LƏĞV — artıq yoxdur
        assertFalse(f.contains("AddPhotoAlternate"))
        assertFalse(f.contains("coverPicker"))
    }

    @Test
    fun `bio redaktorda yazilir profilde gorunur`() {
        // 1.2: redaktor sahəsi + engine setBio + profil kartı
        val edit = src("$main/features/profile/ProfileEditScreen.kt")
        val profile = src("$main/features/profile/ProfileScreen.kt")
        val engine = src("$main/core/engine/AppEngine.kt")
        assertTrue(edit.contains("var bio by rememberSaveable"))
        assertTrue(edit.contains("engine.setBio(bio)"))
        assertTrue(edit.contains("280")) // simvol limiti
        // 2026-12-12 dizayn direktivi: bio HERO kartı daxilində italic
        assertTrue(profile.contains("st.bio.isNotBlank()"))
        assertTrue(profile.contains("FontStyle.Italic"))
        assertTrue(engine.contains("fun setBio("))
    }

    @Test
    fun `dil etiketleri FlowRow ile qatlanir`() {
        // 3.1: düz Row ləğv — FLEXBOX WRAP (FlowRow) + „Əlavə et“ həmişə görünən
        val f = src("$main/features/profile/ProfileEditScreen.kt")
        val section = f.substringAfter("Dillər", "")
        assertTrue(section.contains("FlowRow"))
        assertTrue(f.contains("FLEXBOX"))
        assertTrue(section.contains("Əlavə et"))
    }

    // ── 2) Cover 403 (2.2): 0019 idempotent RLS yenidən-təsdiqi ──

    @Test
    fun `storage siyaretleri idempotent teyid edir (v0.107)`() {
        val sql = src("supabase/migrations/0112_storage.sql")
        // öz-qovluq RLS siyasətləri — 5 bucket üzrə DO dövrü ilə
        // idempotent qurulur (drop if exists + create policy)
        for (b in listOf("avatars", "covers", "event-media", "snaps", "posts")) {
            assertTrue("bucket loop-da: $b", sql.contains("'$b'"))
        }
        assertTrue("idempotent DROP POLICY IF EXISTS",
            Regex("drop\\s+policy\\s+if\\s+exists", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("(storage.foldername(name))[1]",
            sql.contains("(storage.foldername(name))[1]"))
        assertTrue("auth.uid()::text", sql.contains("auth.uid()::text"))
        assertTrue("v0.107: username qovluğu da icazəli (media idarəetməsi)",
            sql.contains("public.my_username()"))
    }


    // ── 3) OSM + „Mərkəzə pin qoy“ (4.1) ──

    @Test
    fun `xerite secicisi OSM maplibre kanvasidir ve merkeze pin qoyur`() {
        val f = src("$main/core/ui/MapPicker.kt")
        // Google Maps LƏĞV — MapLibre (OSM) kanvası
        assertTrue(f.contains("MaplibreMap"))
        assertTrue(f.contains("MAP_STYLE_URL"))
        assertFalse(f.contains("GoogleMap"))
        // „Mərkəzə pin qoy“ funksiyası AKTİVDİR — kamera mərkəzindən oxunur
        assertTrue(f.contains("Mərkəzə pin qoy"))
        assertTrue(f.contains("cameraPosition.center"))
        // həm real, həm test (Robolectric) rejimində mövcuddur
        assertTrue(f.contains("robolectric"))
    }

    // ── 4) Kateqoriyalar + amenitylər (4.2) ──

    @Test
    fun `mekan ve tur qeydiyyatinda kateqoriyalar genislendirilib`() {
        val admin = src("$main/features/admin/AdminApplyScreen.kt")
        assertTrue(admin.contains("Otel / Qonaq evi"))
        assertTrue(admin.contains("İdman mərkəzi"))
        assertTrue(admin.contains("Təlim mərkəzi"))
        assertTrue(admin.contains("Klub / İcma məkanı"))
        // 16 amenity çipi
        assertTrue(admin.contains("Kredit kartı ilə ödəniş"))
        assertTrue(admin.contains("Karaoke"))
        assertTrue(admin.contains("Nərgilə / Hookah"))
        assertTrue(admin.contains("24 saat açıq"))

        val tour = src("$main/features/tours/TourCompanyPanelScreen.kt")
        assertTrue(tour.contains("Dəniz / Sahil turları"))
        assertTrue(tour.contains("Qış turları"))
        assertTrue(tour.contains("Uşaq / Ailəvi turlar"))
        // tur qeydiyyatında ALT-KATEGORİYA
        assertTrue(tour.contains("Alt-kateqoriya seç"))
    }

    // ── 5) Biznes panelləri: cover + status paylaşımları (4.3) ──

    @Test
    fun `her iki biznes panelinde profil cover ve status paylasimlari var`() {
        val tour = src("$main/features/tours/TourCompanyPanelScreen.kt")
        assertTrue(tour.contains("OperatorProfileTab"))
        assertTrue(tour.contains("Status paylaşımları"))
        assertTrue(tour.contains("tourSetCompanyCover"))
        assertTrue(tour.contains("businessPostStatus(\"TOUR\""))

        val admin = src("$main/features/admin/AdminPanelScreen.kt")
        assertTrue(admin.contains("VenueStatusTab"))
        assertTrue(admin.contains("adminSetVenueCover"))
        assertTrue(admin.contains("businessPostStatus(\"VENUE\""))

        // iştirakçı tərəfində görünüş: məkan + tur detallarında
        val venue = src("$main/features/venues/VenueDetailScreen.kt")
        assertTrue(venue.contains("Məkan statusları"))
        val tourDetail = src("$main/features/tours/TourDetailScreen.kt")
        assertTrue(tourDetail.contains("Şirkət statusları"))
    }

    // ── 6) Ana səhifə: dinamik başlıq (5.2) + axtarışa tur/məkan (5.3) ──

    @Test
    fun `basliq dinamikdir istifadecive gore deyisir`() {
        val f = src("$main/features/shell/AppShell.kt")
        assertTrue(f.contains("headerGreeting"))
        assertTrue(f.contains("Səhər xeyir"))
        assertTrue(f.contains("Axşam xeyir"))
        // interaktiv element: klik → Profil
        assertTrue(f.contains("onOpenProfile"))
    }

    @Test
    fun `tedbirler axtarisinda tur ve mekan zengin kartlarla gorsenir`() {
        val f = src("$main/features/events/EventsScreen.kt")
        assertTrue(f.contains("TourResultCard"))
        assertTrue(f.contains("VenueResultCard"))
        assertTrue(f.contains("srch-tour-"))
        assertTrue(f.contains("srch-venue-"))
        // nəticə başlıqları
        assertTrue(f.contains("title = \"Turlar\""))
        assertTrue(f.contains("title = \"Məkanlar\""))
    }

    // ── 7) Yarat → Tur xüsusi axını (6.1 + 6.2) ──

    @Test
    fun `yarat ekraninda Tur kategoriyasi xususi axina yonlendirir`() {
        val f = src("$main/features/events/CreateFinishSheets.kt")
        assertTrue(f.contains("listOf(\"Tur\") + engine.dataSource.allCategories"))
        assertTrue(f.contains("onOpenTourFlow"))
        assertTrue(f.contains("xüsusi interfeys"))
        // MainActivity wiring
        val main = src("$main/MainActivity.kt")
        assertTrue(main.contains("Route.TourCompany"))
    }

    @Test
    fun `tur xususi parametrleri avtobus oturacaq marsrut dayanacaq`() {
        // 6.2: model + yaradıcı formu + iştirakçı vizualı
        val model = src("$main/core/model/Tour.kt")
        assertTrue(model.contains("busType"))
        assertTrue(model.contains("seatCount"))
        assertTrue(model.contains("routeStops"))
        assertTrue(model.contains("TourStop"))
        assertTrue(model.contains("seatFillPct"))

        val panel = src("$main/features/tours/TourCompanyPanelScreen.kt")
        assertTrue(panel.contains("Avtobus növü"))
        assertTrue(panel.contains("Oturacaq sayı"))
        assertTrue(panel.contains("Marşrut dayanacaqları"))
        assertTrue(panel.contains("busTypeOptions"))

        val detail = src("$main/features/tours/TourDetailScreen.kt")
        // iştirakçı vizual qrafiki: nəqliyyat kartı + marşrut TIMELAYNI
        assertTrue(detail.contains("Nəqliyyat"))
        assertTrue(detail.contains("oturacaq"))
        assertTrue(detail.contains("RouteTimeline"))
        assertTrue(detail.contains("Marşrut və dayanacaqlar"))
    }

    // ── 8) Texniki tələblər: çat crash (T1) + tablar (T2) ──

    @Test
    fun `chat acilisi tam mudafie olunub crash veziyyeti yoxdur`() {
        val f = src("$main/core/engine/AppEngine.kt")
        // açılış korpusu runCatching ilə əhatəli — loading hər halda söndürülür
        assertTrue(f.contains("T1 (Loop 37"))
        val openBlock = f.substringAfter("fun openConversation(", "")
            .substringBefore("fun closeConversation")
        assertTrue(openBlock.contains("runCatching"))
    }

    @Test
    fun `söhbətlər tabları ve oxunmamış badge`() {
        val f = src("$main/features/chats/ChatsScreen.kt")
        assertTrue(f.contains("ChatTabPill"))
        assertTrue(f.contains("\"Hamısı\""))
        assertTrue(f.contains("\"Şəxsi\""))
        assertTrue(f.contains("\"Qruplar\""))
        // tab filtri siyahıya tətbiq olunur
        assertTrue(f.contains("shownConvs"))
        // oxunmamış badge hər tabda
        assertTrue(f.contains("dmUnread"))
        assertTrue(f.contains("grpUnread"))
    }

    // ── 9) Regressiya: literal ${'$'}{...} interpolasiya bug-ları təmizlənib ──

    @Test
    fun `engine-de xam literal interpolasiya qaligi yoxdur`() {
        val f = src("$main/core/engine/AppEngine.kt")
        // Loop 33-də TourFeedCard-da tapılan eyni bug — 24 yer idi, hamısı düzəldi
        assertFalse("literal ${'$'}{...} qalığı var", f.contains("\${'\$'}{"))
    }

    // ── 10) Versiya ──

    // Green Campus spec (2026-12-12): köhnə direktiv ləğv edildi — bu audit testi yeni davranışa uyğun yenidən yazılacaq.
}
