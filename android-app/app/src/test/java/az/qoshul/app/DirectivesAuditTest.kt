package az.qoshul.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * D-126..D-134 (v0.44.0) + D-143 (v0.48.0) qoruyucu source-audit testi —
 * istifadəçi direktivlərinin CI-də daimi təsdiqi (TokenAuditTest dili):
 *   D-126: bütün şəhərlər mənbədə (79) + axtarışda şəhər nəticələri;
 *   D-127: SaveableStateProvider GlassNavHost-da;
 *   D-128: window background tema rənginə boyanır + kök fon keçidi;
 *   D-129: Manifest-də runtime icazələri;
 *   D-130: AI FAB liquid glass üzlüyü + index != 1 && index != 2;
 *   D-131: biznes CTA mətnləri PartnersScreen-də YOX;
 *   D-132: „minimum 2“ etiketi + chats izahat barı mətni YOX;
 *   D-133: türkizm/ASCII-dırnaq qalıntıları UI stringlərində YOX;
 *   D-134: push/pop keçidi 2-fazalı (delay 140ms);
 *   D-143: xəritədən +/− həbləri silindi, düzləşdirmə böyütmə yerinə,
 *     kiçiltmə yerinə real lokasiya (telefon datası, mock RƏDD).
 */
class DirectivesAuditTest {

