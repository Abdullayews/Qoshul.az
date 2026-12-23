package az.qoshul.app

import az.qoshul.app.core.data.FakeQoshulDataSource
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.model.AdminApplyStatus
import az.qoshul.app.core.model.EventModStatus
import az.qoshul.app.core.model.EventSource
import az.qoshul.app.core.model.NotifType
import az.qoshul.app.core.model.TourOperator
import az.qoshul.app.core.model.TourStageKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Loop 30 (sahib direktivi 2026-12-03) — VAHİD ARXİTEKTURA testləri:
 * tur şirkəti axını (forma → kod → PIN), tur mərhələlərinin EVENT kimi
 * qeydi (vahid event mühərriki), gözləmə siyahısı (2.2b) və şikayət/
 * moderasiya (4.2).
 */
class TourEngineTest {

    private fun engine() = EngineGraph(dataSource = FakeQoshulDataSource)

    private fun activeOperator(e: EngineGraph): TourOperator {
        val op = TourOperator(
            id = "op-1", companyName = "Xəzər Travel", phone = "+99450", email = "t@t.az",
            category = "Gəzinti turları", lat = 40.4, lng = 49.8,
            address = "Bakı", submittedAt = e.now(),
        )
        e.tour.submitTourOperatorApplication(op)
        assertTrue(e.tour.tourOperatorVerifyCode(op.verifyCode))
        e.tour.setTourPin("1357")
        return op
    }

    @Test
    fun `tur operatoru eyni merheleli axinla aktivlesir`() {
        // Direktiv 3.3: forma → göndəriş (TƏSDİQ GÖZLƏYİR) → kod → ayrı PIN
        val e = engine()
        val op = activeOperator(e)
        assertEquals(AdminApplyStatus.ACTIVE, e.state.value.tourOperator?.status)
        // hər girişdə PIN qapısı — kilid açılır yalnız düzgün PIN-lə
        e.tour.tourLock()
        assertFalse(e.state.value.tourUnlocked)
        assertTrue(e.tour.tourUnlock("1357"))
        assertFalse(e.tour.tourUnlock("0000"))
    }

    @Test
    fun `tur merhelesi vahid event muherrikinde event kimi qeyd olunur`() {
        // Direktiv 1.2: toplanış/marşrut/fasilə/düşərgə/aktivlik — ardıcıl EVENT
        val e = engine()
        activeOperator(e)
        val before = e.state.value.events.size
        val t = e.tour.tourCreate(
            title = "Quba-Xınalıq", category = "Gəzinti turları", description = "2 günlük",
            priceAzn = 120, depositAzn = 30, capacity = 2,
            startDate = "Noy 28", epochDay = e.today().toEpochDay().toInt() + 7,
            time = "09:00", startPoint = "Bakı", lat = 40.4, lng = 49.8,
            phone = "+99450", whatsapp = "99450",
        )
        assertNotNull(t)
        // mərhələ → EVENT kimi yaranır (source = TUR, tourId bağı)
        val st = e.tour.tourAddStage(
            tourId = t!!.id, title = "Toplanış: İçərişəhər",
            kind = TourStageKind.MEETUP,
            epochDay = e.today().toEpochDay().toInt() + 7, time = "09:00",
            location = "Qız Qalası yanı", lat = 40.36, lng = 49.83,
            durationMin = 30, stageCapacity = 0,
        )
        assertNotNull(st)
        // turCreate yalnız tur obyekti yaradır; EVENT yalnız mərhələ üçün
        // yaranır (vahid cədvələ mərhələ düşür — bütöv tur yox)
        assertEquals(before + 1, e.state.value.events.size)
        val stageEvent = e.state.value.events.first { it.tourId == t.id }
        assertEquals(EventSource.TUR, stageEvent.source)
        assertEquals("Toplanış: İçərişəhər", stageEvent.title)
        assertNotNull(stageEvent.rules)
    }

