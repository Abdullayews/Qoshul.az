package az.qoshul.app.backend

import az.qoshul.app.core.backend.BackendConfig
import az.qoshul.app.core.backend.SyncEvent
import az.qoshul.app.core.backend.SyncSink
import az.qoshul.app.core.engine.EngineGraph
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** Test köməkçisi — hadisələri yığıır (mühərrikin güzgü çıxışını sübut edir). */
class RecordingSync : SyncSink {
    val events = mutableListOf<SyncEvent>()
    override fun report(event: SyncEvent) {
        events += event
    }
}

class EngineSyncTest {

    private val frozen: LocalDateTime = LocalDateTime.of(2026, 11, 7, 12, 0)

    // D-151: EngineGraph default dataSource = ServerDataSource (istehsal, boş).
    // Testlər deterministik FakeData fixture-i ilə işləyir (APK-ya düşmür).
    private fun engine(rec: RecordingSync? = RecordingSync()) =
        EngineGraph(
            dataSource = az.qoshul.app.core.data.FakeQoshulDataSource,
            clock = { frozen }, syncSink = rec,
        )

    @Test fun `dailyLogin DailyLoginIntent çıxarır`() {
        val rec = RecordingSync()
        engine(rec).xp.dailyLogin()
        assertTrue(rec.events.any { it is SyncEvent.DailyLoginIntent })
        // lokal award da hadisələnir (XpAwarded — güzgü getmir, amma qeyd olunur)
        assertTrue(rec.events.filterIsInstance<SyncEvent.XpAwarded>().any { it.key.startsWith("login-") })
    }

    @Test fun `swipe OFFLINE güzgü intent-i Interested=true Matched=false`() {
        val rec = RecordingSync()
        val e = engine(rec)
        // D-176: match qərarı SERVERDƏN — test engine-i (scope yoxdur) OFFLINE-dır;
        // güzgü intent-i gedir, matched=false (proqnoz YOX). Server təsdiqli match
        // üçün SwipeServerTest-ə bax (swipeOutcomeOverride).
        val matched = kotlinx.coroutines.runBlocking { e.people.swipe("p1", true) }
        assertFalse(matched)
        val s = rec.events.filterIsInstance<SyncEvent.SwipeIntent>().last()
        assertTrue(s.interested)
        assertFalse(s.matched)
    }

    @Test fun `buyCoupon uğursuz olsa da intent gedir (server qərarı avtoritativ)`() {
        val rec = RecordingSync()
        val e = engine(rec)
        val res = e.venue.buyCoupon("o1")   // o1: Coffee Lab, xpPrice=200, balans 120 → uğursuz
        assertTrue(res is az.qoshul.app.core.model.CouponPurchase.Failure)
        assertTrue(rec.events.any { it is SyncEvent.BuyCouponIntent && it.offerId == "o1" })
    }

    @Test fun `spendVenueXp SpendIntent çıxarır`() {
        val rec = RecordingSync()
        val e = engine(rec)
        val d = e.venue.spendVenueXp("v5", 100, 40.0)
        assertTrue(d != null)
        val s = rec.events.filterIsInstance<SyncEvent.SpendIntent>().first()
        assertEquals("v5", s.venueId)
        assertEquals(100, s.xpAmount)
    }

    @Test fun `checkInReservation UseReservationIntent qr ilə`() {
        val rec = RecordingSync()
        val e = engine(rec)
        val venue = e.venue.partners.first { it.id == "v2" }   // autoAccept=true
        val r = e.venue.createReservation(venue, "Bu gün", "18:00", 2, "", null)
        assertTrue(r != null)
        assertTrue(e.venue.checkInReservation(r!!.id))
        val u = rec.events.filterIsInstance<SyncEvent.UseReservationIntent>().first()
        assertEquals(r.qrCode, u.qrCode)
    }

    @Test fun `createReservation CreateReservationIntent ISO tarixlə`() {
        val rec = RecordingSync()
        val e = engine(rec)
        val venue = e.venue.partners.first { it.id == "v2" }
        e.venue.createReservation(venue, "Bu gün", "18:00", 2, "", null)
        val c = rec.events.filterIsInstance<SyncEvent.CreateReservationIntent>().first()
        assertEquals("2026-11-07", c.dateIso)   // frozen clock — "Bu gün" → ISO
        assertEquals("v2", c.venueId)
        assertEquals(2, c.party)
    }

