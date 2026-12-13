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
            splash.contains("val azure = Color(0xFF007AFF)"),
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
        // şəhər icma çatları (v0.107: community_key + „<Şəhər> şəhər söhbəti“ başlığı)
        val sql = read("supabase/migrations/0105_functions_chat.sql")
        assertTrue(
            "icma çatları title daşıyır",
            sql.contains("community_key") && sql.contains("şəhər söhbəti"),
        )
    }


    // ═══ 3. Alt panel ═══

    @Test
    fun `V2 alt panel 5 slottur ve Xəritə mərkəzdədir`() {
        val shell = read("$main/features/shell/AppShell.kt")
        val eventsScreen = read("$main/features/events/EventsScreen.kt")
        // v0.110 iOS: alt panel klassik tab bar (IosTabBar) — 5 slot
        // dil dəyişib: NavLabel → IosTabItem(label = "…")
        assertTrue(
            "Ana səhifə slotu",
            shell.contains("label = \"Ana səhifə\""),
        )
        assertTrue(
            "Tədbirlər slotu (index=4)",
            shell.contains("label = \"Tədbirlər\"") && shell.contains("selected = index == 4"),
        )
        assertTrue(
            "Söhbətlər slotu qalır",
            shell.contains("label = \"Söhbətlər\""),
        )
        assertTrue(
            "Profil slotu qalır",
            shell.contains("label = \"Profil\""),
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
        // V0.104: köhnə FeedScreen silindi — Tədbirlər yalnız shell-in
        // müstəqil slotundadır (key=4); köhnə ev qalıq deyil
        assertTrue(
            "köhnə ev (FeedScreen) silindi",
            !java.io.File("$main/features/feed/FeedScreen.kt").exists(),
        )
        assertTrue(
            "EventsScreen ana menyu tab zolağı qəbul ETMİR",
            eventsScreen.contains("tabs: (@Composable () -> Unit)?") == false,
        )
    }

    // ═══ 0.98 (0041): ZƏNGİN SEED + SESSİYA/BİLDİRİŞ BƏRPASI ═══

    @Test
    fun `demo seed bütün boş xüsusiyyət cədvəllərini doldurur (v0-107)`() {
        val sql = read("supabase/migrations/0114_demo_seed.sql")
        // istifadəçi direktivi: „databaseyə bütün xüsusiyyətləri test etmək
        // üçün data yerləşdir“ — boş qalan hər cədvəl üçün idempotent seed
        assertTrue("rəylər (reviews)", Regex("insert\\s+into\\s+public\\.reviews", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        assertTrue("məkan rəyləri", Regex("insert\\s+into\\s+public\\.venue_reviews", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        assertTrue("Şip-Şak snap-ları", Regex("insert\\s+into\\s+public\\.ship_shak_snaps", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        assertTrue("24s qeydləri", Regex("insert\\s+into\\s+public\\.user_notes", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        assertTrue("kuponzlar", Regex("insert\\s+into\\s+public\\.user_coupons", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        assertTrue("XP hesabları", Regex("insert\\s+into\\s+public\\.venue_xp_accounts", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        assertTrue("rezervasiyalar", Regex("insert\\s+into\\s+public\\.reservations", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        assertTrue("dostluqlar + match + bildirişlər", Regex("insert\\s+into\\s+public\\.friendships", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        assertTrue("demo söhbətlər (yeni çat sistemi)", Regex("insert\\s+into\\s+public\\.chat_messages", RegexOption.IGNORE_CASE)
                .containsMatchIn(sql))
        // idempotentlik — hər insert NOT EXISTS / ON CONFLICT qorunmalıdır
        val inserts = Regex("insert\\s+into\\s+public\\.[a-z_]+", RegexOption.IGNORE_CASE).findAll(sql).count()
        val guards = Regex("where not exists", RegexOption.IGNORE_CASE).findAll(sql).count() +
            Regex("on conflict", RegexOption.IGNORE_CASE).findAll(sql).count()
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

    // Green Campus spec (2026-12-12): köhnə direktiv ləğv edildi — bu audit testi yeni davranışa uyğun yenidən yazılacaq.

    // ═══ 0.97 (0040): BACKEND↔DB KONTRAKT BƏRPASI ═══

    @Test
    fun `notes_set user_notes sxeminin uc NOT NULL sutununu yazar`() {
        val sql = read("supabase/migrations/0101_schema.sql") +
            read("supabase/migrations/0110_functions_ecosystem.sql")
        assertTrue(
            "notes_set user_name (profildən; username birinci) yazır",
            sql.contains("coalesce(nullif(username, ''),") &&
                sql.contains("coalesce(last_name, ''))"),
        )
        assertTrue(
            "notes_set user_avatar (photo_urls[0]) yazır",
            sql.contains("public.first_photo_url(photo_urls)"),
        )
        assertTrue(
            "notes_set expires_at 24 saat yazır (24s qeyd semantikası)",
            sql.contains("interval '24 hours'"),
        )
        assertTrue(
            "insert bütün NOT NULL sütunları əhatə edir (expires_at default-dur)",
            sql.contains("insert into public.user_notes (user_id, user_name, user_avatar, text, audience)"),
        )
    }


    @Test
    fun `notif_type check app enumu ile uzlasir - SYSTEM ve TOUR`() {
        val sql = read("supabase/migrations/0101_schema.sql")
        // app Domain.kt NotifType: SYSTEM və TOUR daxil — DB check-da
        assertTrue("SYSTEM əlavə edilib", sql.contains("'SYSTEM'"))
        assertTrue("TOUR əlavə edilib", sql.contains("'TOUR'"))
        assertTrue(
            "köhnə dəyərlər qorunur (ACCOUNT daxil)",
            sql.contains("'ACCOUNT'"),
        )
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue(
            "toggleNotifPref serverə yazılır (NotifPrefIntent)",
            engine.contains("fun toggleNotifPref") &&
                engine.contains("SyncEvent.NotifPrefIntent(notifType = t.name, enabled = v)"),
        )
    }


    // ═══ V0.104.2: ONLAYN-PRESENCE (0038) ═══

    @Test
    fun `V2 onlayn presence sxem ve axinini dasiyir (v0-107)`() {
        val schema = read("supabase/migrations/0101_schema.sql")
        val fns = read("supabase/migrations/0104_functions_profiles.sql")
        val views = read("supabase/migrations/0103_views.sql")
        val model = read("$main/core/model/Models.kt")
        val reader = read("$main/core/backend/SupabaseReader.kt")
        val engine = read("$main/core/engine/AppEngine.kt")
        val eco = read("$main/core/backend/EcosystemBackend.kt")
        assertTrue("profiles.last_seen_at sütunu",
            Regex("last_seen_at\\s+timestamptz", RegexOption.IGNORE_CASE).containsMatchIn(schema))
        assertTrue(
            "touch_presence RPC (prefikssiz — D-200)",
            fns.contains("function public.touch_presence()") && "fn_touch_presence" !in fns,
        )
        assertTrue("profile_cards.last_seen_min", views.contains("as last_seen_min"))
        assertTrue("Person.lastSeenMin", model.contains("val lastSeenMin: Int? = null"))
        assertTrue("reader last_seen_min oxuyur", reader.contains("last_seen_min"))
        assertTrue("engine presence touch", engine.contains("touchPresence()"))
        assertTrue("EcosystemBackend.touchPresence", eco.contains("suspend fun touchPresence()"))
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
