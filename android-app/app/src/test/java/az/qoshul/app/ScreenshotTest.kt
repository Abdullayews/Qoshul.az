@file:Suppress("DEPRECATION")

package az.qoshul.app



import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.theme.QoshulTheme
import az.qoshul.app.core.ui.MapFocusState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.features.auth.AuthScreen
import az.qoshul.app.features.people.PeopleScreen
import az.qoshul.app.features.partners.PartnersScreen
import az.qoshul.app.features.events.CreateEventSheet
import az.qoshul.app.features.events.EventDetailSheet
import az.qoshul.app.features.events.FinishActivitySheet
import az.qoshul.app.features.match.MatchScreen
import az.qoshul.app.features.settings.SettingsScreen
import az.qoshul.app.features.shell.AppShell
import az.qoshul.app.features.chats.ChatsScreen
import az.qoshul.app.features.events.CityPickerSheet
import az.qoshul.app.features.profile.PersonalityQuizScreen
import az.qoshul.app.features.venues.VenueDetailScreen
import az.qoshul.app.features.xp.XpCardScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * VİZUAL REQRESSİYA HARNESSİ (D-054) — Robolectric NATIVE graphics ilə
 * Compose UI-ni JVM-də real piksel renderə çevirib PNG yazır.
 * Emulator (KVM) olmadan "proqramın üzünü görmək" üçün: PNG-lər
 * download/shots/ qovluğuna düşür, vizual audit ilə gözdən keçirilir.
 *
 * autoAdvance: açıq saxlanılır (standart idle sync). Sonsuz animasiya
 * (TypingDots) yalnız açıq chat detalındadır — burada capture olunmur,
 * ona görə waitForIdle asqıya düşmür.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    /**
     * PNG çıxış qovluğu — mühitdən asılıdır (CI-də sandbox yolu YOXDUR):
     * (1) QOSHUL_SHOTS_DIR env override; (2) lokal sandbox yolu;
     * (3) build/shots (CI — artifact kimi yüklənir); (4) /tmp fallback.
     * Heç biri yazıla bilmirsə shot() ötürülür (test düşmur — PNG optional).
     */
    private val outDir: File by lazy {
        sequenceOf(
            System.getenv("QOSHUL_SHOTS_DIR")?.let(::File),
            File("/home/z/my-project/download/shots"),
            File("build/shots"),
            File("app/build/shots"),
        ).filterNotNull().firstOrNull { it.isDirectory || it.mkdirs() }
            ?: File("/tmp/qoshul-shots").apply { mkdirs() }
    }

    private fun shot(name: String) {
        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(outDir, "$name.png").outputStream().use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        } catch (t: Throwable) {
            // PNG yazmaq mümkün deyilsə (CI read-only və s.) — ötür, testi düşürtmə
            println("SHOT-SKIP: $name (${t.message})")
        }
    }

    /**
     * Giriş animasiyalarının (StaggerIn/PopIn — delay + fade) bitməsini təmin edir.
     * waitForIdle delay()-də asılı qalmış korutinləri gözləmir — saatı əl ilə
     * irəli salmaq lazımdır, yoxsa alpha=0 kadrları çəkilir.
     */
    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1600)
        compose.waitForIdle()
    }

    private fun newEngine(): EngineGraph {
        val engine = EngineGraph(dataSource = az.qoshul.app.core.data.FakeQoshulDataSource, scope = CoroutineScope(Dispatchers.Unconfined))
        engine.auth.signIn()
        return engine
    }

    /**
     * D-176: keçmişdə konstruktor-da hardcoded ("p2" to "accepted") seed var
     * idi (demo qalığı). Artıq dostluq SERVERDƏN gəlir — UI testləri bu
     * helper ilə server state-i simulyasiya edir (applyServerData).
     */
    private fun seedServerState(engine: EngineGraph) {
        engine.sync.applyServerData(
            az.qoshul.app.core.backend.SupabaseReader.ServerData(
                events = az.qoshul.app.core.data.FakeQoshulDataSource.events,
                people = az.qoshul.app.core.data.FakeQoshulDataSource.people,
                offers = az.qoshul.app.core.data.FakeQoshulDataSource.offers,
                partners = az.qoshul.app.core.data.FakeQoshulDataSource.partners,
                joinedEventIds = setOf("e1"),
                friendships = mapOf("p2" to "accepted"),
                friendMessagePeople = az.qoshul.app.core.data.FakeQoshulDataSource.initialFriendMessages,
                eventMessages = az.qoshul.app.core.data.FakeQoshulDataSource.initialEventMessages,
                venueXp = az.qoshul.app.core.data.FakeQoshulDataSource.initialVenueXp(),
            ),
        )
    }

    // ═══════════════ 1. Ana axın: shell + 4 tab ═══════════════

    @Test
    fun `ana ekranlar — kəşf, tədbirlər, söhbətlər, profil`() {
        val engine = newEngine()
        val nav = NavState()
        compose.setContent {
            QoshulTheme { AppShell(eng = engine, nav = nav, onOpenCreate = {}) }
        }
        settle()
        shot("02-home")

        compose.onAllNodesWithText("Tədbirlər")[0].performClick()
        settle()
        shot("03-events")

        // D-089: kateqoriya pick overlay — açıq panel + seçim
        compose.onNodeWithText("Hamısı").performClick()
        settle()
        shot("21-events-cat-overlay")
        compose.onNodeWithText("Könüllülük").performClick()
        settle()
        shot("22-events-cat-picked")

        // UI-7 (D-098): Söhbətlər tabında nav GİZLİDİR — bu testdə Profil
        // əvvəl çəkilir; Söhbətlər ayrı testdə (aşağıda) — orada nav
        // gizliykən "Profil" klik edilə bilməzdi.
        compose.onNodeWithText("Profil").performClick()
        settle()
        shot("05-profile-top")

        // V2 (Addım 1): profil iyerarxiyası dəyişdi — Məlumatlar artıq
        // tablar/interests-dən SONRA gəlir və ilkin viewport-da kompozisiya
        // olunmur (LazyColumn + performScrollTo klasiki). Əvəzinə jest ilə
        // aşağı sürüşdür: qazanılmış nişanlar artıq BAŞLIQDA üfüqidir.
        compose.onRoot().performTouchInput { swipeUp() }
        settle()
        shot("06-profile-badges")
    }

    // UI-7 (D-098): Söhbətlər tabına girişdə nav hover animasiyası ilə
    // gizlənir və tabda gizli QALIR (scroll-up belə göstərmir).
    @Test
    fun `söhbətlər tabında nav gizlidir`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { AppShell(eng = engine, nav = NavState(), onOpenCreate = {}) }
        }
        settle()
        // D-105: Söhbətlər = standalone dairə (contentDescription)
        compose.onNodeWithContentDescription("Söhbətlər").performClick()
        settle()
        shot("04-chats")
        // nav çıxış animasiyası bitdi — tab düymələri kompozisiyadan silinib
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithText("Ana səhifə", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Xəritə", substring = true).assertDoesNotExist()
    }

    // ═══════════════ 2. Auth ekranı ═══════════════

    @Test
    fun `auth ekranı`() {
        val engine = newEngine()
        compose.setContent { QoshulTheme { AuthScreen(onSignedIn = {}, engine = engine.auth) } }
        settle()
        shot("01-auth")
    }

    // ═══════════════ 3. Tədbir yaratma sheet-i ═══════════════

    @Test
    fun `tədbir yaratma sheeti`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme {
                AppShell(eng = engine, nav = NavState(), onOpenCreate = {})
                CreateEventSheet(engine.profile, engine.events, engine.tour,  onDismiss = {})
            }
        }
        settle()
        shot("07-create")

        // D-089: create-sheet dropdown — üzərinə çıxan panel.
        // "Qəhvə" həm feed-də (arxa fon), həm sheet-də ola bilər —
        // DİALOQ gec kompozisiya olunur → siyahının SONUNCUSU = trigger.
        val qehve = compose.onAllNodesWithText("Qəhvə")
        qehve[qehve.fetchSemanticsNodes().size - 1].performClick()
        settle()
        shot("23-create-ddl")
        compose.onNodeWithText("Futbol").performClick()
        settle()
    }

    // ═══════════════ 4. Tədbir detal sheet-i ═══════════════

    @Test
    fun `tədbir detal sheeti`() {
        val engine = newEngine()
        val event = engine.events.cityEvents.first()
        compose.setContent {
            QoshulTheme {
                AppShell(eng = engine, nav = NavState(), onOpenCreate = {})
                EventDetailSheet(engine.events, engine.notif, engine.ecosystem, engine.qr,  NavState(), event, onDismiss = {})
            }
        }
        settle()
        shot("08-event-detail")
    }

    // ═══════════════ 4.5 Match (tanış ol) kart dəsti ═══════════════

    @Test
    fun `match kart desti`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { MatchScreen(engine.people, engine.venue,  nav = NavState()) }
        }
        settle()
        shot("14-match")
    }

    // ═══════════════ Loop 21: tinder insanları + bərpa edilmiş məkanlar ═══════════════

    @Test
    fun `tinder insanları — sənə uyğun insanlar desti (boş hal)`() {
        val engine = newEngine()
        val nav = NavState()
        compose.setContent {
            QoshulTheme {
                PeopleScreen(engine.people,  nav = nav, onOpenChat = { })
            }
        }
        settle()
        // server yoxdur → EmptyState (hostile halda ÇÖKMƏMƏ sübutu;
        // kart desti özü PeopleTinderTest parse testləri ilə örtülür)
        shot("29-people-tinder")
    }

    @Test
    fun `tərəfdaşlar — yaxınlıq lenti (əvvəlki yerə qaytarılmış məkanlar)`() {
        val engine = newEngine()
        val nav = NavState()
        compose.setContent {
            QoshulTheme {
                PartnersScreen(engine.venue,  nav = nav,
                    onOpenCreateAtVenue = { },
                )
            }
        }
        settle()
        // D-205 məzmunu (məsafə + toxunuş → profil) ƏVVƏLKİ yerdə:
        // header ikonu → Tərəfdaşlar ekranı — lenti + siyahını göstərir
        shot("30-partners-nearby")
    }

    // ═══════════════ 5. Push ekranları (bir setContent, state əsaslı keçid) ═══════════════

    @Test
    fun `push ekranları — venue, settings, xp kart`() {
        val engine = newEngine()
        val nav = NavState()
        val venueId = engine.venue.partners.first().id
        var screen by mutableIntStateOf(0)
        compose.setContent {
            QoshulTheme {
                androidx.compose.runtime.key(screen) {
                    when (screen) {
                        0 -> VenueDetailScreen(engine.events, engine.venue, engine.admin, engine.notif, engine.ecosystem, engine.qr,  nav, venueId, focus = MapFocusState())
                        1 -> SettingsScreen(engine.auth, engine.profile, engine.people, engine.xp,  nav)
                        else -> XpCardScreen(engine.venue,  nav)
                    }
                }
            }
        }
        settle()
        shot("09-venue-detail")

        screen = 1
        settle()
        shot("10-settings")

        screen = 2
        settle()
        shot("11-xp-card")
    }

    // ═══════════════ 5.5 Xəritə filtr overlay (D-089) ═══════════════

    @Test
    fun `xəritə filtri — overlay pick`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { AppShell(eng = engine, nav = NavState(), onOpenCreate = {}) }
        }
        settle()
        compose.onNodeWithText("Xəritə", substring = true).performClick()
        settle()
        shot("24-map")
        compose.onNodeWithText("Hamısı").performClick()
        settle()
        shot("25-map-cat-overlay")
        compose.onNodeWithText("Qəhvə").performClick()
        settle()
        shot("26-map-cat-picked")
    }

    // ═══════════════ 5.6 Dizayn variantları — qızılı + qara (D-118/D-119) ═══════════════

    /**
     * D-118/D-119 vizual sübutu: dinamik palitra — ayarlardakı Dizayn
     * bölməsindən Qızılı (#EAC66C) + Qara seçilir; bütün app (state +
     * Q tokenləri) dərhal yenidən çəkilir. Şəkillər: settings (Dizayn
     * bölməsi + dialoq dili) və home (qara fon, qızılı vurğular).
     * Q GLOBALdır — finally-də SIFIRLAMA (Ağ+Yaşıl) qorunur.
     */
    @Test
    fun `dizayn variantlari — qizili ve qara mod`() {
        val engine = newEngine()
        val nav = NavState()
        var screen by mutableIntStateOf(0)
        try {
            compose.setContent {
                QoshulTheme {
                    androidx.compose.runtime.key(screen) {
                        if (screen == 0) SettingsScreen(engine.auth, engine.profile, engine.people, engine.xp,  nav = nav)
                        else AppShell(eng = engine, nav = nav, onOpenCreate = {})
                    }
                }
            }
            engine.profile.setDesignColor(az.qoshul.app.core.theme.DesignColor.GOLD)
            engine.profile.setDesignMode(az.qoshul.app.core.theme.DesignMode.DARK)
            settle()
            shot("27-design-gold-dark-settings")

            screen = 1
            settle()
            shot("28-design-gold-dark-home")
        } finally {
            az.qoshul.app.core.theme.Q.apply(
                az.qoshul.app.core.theme.DesignColor.GREEN,
                az.qoshul.app.core.theme.DesignMode.LIGHT,
            )
        }
    }

    // ═══════════════ 5.7 NAV AKTİF SLOT — tab keçidində rəng (D-122) ═══════════════

    /**
     * D-122 reqressiya: vendored FloatingTabBar remember(contentKey) ilə tab
     * obyektlərini dondurur — sabit açarda slot content-i (ikon/etiket rəngi)
     * İLK kompozisiyada donurdu (v0.41.0: xəritə/profil tablarında Ana menyu
     * aktif rəngdə qalırdı, kapsul isə düzgün slotda hərəkət edirdi).
     * Həll: contentKey = index. Piksel sübutu: aktiv slotun zonasında Q.primary
     * yaşıl pikselləri, digər slotlarda isə YOX.
     */
    @Test
    fun `nav aktiv slot — xəritə tabında Xəritə yaşılıdır`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { AppShell(eng = engine, nav = NavState(), onOpenCreate = {}) }
        }
        settle()
        compose.onNodeWithText("Xəritə", substring = true).performClick()
        settle()

        val bmp = compose.onRoot().captureToImage().asAndroidBitmap()
        val w = bmp.width
        val h = bmp.height
        // slot enləri (bar ~16dp kənar padding): 5 bərabər zona
        fun greenCount(x0: Int, x1: Int): Int {
            var n = 0
            for (y in h - 260 until h - 10 step 2) {
                for (x in x0 until x1 step 2) {
                    val p = bmp.getPixel(x, y)
                    val r = (p shr 16) and 0xFF
                    val g = (p shr 8) and 0xFF
                    val b = p and 0xFF
                    if (g > 100 && r < 90 && b < 100 && g - r > 50) n++
                }
            }
            return n
        }
        val slotW = w / 5
        // V2 (Addım 8): Xəritə artıq MƏRKƏZ (3-cü) slotdur — 5-slot panel
        val slot0 = greenCount(0, slotW)
        val slot2 = greenCount(slotW * 2, slotW * 3)
        check(slot2 > 50 && slot0 < slot2 / 4) {
            "D-122 reqressiya: Xəritə slotunda aktif rəng yoxdur (slot0=$slot0, slot2=$slot2)"
        }
    }

    // ═══════════════ 6. DPI AUDİTİ — sıx/kompakt ekran (560dpi, w360dp) ═══════════════
    // D-054 tələbi: "hərşey dpi ilə uyğunlaşan olmalıdır" — dəyişən sahələr
    // (ana ekran aktiv zolağı + profil nişanları) fərqli sıxlıqda da düzgün
    // render olunmalıdır. Kompakt en + yüksək sıxlıq = ən stresli hal.

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h740dp-560dpi")
    fun `dpi audit — kompakt sıx ekranda ana ekran və profil`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { AppShell(eng = engine, nav = NavState(), onOpenCreate = {}) }
        }
        settle()
        shot("12-dpi-home")

        compose.onNodeWithText("Profil").performClick()
        settle()
        shot("13-dpi-profile")
    }

    // ═══════════════ 7. Şəxsiyyət testi (D-056) ═══════════════

    @Test
    fun `şəxsiyyət testi — intro, sual və nəticə`() {
        val engine = newEngine()
        compose.setContent { QoshulTheme { PersonalityQuizScreen(engine.profile,  NavState()) } }
        settle()
        shot("15-quiz-intro")

        compose.onNodeWithText("Testə başla").performClick()
        settle()
        shot("16-quiz-question")

        // Loop 22: tam test 60 sualdır — HƏMİSİNİ „Razıyam” ilə keç → nəticə
        repeat(engine.core.dataSource.personalityQuestions.size) {
            compose.onNodeWithText("Razıyam").performClick()
        }
        settle()
        shot("17-quiz-result")
    }

    // ═══════════════ 8. Bitirmə sheeti (D-055 — əvvəl əlçatmaz idi) ═══════════════

    @Test
    fun `bitirmə sheeti — təşkilatçı XP payı`() {
        val engine = newEngine()
        val ev = engine.events.eventById("e-mafiya")!!
        compose.setContent {
            QoshulTheme {
                AppShell(eng = engine, nav = NavState(), onOpenCreate = {})
                FinishActivitySheet(engine.profile, engine.events, engine.venue,  event = ev, onDismiss = {})
            }
        }
        settle()
        shot("18-finish")
    }

    // ═══════════════ 9. Şəhər seçimi sheeti (D-055 — əvvəl ölü fayl idi) ═══════════════

    @Test
    fun `şəhər seçimi sheeti`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme {
                AppShell(eng = engine, nav = NavState(), onOpenCreate = {})
                CityPickerSheet(engine.profile,  onDismiss = {})
            }
        }
        settle()
        shot("19-city")
    }

    // ═══════════════ 10. Şəxsi söhbət + tez cavablar (D-056) ═══════════════

    @Test
    fun `şəxsi söhbət — tez cavab çipləri`() {
        val engine = newEngine()
        seedServerState(engine) // D-176: dostluq serverdən (p2 accepted)
        // Loop 31: çat V2 — otaq engine.chat.openDmWith ilə açılır
        engine.people.acceptedFriends.firstOrNull()?.let { engine.chat.openDmWith(it.id, it.firstName) }
        compose.setContent { QoshulTheme { ChatsScreen(engine.people, engine.chat, engine.ecosystem, engine.sync) } }
        settle()
        shot("20-chat-friend")
    }

    // ═══════════════ 11. Loop 22 — qeydiyyat fazaları (axtarışlı DDL,
    // tək şəkil qutusu, məcburi consent, 60 sual qarşılanması) ═══════════════

    @Test
    fun `loop22 onboarding profili — tək şəkil qutusu + passiv davam`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { az.qoshul.app.features.onboarding.ProfileStep(engine.profile,  onNext = {}) }
        }
        settle()
        shot("31-onb-profile-photo")
    }

    @Test
    fun `loop22 about — axtarışlı drop-down + statusa bağlı universitet sahəsi`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { az.qoshul.app.features.onboarding.AboutStep(engine.profile, engine.venue,  onNext = {}) }
        }
        settle()
        shot("32-onb-about-ddl")
        // statusu axtarışla seç: „Tələbə” → statusa bağlı „Universitet adı” açılır
        compose.onNodeWithText("Status seç").performClick()
        settle()
        shot("33-status-search-ddl")
        compose.onNode(hasSetTextAction()).performTextInput("tələbə")
        settle()
        compose.onNodeWithText("Tələbə").performClick()
        settle()
        shot("34-about-student-university")
    }

    @Test
    fun `loop22 şəxsiyyət testi qarşılanması — 60 sual vurğusu`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { az.qoshul.app.features.onboarding.PersonalityStep(engine.profile,  onNext = {}) }
        }
        settle()
        shot("35-quiz-intro-60")
    }

    @Test
    fun `loop22 icazələr — məcburi consent + şərtlər pop-up`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { az.qoshul.app.features.onboarding.PermissionsStep(engine.profile) }
        }
        settle()
        shot("36-onb-consent")
        // „Daha ətraflı oxumaq üçün” → scroll-olunan tam mətn pop-up
        compose.onNodeWithText("Daha ətraflı oxumaq üçün →").performClick()
        settle()
        shot("37-terms-popup")
    }

    @Test
    fun `loop22 üstünlüklər — müsaitlik gün×saat axtarışlı DDL`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { az.qoshul.app.features.onboarding.PreferencesStep(engine.profile,  onNext = {}) }
        }
        settle()
        shot("38-onb-preferences")
        // müsaitlik menyusu: axtarış çubuğu + gün×saat matrisi
        compose.onNodeWithText("Seçilməyib").performClick()
        settle()
        compose.onNode(hasSetTextAction()).performTextInput("şənbə")
        settle()
        shot("39-availability-search")
    }
}