    @Test fun `regenerateXpCard və markXpCardUsed issue-consume cütü`() {
        val rec = RecordingSync()
        val e = engine(rec)
        e.venue.regenerateXpCard("v5")
        // I.2 (D-170): nonce SERVERDƏ yaranır — kart serverdən gələnədək
        // lokalda YOXDUR (mockCode göstərilmir). Server kartını təqlid edək:
        e.sync.applyServerData(
            az.qoshul.app.core.backend.SupabaseReader.ServerData(
                xpCard = az.qoshul.app.core.backend.SupabaseReader.XpCard(
                    nonce = "QSHUL-XP-4231-77", fallbackCode = "4231",
                    venueId = "v5",
                    expiresAtIso = java.time.Instant.now()
                        .plusSeconds(60).toString(),
                ),
            )
        )
        assertTrue(rec.events.any { it is SyncEvent.XpCardIssueIntent && it.venueId == "v5" })
        e.venue.markXpCardUsed()
        val consume = rec.events.filterIsInstance<SyncEvent.XpCardConsumeIntent>().first()
        // consume server nonce-u ilə gedir (klient kod üretməz)
        assertEquals("QSHUL-XP-4231-77", consume.nonce)
    }

    @Test fun `reportUser + blockUser + messages`() {
        val rec = RecordingSync()
        val e = engine(rec)
        e.people.reportUser("p3", "spam", "")
        e.people.blockUser("p3")
        e.people.unblockUser("p3")
        e.chat.sendEventMessage("e1", "salam")
        e.chat.sendFriendMessage("p2", "nə vaxt?")
        assertTrue(rec.events.any { it is SyncEvent.ReportIntent && it.targetId == "p3" })
        assertTrue(rec.events.filterIsInstance<SyncEvent.BlockIntent>().any { it.blocked })
        assertTrue(rec.events.filterIsInstance<SyncEvent.BlockIntent>().any { !it.blocked })
        // Loop 31: çat V2 — mesajlar birbaşa chat_send RPC ilə gedir (sync
        // intent-i YOX); optimistic mesajlar yeni sistemdə görünür
        assertEquals(0, rec.events.filterIsInstance<SyncEvent.MessageIntent>().size)
        val st = e.state.value
        assertTrue(st.chatMessages.values.any { m -> m.any { it.body == "salam" } })
        assertTrue(st.chatMessages.values.any { m -> m.any { it.body == "nə vaxt?" } })
    }

    @Test fun `finishActivity GrantVenueXpIntent çıxarır`() {
        val rec = RecordingSync()
        val e = engine(rec)
        // D-151: demo "e-mafiya" silindi — test fixture-dəki istənilən
        // past + venueId-li tədbir üzərində eyni axın yoxlanılır.
        val past = e.state.value.events.first { it.venueId != null && it.past }
        e.profile.setProfileName(past.host)
        val res = e.events.finishActivity(past, listOf("p1", "p2"))
        assertTrue(res != null)
        // F2 (audit 2026-11-14): məbləğ artıq klientdən getmir — intent
        // yalnız event ID + taq edilənləri daşıyır; məbləği serverdə
        // finish_activity sabitləyir (50/25, XpRules pariteti).
        assertTrue(
            rec.events.any {
                it is SyncEvent.GrantVenueXpIntent &&
                    it.eventId == past.id &&
                    it.taggedIds == listOf("p1", "p2")
            },
        )
    }

    @Test fun `sync null default — crash yoxdur, behavior dəyişmir`() {
        val e = EngineGraph(clock = { frozen })   // sync YOXDUR (köhnə çağırışlar)
        e.xp.dailyLogin()
        assertTrue(e.state.value.xp > 0)
    }

    @Test fun `BackendConfig PLACEHOLDER dəyərlərlə MOCK-a düşür`() {
        // CI/local: BuildConfig dəyərləri PLACEHOLDER_* → MOCK (D-079)
        if (BackendConfig.isUsableUrl("PLACEHOLDER_SUPABASE_URL")) {
            throw AssertionError("PLACEHOLDER URL usable sayılmamalıdır")
        }
        if (BackendConfig.isUsableKey("PLACEHOLDER_SUPABASE_ANON_KEY")) {
            throw AssertionError("PLACEHOLDER key usable sayılmamalıdır")
        }
        if (BackendConfig.isUsableUrl("https://abcd.supabase.co")) {
            // normal URL usable-dır
        } else throw AssertionError("real URL usable olmalıdır")
    }

    @Test fun `finishOnboarding SaveProfileIntent çıxarır (D-152)`() {
        val rec = RecordingSync()
        val e = engine(rec)
        e.profile.setProfileCreation("Aysel", "Quliyeva", java.time.LocalDate.of(2000, 5, 10), gdr = "qadın")
        e.profile.setInterests(listOf("Futbol", "Qəhvə"))
        e.profile.finishOnboarding()
        // onboarding boyunca 3 SaveProfileIntent gedir: creation + interests + finish
        val saves = rec.events.filterIsInstance<SyncEvent.SaveProfileIntent>()
        assertTrue("ən azı 3 save intent", saves.size >= 3)
        // finish paketində onboarded=true olmalıdır
        val finish = saves.last()
        assertTrue(finish.onboarded == true)
        assertTrue(finish.firstName == "Aysel")
        // maraqlar SLUG kimi (server categories.slug FK)
        val interests = saves[1].interests!!
        assertTrue(interests.contains("futbol"))
    }
}
