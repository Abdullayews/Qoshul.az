package az.qoshul.app

import az.qoshul.app.core.data.FakeQoshulDataSource
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.model.ActivityCategory
import az.qoshul.app.core.model.ChatConversation
import az.qoshul.app.core.model.MsgState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Loop 31 (sahib direktivi 2026-12-04) — ÇAT V2 + TARİXÇƏ + REKLAM +
 * REFERAL engine testləri (scope YOX — lokal/optimistic hissələr;
 * server RPC-lər ayrıca 0015 SQL-də + auditi ilə).
 */
class Loop31ChatV2EngineTest {

    private fun engine() = EngineGraph(dataSource = FakeQoshulDataSource)

    // ═══ Çat V2 ═══

    @Test
    fun `sendFriendMessage yeni sistemde soybet yaradir ve optimistic mesaj elave edir`() {
        val e = engine()
        val st0 = e.state.value
        assertTrue(st0.conversations.none { it.isDm && it.otherId == "p-test" })

        e.chat.sendFriendMessage("p-test", "Salam!")

        val st = e.state.value
        // yeni sistem: placeholder DM söhbəti + PENDING optimistic mesaj
        val conv = st.conversations.firstOrNull { it.isDm && it.otherId == "p-test" }
        assertNotNull("placeholder DM yaranmalıdır", conv)
        assertEquals("dm-p-test", conv!!.id)
        val msgs = st.chatMessages["dm-p-test"].orEmpty()
        assertEquals(1, msgs.size)
        assertTrue(msgs[0].mine)
        assertEquals(MsgState.PENDING, msgs[0].state)
        assertTrue(msgs[0].id < 0) // lokal mənfi ID — server ID gözlənilir
        // legacy güzgü də qorunur (EventDetail sheets)
        assertEquals(1, (st.friendMessages["p-test"] ?: emptyList()).size)
        // sonuncu gedən mesaj statusu: PENDING
        assertEquals("Salam!", conv.lastMessage)
        assertTrue(conv.lastMine)
        // tarixçə: CHAT qeydi
        assertTrue(st.activity.any { it.category == ActivityCategory.CHAT && it.action == "Mesaj göndərildi" })
    }

    @Test
    fun `sendEventMessage event sohbetine yonlendirir`() {
        val e = engine()
        e.chat.sendEventMessage("e1", "Görüşə hazıram!")
        val st = e.state.value
        val conv = st.conversations.first { it.isEvent && it.eventId == "e1" }
        assertEquals("EVENT", conv.kind)
        assertEquals(1, st.chatMessages[conv.id]!!.size)
        // başlıq FakeData event başlığından götürülür
        assertTrue(conv.title.isNotBlank())
    }

    @Test
    fun `sendChatMessage empty ve uzun mesaj gonderilirken qebul olunmur`() {
        val e = engine()
        val conv = ChatConversation(id = "c1", kind = "DM", title = "Test", otherId = "p-test")
        e.chat.sendChatMessage(conv, "   ")
        e.chat.sendChatMessage(conv, "x".repeat(2001))
        assertTrue(e.state.value.chatMessages["c1"].orEmpty().isEmpty())
    }

    @Test
    fun `openConversation odagi acir ve closeConversation qapatir`() {
        val e = engine()
        val conv = ChatConversation(id = "c1", kind = "DM", title = "Test", otherId = "p-test")
        e.chat.openConversation(conv)
        assertEquals("c1", e.state.value.openConversation?.id)
        e.chat.closeConversation()
        assertNull(e.state.value.openConversation)
    }

    @Test
    fun `clearConversation lokal soybeti silir`() {
        val e = engine()
        e.chat.sendFriendMessage("p-test", "Salam!")
        val id = e.state.value.conversations.first { it.otherId == "p-test" }.id
        e.chat.clearConversation(id)
        val st = e.state.value
        assertTrue(st.conversations.none { it.id == id })
        assertTrue(st.chatMessages[id].orEmpty().isEmpty())
    }

    // ═══ Ləğv edilənlər + yenidən yaz ═══

