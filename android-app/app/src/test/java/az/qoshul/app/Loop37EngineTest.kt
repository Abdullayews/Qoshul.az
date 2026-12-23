package az.qoshul.app

import az.qoshul.app.core.data.FakeQoshulDataSource
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.model.TourOperator
import az.qoshul.app.core.model.TourStop
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Loop 37 (sahib direktivi 2026-12-05) — FUNKSİONAL testlər:
 *  - Bio (1.2): setBio → state + server intent;
 *  - Biznes panelləri (4.3): status paylaşımları + profil/cover redaktəsi;
 *  - Tur xüsusi axını (6.2): avtobus növü, oturacaq sayı, marşrut
 *    dayanacaqları + vizual doluluq törəmələri;
 *  - Regressiya: tur/merhəle ID-ləri unikaldır (24 literal-interpolasiya
 *    bug-ının birbaşa nəticəsi).
 */
class Loop37EngineTest {

    private fun engine() = EngineGraph(dataSource = FakeQoshulDataSource)

    private fun activeOperator(e: EngineGraph): TourOperator {
        val op = TourOperator(
            id = "op-37", companyName = "Xəzər Travel", phone = "+99450",
            email = "t@t.az", category = "Gəzinti turları", lat = 40.4, lng = 49.8,
            address = "Bakı", submittedAt = e.now(),
        )
        e.tour.submitTourOperatorApplication(op)
        assertTrue(e.tour.tourOperatorVerifyCode(op.verifyCode))
        e.tour.setTourPin("2468")
        return op
    }

    // ── 1.2: Bio ──

    @Test
    fun `setBio state-i yenileyir ve 280 simvola kirxir`() {
        val e = engine()
        e.profile.setBio("Dağlara çıxmağı, qəhvə və səyahəti sevirəm.")
        assertEquals(
            "Dağlara çıxmağı, qəhvə və səyahəti sevirəm.",
            e.state.value.bio,
        )
        // limit: 300 simvolluq mətn 280-də kəsilir
        e.profile.setBio("x".repeat(300))
        assertEquals(280, e.state.value.bio.length)
        // boş bio = boş string state (kart gizlənir)
        e.profile.setBio("   ")
        assertTrue(e.state.value.bio.isEmpty())
    }

    // ── 4.3: Biznes status paylaşımları + profil redaktəsi ──

    @Test
    fun `mekan status paylasimi yaradir ve scope-a gore filtrelenir`() {
        val e = engine()
        // məkan admini olmadan paylaşılmır (müdafiə)
        e.admin.businessPostStatus("VENUE", "Bu həftə sonu canlı musiqi!")
        assertTrue(e.admin.businessStatusPosts("VENUE").isEmpty())

        // məkan müraciəti → aktiv
        val app = az.qoshul.app.core.model.AdminApplication(
            id = "admin-37", venueName = "Nurgül Lounge", phone = "+99450",
            email = "i@mekan.az", category = "Lounge", subcategory = "Rooftop",
            lat = 40.4, lng = 49.8, address = "Bakı", capacity = 80, sizeSqm = 240,
            hours = "10:00 – 23:00", features = listOf("Wi-Fi"), photos = emptyList(),
            submittedAt = e.now(),
        )
        e.admin.submitAdminApplication(app)
        assertTrue(e.admin.adminVerifyCode(app.verifyCode))

        e.admin.businessPostStatus("VENUE", "Bu həftə sonu canlı musiqi!")
        e.admin.businessPostStatus("VENUE", "Zal təmirə bağlıdır.")
        val posts = e.admin.businessStatusPosts("VENUE")
        assertEquals(2, posts.size)
        // ən yeni birinci (prepend) + müəllif məkan adıdır
        assertEquals("Zal təmirə bağlıdır.", posts.first().text)
        assertEquals("Nurgül Lounge", posts.first().author)
        // TOUR scope-na sızmır
        assertTrue(e.admin.businessStatusPosts("TOUR").isEmpty())
        // boş mətn paylaşılmır
        e.admin.businessPostStatus("VENUE", "   ")
        assertEquals(2, e.admin.businessStatusPosts("VENUE").size)
        // state-də də görünür (AppUiState.businessStatusPosts)
        assertEquals(2, e.state.value.businessStatusPosts.size)
    }

    @Test
    fun `tur operatoru profilini ve coverini panelden redakte eder`() {
        val e = engine()
        val op = activeOperator(e)
        e.tour.tourOperatorUpdate(
            phone = "+99455", email = "yeni@tur.az", category = "Dağ turları",
            subcategory = "Kamp / Düşərgə", address = "Şəki", fleetSize = "4 minibus",
        )
        e.tour.tourSetCompanyCover("https://supabase.qoshul.com/storage/v1/object/public/covers/u1/cover-1.jpg")
        val st = e.state.value.tourOperator
        assertNotNull(st)
        assertEquals("+99455", st!!.phone)
        assertEquals("yeni@tur.az", st.email)
        assertEquals("Dağ turları", st.category)
        assertEquals("Kamp / Düşərgə", st.subcategory)
        assertEquals("Şəki", st.address)
        assertEquals("4 minibus", st.fleetSize)
        assertTrue(st.coverUrl.contains("covers/"))
    }