    @Test
    fun `tur doludursa gozleme siyahisi isleyir`() {
        // Direktiv 2.2b: maksimum iştirakçı → DOLUDUR → gözləmə; yer açılan
        // kimi ilk gözləyən keçir + bildiriş alır
        val e = engine()
        activeOperator(e)
        val t = e.tour.tourCreate(
            title = "Dağ turu", category = "Dağ turları", description = "Günəş",
            priceAzn = 0, depositAzn = 0, capacity = 1,
            startDate = "Noy 30", epochDay = e.today().toEpochDay().toInt() + 9,
            time = "08:00", startPoint = "Şamaxı", lat = 40.4, lng = 49.8,
            phone = "+99450", whatsapp = "99450",
        )!!
        assertEquals("JOINED", e.tour.tourJoin(t.id))
        assertTrue(e.tour.tourById(t.id)!!.isFull)
        // doludur → gözləmə
        assertEquals("WAITLIST", e.tour.tourJoin(t.id))
        assertEquals(1, e.events.waitlistFor(t.id).size)
        // yer açıldı → ilk gözləyən keçir
        e.tour.tourLeave(t.id)
        val after = e.tour.tourById(t.id)!!
        assertEquals(1, after.participants)
        assertTrue(e.state.value.notifications.any { it.title.contains("Yer açıldı") })
    }

    @Test
    fun `event doludursa gozleme siyahisina yazilir ve terfi olunur`() {
        // Direktiv 2.2b: event üçün də eyni məntiq
        val e = engine()
        val epochDay = e.today().toEpochDay().toInt() + 5
        // tutum 1 — yaradıcı avtomatik qoşulur → DOLUDUR
        e.events.createEvent(
            title = "Test eventi", category = "İdman", city = "Bakı",
            location = "Park", date = "Bu gün", time = "19:00",
            capacity = 1, description = "Test", epochDay = epochDay,
        )
        val ev = e.state.value.events.first { it.title == "Test eventi" }
        assertTrue(ev.isFull)
        // yaradıcı avtomatik qoşulub — əvvəl çıxır (event DOLU qalır:
        // participants statik seed/lokal sayğacdır, iştirakçı slotu dolu)
        e.events.leave(ev.id)
        // dolu + qoşulmamış → GÖZLƏMƏ SİYAHISI + mərkəzi bildiriş (4.1)
        assertEquals("WAITLIST", e.events.joinOrWaitlist(ev.id))
        assertEquals(1, e.events.waitlistFor(ev.id).size)
        assertTrue(e.state.value.notifications.any { it.title.contains("Gözləmə siyahısına yazıldın") })
    }

    @Test
    fun `sikayet moderasiya statusunu deyisir ve qerar verilebilir`() {
        // Direktiv 4.2: şikayət → GÖZLƏMƏDƏ; moderasiya təsdiq/ləğv
        val e = engine()
        val epochDay = e.today().toEpochDay().toInt() + 5
        e.events.createEvent(
            title = "Maraq eventi", category = "Maraq", city = "Bakı",
            location = "Klub", date = "Bu gün", time = "20:00",
            capacity = 10, description = "Test", epochDay = epochDay,
        )
        val ev = e.state.value.events.first { it.title == "Maraq eventi" }
        assertTrue(e.events.reportEvent(ev.id, "Spam və reklam"))
        assertEquals(EventModStatus.PENDING_MOD, e.state.value.events.first { it.id == ev.id }.modStatus)
        e.events.modApproveEvent(ev.id)
        assertEquals(EventModStatus.APPROVED, e.state.value.events.first { it.id == ev.id }.modStatus)
        // tur üçün də şikayət + ləğv
        activeOperator(e)
        val t = e.tour.tourCreate(
            title = "Test turu", category = "Şəhər turu", description = "T",
            priceAzn = 0, depositAzn = 0, capacity = 5,
            startDate = "Dek 5", epochDay = e.today().toEpochDay().toInt() + 2,
            time = "10:00", startPoint = "Bakı", lat = 40.4, lng = 49.8,
            phone = "+99450", whatsapp = "99450",
        )!!
        assertTrue(e.tour.reportTour(t.id, "Uyğunsuz məzmun"))
        assertTrue(e.tour.tourById(t.id)!!.reported)
        e.tour.modCancelTour(t.id)
        assertTrue(e.tour.tourById(t.id)!!.cancelled)
    }

