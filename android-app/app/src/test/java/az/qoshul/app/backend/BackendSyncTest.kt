package az.qoshul.app.backend

import az.qoshul.app.core.backend.SyncEvent
import az.qoshul.app.core.backend.SupabaseSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M1 (D-078) testləri — iki qat:
 *
 *  1. [SupabaseMapTest] — [SupabaseSync.mapEvent] XARİS funksiyası:
 *     hər [SyncEvent] → düzgün RPC adı + parametrlər (şəbəkə YOXDUR;
 *     qayda 8: server funksiyaları supabase/0002_server_rules.sql ilə
 *     add adda tutmalıdır).
 *  2. [EngineSyncTest] — AppEngine + recording sink: mutasiyalar güzgü
 *     hadisələri çıxarır; sync=null (default) davranışı dəyişmir.
 */
class SupabaseMapTest {

    private fun fn(e: SyncEvent) = SupabaseSync.mapEvent(e)?.fn

    @Test fun `daily login intent daily_login`() {
        val c = SupabaseSync.mapEvent(SyncEvent.DailyLoginIntent)!!
        assertEquals("daily_login", c.fn)
        assertTrue(c.params.isEmpty())
    }

    @Test fun `swipe intent record_swipe params`() {
        val c = SupabaseSync.mapEvent(
            SyncEvent.SwipeIntent(targetId = "uuid-1", interested = true, matched = true))!!
        assertEquals("record_swipe", c.fn)
        assertEquals("uuid-1", c.params["p_target_id"]!!.toString().trim('"'))
        assertEquals("true", c.params["p_interested"]!!.toString())
    }

    @Test fun `xp awarded lokal nəticədir — güzgü getmir (qayda 8)`() {
        assertNull(SupabaseSync.mapEvent(SyncEvent.XpAwarded("join-e1", 10, "award")))
    }

    // D-169: join/leave/save server axını (əvvəl yalnız lokal idilər)
    @Test fun `leave intent leave_event params`() {
        val c = SupabaseSync.mapEvent(SyncEvent.LeaveEventIntent("evt1"))!!
        assertEquals("leave_event", c.fn)
        assertEquals("evt1", c.params["p_event_id"]!!.toString().trim('"'))
    }

    @Test fun `save intent save_event params`() {
        val c = SupabaseSync.mapEvent(SyncEvent.SaveEventIntent("evt2"))!!
        assertEquals("save_event", c.fn)
        assertEquals("evt2", c.params["p_event_id"]!!.toString().trim('"'))
    }

    @Test fun `buy coupon intent buy_coupon`() {
        val c = SupabaseSync.mapEvent(SyncEvent.BuyCouponIntent("o1"))!!
        assertEquals("buy_coupon", c.fn)
        assertEquals("o1", c.params["p_offer_id"]!!.toString().trim('"'))
    }

    @Test fun `preview spend intent parametrləri`() {
        val c = SupabaseSync.mapEvent(
            SyncEvent.PreviewSpendIntent("v5", xpAmount = 100, billAzn = 40.0))!!
        assertEquals("preview_spend", c.fn)
        assertEquals("v5", c.params["p_venue_id"]!!.toString().trim('"'))
        assertEquals(100.0, (c.params["p_xp_amount"] as kotlinx.serialization.json.JsonPrimitive).content.toDouble(), 1e-9)
    }

    @Test fun `spend intent note ile`() {
        val c = SupabaseSync.mapEvent(
            SyncEvent.SpendIntent("v5", 100, 40.0, "Kassada XP endirimi"))!!
        assertEquals("spend_venue_xp", c.fn)
        assertEquals("Kassada XP endirimi", c.params["p_note"]!!.toString().trim('"'))
    }

    @Test fun `xp kartı issue + consume`() {
        assertEquals("issue_xp_card_nonce",
            fn(SyncEvent.XpCardIssueIntent("v5")))
        val c = SupabaseSync.mapEvent(SyncEvent.XpCardConsumeIntent("QSHUL-XP-123456-9"))!!
        assertEquals("consume_xp_card_nonce", c.fn)
        assertEquals("QSHUL-XP-123456-9", c.params["p_nonce"]!!.toString().trim('"'))
    }

    @Test fun `rezerv intentləri — create confirm use cancel noshow`() {
        val create = SupabaseSync.mapEvent(
            SyncEvent.CreateReservationIntent("v5", "2026-11-09", "18:00", 4, "", null, "r1"))!!
        assertEquals("create_reservation", create.fn)
        // F6 (audit 2026-11-14): kupon KODU p_coupon_code ilə gedir (0004
        // körpüsü); p_coupon_id yalnız M2 server-ID gələndə istifadə olunacaq.
        assertNull(create.params["p_coupon_id"])
        assertEquals("confirm_reservation",
            fn(SyncEvent.ConfirmReservationIntent("QSH-r-abc")))
        assertEquals("use_reservation",
            fn(SyncEvent.UseReservationIntent("QSH-r-abc")))
        assertEquals("cancel_reservation",
            fn(SyncEvent.CancelReservationIntent("r1")))
        assertEquals("mark_no_show", fn(SyncEvent.NoShowIntent("r1")))
    }

    @Test fun `rezerv kupon KODU ilə — F6 körpüsü`() {
        val c = SupabaseSync.mapEvent(
            SyncEvent.CreateReservationIntent("v5", "2026-11-09", "18:00", 2, "",
                "QSHUL-0001-V2", "r2"))!!
        assertEquals("create_reservation", c.fn)
        assertEquals("QSHUL-0001-V2",
            c.params["p_coupon_code"]!!.toString().trim('"'))
        assertNull(c.params["p_coupon_id"])
    }