    // ── 6.2: Tur xüsusi parametrləri ──

    @Test
    fun `tur avtobus oturacaq ve marsrut dayanaqlari ile yaranir`() {
        val e = engine()
        activeOperator(e)
        val stops = listOf(
            TourStop(id = "stop-1", time = "07:30", name = "Gəncə avtovağzalı"),
            TourStop(id = "stop-2", time = "09:30", name = "Şəki, Xan sarayı"),
            TourStop(id = "stop-3", time = "12:00", name = "Kiş meydanı"),
        )
        val t = e.tour.tourCreate(
            title = "Şəki-Qəbələ turu", category = "Tarixi-kultural",
            description = "2 günlük gəzinti", priceAzn = 90, depositAzn = 20,
            capacity = 3, startDate = "Noy 30",
            epochDay = e.today().toEpochDay().toInt() + 5,
            time = "07:00", startPoint = "Bakı", lat = 40.4, lng = 49.8,
            phone = "+99450", whatsapp = "99450",
            busType = "Midibüs (25-35)", seatCount = 28, routeStops = stops,
        )
        assertNotNull(t)
        val tour = e.state.value.tours.first { it.id == t!!.id }
        assertEquals("Midibüs (25-35)", tour.busType)
        assertEquals(28, tour.seatCount)
        assertEquals(3, tour.routeStops.size)
        assertEquals("Gəncə avtovağzalı", tour.routeStops.first().name)
        // vizual doluluq törəmələri
        assertEquals(0, tour.seatFillPct)
        // iştirakçı qoşulanda doluluq artır
        e.tour.tourJoin(tour.id)
        assertEquals(1, e.state.value.tours.first { it.id == tour.id }.participants)
        assertEquals(
            3, // 1*100/28 = 3%
            e.state.value.tours.first { it.id == tour.id }.seatFillPct,
        )
    }

    // ── Regressiya: ID unikallığı (literal ${'$'}{...} bug-ının düzəlişi) ──

    @Test
    fun `tur ve merhele ID-leri unikal ve normal formatlidir`() {
        val e = engine()
        activeOperator(e)
        val day = e.today().toEpochDay().toInt() + 3
        val t1 = e.tour.tourCreate(
            title = "Birinci", category = "Gəzinti turları", description = "d",
            priceAzn = 0, depositAzn = 0, capacity = 5, startDate = "Dek 1",
            epochDay = day, time = "09:00", startPoint = "Bakı",
            lat = 40.4, lng = 49.8, phone = "+99450", whatsapp = "99450",
        )
        val t2 = e.tour.tourCreate(
            title = "İkinci", category = "Gəzinti turları", description = "d",
            priceAzn = 0, depositAzn = 0, capacity = 5, startDate = "Dek 1",
            epochDay = day, time = "09:00", startPoint = "Bakı",
            lat = 40.4, lng = 49.8, phone = "+99450", whatsapp = "99450",
        )
        assertNotNull(t1)
        assertNotNull(t2)
        // ID-lər FƏRLİDİR (əvvəl hər ikisi eyni literal „tour-${…}“ idi)
        assertTrue(t1!!.id != t2!!.id)
        assertTrue(t1.id.startsWith("tour-"))
        assertFalseHasLiteralDollar(t1.id)

        // mərhələ ID-ləri də normal
        val s1 = e.tour.tourAddStage(
            tourId = t1.id, title = "Toplanış", kind = az.qoshul.app.core.model.TourStageKind.MEETUP,
            epochDay = day, time = "09:00", location = "Bakı", lat = 40.4, lng = 49.8,
            durationMin = 30, stageCapacity = 0,
        )
        val s2 = e.tour.tourAddStage(
            tourId = t1.id, title = "Fasilə", kind = az.qoshul.app.core.model.TourStageKind.BREAK,
            epochDay = day, time = "12:00", location = "Yol üstü", lat = 40.4, lng = 49.8,
            durationMin = 45, stageCapacity = 0,
        )
        assertNotNull(s1)
        assertNotNull(s2)
        assertTrue(s1!!.id != s2!!.id)
        assertFalseHasLiteralDollar(s1.id)
    }

    /** ID-də xam „${…}“ literal qalığı olmamalıdır. */
    private fun assertFalseHasLiteralDollar(id: String) {
        assertTrue(
            "ID-də literal $ qalığı: $id",
            !id.contains("$") || !id.contains("{"),
        )
    }
}