    @Test
    fun `recontactPerson swayi LIKE cevirir ve DM acir`() {
        val e = engine()
        assertFalse(e.state.value.swipes["p-test2"] == true)
        e.people.recontactPerson("p-test2", "Ayşən")
        val st = e.state.value
        // serverdə ən yeni hərəkət LIKE kimi yazılır → lokal güzgü də LIKE
        assertTrue(st.swipes["p-test2"] == true)
        // DM otağı açılır (yeni sistemdə)
        val conv = st.conversations.first { it.isDm && it.otherId == "p-test2" }
        assertEquals(conv.id, st.openConversation?.id)
        // tarixçə: MATCH „Yenidən yazıldı“
        assertTrue(st.activity.any { it.action == "Yenidən yazıldı" })
    }

    // ═══ Bildiriş oxundu ═══

    // ═══ Universal tarixçə (mərkəzi report kanalı) ═══

    @Test
    fun `swipe hareketi merkezki tarixceye dusur`() {
        val e = engine()
        val before = e.state.value.activity.size
        kotlinx.coroutines.runBlocking { e.people.swipe("p-test3", false) }
        val after = e.state.value.activity
        assertTrue(after.size > before)
        assertTrue(after.any {
            it.category == ActivityCategory.MATCH && it.entityId == "p-test3"
        })
    }

    @Test
    fun `logActivity 300 qeydden cox saxlamir`() {
        val e = engine()
        repeat(320) { e.core.logActivity(ActivityCategory.OTHER, "qeyd $it") }
        assertEquals(300, e.state.value.activity.size)
    }

    // ═══ Reklamlar ═══

    @Test
    fun `feed reklam intervali ve gun limiti`() {
        val e = engine()
        // 6, 12, 18-ci itemlər reklam yuvasıdır
        assertTrue(e.ads.shouldShowFeedAd(6))
        assertFalse(e.ads.shouldShowFeedAd(5))
        assertFalse(e.ads.shouldShowFeedAd(7))
        // gündəlik cap: 3 göstərişdən sonra dayanır
        e.ads.recordFeedAdShown()
        e.ads.recordFeedAdShown()
        e.ads.recordFeedAdShown()
        assertFalse("3 göstərişdən sonra gündəlik limit", e.ads.shouldShowFeedAd(12))
    }

    @Test
    fun `mukafatli reklam gun limiti ve idempotent mukafat`() {
        val e = engine()
        val xp0 = e.state.value.xp
        var results = mutableListOf<Boolean>()
        e.ads.watchRewardedAd { ok, _ -> results.add(ok) }
        e.ads.watchRewardedAd { ok, _ -> results.add(ok) }
        e.ads.watchRewardedAd { ok, _ -> results.add(ok) }
        // ilk ikisi mükafat verir, üçüncüsü limitdən rədd
        assertEquals(true, results[0])
        assertEquals(true, results[1])
        assertEquals(false, results[2])
        // mükafat: 2 × REWARDED_XP
        val gained = e.state.value.xp - xp0
        assertEquals(az.qoshul.app.core.model.AdsConfig.REWARDED_XP * 2, gained)
        // tarixçə: ADS qeydləri
        assertTrue(e.state.value.activity.any { it.category == ActivityCategory.ADS })
    }

    @Test
    fun `houseAds ev reklam mezmunu yaradir`() {
        val e = engine()
        val ads = e.ads.houseAds()
        // FakeData-da offers var → heç olmazsa 1 ev reklamı
        assertTrue(ads.isNotEmpty())
        assertTrue(ads.take(5).any { it.isVenue }) // partnyor təklifi
    }

    // ═══ Referal ═══

    @Test
    fun `referral link modeli saylar ve istifade statusu`() {
        val link = az.qoshul.app.core.model.ReferralLink(
            id = "l1", code = "AB12CD34",
            claims = listOf(
                az.qoshul.app.core.model.ReferralClaim("c1", "Ayşən", "CONFIRMED"),
                az.qoshul.app.core.model.ReferralClaim("c2", "Elnur", "PENDING"),
            ),
        )
        assertEquals(1, link.confirmedCount)
        assertEquals(1, link.pendingCount)
        assertTrue(link.inviteeAlreadyUsed)
    }
}