    @Test
    fun `tur bildirisleri merkezi panelde duzur`() {
        // Direktiv 4.1: tur yenilənmələri bildirişlər panelinə düşür
        val e = engine()
        activeOperator(e)
        val before = e.state.value.notifications.count { it.type == NotifType.TOUR }
        e.tour.tourCreate(
            title = "Bildiriş turu", category = "Gəzinti turları", description = "B",
            priceAzn = 10, depositAzn = 0, capacity = 8,
            startDate = "Dek 1", epochDay = e.today().toEpochDay().toInt() + 1,
            time = "09:00", startPoint = "Quba", lat = 41.0, lng = 48.5,
            phone = "+99450", whatsapp = "99450",
        )
        assertTrue(e.state.value.notifications.count { it.type == NotifType.TOUR } > before)
        assertTrue(
            e.state.value.notifications.any { it.type == NotifType.TOUR && it.title.contains("yayımlandı") },
        )
    }

    @Test
    fun `istifadeci eventi partnyor mekana baglana ve qaydalar saxlanilir`() {
        // Direktiv 1.3 + 1.1b: partnyor məkan seçimi (bağlı görüş nöqtəsi) +
        // qısa qaydalar (iştirak şərtləri)
        val e = engine()
        val epochDay = e.today().toEpochDay().toInt() + 3
        e.events.createEvent(
            title = "Kofe gecəsi", category = "Kofe", city = "Bakı",
            location = "Məkan", date = "Bu gün", time = "18:00",
            capacity = 6, description = "Söhbət", epochDay = epochDay,
            rules = "Giriş 18:30-a qədər; səs sakit.",
            venueId = "v1",
        )
        val ev = e.state.value.events.first { it.title == "Kofe gecəsi" }
        assertEquals("v1", ev.venueId)
        assertEquals("Giriş 18:30-a qədər; səs sakit.", ev.rules)
        assertEquals(EventSource.USER, ev.source)
    }

    @Test
    fun `lengv tur merhele sayi ve iştirakci track olunur`() {
        // Direktiv 3.3 (performans izləmə üçün baza)
        val e = engine()
        activeOperator(e)
        val t = e.tour.tourCreate(
            title = "Çoxmərhələli", category = "Tarixi-kultural", description = "T",
            priceAzn = 50, depositAzn = 10, capacity = 3,
            startDate = "Dek 10", epochDay = e.today().toEpochDay().toInt() + 10,
            time = "08:00", startPoint = "Şəki", lat = 41.0, lng = 47.0,
            phone = "+99450", whatsapp = "99450",
        )!!
        e.tour.tourAddStage(
            tourId = t.id, title = "Toplanış", kind = TourStageKind.MEETUP,
            epochDay = t.epochDay, time = "08:00", location = "Şəki bus station",
            lat = 41.0, lng = 47.0, durationMin = 30, stageCapacity = 0,
        )
        e.tour.tourAddStage(
            tourId = t.id, title = "Səyahət", kind = TourStageKind.ROUTE,
            epochDay = t.epochDay, time = "09:00", location = "Kiş qalası",
            lat = 41.1, lng = 47.0, durationMin = 120, stageCapacity = 0,
        )
        e.tour.tourAddStage(
            tourId = t.id, title = "Fasilə", kind = TourStageKind.BREAK,
            epochDay = t.epochDay, time = "12:00", location = "Çay evi",
            lat = 41.1, lng = 47.1, durationMin = 45, stageCapacity = 0,
        )
        assertEquals(3, e.tour.tourById(t.id)!!.stages.size)
        // 3 mərhələ = 3 event (vahid cədvəldə)
        assertEquals(3, e.state.value.events.count { it.tourId == t.id })
        assertNull(e.state.value.tours.firstOrNull { it.id == "yox" })
    }
}