    private fun repoDir(): File {
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "settings.gradle.kts").exists()) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String =
        File(repoDir(), rel).readText()

    private val main: String get() = "app/src/main/java/az/qoshul/app"

    // ═══════════ D-126: şəhərlər ═══════════

    @Test
    fun `D126 Taxonomy 79 seher daşıyır`() {
        // D-151: FakeData main scope-dan silindi — şəhərlər Taxonomy obyektindədir.
        assertEquals("Taxonomy-da 79 şəhər olmalıdır", 79, az.qoshul.app.core.data.Taxonomy.cities.size)
    }

    @Test
    fun `D126 ana menyu axtarışı V3 Axin daxilindedir`() {
        // V0.104 (Faza 6): köhnə Kəşf (FeedScreen + cityHits) SİLİNDİ —
        // axtarış V3 Axın DAXİLİNDƏ (insanlar + postlar; 0044 RPC-ləri).
        // Direktivin ruhu qorunur: axtarış paneli ANA SƏTHDƏDİR, shell
        // header-də YOX; nəticələr elə həmin ekranda görünür.
        val axin = read("$main/features/feed3/AxinScreen.kt")
        val shell = read("$main/features/shell/AppShell.kt")
        assertTrue(
            "Axında axtarış paneli var (hint qorunur)",
            axin.contains("Məkan, insan və ya şəhər axtar..."),
        )
        assertTrue(
            "V3 nəticələr Axın daxilində (axtarış rejimi)",
            axin.contains("search.trim().length >= 2"),
        )
        assertTrue(
            "qlobal axtarış çubuğu shell headerdən LƏĞV edilib",
            !shell.contains("SearchBarField("),
        )
        assertTrue(
            "köhnə Kəşf səthi silindi (V0.104)",
            !java.io.File("$main/features/feed/FeedScreen.kt").exists(),
        )
    }

    // ═══════════ D-127: tab qorunması ═══════════

    @Test
    fun `D127 glassnavhost saveablestateprovider isledir`() {
        val nav = read("$main/core/ui/Nav.kt")
        assertTrue(
            "GlassNavHost SaveableStateProvider içində çəkməlidir",
            nav.contains("SaveableStateProvider"),
        )
    }

    // ═══════════ D-128: ağ flaş həlli ═══════════

    @Test
    fun `D128 window fonu tema rengine boyanır`() {
        val theme = read("$main/core/theme/Theme.kt")
        assertTrue(
            "Theme.kt window background-ı Q.background rənginə boyamalıdır",
            theme.contains("setBackgroundDrawable"),
        )
        val mainAct = read("$main/MainActivity.kt")
        assertTrue(
            "MainActivity kök fonu animateColorAsState ilə keçirməlidir",
            mainAct.contains("animateColorAsState"),
        )
    }

    // ═══════════ D-129: runtime icazələr ═══════════

    @Test
    fun `D129 manifestde icazeler elan edilib`() {
        val mf = read("app/src/main/AndroidManifest.xml")
        listOf(
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.READ_MEDIA_IMAGES",
            "android.permission.READ_EXTERNAL_STORAGE",
            "android.permission.POST_NOTIFICATIONS",
        ).forEach { p ->
            assertTrue("Manifest-də $p olmalıdır", mf.contains(p))
        }
    }

    @Test
    fun `D129 onboarding real launcher işlədir`() {
        val ob = read("$main/features/onboarding/OnboardingScreen.kt")
        assertTrue(
            "Onboarding real permission launcher işlətməlidir",
            ob.contains("rememberLauncherForActivityResult"),
        )
        assertTrue(
            "Şəkil/saxlama kartı əlavə olunmalıdır",
            ob.contains("Şəkil və saxlama"),
        )
    }

    // ═══════════ D-130: AI FAB ═══════════

    @Test
    fun `D130 ai fab liquid glass ve tab qaydası`() {
        val shell = read("$main/features/shell/AppShell.kt")
        assertTrue(
            "AiFab liquidGlassNavBar recipesi istifadə etməlidir",
            shell.contains("liquidGlassNavBar(CircleShape)"),
        )
        assertTrue(
            "Görünüş qaydası: yalnız xəritə (1) və söhbətlər (2) gizli",
            shell.contains("visible = index != 1 && index != 2"),
        )
    }

    // ═══════════ D-131: biznes yalnız ayarlarda ═══════════

    @Test
    fun `D131 partnersde biznes cta metnleri yoxdur`() {
        val p = read("$main/features/partners/PartnersScreen.kt")
        assertTrue(
            "„Öz məkanını əlavə et“ PartnersScreen-də olmamalıdır",
            !p.contains("Öz məkanını əlavə et"),
        )
        assertTrue(
            "„Biznes rejimi — XP endirimi ver“ PartnersScreen-də olmamalıdır",
            !p.contains("Biznes rejimi — XP endirimi ver"),
        )
    }

    @Test
    fun `D131 ayarlarda şirkət dialoqu biznesi açır`() {
        // Loop 29 (direktiv 1.1): D-115 şirkət dialoqu LƏĞV — düymə birbaşa
        // müraciət formasını açır. İşçi (biznes) rejimi girişi itmir:
        // AdminApplyScreen-in altındakı keçid + admin panelin Ayarlar tabı.
        val s = read("$main/features/settings/SettingsScreen.kt")
        val apply = read("$main/features/admin/AdminApplyScreen.kt")
        val panel = read("$main/features/admin/AdminPanelScreen.kt")
        assertTrue(
            "Loop 29: Settings düyməsi müraciət formasına gedir",
            s.contains("Route.AdminApply"),
        )
        assertFalse(
            "Loop 29: köhnə dialoq dili qalmamalıdır",
            s.contains("Biznes rejimini aç"),
        )
        assertTrue(
            "D-131 işçi rejimi girişi QORUNUR — müraciət formasından",
            apply.contains("Biznes (işçi) rejimini aç"),
        )
        assertTrue(
            "D-131 işçi rejimi girişi — admin panelin Ayarlar tabından da",
            panel.contains("Biznes (işçi) rejimi"),
        )
    }

    // ═══════════ D-132: minimum 2 + chats + boş chat ═══════════

    @Test
    fun `D132 iştirakçı etiketi minimum 2 dir`() {
        val c = read("$main/features/events/CreateFinishSheets.kt")
        assertTrue(
            "Etiket „İştirakçı sayı (minimum 2)“ olmalıdır",
            c.contains("İştirakçı sayı (minimum 2)"),
        )
        assertTrue(
            "köhnə „(2–500)“ etiketi qalmamalıdır",
            !c.contains("(2–500)"),
        )
    }

    @Test
    fun `D132 chats izahat barı ləğv edilib`() {
        val ch = read("$main/features/chats/ChatsScreen.kt")
        assertTrue(
            "„Yeni söhbətlər burada açılır“ barı ChatsScreen-də olmamalıdır",
            !ch.contains("Yeni söhbətlər burada açılır"),
        )
    }

    @Test
    fun `D132 boş ai chatı mərkəzləşdirilib`() {
        val a = read("$main/features/assistant/AssistantScreen.kt")
        assertTrue(
            "Boş chatda „İlk mesajı sən yaz“ başlığı olmalıdır",
            a.contains("İlk mesajı sən yaz"),
        )
        assertTrue(
            "Sütun mərkəzə düzülməlidir",
            a.contains("Alignment.CenterHorizontally"),
        )
    }

    // ═══════════ D-133: orfoqrafiya ═══════════

    @Test
    fun `D133 turkizm qalıntıları ui stringlerinde yoxdur`() {
        val banned = listOf(
            "tercih", "Aktiviteyi", "aktivite", "Müştəçi",
            "hərkəsə", "seçenek", "değil", "sadece",
        )
        val root = File(repoDir(), "$main")
        val hits = root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .flatMap { f ->
                // şərhləri kənarlaşdır (yalnız string literallar)
                val noComment = f.readText()
                    .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
                    .replace(Regex("//[^\\n]*"), "")
                banned.map { b -> f.name to b to noComment.contains(b) }
            }.filter { it.second }.toList()
        assertTrue(
            "UI stringlərində türkizm/imla qalıntıları: ${hits.map { it.first }}",
            hits.isEmpty(),
        )
    }

    // ═══════════ D-134: 2-fazalı push/pop ═══════════

    @Test
    fun `D134 push pop keçidi 2 fazalıdır`() {
        val nav = read("$main/core/ui/Nav.kt")
        assertTrue(
            "Girişin 140ms gecikməsi (çıxış fazasından sonra) olmalıdır",
            nav.contains("delayMillis = 140"),
        )
    }

    // ═══════════ Xəritə attribution (D-117 qorunması — v0.44 yoxlaması) ═══════════

    @Test
    fun `xerite overlay lgv qorunur — attribution yoxdur`() {
        val m = read("$main/features/map/MaplibreCanvas.kt")
        assertTrue(
            "MapLibre default overlay (loqo/atribusiya) söndürülmüş qalmalıdır",
            m.contains("overlay = {}"),
        )
    }

    // ═══════════ Əsas rənglər sabit (istifadəçi direktivi: dəyişməz) ═══════════

    @Test
    fun `esas brend rengleri 008B2D ve EAC66C sabitdir`() {
        val c = read("$main/core/theme/Color.kt")
        assertTrue(
            "Yaşıl brend #008B2D sabit qalmalıdır",
            c.contains("0xFF008B2D"),
        )
        assertTrue(
            "Qızılı brend #EAC66C sabit qalmalıdır",
            c.contains("0xFFEAC66C"),
        )
    }

    // ═══════════ D-143: xəritə həbləri (v0.48) ═══════════
    // Direktiv 2026-11-14: „böyüdüb kiçiltmə düymələrini sil, düzləşdirmə
    // düyməsini böyütmə düyməsinin yerinə qoy, kiçiltmə yerinə telefondan
    // alınan dataya görə istifadəçinin lokasiyasına getmək — mock YOX“.

    @Test
    fun `D-143 zoom plus minus hebleri silinir`() {
        val chrome = read("$main/features/map/MapChrome.kt")
        assertFalse(
            "MapChrome-da böyütmə/kiçiltmə həbi qalmamalıdır",
            chrome.contains("Icons.Filled.Add") || chrome.contains("Icons.Filled.Remove"),
        )
        assertFalse(
            "MapZoomControls ləğv olunub — MapControls var",
            chrome.contains("fun BoxScope.MapZoomControls"),
        )
    }

    @Test
    fun `D-143 duzlesdirme birinci heybede lokasiya ikincidedir`() {
        // sütun sırası: Explore (düzləşdirmə) ÜST, MyLocation ALT
        val chrome = read("$main/features/map/MapChrome.kt")
        val iExplore = chrome.indexOf("Icons.Filled.Explore")
        val iMyLoc = chrome.indexOf("Icons.Filled.MyLocation")
        assertTrue("hər iki həb mövcuddur", iExplore >= 0 && iMyLoc >= 0)
        assertTrue(
            "düzləşdirmə (böyütmə yeri) lokasiyadan (kiçiltmə yeri) YUXARIDA",
            iExplore < iMyLoc,
        )
    }

    @Test
    fun `D-143 canvaslar mapcontrols istifade edir ve onzoom yoxdur`() {
        for (f in listOf("MaplibreCanvas.kt", "GoogleMapCanvas.kt")) {
            val src = read("$main/features/map/$f")
            assertTrue("$f MapControls çağırmalıdır", src.contains("MapControls("))
            assertFalse("$f onZoom parametri qalmamalıdır", src.contains("onZoom"))
        }
    }

    @Test
    fun `D-143 istifadeci lokasiyasi mock data ola bilmez`() {
        val loc = read("$main/core/location/QoshulLocation.kt")
        assertTrue(
            "mock provayder fix-ləri rədd edilməlidir (isFromMockProvider)",
            loc.contains("isFromMockProvider"),
        )
        // MapScreen: „mənim yerim“ real fix-dən gəlir — hardcoded dəyər
        // YALNIZ fallback (?: operatoru) kimi qala bilər
        val scr = read("$main/features/map/MapScreen.kt")
        assertTrue(
            "MapScreen QoshulLocation istifadə etməlidir (real fix)",
            scr.contains("QoshulLocation."),
        )
        assertFalse(
            "hardcoded koordinat birbaşa təyinat ola bilməz — fallback olmalıdır",
            Regex("val myLat = \\s*40\\.4093\\s*$", RegexOption.MULTILINE).containsMatchIn(scr),
        )
    }

    // ═══════════ D-144: köhnə loqo ləğv + böyük hərf (v0.49) ═══════════
    // Direktiv 2026-11-14: „hər yerdə köhnə loqonu sil. Qoşul adını
    // böyük hərflə başlat“.

    @Test
    fun `D-144 kohnelogo qaliqilari yoxdur`() {
        // favicon portu (yaşıl kvadrat + halqalar) hər qatda ləğv:
        assertFalse("ic_logo_mark.xml silinməlidir", File(repoDir(), "app/src/main/res/drawable/ic_logo_mark.xml").exists())
        assertFalse("ic_launcher_monochrome.xml (köhnə halqalar) silinməlidir", File(repoDir(), "app/src/main/res/drawable/ic_launcher_monochrome.xml").exists())
        for (f in listOf("ic_launcher.xml", "ic_launcher_round.xml")) {
            val xml = read("app/src/main/res/mipmap-anydpi-v26/$f")
            assertFalse("$f tək-rəngli köhnə qatına istinad etməməlidir", xml.contains("monochrome"))
        }
        // README əsl Git kökündədir (repoDir = android-app/) — mövcuddursa yoxla
        val gitRoot = repoDir().parentFile
        val readme = File(gitRoot, "README.md")
        if (readme.exists()) {
            assertFalse(
                "README-də köhnə favicon şəkli qalmamalıdır",
                readme.readText().contains("favicon.svg"),
            )
        }
    }

    @Test
    fun `D-144 brend marki yeni ikondan gelir`() {
        val ui = read("$main/core/ui/Ui.kt")
        assertTrue(
            "LogoMark yeni brand_mark resursunu çəkməlidir",
            ui.contains("R.drawable.brand_mark"),
        )
        assertTrue(
            "brand_mark.webp mövcuddur (drawable-nodpi)",
            File(repoDir(), "app/src/main/res/drawable-nodpi/brand_mark.webp").exists(),
        )
    }

    @Test
    fun `D-144 qoshul adi boyuk herfle baslayir`() {
        // Görünən brend mətnlərində "qoshul" kiçik başlanğıc YOX
        // (URL/domen kod identifikatorları istisnadır — yalnız UI mətnləri)
        val ui = read("$main/core/ui/Ui.kt")
        assertFalse(
            "Wordmark 'qoshul' kiçik hərflə başlamamalıdır",
            ui.contains("\"qoshul\""),
        )
        // Loop 28 (direktiv: „tətbiqin adı (Qoşul.az / .az uzantısı) tamamilə
        // silinir“): Wordmark komponenti LƏĞV — brend artıq YALNIZ dairəvi
        // loqo ilə təmsil olunur (QoshulLogo); Ui.kt-də ad mətni QALMAMALIDIR
        assertTrue(
            "Loop 28: QoshulLogo komponenti mövcuddur (Wordmark-ın əvəzi)",
            ui.contains("fun QoshulLogo("),
        )
        assertFalse(
            "Loop 28: Wordmark (ad mətni) tamamilə silinməlidir",
            ui.contains("fun Wordmark(") || ui.contains("\".az\""),
        )
        // Header-də də ad yoxdur — yalnız loqo (Loop 28 direktivi 1.1/1.2)
        val shell = read("$main/features/shell/AppShell.kt")
        assertFalse(
            "Loop 28: header-də Wordmark qalmamalıdır",
            shell.contains("Wordmark("),
        )
        assertTrue(
            "Loop 28: header sol küncdə dairəvi loqo (QoshulLogo)",
            shell.contains("QoshulLogo("),
        )
    }

    // ═══════════ D-145: audit v0.49 düzəlişlərinin qorunması ═══════════

    @Test
    fun `D-145 location listener teberligi awaitclose ile qorunur`() {
        // H1: callbackFlow-da return@callbackFlow awaitClose-i atmamalıdır
        val loc = read("$main/core/location/QoshulLocation.kt")
        assertFalse(
            "awaitClose atlanmamalıdır — return@callbackFlow yolverilməz",
            loc.contains("return@callbackFlow"),
        )
        assertTrue(
            "provayderlər fərdi qeydiyyata alınmalıdır (mapNotNull)",
            loc.contains("mapNotNull"),
        )
    }

    @Test
    fun `D-145 xarite kateqoriya filtri events paritetidir`() {
        // H2: tədbir pin-ləri QRUP üzrə filtrlənir (groupOf)
        val scr = read("$main/features/map/MapScreen.kt")
        assertTrue(
            "eventPins groupOf ilə filtrlənməlidir (EventsScreen pariteti)",
            scr.contains("groupOf(it.category) == category"),
        )
    }

    @Test
    fun `D-145 google me markeri sinxronlasdirilir`() {
        // H3: rememberMarkerState ilk pozisiyadan sonra yenilənmir —
        // LaunchedEffect(manual sync) olmalıdır
        val g = read("$main/features/map/GoogleMapCanvas.kt")
        assertTrue(
            "meState.position manual sinxronlaşdırılmalıdır",
            g.contains("meState.position ="),
        )
    }

    @Test
    fun `D-145 seher merkezi fallback ve permission recompose`() {
        // M1: fallback sabit Bakı deyil — findCity(st.city)
        val scr = read("$main/features/map/MapScreen.kt")
        assertTrue(
            "fallback şəhər mərkəzindən gəlməlidir (findCity)",
            scr.contains("findCity(st.city)"),
        )
        // M2: icazə dialoqundan qayıdış recompose tetikləməlidir
        // D-193: callback artıq blok-dur (GPS paneli də oradadır) —
        // locateRequest artırı hələ də granted qolundadır
        assertTrue(
            "launcher callback-i locateRequest-i artırmalıdır",
            scr.contains("locateRequest++"),
        )
    }

    @Test
    fun `D-145 sohbet mesaj acari stabildir`() {
        // M4: LazyColumn key-i body hash-inə deyil, mesaj id-sinə bağlanır
        val a = read("$main/features/assistant/AssistantScreen.kt")
        val c = read("$main/features/chats/ChatsScreen.kt")
        assertTrue("AssistantScreen key = m.id olmalıdır", a.contains("key = { _, m -> m.id }"))
        assertTrue("ChatsScreen key = m.id olmalıdır", c.contains("key = { _, m -> m.id }"))
        assertFalse(
            "köhnə body-hash kompozit açar qalmamalıdır",
            a.contains("body.hashCode()") || c.contains("body.hashCode()"),
        )
        // D-175: typing simulyasiyası SİLİNDİ — cavab serverdən (assistant_reply)
        // bir dəfəyə gəlir; „yazır...“ yalnız Supabase Realtime-dan
        // (TypingIndicator.kt). Uydurma copy(body=shown) yayımı ARTIQ YOXDUR.
        val e = read("$main/core/engine/AppEngine.kt")
        assertFalse(
            "typing simulyasiyası (copy body=shown) qalmamalıdır",
            e.contains(".copy(body = shown)"),
        )
        assertTrue(
            "typing yalnız Realtime (TypingIndicator) olmalıdır",
            File(repoDir(), "$main/core/backend/TypingIndicator.kt").exists(),
        )
    }

    @Test
    fun `D-145 locale bagli formatlar us drdir`() {
        // L4: onluq ayırıcı locale-dən asılı olmamalıdır
        for (f in listOf(
            "$main/features/map/MapScreen.kt",
            "$main/features/venues/VenueDetailScreen.kt",
            "$main/features/partners/PartnersScreen.kt",
            "$main/core/ui/Ui.kt",
            "$main/core/engine/AppEngine.kt",
        )) {
            assertFalse(
                "$f — Locale.US-suz String.format qalmamalıdır",
                read(f).contains("String.format(\""),
            )
        }
    }

    // ═══════════ D-182 (P0.1–P0.3): GPS filtrləri + auth təmizliyi ═══════════

    @Test
    fun `D-182 locateOnce köhnəlik filtri var (elapsedRealtimeNanos)`() {
        val loc = read("$main/core/location/QoshulLocation.kt")
        assertTrue(
            "köhnə fix rədd edilməlidir — 10 s elapsedRealtimeNanos qapısı",
            loc.contains("MAX_FIX_AGE_NS") && loc.contains("elapsedRealtimeNanos"),
        )
        assertTrue(
            "locateOnce accuracy filtri ilə (isUsableFix)",
            loc.contains("isUsableFix(last)"),
        )
    }

    @Test
    fun `D-182 isMock API 31+ (deprecated fallback ilə)`() {
        val loc = read("$main/core/location/QoshulLocation.kt")
        assertTrue(
            "Location.isMock (API 31+) istifadə olunmalıdır",
            loc.contains("location.isMock"),
        )
        // isFromMockProvider yalnız SDK < 31 fallback-i kimi qalır
        assertTrue(
            "isFromMockProvider yalnız deprecated fallback şəklində",
            loc.contains("Suppress(\"DEPRECATION\")"),
        )
    }

    @Test
    fun `D-182 GPS status UI + ayar keçidi var`() {
        val scr = read("$main/features/map/MapScreen.kt")
        assertTrue(
            "„Dəqiq mövqe axtarılır“ göstəricisi olmalıdır",
            scr.contains("Dəqiq mövqe axtarılır"),
        )
        assertTrue(
            "GPS söndürüübsə ayar keçidi (ACTION_LOCATION_SOURCE_SETTINGS)",
            scr.contains("ACTION_LOCATION_SOURCE_SETTINGS"),
        )
        assertTrue(
            "isLocationEnabled yoxlaması (xidmət statusu)",
            scr.contains("QoshulLocation.isLocationEnabled"),
        )
    }

    @Test
    fun `D-182 google girişdə köhnə sessiya təmizlənir + e-poçt müqayisəsi`() {
        val be = read("$main/core/backend/SupabaseBackend.kt")
        // signInWithGoogle DAXİLINDA signOut çağırışı olmalıdır
        val fnStart = be.indexOf("suspend fun signInWithGoogle")
        val fnEnd = be.indexOf("suspend fun", fnStart + 10)
        val fnBody = be.substring(fnStart, if (fnEnd > 0) fnEnd else be.length)
        assertTrue(
            "yeni girişdən əvvəl köhnə sessiya ləğv olunmalıdır",
            fnBody.contains("signOut()"),
        )
        assertTrue(
            "e-poçt müqayisəsi (seçilən hesab ≡ açılan sessiya)",
            fnBody.contains("sessionEmail") && fnBody.contains("googleEmail"),
        )
        // signOut — clearCredentialState (Credential Manager təmizliyi)
        val soStart = be.indexOf("suspend fun signOut")
        val soBody = be.substring(soStart, be.indexOf("}", be.indexOf("clearCredentialState")))
        assertTrue(
            "clearCredentialState çağırılmalıdır (logout tam təmizlik)",
            soBody.contains("clearCredentialState"),
        )
    }

    @Test
    fun `D-182 auth timeout-ları var (15 s)`() {
        val au = read("$main/features/auth/AuthScreen.kt")
        assertTrue(
            "AUTH_TIMEOUT_MS sabiti (15 s) olmalıdır",
            au.contains("AUTH_TIMEOUT_MS = 15_000L"),
        )
        assertTrue(
            "Google girişi timeout-a alınmalıdır",
            au.contains("withTimeoutOrNull(AUTH_UI_TIMEOUT_MS)"),
        )
        assertTrue(
            "GoTrue çağırışları withTimeout içində olmalıdır",
            au.contains("withTimeout(AUTH_TIMEOUT_MS)"),
        )
        assertTrue(
            "vaxtaşımı mesajı istifadəçiyə aydın olmalıdır",
            au.contains("vaxtaşımı"),
        )
    }

    @Test
    fun `D-182 fetchGoogleConfig TTL cache (login gecikməsi)`() {
        val be = read("$main/core/backend/SupabaseBackend.kt")
        assertTrue(
            "m4 /config cache-lənməlidir (TTL)",
            be.contains("GOOGLE_CONFIG_TTL_MS") && be.contains("googleConfigCachedAtMs"),
        )
    }


    // ═══════════ D-183 (P1): MapLibre əsas backend + attribution + ES 3.0 ═══════════

    @Test
    fun `D-183 maplibre esas backenddir (default konfiqurasiyasiz)`() {
        val gradle = read("app/build.gradle.kts")
        assertTrue(
            "MAP_BACKEND default „maplibre“ olmalıdır (D-183 P1)",
            Regex("MAP_BACKEND[\\s\\S]{0,200}\\?: \"maplibre\"").containsMatchIn(gradle),
        )
    }

    @Test
    fun `D-183 attribution xeritede gorunur (OSM kredit)`() {
        // D-187 (sahib direktivi: „xəritədə openstreetmap sözünü sil“):
        // çip xəritədən SİLİNDİ; lisenziya krediti Ayarlar→Haqqında-da
        // qalır (hüquqi tələb). Bu test indi orada sübut edir.
        val settings = read("$main/features/settings/SettingsScreen.kt")
        assertTrue(
            "OSM krediti Ayarlar→Haqqında-da saxlanılmalıdır",
            settings.contains("© OpenStreetMap contributors"),
        )
        val canvas = read("$main/features/map/MaplibreCanvas.kt")
        assertTrue(
            "attribution sabiti („© OpenStreetMap contributors“) qalır — Ayarlar üçün",
            canvas.contains("© OpenStreetMap contributors"),
        )
    }
    @Test
    fun `D-183 manifest OpenGL ES 3 elan olunub`() {
        val mf = read("app/src/main/AndroidManifest.xml")
        assertTrue(
            "uses-feature glEsVersion 0x00030000 olmalıdır (MapLibre v11+)",
            mf.contains("0x00030000"),
        )
    }

    @Test
    fun `D-183 style URL konfiqurasiya olunandir (tile openstreetmap org qadaga)`() {
        val gradle = read("app/build.gradle.kts")
        assertTrue(
            "MAP_STYLE_URL BuildConfig sahəsi olmalıdır (tək konfiq dəyəri)",
            gradle.contains("MAP_STYLE_URL"),
        )
        val canvas = read("$main/features/map/MaplibreCanvas.kt")
        assertFalse(
            "tile.openstreetmap.org production mənbəyi kimi QADAĞDIR",
            canvas.contains("tile.openstreetmap.org"),
        )
        assertTrue(
            "OpenFreeMap (açarsız OSM əsaslı) istifadə olunmalıdır",
            canvas.contains("tiles.openfreemap.org"),
        )
    }


    // ═══════════ D-184 (Loop 3): P1-P2 UX paketi ═══════════

    @Test
    fun `D-184 QRDropDown vahid dropdown komponenti movcuddur`() {
        val ui = read("$main/core/ui/Ui.kt")
        assertTrue(
            "QRDropDown Material3 ExposedDropdownMenuBox üzərində olmalıdır",
            ui.contains("ExposedDropdownMenuBox"),
        )
        assertTrue(
            "48dp+ toxunma hədəfi (height(56dp)) tələbi",
            ui.contains(".height(56.dp)") || ui.contains("heightIn(min = 48.dp)"),
        )
        // dropdown parametrləri: label/options/selected/onPick + allowEmpty
        assertTrue(
            "allowEmpty parametri („Heç nə“ = DB NULL seçimi)",
            ui.contains("allowEmpty: Boolean"),
        )
    }

    @Test
    fun `D-184 profil redakte rememberSaveable ile proses olumune davam edir`() {
        val scr = read("$main/features/profile/ProfileEditScreen.kt")
        assertTrue(
            "forma state-i rememberSaveable olmalıdır (6.1)",
            scr.contains("rememberSaveable"),
        )
        assertFalse(
            "köhnə adi remember { mutableStateOf(st.firstName) } qalmamalıdır",
            "remember { mutableStateOf(st.firstName) }" in scr,
        )
    }

    @Test
    fun `D-184 profil redakteededir grup olcusu budget seviyye diller`() {
        val scr = read("$main/features/profile/ProfileEditScreen.kt")
        assertTrue("qrup ölçüsü sahəsi", scr.contains("Qrup ölçüsü"))
        assertTrue("büdcə sahəsi", scr.contains("Büdcə"))
        assertTrue("səviyyə sahəsi", scr.contains("səviyyə"))
        assertTrue("dillər sahəsi (bilir/öyrənir)", scr.contains("Dillər"))
        assertTrue(
            "„Heç nə“ (DB NULL) seçimi allowEmpty",
            scr.contains("emptyLabel = \"Heç nə\""),
        )
        assertTrue(
            "„Öz aralığım“ min≤max validasiyası",
            scr.contains("min > mx") || scr.contains("mn > mx"),
        )
    }

    @Test
    fun `D-184 ayarlarda hesab bolmesi (e-poct + sifre)`() {
        val scr = read("$main/features/settings/SettingsScreen.kt")
        assertTrue(
            "E-poçt sətri Ayarlar→Hesab-da olmalıdır (6.3)",
            scr.contains("\"E-poçt\""),
        )
        assertTrue(
            "Şifrə sətri Ayarlar→Hesab-da olmalıdır (6.3)",
            scr.contains("\"Şifrə\""),
        )
        assertTrue(
            "updateUserEmail çağırışı (D-167 köçürmə)",
            scr.contains("updateUserEmail"),
        )
        // ProfileEdit-dən KÖÇÜRÜLDÜ — orada qalmamalıdır
        val pe = read("$main/features/profile/ProfileEditScreen.kt")
        assertFalse(
            "e-poçt idarəetməsi ProfileEdit-dən çıxarılmalıdır (6.3)",
            "updateUserEmail" in pe,
        )
    }

    @Test
    fun `D-184 xerite menim yerim zoom 16 ve jest izlemeni dayandirir`() {
        val ml = read("$main/features/map/MaplibreCanvas.kt")
        assertTrue(
            "izləmə rejimində zoom 16 (6.5)",
            ml.contains("zoom = 16.0"),
        )
        assertTrue(
            "jest izləməni dayandırır — SDK CameraMoveReason.Gesture API",
            ml.contains("CameraMoveReason.Gesture"),
        )
        val g = read("$main/features/map/GoogleMapCanvas.kt")
        assertTrue(
            "Google backend pariteti — cameraMoveStartedReason GESTURE",
            g.contains("CameraMoveStartedReason.GESTURE"),
        )
        val scr = read("$main/features/map/MapScreen.kt")
        assertTrue(
            "MapScreen followMe state-i + jest ləğvi",
            scr.contains("followMe = false"),
        )
    }

    @Test
    fun `D-184 serverde null clearing (0004 migrasiyasi)`() {
        val mig = read("../supabase/migrations/0004_functions.sql")
        assertTrue(
            "p_group_size btrim('')='' → NULL yazır",
            mig.contains("when btrim(p_group_size) = '' then null"),
        )
        assertTrue(
            "p_budget btrim('')='' → NULL yazır",
            mig.contains("when btrim(p_budget) = '' then null"),
        )
        // engine setterləri boş stringi ÖTÜRÜR (null yox)
        val eng = read("$main/core/engine/AppEngine.kt")
        assertFalse(
            "setGroupSize köhnə ifBlank{null} toxunma kontraktı qalmamalıdır",
            "groupSize = gs.ifBlank { null }" in eng,
        )
    }


    // ═══════════ D-185 (Loop 4): Snapchat paritet analizi ═══════════

    @Test
    fun `D-185 paritet senedi movcuddur ve 7 kateqoriyani ehative edir`() {
        val doc = read("../docs/feature_parity_snapchat.md")
        listOf(
            "mövqe məxfiliyi", "Streak", "ephemeral", "Stories",
            "Kamera", "kəşfi", "Monetizasiya",
        ).forEach { topic ->
            assertTrue("paritet sənədində \"$topic\" bölməsi olmalıdır", topic in doc)
        }
        // bütün mənbələr rəsmi help.snapchat.com-dur
        assertTrue(
            "mənbələr rəsmi Snapchat kömək mərkəzindən olmalıdır",
            doc.contains("help.snapchat.com/hc/en-us/articles/7012322854932"),
        )
        // kod referansları fayl:sətir formatında
        assertTrue(
            "kod referansları AppEngine sətir göstəricisi ilə",
            doc.contains("AppEngine.kt:"),
        )
    }

    @Test
    fun `D-185 streak gostericisi ProfileScreen statistikasindadir (P3-2)`() {
        val scr = read("$main/features/profile/ProfileScreen.kt")
        assertTrue(
            "giriş seriyası göstəricisi (• + loginStreak) profil statistikasında",
            scr.contains("st.loginStreak") && scr.contains("•"),
        )
    }


    // ═══════════ D-186 (Loop 5): P4 perf baseline + lokal exclude ═══════════

    @Test
    fun `D-186 perf baseline senedi movcuddur ve bolme tahlilini ehative edir`() {
        val doc = read("../docs/perf_baseline.md")
        listOf(
            "lib/", "classes.dex", "res/", "composeResources",
            "maplibre", "R8", "başlanğıc zənciri",
        ).forEach { topic ->
            assertTrue("perf baseline sənədində \"$topic\" olmalıdır", topic in doc)
        }
        assertTrue("APK ölçüsü rəqəmsal qeyd olunmalıdır", "30.5 MB" in doc)
    }

    @Test
    fun `D-186 locale exclude revert edilib ve du-versus-zip dersli seneqlenib (P4-1)`() {
        val gradle = read("app/build.gradle.kts")
        // exclude silinib — yalnız META-INF default qalıb
        assertTrue(
            "maplibre values-* exclude REVERT olunmalıdır (qənaət 7.3 KB idi)",
            "org.maplibre.compose.generated/values-*" !in gradle,
        )
        // revert səbəbi şərhdə sənədləşib
        assertTrue("revert şərhi D-186 düzəlişini göstərməlidir", "DÜZƏLİŞ" in gradle)
        val doc = read("../docs/perf_baseline.md")
        assertTrue(
            "sənəd real ZIP ölçüsünü göstərməlidir (7.3 KB, 0.02%)",
            "7.3 KB" in doc && "0.02%" in doc,
        )
        assertTrue(
            "sənəd du blok ölçüsü dərsini yazmalıdır",
            "du" in doc,
        )
    }

    // ═══════════ D-187 (Loop 6): kəşf/cover/Gemini/ripple/xəritə paketi ═══════════

    @Test
    fun `D-187 like kart siyahisinden qalici silinir ve pass 30 gun penceresindedir`() {
        val sql = read("../supabase/migrations/0004_functions.sql")
        assertTrue("read_swipes 30 günlük PASS pəncərəsi olmalıdır",
            "interval '30 days'" in sql)
        assertTrue("LIKE hərəkətləri həmişə qaytarılır (kart geri gəlmir)",
            "s.action = 'LIKE'" in sql)
    }

    @Test
    fun `D-187 cover sekili serverde saxlanilir ve UIda yumru kunc gosterilir`() {
        val sql = read("../supabase/migrations/0004_functions.sql")
        assertTrue("profiles.cover_image_key sütunu olmalıdır", "cover_image_key" in sql)
        assertTrue("set_cover RPC olmalıdır", "set_cover" in sql)
        val edit = read("app/src/main/java/az/qoshul/app/features/profile/ProfileEditScreen.kt")
        assertTrue("redaktə ekranında cover seçimi olmalıdır",
            "Uzun şəkil (cover)" in edit && "androidxCoverPick" in edit)
        val profile = read("app/src/main/java/az/qoshul/app/features/profile/ProfileScreen.kt")
        // D-204 (Loop 15): cover ARXADA (150dp, Q.rLg künc — CoverImage URL/paket),
        // avatar 1.5× üst-üstə; yumru künc Q.rLg tokenindən gəlir (20dp dəyəri Color.kt-də)
        assertTrue("profil başlığında cover göstərilir (CoverImage, D-204)",
            "coverImageKey" in profile && "CoverImage(" in profile)
        assertTrue("cover Q.rLg yumru künc (rLg=20dp, D-204)",
            "RoundedCornerShape(Q.rLg.dp)" in profile)
        val engine = read("app/src/main/java/az/qoshul/app/core/engine/AppEngine.kt")
        assertTrue("engine setCover + SetCoverIntent göndərir",
            "fun setCover" in engine && "SetCoverIntent" in engine)
    }

    @Test
    fun `D-187 Gemini acar yalniz DBde, klient M4 proksiden istifade edir`() {
        // Təməl zənciri: cədvəl 0001-də, RLS 0002-də
        val sql = read("../supabase/migrations/0001_schema.sql") +
            read("../supabase/migrations/0002_rls.sql")
        assertTrue("ai_api_keys cədvəli yaradılmalıdır", "ai_api_keys" in sql)
        assertTrue("ai_api_keys cədvəli RLS ilə qorunmalıdır",
            read("../supabase/migrations/0002_rls.sql").contains(
                "ALTER TABLE public.ai_api_keys ENABLE ROW LEVEL SECURITY"))
        val gemini = read("app/src/main/java/az/qoshul/app/core/backend/GeminiClient.kt")
        assertTrue("GeminiClient M4 /ai/chat istifadə edir", "/ai/chat" in gemini)
        assertTrue("klientdə Gemini API açarı HARDCODE edilməməlidir",
            "AQ.Ab8" !in gemini && "AIza" !in gemini)
        val engine = read("app/src/main/java/az/qoshul/app/core/engine/AppEngine.kt")
        assertTrue("sendAssistant GeminiClient-ı çağırır",
            "GeminiClient.chat" in engine)
        val m4 = read("../service/src/ai_chat.rs")
        assertTrue("M4 /ai/chat JWT qorumalıdır", "UNAUTHORIZED" in m4)
        assertTrue("M4 açarı ai_api_keys-dən oxuyur", "ai_api_keys" in m4)
    }

    @Test
    fun `D-187 ripple qlobal sondurulub`() {
        val theme = read("app/src/main/java/az/qoshul/app/core/theme/Theme.kt")
        assertTrue("LocalRippleConfiguration=null təmin edilməlidir",
            "LocalRippleConfiguration provides null" in theme)
    }

    @Test
    fun `D-187 xarite attribution cipi silinib ve OSM reng teması tətbiq edilib`() {
        val mapScreen = read("app/src/main/java/az/qoshul/app/features/map/MapScreen.kt")
        assertFalse(
            "xəritə üzərində attribution çipi olmamalıdır (Ayarlar-da qalır)",
            "Text(\n                MAP_ATTRIBUTION" in mapScreen,
        )
        val canvas = read("app/src/main/java/az/qoshul/app/features/map/MaplibreCanvas.kt")
        assertTrue("default stil liberty (OSM Carto) olmalıdır", "styles/liberty" in canvas)
        val palette = read("app/src/main/java/az/qoshul/app/core/theme/MapPalette.kt")
        assertTrue("torpaq OSM bej olmalıdır", "0xFFF2EFE9" in palette)
        assertTrue("su OSM pale mavi olmalıdır", "0xFFAAD3DF" in palette)
        assertTrue("magistral OSM çəhrayı olmalıdır", "0xFFE892A2" in palette)
        val settings = read("app/src/main/java/az/qoshul/app/features/settings/SettingsScreen.kt")
        assertTrue("Ayarlar→Haqqında OSM krediti saxlanılır",
            "OpenStreetMap contributors" in settings)
    }

    @Test
    fun `D-187 maraq bildirilen insanlar Sohbetler siyahisinda gorunur`() {
        val engine = read("app/src/main/java/az/qoshul/app/core/engine/AppEngine.kt")
        assertTrue("AppEngine.likedPeople getter-i olmalıdır", "val likedPeople" in engine)
        // Loop 31: köhnə „Maraq bildirdiyin“ bölməsi vahid server söhbət
        // siyahısı ilə əvəz olundu — maraq DM söhbəti kimi açılır
        val chats = read("app/src/main/java/az/qoshul/app/features/chats/ChatsScreen.kt")
        assertTrue("chatFocus Friend → openDmWith", chats.contains("engine.openDmWith"))
        val match = read("app/src/main/java/az/qoshul/app/features/match/MatchScreen.kt")
        assertTrue("LIKE-dan sonra (match-siz də) chat açılır", "lastLiked" in match)
    }

    @Test
    fun `D-187 profil yuklenme surati — loadAll paralel icra olunur`() {
        val reader = read("app/src/main/java/az/qoshul/app/core/backend/SupabaseReader.kt")
        assertTrue("sorğular async/Deferred ilə paralel başlayır",
            "async {" in reader && "Deferred" in reader)
        assertTrue("venue rəyləri venue_reviews_public görünüşündən oxunur (bug fix)",
            "venue_reviews_public" in reader)
    }

    // ═══════════ D-189: P0 GPS dəqiqlik qapısı (PHASE0 H5) ═══════════

    // ═══════════ D-190 (sahib: „Google login tam düzgün işləməlidir“ —
    // forum/open-source araşdırması: supabase-kt #861/#659, android
    // identity-samples #94/#113, rəsmi troubleshooting guide) ═══════════

    // ═══════════ D-191 (sahib direktivi: „Tam auth sistemi Supabase ilə —
    // Android only“): Rust ayrıca auth backend DEYİL; Supabase = tək həqiqət ═══════════

    // ═══════════ D-192 (sahib direktivi 2026-11-29: „Default/demo hesab
    // məntiqi kökdən sil; giriş keşə yazılsın, açılışda çıxma YOX“) ═══════════

    @Test
    fun `D-192 demo hesab seed-i YOXDUR (təməl zənciri təmizdir)`() {
        val repoRoot = repoDir().parentFile!!
        val dir = java.io.File(repoRoot, "supabase/migrations")
        // QAYDA: heç bir miqrasiya auth.users-ə birbaşa insert ETMƏMƏLİDİR
        val offenders = dir.listFiles { f -> f.name.endsWith(".sql") }!!
            .filter { "insert into auth.users" in it.readText() }
        assertTrue(
            "heç bir migration auth.users-ə birbaşa insert ETMƏMƏLİDİR (tapıldı: ${offenders.map { it.name }})",
            offenders.isEmpty(),
        )
        // QAYDA: demo- prefiksli data YOXDUR
        val demo = dir.listFiles { f -> f.name.endsWith(".sql") }!!
            .filter { "demo-" in it.readText() || "@qoshul.demo" in it.readText() }
        assertTrue("demo məzmun qalması yoxdur (${demo.map { it.name }})", demo.isEmpty())
    }

    @Test
    fun `D-192 Google girişindən əvvəl könüllü signOut QADAĞANDIR`() {
        val backend = read("$main/core/backend/SupabaseBackend.kt")
        // Yalnız getCredential-dən ƏVVƏLKİ hissə yoxlanılır — dialoq ləğv
        // olunarsa köhnə sessiya toxunulmaz qalmalıdır (D-192). Uyğunsuz
        // YENİ sessiyanın təmizlənməsi (e-poçt müqayisəsi) legitimdir.
        val i = backend.indexOf("suspend fun signInWithGoogle")
        val pre = backend.substring(i, backend.indexOf("cm.getCredential", i))
        assertFalse(
            "signInWithGoogle getCredential-dən əvvəl signOut çağırmamalıdır — " +
                "dialoq ləğvi köhnə sessiyanı öldürür, istifadəçi növbəti " +
                "açılışda çıxışda qalır (D-192)",
            "signOut(" in pre,
        )
        // signOut yalnız iki legitim yerdə: ayarlar (istifadəçi niyyəti) + AuthManager.signOut
        val settings = read("$main/features/settings/SettingsScreen.kt")
        assertTrue(
            "Ayarlar ekranında çıxış (istifadəçi niyyəti) qalmalıdır",
            "SupabaseBackend.signOut(" in settings,
        )
    }

    @Test
    fun `D-192 start awaitInitialization istifadə edir — Initializing ilişməsi YOX`() {
        val am = read("$main/core/auth/AuthManager.kt")
        assertTrue(
            "AuthManager.start SDK awaitInitialization gözləməlidir (boş storage-də " +
                "status Initializing-də qalır — supabase-kt 3.9.0)",
            am.contains("awaitInitialization()"),
        )
        assertTrue(
            "5 s müdafiə timeout-u (zəif şəbəkədə sonsuz gözləmə YOX)",
            am.contains("withTimeoutOrNull(5_000L)"),
        )
        assertTrue(
            "Initializing-də diskdən sessiya gəlibsə istifadəçi ÇIXARILMAMALI (currentSessionOrNull yoxlaması)",
            am.contains("currentSessionOrNull()"),
        )
        assertTrue(
            "SettingsSessionManager — sessiya diskə yazılır (SDK autoSaveToStorage)",
            read("$main/core/backend/SupabaseBackend.kt").contains("sessionManager = SettingsSessionManager(Settings())"),
        )
    }

    @Test
    fun `D-191 Rust-da müstəqil Google OAuth backend silinməlidir`() {
        // google_auth.rs → auth.rs (yalnız /config + get_user qalır).
        // QEYD: repoDir() = android-app/ (settings.gradle.kts buradadır),
        // service/ isə repo kökündədir → ../../service/ (CI İşçi dir:
        // android-app/app → yuxarı 2 səviyyə).
        val repoRoot = repoDir().parentFile!!
        val f = java.io.File(repoRoot, "service/src/google_auth.rs")
        assertFalse(
            "service/src/google_auth.rs mövcud OLMAMALI (D-191: auth.rs ilə əvəz olundu)",
            f.exists(),
        )
        // Şərhləri strip edirik — yoxlama YALNIZ koda baxır (şərhdə
        // „SİLİNDİ/JWKS lazım deyil“ izahatları qalmaqdadır, qadağan deyil).
        val auth = java.io.File(repoRoot, "service/src/auth.rs").readText()
        val authCode = auth.replace(Regex("//[^\\n]*"), "")
        assertTrue(
            "auth.rs yalnız konfiq + token doğrulama saxlamalıdır",
            "public_config" in authCode && "get_user" in authCode,
        )
        assertFalse(
            "auth.rs KODUNDA JWKS/googleapis sertifikat fetch-i QADAĞANDIR (validasiya GoTrue-dadır)",
            "googleapis.com" in authCode || "jwks" in authCode.lowercase(),
        )
        val lib = java.io.File(repoRoot, "service/src/lib.rs").readText()
        val libCode = lib.replace(Regex("//[^\\n]*"), "")
        assertFalse(
            "/auth/google/verify ROUTE-U SİLİNMƏLİDİR (app → GoTrue signInWith(IDToken) birbaşa)",
            ".route(\"/auth/google/verify" in libCode,
        )
    }

    @Test
    fun `D-191 Android Supabase tək həqiqət — IDToken və Email`() {
        val backend = read("$main/core/backend/SupabaseBackend.kt")
        assertTrue(
            "Google girişi YALNIZ GoTrue IDToken grant ilə",
            backend.contains("signInWith(IDToken)") && backend.contains("provider = Google"),
        )
        assertTrue(
            "Email qeydiyyat/giriş rəsmi SDK çağırışları",
            backend.contains("signUpWith(Email)") && backend.contains("signInWith(Email)"),
        )
        assertTrue(
            "Nonce qaydası: raw UUID → SHA-256 hex → Google-a hashed, GoTrue-a raw",
            backend.contains("UUID.randomUUID") && backend.contains("setNonce(hashedNonce)") &&
                backend.contains("nonce = rawNonce"),
        )
        // service_role açarı APK-da OLMAMALI — kod-səviyyəli yoxlama
        // (şərhlərdə keçən sözə yox, real identifikatora baxır)
        assertFalse(
            "service_role/serviceRole identifikatoru APK kodunda OLMAMALI",
            Regex("service_?[rR]ole\\w*\\s*=").containsMatchIn(backend),
        )
    }

    @Test
    fun `D-191 signUp e-poçt təsdiqi və şifrə görünürlük keçidi`() {
        val backend = read("$main/core/backend/SupabaseBackend.kt")
        assertTrue(
            "signUp Boolean qaytarır — autoconfirm OFF halı UI-a çatır",
            backend.contains("fun signUp(email: String, password: String, fullName: String?): Boolean"),
        )
        val scr = read("$main/features/auth/AuthScreen.kt")
        assertTrue(
            "„təsdiq linkinə kliklə“ mesajı (email verification state)",
            scr.contains("təsdiq linkinə kliklə"),
        )
        assertTrue(
            "Şifrə görünürlük keçidi (göz ikonu)",
            scr.contains("passwordToggle") && scr.contains("Visibility"),
        )
        assertTrue(
            "GoTrue xətaları aydın tərcümə olunur (raw exception YOX)",
            scr.contains("Invalid login credentials") && scr.contains("already registered"),
        )
    }

    @Test
    fun `D-190 Google login — NoCredential fallback + retry + WEB ID keşi`() {
        val backend = read("$main/core/backend/SupabaseBackend.kt")
        assertTrue(
            "NoCredentialException → GetSignInWithGoogleOption fallback olmalıdır " +
                "(cihazda Google hesabı yoxdursa button flow həmişə UI göstərir)",
            backend.contains("NoCredentialException") &&
                backend.contains("GetSignInWithGoogleOption"),
        )
        assertTrue(
            "GetCredentialInterruptedException təhlükəsiz retry olmalıdır",
            backend.contains("GetCredentialInterruptedException"),
        )
        assertTrue(
            "IDToken grant retry — yalnız şəbəkə xətaları (supabase-kt #861; " +
                "grant idempotentdir, 4xx retry YOX)",
            backend.contains("isRetryableNetError") && backend.contains("CancellationException"),
        )
        assertTrue(
            "requestTimeout builder property-si (supabase-kt #861 — httpConfig " +
                "HttpTimeout iqnor edilir)",
            backend.contains("requestTimeout = 20.seconds"),
        )
        assertTrue(
            "WEB client ID disk keşi — m4 alınmayanda offline fallback",
            backend.contains("cachedWebId") && backend.contains("storeWebId"),
        )
        val scr = read("$main/features/auth/AuthScreen.kt")
        assertTrue(
            "identity_already_exists aydın istifadəçi mesajı (422)",
            scr.contains("identity_already_exists"),
        )
        assertTrue(
            "NoCredential istifadəçi mesajı (hesab əlavə et yolu)",
            scr.contains("NoCredential"),
        )
    }

    @Test
    fun `D-189 GPS dəqiqlik qapısı 20m — PHASE0 H5 düzəlişi`() {
        val loc = read("$main/core/location/QoshulLocation.kt")
        assertTrue(
            "MAX_ACCURACY_M = 20f olmalıdır (master prompt P0: ≤20m; 50m liberal idi)",
            loc.contains("MAX_ACCURACY_M = 20f"),
        )
        // vahid qapı hər yerdə eyni sabitdən oxunur — kodda 50m qalığı qalmamalıdır
        val mapScreen = read("$main/features/map/MapScreen.kt")
        assertFalse(
            "MapScreen-də ≤50m qalığı qalmamalıdır (vahid MAX_ACCURACY_M sabiti)",
            "≤50m" in mapScreen,
        )
        // çip istifadçiyə qapını DİNAMİK göstərir (sabit dəyişsə UI da dəyişir)
        assertTrue(
            "GPS çipi MAX_ACCURACY_M-dən dinamik dəyər göstərməlidir",
            "MAX_ACCURACY_M.toInt()" in mapScreen,
        )
    }


    // ═══════════ D-193: load_home + keş + reload + konum ═══════════

    @Test
    fun `D193 load_home vahid RPC migration-da mövcuddur və oxunur`() {
        val repoRoot = repoDir().parentFile!!
        // D-200: 0004 tarixi mənbədir (fn_load_home); yeni ad load_home
        // 0009 RENAME-dən gəlir — hər ikisi yoxlanılır.
        val m = File(repoRoot, "supabase/migrations/0004_functions.sql").readText()
        assertTrue("load_home PUBLIC sxemdə yaradılmalıdır (Content-Profile uyğunsuzluğu YOX; 0004 tarixi fn_ adı)",
            m.contains("CREATE OR REPLACE FUNCTION public.fn_load_home()"))
        assertTrue("SECURITY DEFINER + pin-lənmiş search_path",
            m.contains("SECURITY DEFINER"))
        val m9 = File(repoRoot, "supabase/migrations/0009_rename_rpc_and_columns.sql").readText()
        assertTrue("D-200: fn_load_home → load_home",
            m9.contains("ALTER FUNCTION public.fn_load_home() RENAME TO load_home;"))
        val reader = read("app/src/main/java/az/qoshul/app/core/backend/SupabaseReader.kt")
        assertTrue("reader fast-path işlədir (loadAllFast)", reader.contains("loadAllFast"))
        assertTrue("fast-path uğursuz olanda legacy fallback qalır",
            reader.contains("loadAllLegacy"))
        assertTrue("load_home RPC çağırılır", reader.contains("\"load_home\""))
    }

    @Test
    fun `D193 disk keşi — açılışda cache-dən, çıxışda silinir`() {
        assertTrue("HomeCache faylı mövcuddur",
            File(repoDir(), "app/src/main/java/az/qoshul/app/core/backend/HomeCache.kt").exists())
        val cache = read("app/src/main/java/az/qoshul/app/core/backend/HomeCache.kt")
        assertTrue("keş istifadəçi ID-sinə görə ayrılır (başqa hesab görməz)",
            cache.contains("user"))
        val engine = read("app/src/main/java/az/qoshul/app/core/engine/AppEngine.kt")
        assertTrue("refreshFromServer keşdən başlayır (HomeCache.load)",
            engine.contains("HomeCache.load"))
        assertTrue("signOut keşi silir (HomeCache.clear)", engine.contains("HomeCache.clear()"))
    }

    @Test
    fun `D193 reload sistemi — ana menyu, profil, söhbətlər pull-to-refresh`() {
        // V0.104: köhnə FeedScreen silindi — engine ekranları (Profil +
        // Söhbətlər) engine.refreshFromServer; V3 Axın öz controller-i ilə
        // (PullToRefreshBox + ctrl.refresh — V3 dili).
        for (screen in listOf("profile/ProfileScreen", "chats/ChatsScreen")) {
            val src = read("app/src/main/java/az/qoshul/app/features/$screen.kt")
            assertTrue(
                "$screen PullToRefreshBox istifadə etməlidir (reload sistemi)",
                src.contains("PullToRefreshBox"),
            )
            assertTrue(
                "$screen engine.refreshFromServer çağırmalıdır",
                src.contains("engine.refreshFromServer()"),
            )
        }
        val axin = read("app/src/main/java/az/qoshul/app/features/feed3/AxinScreen.kt")
        assertTrue(
            "V3 Axın da pull-to-refresh (ctrl.refresh)",
            axin.contains("PullToRefreshBox") && axin.contains("ctrl.refresh()"),
        )
        val engine = read("app/src/main/java/az/qoshul/app/core/engine/AppEngine.kt")
        assertTrue("engine refreshing StateFlow keçirməlidir",
            engine.contains("refreshingV"))
    }

    @Test
    fun `D194 konum — sistem paneli, avto-kamera, app-wide DB yazma`() {
        val loc = read("app/src/main/java/az/qoshul/app/core/location/QoshulLocation.kt")
        assertTrue("icazə sonrası Android SİSTEM paneli (ACTION_LOCATION)",
            loc.contains("Settings.Panel.ACTION_LOCATION"))
        val map = read("app/src/main/java/az/qoshul/app/features/map/MapScreen.kt")
        assertTrue("ilk fix-də kamera avtomatik uçur (avtoFlew)",
            map.contains("autoFlew"))
        val mainAct = read("app/src/main/java/az/qoshul/app/MainActivity.kt")
        assertTrue("MainActivity app-wide konum axını toplayır (reportLocation)",
            mainAct.contains("reportLocation(fix.lat, fix.lng)"))
        // xəritə tabı artıq DB yazmır — yalnız dot/kamera
        assertFalse(
            "MapScreen-in axını DB yazmamalıdır (app-wide tək yol MainActivity-də)",
            map.contains("engine.reportLocation"),
        )
    }

    // ═══════════ D-195: qruplar + D-196: username ═══════════

    @Test
    fun `D195 qrup cədvəlləri və RPC-ləri migration-da mövcuddur`() {
        val repoRoot = repoDir().parentFile!!
        val m = File(repoRoot, "supabase/migrations/0001_schema.sql").readText() +
            File(repoRoot, "supabase/migrations/0004_functions.sql").readText()
        assertTrue("groups cədvəli", m.contains("CREATE TABLE public.groups"))
        assertTrue("group_members cədvəli", m.contains("public.group_members"))
        assertTrue("messages GROUP kind", m.contains("kind = 'GROUP'"))
        // D-200: 0001/0004 tarixi mənbədir (fn_ adları ilə); yeni adlar
        // 0009 RENAME-dən gəlir — hər ikisi yoxlanılır.
        assertTrue("create_group (public, 0004 tarixi)", m.contains("public.fn_create_group"))
        assertTrue("join_group (public, 0004 tarixi)", m.contains("public.fn_join_group"))
        assertTrue("leave_group (public, 0004 tarixi)", m.contains("public.fn_leave_group"))
        val m9 = File(repoRoot, "supabase/migrations/0009_rename_rpc_and_columns.sql").readText()
        assertTrue("D-200: fn_create_group → create_group",
            m9.contains("RENAME TO create_group;"))
        assertTrue("D-200: fn_join_group → join_group",
            m9.contains("RENAME TO join_group;"))
        assertTrue("D-200: fn_leave_group → leave_group",
            m9.contains("RENAME TO leave_group;"))
        assertTrue("RLS aktivdir (groups)",
            File(repoRoot, "supabase/migrations/0002_rls.sql").readText()
                .contains("ALTER TABLE public.groups ENABLE ROW LEVEL SECURITY"))
    }

    @Test
    fun `D195 söhbətlərdə axtarış + qrup yaratma UI mövcuddur`() {
        val chats = read("app/src/main/java/az/qoshul/app/features/chats/ChatsScreen.kt")
        assertTrue("axtarış sahəsi (Loop 31: SearchField)", chats.contains("SearchField"))
        assertTrue("istifadəçi axtarışı nəticəsi", chats.contains("fn: searchUsers") || chats.contains("engine.searchUsers"))
        assertTrue("qrup axtarışı nəticəsi", chats.contains("engine.searchGroups"))
        assertTrue("qrup yaratma dialoqu (CreateGroupSheet)", chats.contains("CreateGroupSheet"))
        // Loop 31: qrup söhbəti yeni sistemdə openGroupChat ilə açılır
        assertTrue("qrup söhbəti (openGroupChat)", chats.contains("openGroupChat"))
        assertTrue("ChatFocus.Target.Group", read("app/src/main/java/az/qoshul/app/core/ui/ChatFocus.kt")
            .contains("data class Group"))
    }

    @Test
    fun `D196 username formatları TAM AYRIDIR (user=nöqtə, qrup=alt xətt)`() {
        val repoRoot = repoDir().parentFile!!
        val m = File(repoRoot, "supabase/migrations/0001_schema.sql").readText() +
            File(repoRoot, "supabase/migrations/0004_functions.sql").readText()
        // user: [a-z0-9] + NÖQTƏ ilə
        assertTrue("istifadəçi username formatı nöqtəlidir",
            m.contains("~ '^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$'"))
        // qrup: alt xətt — nöqtə QADAĞAN
        assertTrue("qrup username formatı alt xəttdir (nöqtə yox)",
            m.contains("~ '^[a-z0-9][a-z0-9_]{2,29}$'"))
        assertTrue("unikal index (profiles.username)",
            m.contains("profiles_username_key"))
        assertTrue("search_users RPC", m.contains("search_users"))
        assertTrue("search_groups RPC", m.contains("search_groups"))
        assertTrue("avto-generasiya (translitterasiya)",
            m.contains("translate"))
    }

    @Test
    fun `D196 profildə username sahəsi var`() {
        val edit = read("app/src/main/java/az/qoshul/app/features/profile/ProfileEditScreen.kt")
        assertTrue("ProfileEdit-də username sahəsi", edit.contains("Username"))
        assertTrue("engine.setUsername çağırılır", edit.contains("engine.setUsername"))
        val engine = read("app/src/main/java/az/qoshul/app/core/engine/AppEngine.kt")
        assertTrue("SaveProfileIntent username daşıyır",
            read("app/src/main/java/az/qoshul/app/core/backend/Sync.kt")
                .contains("val username: String? = null"))
    }

    // ═══════════ D-197: xəritə mətnləri ═══════════

    @Test
    fun `D197 xəritədə bizim olmadığımız mətnlər gizlədilir`() {
        val ml = read("app/src/main/java/az/qoshul/app/features/map/MaplibreCanvas.kt")
        assertTrue("symbol layer-lar stildən SİLİNİR (fetchNoLabelStyle)",
            ml.contains("fetchNoLabelStyle"))
        assertTrue("no-label stil keşlənir", ml.contains("noLabelStyleCache"))
        assertTrue("app açılışında əvvəlcədən istila (warmNoLabelStyle)",
            read("app/src/main/java/az/qoshul/app/QoshulApplication.kt")
                .contains("warmNoLabelStyle"))
        val g = read("app/src/main/java/az/qoshul/app/features/map/GoogleMapCanvas.kt")
        // administrative labels YALNIZ D-197 blokunda var (köhnə stildə yox idi)
        assertTrue("Google: POI/yol/inzibati mətnlər söndürülüb (D-197)",
            g.contains("D-197") && g.contains("administrative"))
    }

    // ═══════════ D-198: linter 0 planı ═══════════

    // ═══════════ TƏMƏL ZƏNCİRİ (2026-11-29 yenidənqurma) ═══════════
    // Qaydalar: hər şey `public` sxemdə; RPC-lərdə DEFAULT arqument YOX
    // (PostgREST overload qərarı ilk açarla gedir — save_profile(p_interests)
    // xətasının kökü); RLS hər cədvəldə; storage öz qovluğuna yazır.

    @Test
    fun `T1 hər şey public sxemindədir — api sxemi yoxdur`() {
        val repoRoot = repoDir().parentFile!!
        val dir = java.io.File(repoRoot, "supabase/migrations")
        val offenders = dir.listFiles { f -> f.name.endsWith(".sql") }!!
            .filter { Regex("create\\s+(or replace\\s+)?(function|view|table)\\s+api\\.",
                RegexOption.IGNORE_CASE).containsMatchIn(it.readText()) }
        assertTrue("api sxemində obyekt YOXDUR (${offenders.map { it.name }})", offenders.isEmpty())
    }

    @Test
    fun `T2 RPC funksiyalarında DEFAULT arqument YOX (PostgREST overload qədası)`() {
        val repoRoot = repoDir().parentFile!!
        val m = File(repoRoot, "supabase/migrations/0004_functions.sql").readText()
        // p_* parametri «default» açar sözü ilə təyin OLUNMAMALI
        val bad = Regex("p_\\w+\\s+[\\w\\s]+?\\sdefault\\s", RegexOption.IGNORE_CASE)
            .findAll(m).map { it.value }.toList()
        assertTrue("RPC parametrlərində default YOXDUR (tapıldı: $bad)", bad.isEmpty())
    }

    @Test
    fun `T3 null açarlar ATILMIR — JsonNull göndərilir (PGRST202 kökü)`() {
        val me = read("app/src/main/java/az/qoshul/app/core/backend/MapEvent.kt")
        assertTrue("rpcCall null → JsonNull (tam açar dəsti)",
            me.contains("null -> put(k, JsonNull)"))
        assertFalse("null açar atma bloku qalmamalıdır", "null -> {}" in me)
    }

    @Test
    fun `T4 storage bucket-lər öz qovluğuna yazır (avatars və covers)`() {
        val repoRoot = repoDir().parentFile!!
        val m = File(repoRoot, "supabase/migrations/0006_storage.sql").readText()
        assertTrue("avatars bucket public oxunuşlu", m.contains("'avatars', 'avatars', true"))
        assertTrue("covers bucket", m.contains("'covers', 'covers', true"))
        assertTrue("INSERT yalnız öz qovluğuna (auth.uid foldername)",
            m.contains("bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text"))
        val be = read("app/src/main/java/az/qoshul/app/core/backend/SupabaseBackend.kt")
        assertTrue("uploadPhoto avatars/ və covers/ yollarını məhdudlaşdırır",
            be.contains("avatars/") && be.contains("covers/"))
        assertTrue("uploadUserPhoto öz uid qovluğuna yazır",
            be.contains("\$dir/\$uid/\$name-"))
        assertTrue("public URL qaytarılır (photo_urls[0] üçün)",
            be.contains("/storage/v1/object/public/"))
    }

    @Test
    fun `T5 save_profile TƏK jsonb parametr (0007) — hər APK işləyər`() {
        val repoRoot = repoDir().parentFile!!
        val m = File(repoRoot, "supabase/migrations/0007_jsonb_rpc_and_username.sql").readText()
        // PostgREST „single UNNAMED json parameter“: parametr ADSIZ olmalıdır —
        // adlı parametr named-arg axtarışına düşür və fallback işləmir.
        // Body TAM jsonb parametrə düşür — qismən açar dəsti də işləyir.
        // D-200: 0007 tarixi mənbədir və fn_ adını daşıyır; yeni ad
        // save_profile 0009 RENAME-dən gəlir (aşağıdakı ayrıca assert).
        assertTrue("tək ADSIZ jsonb parametr (0007, tarixi fn_ adı)",
            Regex("CREATE OR REPLACE FUNCTION public\\.fn_save_profile\\(jsonb\\) RETURNS boolean").containsMatchIn(m))
        assertTrue("body-də \$1 alias",
            m.contains("p_payload jsonb := \$1;"))
        // köhnə 21-parametrli imza DROP edilməlidir (arqumentlər p_payload->>'p_x' ilə oxunur)
        assertTrue("köhnə imza drop",
            Regex("DROP FUNCTION IF EXISTS public\\.fn_save_profile\\(").containsMatchIn(m))
        assertTrue("declare çıxarışı: p_first_name jsonb-dən",
            m.contains("p_first_name text := nullif(p_payload ->> 'p_first_name', '')::text;"))
        assertTrue("jsonb siyahı açarları: p_languages",
            m.contains("p_languages jsonb := p_payload -> 'p_languages';"))
        assertTrue("grant authenticated (jsonb imza)",
            m.contains("GRANT EXECUTE ON FUNCTION public.fn_save_profile(jsonb) TO authenticated"))
        // semantika qorunur: NULL = saxla (coalesce), boş string = təmizlə
        assertTrue("coalesce saxlama semantikası", m.contains("coalesce(p_first_name, first_name)"))
        // D-200: yeni ad — 0009 RENAME + compat shim (köhnə APK ≤0.74 ötürəni)
        val m9 = File(repoRoot, "supabase/migrations/0009_rename_rpc_and_columns.sql").readText()
        assertTrue("D-200: fn_save_profile(jsonb) → save_profile",
            m9.contains("ALTER FUNCTION public.fn_save_profile(jsonb) RENAME TO save_profile;"))
        assertTrue("D-200: compat shim köhnə APK-ları ötürür",
            m9.contains("SELECT public.save_profile(\$1)"))
    }

    @Test
    fun `T8 adlar username birinci dərəcəlidir (axtarış, söhbət, names)`() {
        val repoRoot = repoDir().parentFile!!
        val m = File(repoRoot, "supabase/migrations/0007_jsonb_rpc_and_username.sql").readText()
        assertTrue("profile_cards görünüşünə username düşür",
            m.contains("coalesce(username, '') as username"))
        assertTrue("load_home names/people → username sahəsi",
            Regex("coalesce\\(username, ''\\) as username").containsMatchIn(m))
        val eng = read("app/src/main/java/az/qoshul/app/core/model/Models.kt")
        assertTrue("Person.handle: @username (fallback ad.soyad)",
            eng.contains("val handle: String get() = if (username.isBlank()) fullName else \"@\$username\""))
        val chats = read("app/src/main/java/az/qoshul/app/features/chats/ChatsScreen.kt")
        assertTrue("axtarış nəticəsi @username başlıq",
            chats.contains("title = if (u.username.isNotBlank()) \"@\${u.username}\" else u.displayName"))
        // Loop 31: söhbət başlıqları serverdən (chat_conversations — DM
        // başlığı qarşı tərəfin adı); axtarışda @username birinci dərəcəli
    }

    @Test
    fun `T9 DB-dəki HƏR şəxsi sahə qeydiyyatda istifadə olunur (0009)`() {
        // sahib direktivi: „databasedə olan hər field proqramda istifadə
        // olunmalıdır, qeydiyyat hissəsini genişləndir“
        val eng = read("app/src/main/java/az/qoshul/app/core/engine/AppEngine.kt")
        // engine-də HƏR profil sahəsi üçün setter var (0009 əvvəl
        // university/workField/goals/availability setter-i ÜMUMİYYƏTLƏ yox idi)
        listOf(
            "fun setCity(", "fun setStatus(", "fun setUniversity(", "fun setWorkField(",
            "fun setLanguages(", "fun setGoals(", "fun setPersonality(", "fun setAvailability(",
            "fun setGroupSize(", "fun setBudget(", "fun setInterests(",
        ).forEach { s ->
            assertTrue("engine-də $s setter-i olmalıdır", eng.contains(s))
        }
        // son paket (finishOnboarding) BÜTÜN sahələri daşıyır
        listOf(
            "university = universityV", "workField = workFieldV", "languages = languagesV",
            "goals = goalsV", "personality = personalityV", "availability = availabilityV",
            "groupSize = groupSizeV", "budget = budgetV",
        ).forEach { s ->
            assertTrue("final paketdə $s olmalıdır", eng.contains(s))
        }
        val onb = read("app/src/main/java/az/qoshul/app/features/onboarding/OnboardingScreen.kt")
        // onboarding addımları BÜTÜN setter-ləri çağırır
        listOf(
            "engine.setCity(", "engine.setStatus(", "engine.setUniversity(", "engine.setWorkField(",
            "engine.setLanguages(", "engine.setGoals(", "engine.setPersonality(", "engine.setAvailability(",
            "engine.setGroupSize(", "engine.setBudget(",
        ).forEach { s ->
            assertTrue("onboarding-də $s çağırılmalıdır", onb.contains(s))
        }
    }

    @Test
    fun `T10 onboarded keşi istifadəçiyə aiddir — ana ekran flash yox (0009)`() {
        // sahib direktivi: „hesab yaradılarkən səvhən ana ekranın görünməsi
        // ehtimalını aradan qaldır“ — köhnə qlobal keş əvvəlki hesabdan
        // qalaraq YENİ qeydiyyatda SignedIn(true) verirdi (ana menyu flash).
        val am = read("app/src/main/java/az/qoshul/app/core/auth/AuthManager.kt")
        assertTrue("keş user-id ilə yazılır", am.contains("onboarded_user"))
        assertTrue("keş oxunuşuda user yoxlanılır",
            Regex("if \\(cachedUser == uid\\) true else null").containsMatchIn(am))
        assertTrue("başqa istifadəçinin keşi etibarsızdır",
            Regex("if \\(mem\\.first == uid\\) mem\\.second else null").containsMatchIn(am))
    }

    @Test
    fun `T11 0008 — jsonb typeof qoruması (22023 kökü)`() {
        val m = File(repoDir().parentFile!!, "supabase/migrations/0008_jsonb_null_guards.sql").readText()
        // JSON-null → SQL NULL (yeni APK-nın JsonNull tam dəsti işləyir)
        assertTrue("languages typeof qoruması",
            m.contains("case when jsonb_typeof(p_payload -> 'p_languages') = 'array'"))
        assertTrue("interests typeof qoruması (22023: jsonb_array_elements_text jsonb-null üzrə partlayırdı)",
            m.contains("case when jsonb_typeof(p_payload -> 'p_interests') = 'array'"))
        assertTrue("personality yalnız object", m.contains("= 'object'"))
        // data təmiri: jsonb-'null' yazılmış dəyərlər normal hala qayıdır
        assertTrue("languages təmiri", m.contains("UPDATE public.profiles SET languages    = '[]'::jsonb WHERE jsonb_typeof(languages) = 'null'"))
    }

    @Test
    fun `T6 RLS hər cədvəldə + XP yazı cədvəllərində DML revoke`() {
        val repoRoot = repoDir().parentFile!!
        val m2 = File(repoRoot, "supabase/migrations/0002_rls.sql").readText()
        listOf("profiles", "events", "messages", "swipes", "user_interests",
               "groups", "group_members", "reservations", "coupons_offers")
            .forEach { tbl ->
                assertTrue("RLS: public.$tbl",
                    m2.contains("ALTER TABLE public.$tbl ENABLE ROW LEVEL SECURITY"))
            }
        listOf("xp_events", "venue_xp_accounts", "venue_xp_ledger",
               "xp_card_nonces", "rate_limit_buckets").forEach { tbl ->
            assertTrue("XP DML revoke: public.$tbl",
                m2.contains("REVOKE INSERT, UPDATE, DELETE ON public.$tbl FROM authenticated"))
        }
    }

    @Test
    fun `T7 funksiya qrantları — anon revoke, authenticated grant (app RPC-ləri)`() {
        val repoRoot = repoDir().parentFile!!
        // D-200: 0004 tarixi mənbədir (fn_ adları ilə); 0009 RENAME grant-ları
        // OID-lə birlikdə saxlayır → son vəziyyət = 0004 qrantı + 0009 rename.
        val m = File(repoRoot, "supabase/migrations/0004_functions.sql").readText()
        // daxili köməkçi: anon-a AÇIQ OLMAMALI (istənilən istifadəçiyə XP yazır)
        val award = m.substringAfter("CREATE OR REPLACE FUNCTION public.fn_award_xp")
        assertTrue("award_xp yalnız service_role (istismar qapısı)",
            award.contains("GRANT EXECUTE ON FUNCTION public.fn_award_xp(uuid, text, integer, text) TO service_role"))
        assertFalse("award_xp authenticated üçün AÇIQ DEYİL",
            "GRANT EXECUTE ON FUNCTION public.fn_award_xp(uuid, text, integer, text) TO authenticated" in m)
        assertTrue("load_home authenticated üçün açıqdır",
            m.contains("GRANT EXECUTE ON FUNCTION public.fn_load_home() TO authenticated"))
        // D-200: 0009 hər ikisini yeni adlara keçirir
        val m9 = File(repoRoot, "supabase/migrations/0009_rename_rpc_and_columns.sql").readText()
        assertTrue("D-200: fn_award_xp → award_xp",
            m9.contains("ALTER FUNCTION public.fn_award_xp(uuid, text, integer, text) RENAME TO award_xp;"))
        assertTrue("D-200: fn_load_home → load_home",
            m9.contains("ALTER FUNCTION public.fn_load_home() RENAME TO load_home;"))
    }

    // ═══════════ D-200: RPC + sütun adlandırması (0009) ═══════════

    @Test
    fun `D200 APK-da fn_ prefiksli RPC stringi YOXDUR`() {
        // Adlandırma qaydası (araşdırma: supabase.com/docs/guides/database/
        // functions + sqlstyle.guide): RPC = fel_isim snake_case, fn_/sp_
        // prefiksi YOX. Bütün backend çağırış faylları təmiz olmalıdır.
        val files = listOf(
            "core/backend/MapEvent.kt", "core/backend/SupabaseReader.kt",
            "core/backend/Sync.kt", "core/backend/BackendConfig.kt",
            "core/backend/HomeCache.kt", "core/engine/AppEngine.kt",
        )
        for (rel in files) {
            val src = read("$main/$rel")
            assertFalse("$rel: \"fn_ prefiksli RPC stringi qalmamalıdır",
                "\"fn_" in src)
        }
    }

    @Test
    fun `D200 əsas RPC-lər yeni adlarla çağırılır`() {
        val mapEvent = read("$main/core/backend/MapEvent.kt")
        // save_profile — rpcCall( ... "save_profile" (jsonb tam-açar kontraktı ilə)
        assertTrue("MapEvent-də \"save_profile\" RPC çağırışı",
            Regex("rpcCall\\(\\s*\"save_profile\"").containsMatchIn(mapEvent))
        listOf(
            "\"create_event\"", "\"join_event\"", "\"send_message\"",
            "\"update_location\"", "\"daily_login\"",
        ).forEach { s ->
            assertTrue("MapEvent-də $s olmalıdır", mapEvent.contains(s))
        }
        val reader = read("$main/core/backend/SupabaseReader.kt")
        assertTrue("reader load_home çağırır", reader.contains("rpc(function = \"load_home\")"))
        assertTrue("reader recommend_events çağırır", reader.contains("\"recommend_events\""))
    }

    @Test
    fun `D200 migration 0009 — rename + shim + role sütunları`() {
        val repoRoot = repoDir().parentFile!!
        val m9 = File(repoRoot, "supabase/migrations/0009_rename_rpc_and_columns.sql").readText()
        // (1) role → app_role / group_role (R2: SQL-standart reserved `role`)
        assertTrue("profiles.role → app_role",
            m9.contains("ALTER TABLE public.profiles RENAME COLUMN role TO app_role;"))
        assertTrue("group_members.role → group_role",
            m9.contains("ALTER TABLE public.group_members RENAME COLUMN role TO group_role;"))
        // (2) trigger funksiyaları üçün shim YOX (trigger-lər OID ilə izləyir)
        assertFalse("touch_updated_at üçün compat shim YOXDUR (trigger-only)",
            m9.contains("compat: fn_touch_updated_at"))
        // (3) köməkçi funksiyalar da yenidən adlandırılır
        assertTrue("fn_touch_updated_at → touch_updated_at",
            m9.contains("RENAME TO touch_updated_at;"))
        assertTrue("fn_ensure_profile → ensure_profile",
            m9.contains("RENAME TO ensure_profile;"))
        // (4) JWT 'role' claim-i toxunulmaz (yalnız SÜTUN adı dəyişir)
        assertTrue("JWT role claim qalır (service_role yoxlaması)",
            m9.contains("request.jwt.claims"))
        // (5) view: app_role
        assertTrue("profile_cards view-da app_role",
            m9.contains("ALTER VIEW public.profile_cards RENAME COLUMN role TO app_role;"))
        // (6) is_staff: app_role oxuyur
        assertTrue("is_staff p.app_role oxuyur", m9.contains("p.app_role"))
        // (7) qalan borderline sözlər saxlanılır (PG non-reserved — sənədləşib)
        assertTrue("0009 qayda qeydi: note/location/level/key saxlanılır",
            m9.contains("note/location/language/level/key/status saxlanılır"))
    }

    // ═══════════ D-202..D-204 (Loop 15): insanlar + media ═══════════

    @Test
    fun `D202 people_for_you migration-da mövcuddur + qrantları`() {
        val repoRoot = repoDir().parentFile!!
        val m = File(repoRoot, "supabase/migrations/0010_people_media.sql").readText()
        assertTrue("people_for_you RPC", m.contains("FUNCTION public.people_for_you(p_limit integer)"))
        assertTrue("SECURITY DEFINER", m.contains("SECURITY DEFINER"))
        assertTrue("anon revoke", m.contains("REVOKE ALL ON FUNCTION public.people_for_you(integer) FROM PUBLIC, anon"))
        assertTrue("authenticated grant", m.contains("GRANT EXECUTE ON FUNCTION public.people_for_you(integer) TO authenticated"))
        assertTrue("DEFAULT arqument YOX (T2)", "DEFAULT 20" !in m)
        assertTrue("crash-qoruması: anonim → boş siyahı", m.contains("return '[]'::jsonb"))
        assertTrue("first_photo_url typeof qoruması", m.contains("jsonb_typeof"))
        assertTrue("add_profile_photo RPC", m.contains("FUNCTION public.add_profile_photo(p_image_url text)"))
        assertTrue("set_event_image RPC", m.contains("FUNCTION public.set_event_image(p_event_id text, p_image_url text)"))
        assertTrue("events.image_url sütunu", m.contains("ADD COLUMN image_url text"))
    }

    @Test
    fun `D202 PeopleScreen server tərəfli + müdafiəli parse`() {
        val f = File(repoDir(), "app/src/main/java/az/qoshul/app/features/people/PeopleScreen.kt")
        assertTrue("PeopleScreen faylı", f.exists())
        val s = f.readText()
        assertTrue("people_for_you RPC çağırışı", s.contains("people_for_you"))
        assertTrue("parse null-qorumalı (contentOrNull)", s.contains("contentOrNull"))
        assertTrue("runCatching — crash YOX", s.contains("runCatching"))
        assertTrue("boş siyahı fallback", s.contains("emptyList()"))
        assertTrue("swipe server avtoriteti (engine.swipe)", s.contains("engine.swipe("))
        assertTrue("foto URL (AvatarImage)", s.contains("AvatarImage("))
    }

    @Test
    fun `D203 şəkil editoru axını — seç → kəs → təsdiq → kayd et → DB`() {
        val f = File(repoDir(), "app/src/main/java/az/qoshul/app/features/media/ImageEditorScreen.kt")
        assertTrue("ImageEditorScreen faylı", f.exists())
        val s = f.readText()
        assertTrue("kəs çərçivəsi (aspectRatio/ratio)", s.contains("ratio"))
        assertTrue("zoom/pan (transformable)", s.contains("transformable"))
        assertTrue("fırlanma", s.contains("rot"))
        assertTrue("TƏSDİQ addımı", s.contains("Təsdiqlə"))
        assertTrue("KAYD ET addımı → DB", s.contains("Kayd et"))
        assertTrue("set_avatar yoluna düşür (AVATAR)", s.contains("ImageEditorKind.AVATAR -> engine.setAvatar(u)"))
        assertTrue("set_cover (COVER)", s.contains("ImageEditorKind.COVER -> engine.setCover(u)"))
        assertTrue("add_profile_photo (PROFILE_PHOTO)", s.contains("ImageEditorKind.PROFILE_PHOTO -> engine.addProfilePhoto(u)"))
        assertTrue("set_event_image (EVENT)", s.contains("ImageEditorKind.EVENT -> engine.setEventImage("))
    }

    @Test
    fun `D203 hər şəkil sistemi istifadəçi seçiminə açıqdır`() {
        val pe = read("$main/features/profile/ProfileEditScreen.kt")
        // Loop 22 (Faza II) sahib direktivi: avatar seçimi MƏCBURİ MƏRKƏZİ
        // POP-UP redaktorla (zoom/kəs → yadda saxla → set_avatar). D-203-ün
        // MƏQSƏDİ qorunur — hər şəkil seçimi redaktordan keçərək DB-yə yazılır;
        // Route.ImageEditor("AVATAR") push-u və 6-lıq qalereya sahəsi
        // ("Şəkil əlavə et (maks 6)") Faza II ilə ləğv edilib (tək şəkil).
        assertTrue(
            "avatar → MƏCBURİ pop-up redaktor",
            pe.contains("ProfilePhotoCropDialog("),
        )
        val ppd = read("$main/features/media/ProfilePhotoCropDialog.kt")
        assertTrue(
            "pop-up redaktor zoom/kəs/fırlanma verir",
            ppd.contains("transformable") && ppd.contains("cropTransformed"),
        )
        assertTrue(
            "pop-up → set_avatar → DB",
            ppd.contains("engine.setAvatar(u)"),
        )
        assertTrue("cover → editor", pe.contains("Route.ImageEditor(\"COVER\""))
        val onb = read("$main/features/onboarding/OnboardingScreen.kt")
        assertTrue(
            "onboarding real şəkil seçimi → məcburi pop-up redaktor",
            onb.contains("ProfilePhotoCropDialog("),
        )
        val ed = read("$main/features/events/EventDetailSheet.kt")
        assertTrue("tədbir şəkli → editor", ed.contains("Route.ImageEditor("))
        assertTrue("tədbir şəkli EVENT rejimi", ed.contains("\"EVENT\""))
    }

    @Test
    fun `D204 profil başlığı — cover ARXADA, avatar 1,5×`() {
        val ps = read("$main/features/profile/ProfileScreen.kt")
        // 0.96 (istifadəçi direktivi — üst hissənin stili dəyişdi): avatar
        // cover-dən ŞÜŞƏ HERO kartına köçdü — 96dp, kart cover-ə 44dp
        // üst-üstə düşür (offset), mətn sola yaslanır
        assertTrue("avatar 96dp hero kartında", ps.contains(".size(96.dp)"))
        assertFalse("köhnə 84dp yoxdur", ".size(84.dp)" in ps)
        assertTrue("hero kartı cover-ə üst-üstə (offset -44)", ps.contains("offset(y = (-44).dp)"))
        // Loop 33 (direktiv 3.2): full-bleed cover — 232dp, kenardan-kənara,
        // aşağı kənarda yumşaq blur + gradient keçid (oxunaqlıq qatı)
        assertTrue("cover 232dp (kenardan-kənara)", ps.contains(".height(232.dp)"))
        assertTrue("yumşaq blur zolağı (0.96: animasiyalı)", ps.contains(".androidxSoftBlur(blurRadius)"))
        assertTrue("gradient keçid", ps.contains("verticalGradient"))
        assertTrue("CoverImage URL komponenti", ps.contains("CoverImage("))
    }

    @Test
    fun `D204 söhbət marginləri düzəldilib`() {
        // Loop 31: çat UI TAM yenidən yazıldı — yeni ritm (sətir 10dp +
        // 14dp kart boşluğu; 12dp qalığı hələ də yoxdur)
        val ch = read("$main/features/chats/ChatsScreen.kt")
        assertTrue("yeni sətir ritmi", ch.contains(".padding(horizontal = 4.dp, vertical = 10.dp)"))
        assertTrue("12dp qalığı yoxdur", ".padding(vertical = 12.dp)" !in ch)
    }

    @Test
    fun `D204 şəkil adlandırması — URL və paket ayırımı təmiz`() {
        val ui = read("$main/core/ui/Ui.kt")
        assertTrue("PersonMiniCard photoUrl parametri (server foto)",
            ui.contains("photoUrl: String = \"\""))
        assertTrue("CoverImage komponenti (URL + paket)", ui.contains("fun CoverImage("))
        val rd = read("$main/core/backend/SupabaseReader.kt")
        assertTrue("events.image_url parse", rd.contains("this[\"image_url\"]"))
    }

    // ═══════════ Loop 16 — D-205..D-209 (sahib direktivi 2026-12-01) ═══════════

    @Test
    fun `Loop21 məkanlar ƏVVƏLKİ yerdə — header ikonu, tab-4 YOX`() {
        // Sahib direktivi (Loop 21): „məkanlar yerini əvvəlki yerə qaytar“ —
        // D-205-in yerləşdirməsi LƏĞV (məzmunu Tərəfdaşlar ekranında qalır).
        // Loop 28 (sahib direktivi 2.1: „əsas səhifədəki ayrı tərəfdaşlar
        // ikonu ləğv edilir“): header Storefront ikonu LƏĞV — Tərəfdaşlar
        // girişi əsas səhifənin vahid „Partnyor endirimləri“ blokundan
        // („Hamısı“ linki, direktiv 2.3) keçir. Regressiya qorunması:
        // Partners YENİ DƏ QATILIR + tab-4 yenə YOX.
        val shell = read("$main/features/shell/AppShell.kt")
        // V0.104: köhnə Feed silindi — Tərəfdaşlar girişi Events
        // səthindən keçir (header ikonu ləğv qalır)
        val events = read("$main/features/events/EventsScreen.kt")
        assertTrue("Loop 28: header-də tərəfdaşlar ikonu YOXDUR (ləğv)",
            !shell.contains("Icon(Icons.Filled.Storefront"))
        assertTrue("Loop 28: Tərəfdaşlar girişi Events səthindən",
            events.contains("Route.Partners"))
        // V2 (Addım 8, docs/QOSHUL_V2_MASTER_SPEC.md): alt panel 5 slota
        // genişləndi — tab-4 artıq TƏDBİRLƏR slotudur (Feed-in tədbir
        // görünüşünə birbaşa). MƏKANLAR qadağası QALIR (aşağıdakı
        // VenuesScreen yoxlamaları); köhnə "key=4 yoxdur" qadağası ləğv.
        assertTrue("tab-4 V2-də Tədbirlərdir (məkanlar deyil)",
            !shell.contains("4 -> VenuesScreen(engine, nav)"))
        assertTrue("AnimatedContent-də VenuesScreen YOX",
            !shell.contains("4 -> VenuesScreen(engine, nav)"))
        assertTrue("Rail-də Məkanlar item YOX",
            !shell.contains("\"Məkanlar\", 4)"))
        assertTrue("VenuesScreen importu YOX", !shell.contains("import az.qoshul.app.features.venues.VenuesScreen"))
    }

    @Test
    fun `D205 məkan kartında məsafə mütləq + toxunuş profil açır`() {
        val ui = read("$main/core/ui/Ui.kt")
        assertTrue("VenueMiniCard distanceLabel parametri",
            ui.contains("distanceLabel: String? = null"))
        // Loop 21: məkanlar ƏVVƏLKİ yerdə (Tərəfdaşlar ekranı) — lent oradadır
        val pc = read("$main/features/partners/PartnersScreen.kt")
        assertTrue("Tərəfdaşlar ekranında LazyRow lenti (Sənə uyğun insanlar patterni)",
            pc.contains("LazyRow("))
        assertTrue("Kart toxunuşu → Route.VenueDetail",
            pc.contains("Route.VenueDetail(v.id)"))
        assertTrue("məsafə formatı", pc.contains("formatDistanceKm"))
        assertTrue("PartnerCard onClick (kart toxunuşu → profil)",
            pc.contains("onClick: (() -> Unit)? = null"))
        // məlumat qatı (VenueNearbyData/parse/fetch) VenuesNearby.kt-də
        val vn = read("$main/features/venues/VenuesNearby.kt")
        assertTrue(" venues_nearby fetch (məlumat qatı qalır)",
            vn.contains("fetchVenuesNearby"))
        assertTrue("hostile-parse qalır", vn.contains("parseVenueNearby"))
    }

    @Test
    fun `D205 məkan qalereyası — DB + parse + ekran`() {
        val mig = read("../supabase/migrations/0011_venue_gallery_nearby.sql")
        assertTrue("venues.photo_urls miqrasiyası", mig.contains("photo_urls jsonb"))
        val rd = read("$main/core/backend/SupabaseReader.kt")
        assertTrue("photo_urls select", rd.contains("photo_urls"))
        assertTrue("Partner.photoUrls parse", rd.contains("photoUrls = photoUrls"))
        val mdl = read("$main/core/model/Models.kt")
        assertTrue("Partner modelində photoUrls", mdl.contains("val photoUrls: List<String> = emptyList()"))
        val vd = read("$main/features/venues/VenueDetailScreen.kt")
        assertTrue("VenueDetailScreen qalereya bölməsi", vd.contains("Qalereya"))
    }

    @Test
    fun `D206 xəritə filtrləri çoxseçimlidir`() {
        val ms = read("$main/features/map/MapScreen.kt")
        assertTrue("çoxseçimli dəst (Set<MapLayer>)", ms.contains("emptySet<MapLayer>()"))
        assertTrue("köhnə single-select state silindi",
            !ms.contains("var mapLayer by remember"))
        assertTrue("toggleLayer təmiz funksiyası", ms.contains("internal fun toggleLayer"))
        assertTrue("layerActive təmiz funksiyası", ms.contains("internal fun layerActive"))
    }

    @Test
    fun `D206 tədbir yaratma — venue avto-tamamlama + sərbəst mətn`() {
        val cf = read("$main/features/events/CreateFinishSheets.kt")
        assertTrue("fokusda venue siyahısı açılır", cf.contains("venueListOpen = true"))
        assertTrue("sərbəst mətn seçilmiş venue-ni ləğv edir",
            cf.contains("venueId = null"))
        assertTrue("create_event venueId ötürülür",
            cf.contains("venueId = chosen?.id"))
        assertTrue("venues_nearby çağırışı",
            cf.contains("fetchVenuesNearby"))
        val eng = read("$main/core/engine/AppEngine.kt")
        assertTrue("engine.createEvent venueId parametri",
            eng.contains("venueId: String? = null"))
    }

    @Test
    fun `D207 ayarlardan şəxsi parametrlər silindi — yalnız Profili redaktə-də`() {
        val st = read("$main/features/settings/SettingsScreen.kt")
        assertTrue("Ayarlar-da Büdcə NavRow yoxdur", !st.contains("\"Büdcə\""))
        assertTrue("Ayarlar-da Status NavRow yoxdur", !st.contains("\"Status\""))
        assertTrue("Ayarlar-da Qrup ölçüsü NavRow yoxdur", !st.contains("\"Qrup ölçüsü\""))
        assertTrue("Ayarlar-da Dillər NavRow yoxdur", !st.contains("NavRow(Icons.Filled.Translate"))
        val pe = read("$main/features/profile/ProfileEditScreen.kt")
        assertTrue("ProfileEdit-də Status var", pe.contains("label = \"Status\""))
        assertTrue("ProfileEdit-də Qrup ölçüsü var", pe.contains("label = \"Qrup ölçüsü\""))
        assertTrue("ProfileEdit-də Büdcə var", pe.contains("label = \"Büdcə\""))
        assertTrue("ProfileEdit-də Dillər var", pe.contains("Text(\"Dillər\", style = T.label)"))
    }

    @Test
    fun `D208 qeydiyyatda məcburi consent checkbox`() {
        val ob = read("$main/features/onboarding/OnboardingScreen.kt")
        assertTrue("consent state", ob.contains("var consent by rememberSaveable"))
        // Loop 22 (Faza I) sahib direktivi ilə mətn DƏQİQ formada:
        // „Məxfilik siyasəti və istifadə şərtlərini oxudum və qəbul edirəm“
        assertTrue(
            "Loop 22 dəqiq consent mətni",
            ob.contains("Məxfilik siyasəti və istifadə şərtlərini "),
        )
        assertTrue(
            "cümlədaxili „oxudum” AKTİV LİNK (annotation + tap)",
            ob.contains("pushStringAnnotation(tag = TERMS_LINK_TAG") &&
                ob.contains("androidxLinkTap"),
        )
        assertTrue("Daha ətraflı oxumaq linki", ob.contains("Daha ətraflı oxumaq üçün"))
        assertTrue("düymə consent ilə məhdud (enabled = consent)",
            ob.contains("enabled = consent"))
        assertTrue("qısa xülasə bölməsi", ob.contains("Məxfilik və istifadə şərtləri"))
    }

    @Test
    fun `Loop22 Faza I məsuliyyət imtinası bəndi şərtlərdə`() {
        val tc = read("$main/core/ui/TermsContent.kt")
        assertTrue(
            "Məsuliyyət imtinası başlığı",
            tc.contains("Məsuliyyət imtinası"),
        )
        assertTrue(
            "imtinas bəndinin dəqiq mətni",
            tc.contains("heç bir hüquqi və ya maddi məsuliyyət daşımır"),
        )
    }

    @Test
    fun `D209 hüquqi mətn vahid mənbədən (TermsContent)`() {
        val tc = read("$main/core/ui/TermsContent.kt")
        assertTrue("TermsContent komponenti", tc.contains("fun TermsContent("))
        assertTrue("qısa xülasə siyahısı", tc.contains("fun termsSummaryLines"))
        val st = read("$main/features/settings/SettingsScreen.kt")
        assertTrue("Ayarlar TermsContent istifadə edir", st.contains("text = { TermsContent() }"))
        val ob = read("$main/features/onboarding/OnboardingScreen.kt")
        assertTrue("Onboarding TermsContent istifadə edir",
            ob.contains("az.qoshul.app.core.ui.TermsContent()"))
    }

    // ═══════════ Loop 29 — ŞİRKƏT QEYDİYYATI + ADMIN PANEL (2026-12-03) ═══════════

    @Test
    fun `Loop29 sirket hesabina kec muraciet formasini acir`() {
        // Direktiv 1.1: düymə birbaşa admin panelə KEÇMİR — əvvəlcə məkan
        // qeydiyyatı/müraciət forması açılır (köhnə D-115 dialoqu ləğv)
        val settings = read("$main/features/settings/SettingsScreen.kt")
        assertFalse(
            "Köhnə şirkət dialoqu (showCompany) ləğv edilməlidir",
            settings.contains("showCompany"),
        )
        assertTrue(
            "Düymə Route.AdminApply-a gedir (müraciət forması)",
            settings.contains("Route.AdminApply"),
        )
        val apply = read("$main/features/admin/AdminApplyScreen.kt")
        assertTrue(
            "Forma mövcuddur — ekrana keçid yoxdur, MÜRACİƏT formasıdur",
            apply.contains("Məkan qeydiyyatı"),
        )
    }

    @Test
    fun `Loop29 muraciet formasinin butun meydanlari var`() {
        // Direktiv 1.2a-d: ad, telefon, e-poçt, kateqoriya/alt-kateqoriya
        // (drop-down), xəritə pin + ünvan təsdiqi, tutum, sahə, iş saatları,
        // xüsusiyyətlər, şəkillər
        val apply = read("$main/features/admin/AdminApplyScreen.kt")
        assertTrue(apply.contains("Məkanın adı"))
        assertTrue(apply.contains("Əlaqə telefonu"))
        assertTrue(apply.contains("Rəsmi e-poçt ünvanı"))
        assertTrue(apply.contains("QRDropDown")) // kateqoriya/alt-kateqoriya drop-down
        // Loop 30: seçici paylaşıldı (core/ui/MapPicker.kt — MapLocationPicker)
        assertTrue(
            apply.contains("MapLocationPicker") || apply.contains("AdminMapPicker"),
        ) // xəritədə dəqiq konum
        assertTrue(apply.contains("Ünvan təsdiqi"))
        assertTrue(apply.contains("Ümumi tutum"))
        assertTrue(apply.contains("Sahəsi (m²)"))
        assertTrue(apply.contains("Açılış saatı"))
        assertTrue(apply.contains("Wi-Fi")) // xüsusiyyətlər
        assertTrue(apply.contains("Əsas şəkillər"))
    }

    @Test
    fun `Loop29 gonder axini tesdiq gozleyir statusu`() {
        // Direktiv 1.3: „Göndər“ → rəsmi e-poçta yönləndirilir + status
        val apply = read("$main/features/admin/AdminApplyScreen.kt")
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue(apply.contains("Göndər — müraciəti tamamla"))
        assertTrue(apply.contains("partners@qoshul.az")) // rəsmi e-poçt
        assertTrue(apply.contains("Təsdiq gözləyir")) // status görünüşü
        assertTrue(engine.contains("AdminApplyStatus.PENDING"))
    }

    @Test
    fun `Loop29 kod aktivlesdirme ve musteqil pin qapisi`() {
        // Direktiv 2.1-2.3: kod daxiletmə → panel aktiv; SONRAKI HƏR
        // girişdə müstəqil admin PIN
        val engine = read("$main/core/engine/AppEngine.kt")
        val panel = read("$main/features/admin/AdminPanelScreen.kt")
        assertTrue("Kod yoxlaması var", engine.contains("fun adminVerifyCode"))
        assertTrue("Müstəqil PIN qurulur", engine.contains("fun setAdminPin"))
        assertTrue("PIN qapısı hər girişdə", engine.contains("fun adminUnlock"))
        assertTrue("Paneldən çıxanda kilid", panel.contains("engine.adminLock()"))
        assertTrue("PIN qapısı UI var", panel.contains("AdminPinGate"))
    }

    @Test
    fun `Loop29 zonalar resurslari ve aciq-bagli-mesgul idaresi`() {
        // Direktiv 3.1/3.2a: ad + tutum + tip; hər zona üçün status
        val model = read("$main/core/model/Admin.kt")
        val engine = read("$main/core/engine/AppEngine.kt")
        val panel = read("$main/features/admin/AdminPanelScreen.kt")
        assertTrue(model.contains("AdminZoneType"))
        assertTrue(model.contains("AdminZoneStatus"))
        assertTrue("Zona əlavə etmə funksiyası", engine.contains("fun adminAddZone"))
        assertTrue("Zona status idarəsi", engine.contains("fun adminSetZoneStatus"))
        assertTrue("Panel zonalar tabı", panel.contains("Zonalar"))
        assertTrue("Üç status çipi: AÇIQ/MƏŞĞUL/BAĞLI", panel.contains("AdminZoneStatus.entries.forEach"))
    }

    @Test
    fun `Loop29 istifadeci yalniz aciq zonalar gorur`() {
        // Direktiv 3.2c: yalnız həmin an boş və açıq olan yerlər görünür
        val vd = read("$main/features/venues/VenueDetailScreen.kt")
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue(
            "Rezerv sheet yalnız AÇIQ zonaları göstərir",
            vd.contains("st.adminZones.filter { it.status == AdminZoneStatus.OPEN }"),
        )
        assertTrue(
            "createReservation zonasız/ bağlı zonaya icazə vermir",
            engine.contains("adminZone.status != AdminZoneStatus.OPEN"),
        )
    }

    @Test
    fun `Loop29 kenar rezerv zona derhal baglanir`() {
        // Direktiv 3.2b: telefon/WhatsApp/yerində rezerv → zona MƏŞĞUL
        val engine = read("$main/core/engine/AppEngine.kt")
        val panel = read("$main/features/admin/AdminPanelScreen.kt")
        assertTrue(engine.contains("fun adminAddExternalReservation"))
        assertTrue(
            "Kənar rezerv zonanı MƏŞĞUL edir",
            engine.contains("zone.status = AdminZoneStatus.BUSY"),
        )
        assertTrue(
            "Kənar rezerv dialoqu (mənbə seçimi ilə)",
            panel.contains("Kənar rezervasiya əlavə et") && panel.contains("AdminResvSource"),
        )
    }

    @Test
    fun `Loop29 rezervasiya siyahisi statuslarla gorunur`() {
        // Direktiv 3.3: müştəri + zona + tarix/saat + status idarəsi
        val panel = read("$main/features/admin/AdminPanelScreen.kt")
        assertTrue(panel.contains("Gələn rezervasiyalar"))
        assertTrue(panel.contains("r.status.label")) // status etiketi
        assertTrue(panel.contains("Təsdiqlə")) // status əməliyyatı
        assertTrue(panel.contains("Tamamlandı"))
        assertTrue(panel.contains("Ləğv et"))
    }

    @Test
    fun `Loop29 zona uzre depozit qaydalari idare olunur`() {
        // Direktiv 4.1/4.2: hər zona üçün ayrıca depozit (məbləğ, saat
        // aralığı, həftəsonu, qısa qeyd)
        val model = read("$main/core/model/Admin.kt")
        val engine = read("$main/core/engine/AppEngine.kt")
        val panel = read("$main/features/admin/AdminPanelScreen.kt")
        assertTrue("AdminDeposit modeli", model.contains("data class AdminDeposit"))
        assertTrue(model.contains("fromHour"))
        assertTrue(model.contains("weekendOnly"))
        assertTrue(model.contains("note: String"))
        assertTrue("Depozit qaydası funksiyası", engine.contains("fun adminSetZoneDeposit"))
        assertTrue("Depozit dialoqu", panel.contains("Məcburi depozit aktiv"))
    }

    @Test
    fun `Loop29 idareetme bolmelerinin hamisi var`() {
        // Direktiv 5.1-5.5: profil/media, təkliflər, kupon/Coin,
        // statistika, təhlükəsizlik/ayarlar
        val panel = read("$main/features/admin/AdminPanelScreen.kt")
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue("5.1 profil + fotoqalereya", panel.contains("Profil & Media") && panel.contains("Fotoqalereya"))
        assertTrue("5.1 profil yeniləmə", engine.contains("fun adminUpdateProfile"))
        assertTrue("5.2 təkliflər tabı", panel.contains("Təkliflər"))
        assertTrue("5.2 aktiv/passiv idarə", panel.contains("adminSetOfferActive"))
        assertTrue("5.3 kupon yoxlama", panel.contains("Kupon yoxlama") && engine.contains("fun adminLookupCoupon"))
        assertTrue("5.3 Coin yoxlama", engine.contains("fun adminVerifyXpCard"))
        assertTrue("5.3 istifadə statusu", engine.contains("fun adminMarkCouponUsed"))
        assertTrue("5.4 statistika tabı", panel.contains("Statistika") && panel.contains("Doluluq"))
        assertTrue("5.5 PIN dəyişmə", panel.contains("Admin PIN-i dəyiş"))
        assertTrue("5.5 dəstək əlaqəsi", panel.contains("support@qoshul.az"))
    }

    @Test
    fun `Loop29 teklifler partnyor endirimlerine dusecek`() {
        // Direktiv 5.2: admin təklifləri „Partnyor endirimləri“ blokunda
        // görünür + aktiv məkan Partner kimi feed-də/xəritədə
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue(
            "Aktiv təkliflər visibleOffers-a qoşulur",
            engine.contains("adminOffersActive().map"),
        )
        assertTrue(
            "Aktiv müraciət Partner olur (xəritə + feed)",
            engine.contains("listOfNotNull(adminPartnerOrNull())"),
        )
    }

    // ═══════════ Loop 30 — VAHİD ARXİTEKTURA: PARTNYOR + TUR + EVENT (2026-12-03) ═══════════

    @Test
    fun `Loop30 vahid event muherriki uc menbe uzre isleyir`() {
        // Direktiv 1.1a: tur aktivlikləri + partnyor tədbirləri + istifadəçi
        // eventləri EYNİ Event modeli üzərində
        val models = read("$main/core/model/Models.kt")
        val tour = read("$main/core/model/Tour.kt")
        assertTrue("EventSource enumı (USER/PARTNER/TUR)", tour.contains("enum class EventSource"))
        assertTrue("QoshulEvent.source sahəsi", models.contains("val source: EventSource"))
        assertTrue("QoshulEvent.tourId bağı (mərhələ → tur)", models.contains("val tourId: String?"))
        assertTrue("QoshulEvent.rules (qısa qaydalar)", models.contains("val rules: String"))
        assertTrue("modStatus status etiketi", tour.contains("enum class EventModStatus"))
    }

    @Test
    fun `Loop30 tur merheleleri ardicil event kimi qeyd olunur`() {
        // Direktiv 1.2: toplanış/marşrut/fasilə/düşərgə/aktivlik — event
        // cədvəlinə düşür; istifadəçi həm tura, həm ayrı eventə baxır
        val engine = read("$main/core/engine/AppEngine.kt")
        val detail = read("$main/features/tours/TourDetailScreen.kt")
        assertTrue("tourAddStage funksiyası", engine.contains("fun tourAddStage"))
        assertTrue("Mərhələ EVENT kimi yaranır (source=TUR)", engine.contains("source = EventSource.TUR"))
        assertTrue("TurStageKind — 5 mərhələ növü", read("$main/core/model/Tour.kt").contains("MEETUP") &&
            read("$main/core/model/Tour.kt").contains("ROUTE") && read("$main/core/model/Tour.kt").contains("CAMP"))
        assertTrue("Tur detallarında marşrut timeline", detail.contains("Marşrut — mərhələlər (event cədvəli)"))
    }

    @Test
    fun `Loop30 istifadeci eventi mekana ve ya xeriteye baglanir`() {
        // Direktiv 1.3: partnyor məkan seçimi VƏ YA açıq/xəritə konumu
        val engine = read("$main/core/engine/AppEngine.kt")
        val vd = read("$main/features/venues/VenueDetailScreen.kt")
        assertTrue("createEvent venueId parametri (bağlı görüş nöqtəsi)", engine.contains("venueId: String? = null"))
        assertTrue("ReserveSheet zonalarla işləyir (məkan bağlantısı)", vd.contains("zoneId"))
    }

    @Test
    fun `Loop30 xeritede turlar layi ve pinleri var`() {
        // Direktiv 2.1: partnyor məkanlar + tur başlanğıc nöqtələri + eventlər
        // konum/kateqoriya üzrə xəritədə
        val map = read("$main/features/map/MapScreen.kt")
        val pins = read("$main/features/map/MapPins.kt")
        val gcanvas = read("$main/features/map/GoogleMapCanvas.kt")
        assertTrue("MapLayer.TOURS („Turlar“ layı)", map.contains("TOURS(\"Turlar\")"))
        assertTrue("turPins qurulur", map.contains("val tourPins"))
        assertTrue("MapPin.Tour pin tipi", pins.contains("data class Tour(val t:"))
        assertTrue("Xəritə pin ikonu (Hiking)", gcanvas.contains("is MapPin.Tour -> Icon"))
        assertTrue("Alt kartda tur Ətraflı düyməsi", map.contains("onTourDetail"))
    }

    @Test
    fun `Loop30 mekan zonalar sistemi qorunur`() {
        // Direktiv 2.2a: Loop 29-un zona sistemi (açıq/bağlı/məşğul +
        // canlı rezerv + depozitlər) vahid arxitekturada qalır
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue("adminSetZoneStatus", engine.contains("fun adminSetZoneStatus"))
        assertTrue("adminSetZoneDeposit", engine.contains("fun adminSetZoneDeposit"))
        assertTrue("Kənar rezerv → zona MƏŞĞUL", engine.contains("zone.status = AdminZoneStatus.BUSY"))
    }

    @Test
    fun `Loop30 doludur ve gozleme siyahisi mentiqi`() {
        // Direktiv 2.2b: maksimum iştirakçı → doludur/yer bitib + gözləmə
        val engine = read("$main/core/engine/AppEngine.kt")
        val detail = read("$main/features/tours/TourDetailScreen.kt")
        val edetail = read("$main/features/events/EventDetailSheet.kt")
        assertTrue("joinOrWaitlist funksiyası", engine.contains("fun joinOrWaitlist"))
        assertTrue("Tur DOLUDUR avtomatik", read("$main/core/model/Tour.kt").contains("val isFull: Boolean get() = participants >= capacity"))
        assertTrue("Tur detalında DOLUDUR etiketi", detail.contains("DOLUDUR — yer bitib"))
        // V2 (Addım 5): gözləmə düyməsi STICKY ALT PANELDƏ — mətn orada
        // „Gözləmə siyahısına yazıl“ (böyük hərflə) kimi getmir, joinOrWaitlist
        // ÇAĞIRIŞI + „Gözləmə“ etiketi footer-dədir:
        assertTrue("Event detalında gözləmə düyməsi",
            edetail.contains("Gözləmə siyahısına yazıl") &&
                edetail.contains("engine.joinOrWaitlist(event.id)"))
        assertTrue("Gözləmədən terfi + bildiriş", engine.contains("promoteFromWaitlist") && engine.contains("promoteTourWaitlist"))
    }

    @Test
    fun `Loop30 tur sirketi paneli eyni merheleli axindadir`() {
        // Direktiv 3.3: forma → göndəriş → kod → ayrı PIN → panel (tur
        // yaratma, mərhələ planlama, qrup/tarix, müraciət/əlaqə, performans)
        val engine = read("$main/core/engine/AppEngine.kt")
        val panel = read("$main/features/tours/TourCompanyPanelScreen.kt")
        val settings = read("$main/features/settings/SettingsScreen.kt")
        assertTrue("submitTourOperatorApplication", engine.contains("fun submitTourOperatorApplication"))
        assertTrue("tourOperatorVerifyCode (kod aktivləşmə)", engine.contains("fun tourOperatorVerifyCode"))
        assertTrue("setTourPin (ayrı PIN)", engine.contains("fun setTourPin"))
        assertTrue("Panel tabları (Turlarım/Tur yarat/Müraciətlər/Statistika)",
            panel.contains("\"Turlarım\"") && panel.contains("\"Tur yarat\"") &&
                panel.contains("\"Müraciətlər\"") && panel.contains("\"Statistika\""))
        assertTrue("Mərhələ planlama dialoqu", panel.contains("Mərhələ əlavə et"))
        assertTrue("Performans izləmə", panel.contains("Performans izləmə"))
        assertTrue("Settings girişi („Tur şirkəti kimi keç“)", settings.contains("Tur şirkəti kimi keç"))
    }

    @Test
    fun `Loop30 istifadeci tur baxis ve elaqe axini`() {
        // Direktiv 3.1: tur baxışı + əlaqə (zəng, WhatsApp, tətbiqdaxili) —
        // vahid interfeysdə (feed + xəritə + detay)
        val detail = read("$main/features/tours/TourDetailScreen.kt")
        val tours = read("$main/features/tours/TourCompanyPanelScreen.kt")
        assertTrue("Zəng (ACTION_DIAL)", detail.contains("ACTION_DIAL"))
        assertTrue("WhatsApp (wa.me)", detail.contains("wa.me"))
        assertTrue("Tətbiqdaxili söhbət", detail.contains("Route.Assistant"))
        // V0.104: köhnə ev silindi — Turlar bloku Tours səthində
        assertTrue("Turlar səthində blok", tours.contains("Turlarım"))
        assertTrue("Qoşulma düyməsi + DOLUDUR/gözləmə", detail.contains("Tura qoşul"))
    }

    @Test
    fun `Loop30 merkezi bildirisler standarti`() {
        // Direktiv 4.1: rezerv, event, tur yenilənməsi, kupon/coin,
        // moderasiya — hamısı bildirişlər panelində
        val domain = read("$main/core/model/Domain.kt")
        val notif = read("$main/features/notifications/NotificationsScreen.kt")
        assertTrue("NotifType.TOUR", domain.contains("TOUR(\"Tur yeniliyi\")"))
        assertTrue("Bildiriş ikonu TOUR üçün", notif.contains("NotifType.TOUR -> Icons.Filled.Hiking"))
    }

    @Test
    fun `Loop30 sikayet ve moderasiya standarti`() {
        // Direktiv 4.2: istifadəçi eventləri + partnyor/tur paylaşımları üçün
        // şikayət + məlumat təsdiqi + aydın status etiketləri
        val engine = read("$main/core/engine/AppEngine.kt")
        val edetail = read("$main/features/events/EventDetailSheet.kt")
        val tdetail = read("$main/features/tours/TourDetailScreen.kt")
        assertTrue("reportEvent", engine.contains("fun reportEvent"))
        assertTrue("reportTour", engine.contains("fun reportTour"))
        assertTrue("Moderasiya qərarı (təsdiq)", engine.contains("fun modApproveEvent") && engine.contains("fun modApproveTour"))
        assertTrue("Event şikayət dialoqu", edetail.contains("Şikayət et (moderasiya)"))
        assertTrue("Tur şikayəti", tdetail.contains("Şikayət et (moderasiya)"))
        assertTrue("Status etiketləri (TƏSDİQLƏNİB/GÖZLƏMƏDƏ/LƏĞV)", edetail.contains("LƏĞV EDİLİB") && edetail.contains("GÖZLƏMƏDƏ"))
    }

    @Test
    fun `Loop30 dizayn ve dil standarti`() {
        // Direktiv 4.3: brend vizuallığı (Q token) + təbii AZ dili
        val panel = read("$main/features/tours/TourCompanyPanelScreen.kt")
        val tours = read("$main/features/tours/TourCompanyPanelScreen.kt")
        assertTrue("Brend Q tokenləri", panel.contains("Q.primary") && panel.contains("Q.rPill"))
        // V0.104: köhnə Feed silindi — "yer qalıb" ToursScreen-də
        assertTrue("Təbii AZ dili (qoşul/gözləmə/yayımla)",
            panel.contains("Turu yayımla") && tours.contains("yer qalıb"))
    }
}