    @Test fun `check-in intent null koordinatla`() {
        val c = SupabaseSync.mapEvent(
            SyncEvent.CheckInIntent("e1", lat = null, lng = null))!!
        assertEquals("check_in_event", c.fn)
        // TƏMƏL QAYDA (2026-11-29): null açar ATILMIR — JsonNull gedir
        assertEquals(kotlinx.serialization.json.JsonNull, c.params["p_lat"])
        assertEquals(kotlinx.serialization.json.JsonNull, c.params["p_lng"])
    }

    @Test fun `review + report + block + message`() {
        assertEquals("add_review",
            fn(SyncEvent.AddReviewIntent("e1", 5, "əla idi")))
        assertEquals("report",
            fn(SyncEvent.ReportIntent("USER", "p2", "spam", "")))
        assertEquals("block_user", fn(SyncEvent.BlockIntent("p2", blocked = true)))
        assertEquals("unblock_user", fn(SyncEvent.BlockIntent("p2", blocked = false)))
        assertEquals("send_message",
            fn(SyncEvent.MessageIntent("PERSONAL", null, "p2", "salam")))
    }

    @Test fun `create event intent bütün sahələr`() {
        val c = SupabaseSync.mapEvent(
            SyncEvent.CreateEventIntent(
                localId = "c1", title = "Yürüş", category = "Yürüş", city = "Bakı",
                location = "Qala", dateIso = "2026-11-14", time = "09:00", capacity = 10,
                description = "5 km", priceAzn = null, ageLimit = "Hamı üçün",
                language = "Azərbaycan dili", level = "Başlanğıc", format = "Oflayn",
                approval = false, recurring = "Bir dəfəlik",
                lat = 40.4, lng = 49.8, venueId = null, imageKey = "friends",
            ))!!
        assertEquals("create_event", c.fn)
        assertEquals("2026-11-14", c.params["p_event_date"]!!.toString().trim('"'))
        assertEquals(kotlinx.serialization.json.JsonNull, c.params["p_price_azn"]) // pulsuz → JsonNull
        assertEquals("10", (c.params["p_capacity"] as kotlinx.serialization.json.JsonPrimitive).content)
        assertEquals("Yürüş", c.params["p_title"]!!.toString().trim('"'))
    }

    @Test fun `grant venue xp intent — F2 finish_activity`() {
        // F2 (audit 2026-11-14): self-grant qapısı bağlandı — köhnə
        // grant_venue_xp authenticated-dən revok olundu; yeni axın
        // host-müəlliflik + sabit məbləği serverdə yoxlayır.
        val c = SupabaseSync.mapEvent(
            SyncEvent.GrantVenueXpIntent("v5", "e9", listOf("u1", "u2")))!!
        assertEquals("finish_activity", c.fn)
        assertEquals("e9", c.params["p_event_id"]!!.toString().trim('"'))
        // taq edilmiş iştirakçılar massiv kimi gedir
        val tagged = c.params["p_tagged_ids"]!!.toString()
        assertTrue(tagged.contains("u1") && tagged.contains("u2"))
        assertNull(c.params["p_amount"])   // məbləş artıq klientdən GƏLMİR
    }

    @Test fun `location + notif pref + invite`() {
        assertEquals("update_location",
            fn(SyncEvent.LocationUpdateIntent(40.4, 49.8)))
        assertEquals("set_notif_pref",
            fn(SyncEvent.NotifPrefIntent("MARKETING", enabled = false)))
        assertEquals("create_invite", fn(SyncEvent.InviteIntent))
    }

    @Test fun `claim share intent`() {
        assertEquals("claim_share", fn(SyncEvent.ClaimShareIntent("shr-abc")))
    }

    @Test fun `save profile intent — D-152 save_profile`() {
        // D-152: onboarding/profil redaktə persistensiyası — yalnız DOLU
        // sahələr gedir, null-lar çıxarılır (server default null qəbul edir).
        val c = SupabaseSync.mapEvent(
            SyncEvent.SaveProfileIntent(
                firstName = "Aysel", lastName = "Quliyeva",
                city = "Bakı", onboarded = true,
                interests = listOf("futbol", "stolustu-tennis"),
            ))!!
        assertEquals("save_profile", c.fn)
        assertEquals("Aysel", c.params["p_first_name"]!!.toString().trim('"'))
        assertEquals("Bakı", c.params["p_city"]!!.toString().trim('"'))
        assertEquals("true", c.params["p_onboarded"]!!.toString())
        // maraqlar SLUG kimi gedir (serverdə categories.slug FK)
        val ints = c.params["p_interests"]!!.toString()
        assertTrue(ints.contains("futbol") && ints.contains("stolustu-tennis"))
        // boş sahələr (null) JsonNull kimi GEDİR (tam açar dəsti — PGRST202 kökü)
        assertEquals(kotlinx.serialization.json.JsonNull, c.params["p_bio"])
        assertEquals(kotlinx.serialization.json.JsonNull, c.params["p_gender"])
    }

    @Test fun `set avatar intent — set_avatar`() {
        val c = SupabaseSync.mapEvent(SyncEvent.SetAvatarIntent("coffee"))!!
        assertEquals("set_avatar", c.fn)
        assertEquals("coffee", c.params["p_image_key"]!!.toString().trim('"'))
    }
}
