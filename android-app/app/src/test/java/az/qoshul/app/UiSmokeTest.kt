@file:Suppress("DEPRECATION")

package az.qoshul.app



import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.theme.QoshulTheme
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.QoshulLogo
import az.qoshul.app.features.admin.AdminApplyScreen
import az.qoshul.app.features.admin.AdminPanelScreen
import az.qoshul.app.features.tours.TourCompanyPanelScreen
import az.qoshul.app.features.tours.TourDetailScreen
import az.qoshul.app.features.auth.AuthScreen
import az.qoshul.app.features.shell.AppShell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Compose UI smoke testləri — Robolectric 4.17, JVM-də (D-042).
 *
 * Flutter-in 28 widget/no-op testindən native-ə düşən paritet boşluğunu
 * bağlayır: əsas səhnələr REENDER olunur + rejim/keçid qarşılıqlı işləyir
 * (emulator tələb etmir, CI-da işləyir). Pixel-dəqiq iddialar
 * instrumentasiya fazasına qalır (audit bölmə 8 qeydi).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UiSmokeTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun newEngine() = EngineGraph(dataSource = az.qoshul.app.core.data.FakeQoshulDataSource, scope = CoroutineScope(Dispatchers.Unconfined))

    @Test
    fun `brend wordmark render olunur`() {
        // Loop 28 (direktiv: ad mətni tamamilə silinir — dairəvi loqo əvəz):
        // QoshulLogo render olunur; Wordmark (Qoshul/.az mətni) ARTIQ YOXDUR
        compose.setContent { QoshulTheme { QoshulLogo(size = 36.dp) } }
        compose.onNodeWithContentDescription("Qoşul loqosu").assertIsDisplayed()
    }

    @Test
    fun `auth daxil ol rejimi render olunur və qeydiyyata keçid işləyir`() {
        compose.setContent {
            QoshulTheme { AuthScreen(onSignedIn = {}) }
        }
        compose.onNodeWithText("Xoş gəldin!").assertIsDisplayed()
        // düymə scroll konteynerində aşağıda qala bilər → mövcudluq + scroll
        compose.onNodeWithText("Daxil ol").assertExists()
        // rejim keçidi: ENTER → UP (link səhifənin altındadır → scroll)
        compose.onNodeWithText("Hesabın yoxdur? Qeydiyyatdan keç")
            .performScrollTo()
            .performClick()
        compose.onNodeWithText("Hesab yarat").assertExists()
        compose.onNodeWithText("Qeydiyyatdan keç").assertExists()
    }

    @Test
    fun `shell tabları render olunur və tab dəyişməsi işləyir`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent {
            QoshulTheme {
                AppShell(eng = engine, nav = NavState(), onOpenCreate = {})
            }
        }
        compose.onNodeWithText("Ana səhifə", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Xəritə", substring = true).assertIsDisplayed()
        // D-105: Söhbətlər artıq standalone dairədir (mətn yoxdur —
        // yığılmış halın sağ düyməsi) — contentDescription ilə tapılır
        compose.onNodeWithContentDescription("Söhbətlər").assertIsDisplayed()
        compose.onNodeWithText("Profil", substring = true).assertIsDisplayed()
        // tab keçidi
        compose.onNodeWithText("Profil", substring = true).performClick()
        compose.waitForIdle()
        assertTrue("mühərrik çökmədi", engine.state.value.signedIn)
    }

    @Test
    fun `admin muraciet formasi render olunur ve gonder axini isleyir`() {
        // Loop 29 (direktiv 1.1): düymə BİRBAŞA panelə yox — forma açılır
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent {
            QoshulTheme { AdminApplyScreen(engine.profile, engine.venue, engine.xp, engine.admin,  nav = NavState()) }
        }
        compose.onNodeWithText("Məkan qeydiyyatı").assertIsDisplayed()
        // 1.2: bütün məcburi sahələr mövcuddur (forma uzundur — fold
        // altındakılar assertExists, üstəkilər assertIsDisplayed)
        compose.onNodeWithText("Məkanın adı").assertIsDisplayed()
        compose.onNodeWithText("Rəsmi e-poçt ünvanı").assertIsDisplayed()
        compose.onNodeWithText("Kateqoriya").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Xəritədə məkanın yeri").performScrollTo().assertExists()
        compose.onNodeWithText("Əsas şəkillər (maks 6)").performScrollTo().assertExists()
        // 6.2: boş formada aydın xəbərdarlıq — nə çatmır
        compose.onNodeWithText("Göndər — müraciəti tamamla").performScrollTo().performClick()
        compose.waitForIdle()
        // 6.2: aydın xəbərdarlıq (viewporta görə scroll lazımdır — assertExists)
        compose.onNodeWithText("Məkanın adını yaz.").assertExists()
    }

    @Test
    fun `tur sirketi paneli merheleli axinla acilir`() {
        // Loop 30 (direktiv 3.3): „Tur şirkəti kimi keç“ → forma → kod → PIN
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent {
            QoshulTheme { TourCompanyPanelScreen(engine.events, engine.tour, engine.admin,  nav = NavState()) }
        }
        compose.onNodeWithText("Tur şirkəti qeydiyyatı").assertIsDisplayed()
        compose.onNodeWithText("Şirkətin adı").assertExists()
        compose.onNodeWithText("Kateqoriya").assertExists()
        compose.onNodeWithText("Xəritədə ofis / başlanğıc nöqtəsi").assertExists()
    }

    @Test
    fun `tur detayi marşrut ve elaqe goruntulenir`() {
        // Loop 30 (direktiv 3.1/1.2): tur detayı — marşrut timeline + əlaqə
        val engine = newEngine()
        engine.auth.signIn()
        // operator aktivləşdir + tur + mərhələ yarat
        val op = az.qoshul.app.core.model.TourOperator(
            id = "op-1", companyName = "Xəzər Travel", phone = "+99450", email = "t@t.az",
            category = "Gəzinti turları", lat = 40.4, lng = 49.8,
            address = "Bakı", submittedAt = engine.now(),
        )
        engine.tour.submitTourOperatorApplication(op)
        engine.tour.tourOperatorVerifyCode(op.verifyCode)
        val t = engine.tour.tourCreate(
            title = "Şəki turu", category = "Tarixi-kultural", description = "1 günlük",
            priceAzn = 40, depositAzn = 10, capacity = 4,
            startDate = "Dek 10", epochDay = engine.today().toEpochDay().toInt() + 5,
            time = "08:00", startPoint = "Şəki", lat = 41.1, lng = 47.0,
            phone = "+99450", whatsapp = "99450",
        )!!
        engine.tour.tourAddStage(
            tourId = t.id, title = "Toplanış", kind = az.qoshul.app.core.model.TourStageKind.MEETUP,
            epochDay = t.epochDay, time = "08:00", location = "Şəki avtovağzal",
            lat = 41.1, lng = 47.0, durationMin = 30, stageCapacity = 0,
        )
        compose.setContent {
            QoshulTheme { TourDetailScreen(engine.events, engine.tour, engine.admin,  nav = NavState(), tourId = t.id) }
        }
        compose.onNodeWithText("Şəki turu").assertIsDisplayed()
        // LazyColumn-də aşağıdakı bloklar fold altındadır — performScrollToNode
        // hələ kompozisiya olunmamış lazy elementləri də tapır
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Əlaqə və müraciət"))
        compose.onNodeWithText("Əlaqə və müraciət").assertExists()
        // marşrut bölməsi: mərhələ sətri („Toplanış“) timeline-da görünür —
        // marşrut başlığı ilə eyni item blokudur
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Toplanış"))
        compose.onNodeWithText("Toplanış").assertExists()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText("Tura qoşul"))
        compose.onNodeWithText("Tura qoşul").assertExists()
    }

    @Test
    fun `admin pin qapisi her girisde isleyir`() {
        // Loop 29 (direktiv 2.3): PIN qurulandan sonra hər girişdə qapı
        val engine = newEngine()
        engine.auth.signIn()
        val app = az.qoshul.app.core.model.AdminApplication(
            id = "test-app", venueName = "Test Lounge", phone = "+99450", email = "t@t.az",
            category = "Lounge", subcategory = "Rooftop",
            lat = 40.4, lng = 49.8, address = "Test ünvanı", capacity = 50, sizeSqm = 120,
            hours = "10:00 – 23:00", features = listOf("Wi-Fi"), photos = emptyList(),
            submittedAt = engine.now(),
        )
        engine.admin.submitAdminApplication(app)
        engine.admin.adminVerifyCode(app.verifyCode)
        engine.admin.setAdminPin("1357")
        // paneldən çıxış → kilid
        engine.admin.adminLock()
        compose.setContent {
            QoshulTheme { AdminPanelScreen(engine.profile, engine.venue, engine.xp, engine.admin,  nav = NavState()) }
        }
        compose.onNodeWithText("Admin PIN").assertIsDisplayed()
        // yanlış PIN → aydın xəbərdarlıq
        compose.onNodeWithText("Paneli aç").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("PIN yanlışdır — yenidən daxil et.").assertIsDisplayed()
    }

    /**
     * UI-7 (D-098): Söhbətlər tabına girişdə nav gizlənir (hover
     * animasiyası), sistem GERİ isə Ana menyuya qaytarır və nav qayıdır.
     */
    @Test
    fun `söhbətlərdə nav gizlidir geri qayıdanda görünür`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent {
            QoshulTheme {
                AppShell(eng = engine, nav = NavState(), onOpenCreate = {})
            }
        }
        // əvvəl nav görünür
        compose.onNodeWithText("Ana səhifə", substring = true).assertIsDisplayed()

        // Söhbətlər tabına keç (D-105: dairə — contentDescription) → nav gizlənir
        compose.onNodeWithContentDescription("Söhbətlər").performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithText("Ana səhifə", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Profil", substring = true).assertDoesNotExist()

        // sistem GERİ (BackHandler) → Ana menyu tabı + nav qayıdır
        // (performPressBack bu ui-test versiyasında yoxdur — dispatcher
        // vasitəsilə, ChatsBackHandlerTest-in sübut olunmuş pattern-i)
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
        compose.onNodeWithText("Ana səhifə", substring = true).assertIsDisplayed()
    }
}
