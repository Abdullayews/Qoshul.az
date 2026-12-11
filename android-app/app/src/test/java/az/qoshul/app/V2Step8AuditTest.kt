package az.qoshul.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * V2 ADDIM 8 qoruyucu source-audit testi — mənbə:
 * docs/QOSHUL_V2_MASTER_SPEC.md (Addım 8/8 — Xəritə, Çatlar, Alt Panel).
 *
 *   1) Xəritə: V2 pin palitrası (tədbir=zümrüd, məkan=qızılı-zümrüd,
 *      tur=narıncı, insan=göy V2Brand.azure) + istiqamət konusu
 *      (iconRotate) + tur qatı + idarəetmə sətri (Hamını gör / Yalnız
 *      dostlarım / Məni hamıya göstər);
 *   2) Çatlar: „Qoshul Bələdçi“ həmişə birinci pinlənir + İstəklər
 *      (dostluq istəkləri) tabı qəbul/rədd kartları ilə;
 *   3) Alt panel: 5 slot — Ana səhifə / Tədbirlər / Xəritə (MƏRKƏZ) /
 *      Söhbətlər / Profil; „Yarat“ başlığa köçüb (AddCircleOutline).
 */
class V2Step8AuditTest {

    private fun repoDir(): File {
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "supabase/migrations").isDirectory) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()

    private val main: String get() = "android-app/app/src/main/java/az/qoshul/app"

    // ═══ 1. Xəritə ═══

    @Test
    fun `V2 xəritə pinləri V2Brand palitrası ilə rənglənir`() {
        val map = read("$main/features/map/MaplibreCanvas.kt")
        val splash = read("$main/core/ui/Splash.kt")
        // tədbir = zümrüd
        assertTrue(
            "tədbir pinləri zümrüd olmalıdır",
            map.contains("qoshul-event-dot") && map.contains("V2Brand.emerald"),
        )
        // məkan = qızılı dolgu + zümrüd kontur (gold-emerald)
        assertTrue(
            "məkan pinləri qızılı-zümrüd olmalıdır",
            map.contains("V2Brand.amber") && map.contains("V2Brand.emeraldDeep"),
        )
        // tur = narıncı qat + Hiking qlifi
        assertTrue(
            "tur pinləri narıncı + hiking qlifi olmalıdır",
            map.contains("qoshul-tour-dot") && map.contains("V2Brand.amberDeep") &&
                map.contains("Icons.Filled.Hiking"),
        )
        // insan = göy (V2Brand.azure token)
        assertTrue(
            "V2Brand.azure token təyin olunmalı",
            splash.contains("val azure = Color(0xFF2563EB)"),
        )
        assertTrue(
            "insan pinləri göy olmalıdır",
            map.contains("qoshul-people-dot") && map.contains("V2Brand.azure"),
        )
    }

    @Test
    fun `V2 istiqamət konusu bearing ilə fırlanır`() {
        val map = read("$main/features/map/MaplibreCanvas.kt")
        assertTrue(
            "bələdçi konusu (Navigation qlifi) olmalıdır",
            map.contains("qoshul-me-heading") && map.contains("Icons.Filled.Navigation"),
        )
        assertTrue(
            "konu bearing ilə fırlanmalıdır (iconRotate)",
            map.contains("iconRotate = const(bearingDeg)"),
        )
    }

    @Test
    fun `V2 xəritə idarəetmə sətri hamısını dostları və görünməni daşıyır`() {
        val map = read("$main/features/map/MapScreen.kt")
        assertTrue(
            "„Hamını gör“ çipi olmalıdır",
            map.contains("\"Hamını gör\""),
        )
        // V0.104.2 (0038): REAL presence filtri — „Yalnız onlayn“ chip-i
        // lastSeenMin <= 15 şərti ilə; dostlar filtri ikinci çip kimi qalır
        assertTrue(
            "onlayn filtri (peoplePins) real presence ilə",
            map.contains("\"Yalnız onlayn\"") &&
                map.contains("p.lastSeenMin != null && p.lastSeenMin <= 15"),
        )
        assertTrue(
            "dost filtri qalır (peopleFilter == 2)",
            map.contains("p.id in st.friendships"),
        )
        assertTrue(
            "„Məni hamıya göstər“ görünmə açarı olmalıdır",
            map.contains("\"Məni hamıya göstər\"") && map.contains("setMapVisibility"),
        )
    }

    // ═══ 2. Çatlar ═══

    @Test
    fun `V2 bələdçi söhbəti pinlənir ve İstəklər tabı var`() {
        val chats = read("$main/features/chats/ChatsScreen.kt")
        assertTrue(
            "„Qoshul Bələdçi“ həmişə birinci pinlənməlidir",
            chats.contains("sortedByDescending") &&
                chats.contains("it.title == \"Qoshul Bələdçi\""),
        )
        assertTrue(
            "İstəklər pilli olmalıdır",
            chats.contains("label = \"İstəklər\""),
        )
        assertTrue(
            "qəbul/rədd kartları (acceptFriend) olmalıdır",
            chats.contains("engine.acceptFriend(personId, true)") &&
                chats.contains("engine.acceptFriend(personId, false)"),
        )
        // şəhər icma çatları: title sütunu (0035) → „<Şəhər> İcması“
        val sql = read("supabase/migrations/0035_v2_ecosystem.sql")
        assertTrue(
            "icma çatları title daşıyır",
            sql.contains("community_key") && sql.contains("İcması"),
        )
    }

    // ═══ 3. Alt panel ═══

    @Test
    fun `V2 alt panel 5 slottur ve Xəritə mərkəzdədir`() {
        val shell = read("$main/features/shell/AppShell.kt")
        val feed = read("$main/features/feed/FeedScreen.kt")
        val eventsScreen = read("$main/features/events/EventsScreen.kt")
        // 5 slot: Ana səhifə / Tədbirlər / Xəritə / Söhbətlər / Profil
        assertTrue(
            "Ana səhifə slotu",
            shell.contains("NavLabel(\"Ana səhifę\"".replace('ę', 'ə')) ||
                shell.contains("Ana səhifə"),
        )
        assertTrue(
            "Tədbirlər slotu (key=4)",
            shell.contains("key = 4") && shell.contains("NavLabel(\"Tədbirlər\""),
        )
        assertTrue(
            "Söhbətlər slotu qalır",
            shell.contains("NavLabel(\"Söhbətlər\""),
        )
        assertTrue(
            "Profil slotu qalır",
            shell.contains("NavLabel(\"Profil\""),
        )
        // Yarat mərkəz slotu DEYİL — başlıqdadır
        assertTrue(
            "Yarat başlıqda olmalıdır (AddCircleOutline)",
            shell.contains("Icons.Filled.AddCircleOutline") && shell.contains("onCreate = onOpenCreate"),
        )
        assertTrue(
            "köhnə mərkəz action-slot silinməlidir",
            "key = \"create\"" !in shell,
        )
        // 0.96: Tədbirlər daxili tabı ləğv — ana menyu 2 tab (Sənin üçün |
        // Paylaşımlar); „Hamısı“ CTA-ları shell-in Tədbirlər slotuna açılır
        assertTrue(
            "FeedScreen-də Tədbirlər daxili tabı YOXDUR",
            "Triple(Icons.Outlined.Event, Icons.Rounded.Event, \"Tədbirlər\")" !in feed,
        )
        assertTrue(
            "FeedScreen onOpenEventsTab (shell slot 4)",
            feed.contains("onOpenEventsTab: () -> Unit = {}") &&
                feed.contains("onOpenEvents = onOpenEventsTab"),
        )
        assertTrue(
            "EventsScreen ana menyu tab zolağı qəbul ETMİR",
            eventsScreen.contains("tabs: (@Composable () -> Unit)?") == false,
        )
    }

    // ═══ 0.98 (0041): ZƏNGİN SEED + SESSİYA/BİLDİRİŞ BƏRPASI ═══

    @Test
    fun `V0041 seed bütün boş xüsusiyyət cədvəllərini doldurur`() {
        val sql = read("supabase/migrations/0041_v2_seed_rich.sql")
        // istifadəçi direktivi: „databaseyə bütün xüsusiyyətləri test etmək
        // üçün data yerləşdir“ — boş qalan hər cədvəl üçün idempotent seed
        assertTrue("rəylər (reviews)", sql.contains("insert into public.reviews"))
        assertTrue("məkan rəyləri", sql.contains("insert into public.venue_reviews"))
        assertTrue("Şip-Şak snap-ları", sql.contains("insert into public.ship_shak_snaps"))
        assertTrue("24s qeydləri", sql.contains("insert into public.user_notes"))
        assertTrue("kuponzlar (ACTIVE + USED)", sql.contains("insert into public.user_coupons"))
        assertTrue("XP hesabları", sql.contains("insert into public.venue_xp_accounts"))
        assertTrue("rezervasiyalar (PENDING/CONFIRMED/USED)", sql.contains("insert into public.reservations"))
        assertTrue("dostluqlar + match + bildirişlər", sql.contains("insert into public.friendships"))
        // idempotentlik — hər blok NOT EXISTS / ON CONFLICT qorunmalıdır
        val inserts = Regex("insert into public\\.[a-z_]+").findAll(sql).count()
        val guards = Regex("where not exists").findAll(sql).count()
        assertTrue("hər insert qorunandır ($inserts insert / $guards guard)", guards >= inserts)
    }

    @Test
    fun `V098 sessiya sabitliyi - GoTrue reuse interval 60s`() {
        // „update olanda user hesabdan çıxır“ — APK update öldürəndə SDK yeni
        // refresh tokeni saxlamır; köhnəsi 10s-dən sonra rədd edilirdi.
        val compose = read("infra/selfhost/docker-compose.yml")
        assertTrue(
            "GOTRUE_SECURITY_REFRESH_TOKEN_REUSE_INTERVAL=60 təyin edilib",
            compose.contains("GOTRUE_SECURITY_REFRESH_TOKEN_REUSE_INTERVAL: \"60\""),
        )
    }

    @Test
    fun `V098 bildiriş oxundu - avto-mark ve uğursuzluqda geri qayıtma`() {
        // „bildirişlər oxundu olmur“ — ekran açılanda avtomatik oxundu +
        // RPC uğursuzsa lokal bayraq GERİ qaytarılır (əvvəl xəta udulurdu)
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue(
            "markAll retry + revert var",
            engine.contains("rpcNow(call).isSuccess") &&
                engine.contains("it.read = false"),
        )
        val screen = read("$main/features/notifications/NotificationsScreen.kt")
        assertTrue(
            "ekran açılışında avto-oxundu (900ms gecikmə)",
            screen.contains("delay(900)") &&
                screen.contains("markAllNotificationsRead"),
        )
    }

    // ═══ 0.97 (0040): BACKEND↔DB KONTRAKT BƏRPASI ═══

    @Test
    fun `V0040 notes_set user_notes sxeminin uc NOT NULL sutununu yazar`() {
        val sql = read("supabase/migrations/0040_v2_backend_contract_fixes.sql")
        assertTrue(
            "notes_set user_name (profildən) yazır",
            sql.contains("user_name (profildən)") && sql.contains("btrim(first_name || ' ' || last_name)"),
        )
        assertTrue(
            "notes_set user_avatar (photo_urls[0]) yazır",
            sql.contains("photo_urls ->> 0"),
        )
        assertTrue(
            "notes_set expires_at 24 saat yazır (24s qeyd semantikası)",
            sql.contains("interval '24 hours'"),
        )
        // yazılan sütun dəsti user_notes (0035) NOT NULL tələblərini qarşılayır
        assertTrue(
            "insert bütün NOT NULL sütunları əhatə edir",
            sql.contains("insert into public.user_notes (user_id, user_name, user_avatar, text, audience, expires_at)"),
        )
    }

    @Test
    fun `V0040 notif_type check app enumu ile uzlasir - SYSTEM ve TOUR`() {
        val sql = read("supabase/migrations/0040_v2_backend_contract_fixes.sql")
        // app Domain.kt NotifType: SYSTEM (Loop 29) və TOUR (Loop 30)
        // DB check-da əvvəl YOX idi → toggle 400 check pozuntusu
        assertTrue("SYSTEM əlavə edildi", sql.contains("'SYSTEM'"))
        assertTrue("TOUR əlavə edildi", sql.contains("'TOUR'"))
        assertTrue(
            "köhnə dəyərlər qorunur (ACCOUNT daxil)",
            sql.contains("'ACCOUNT'"),
        )
        // app: toggleNotifPref serverə PERSIST olunur (0040-un app tərəfi)
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue(
            "toggleNotifPref serverə yazılır (NotifPrefIntent)",
            engine.contains("fun toggleNotifPref") &&
                engine.contains("SyncEvent.NotifPrefIntent(notifType = t.name, enabled = v)"),
        )
    }

    // ═══ V0.104.2: ONLAYN-PRESENCE (0038) ═══

    @Test
    fun `V2 onlayn presence 0038 sxem ve axinini dasiyir`() {
        val sql = read("supabase/migrations/0038_v2_presence.sql")
        val model = read("$main/core/model/Models.kt")
        val reader = read("$main/core/backend/SupabaseReader.kt")
        val engine = read("$main/core/engine/AppEngine.kt")
        val eco = read("$main/core/backend/EcosystemBackend.kt")
        // sxem: sütun + RPC (D-200: prefikssiz) + görünüş sütunu
        assertTrue("profiles.last_seen_at sütunu", sql.contains("add column if not exists last_seen_at"))
        assertTrue(
            "touch_presence RPC (prefikssiz — D-200)",
            sql.contains("function public.touch_presence()") && "fn_touch_presence" !in sql,
        )
        assertTrue("profile_cards.last_seen_min", sql.contains("as last_seen_min"))
        // model + reader
        assertTrue("Person.lastSeenMin", model.contains("val lastSeenMin: Int? = null"))
        assertTrue("reader last_seen_min oxuyur", reader.contains("last_seen_min"))
        // engine: refreshEcosystem → touchPresence (aktivlik nəfəsi)
        assertTrue("engine presence touch", engine.contains("touchPresence()"))
        assertTrue("EcosystemBackend.touchPresence", eco.contains("suspend fun touchPresence()"))
        // xəritə halosu
        val canvas = read("$main/features/map/MaplibreCanvas.kt")
        assertTrue(
            "onlayn halosu qatı (filter on)",
            canvas.contains("qoshul-people-online") &&
                canvas.contains("feature[\"on\"] eq const(true)"),
        )
        assertTrue(
            "pinFeatures onlayn xassəsi",
            canvas.contains("put(\"on\""),
        )
    }

    @Test
    fun `V2 LiquidRail bes slotla alt panel ile paritetdadir`() {
        val shell = read("$main/features/shell/AppShell.kt")
        assertTrue(
            "rail-da Tədbirlər slotu (tab 4)",
            shell.contains("RailItem(Icons.Outlined.Event, Icons.Rounded.Event, \"Tədbirlər\", 4)"),
        )
        assertTrue(
            "rail-da Ana səhifə (V2 dil)",
            shell.contains("\"Ana səhifə\", 0"),
        )
        assertTrue(
            "rail sırası: 5 item (Yarat FAB i==3-də)",
            shell.contains("if (i == 3) {"),
        )
    }

    // ═══ Model (tur marşrutu etiketi — 8-ci addım xəritəsi ilə paritet) ═══

    @Test
    fun `V2 tur pinləri marşrut etiketi daşıyır`() {
        val pins = read("$main/features/map/MapPins.kt")
        assertTrue(
            "MapPin.Tour tipli pin mövcuddur",
            pins.contains("data class Tour(val t: az.qoshul.app.core.model.Tour)"),
        )
        assertEquals(
            "tour pin açarı stabil",
            true,
            pins.contains("is MapPin.Tour -> \"t\${t.id}\""),
        )
    }
}
