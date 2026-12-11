package az.qoshul.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import az.qoshul.app.core.data.FakeQoshulDataSource
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.theme.QoshulTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * D-062: "Bu tabda hər hansısa birşeyə basmaq proqramın çökməsi ilə
 * nəticələnir" — REAL istifadəçi yolu ilə regressiya:
 * Yarat düyməsi → sheet → dropdown AÇ (əvvəl BURADA çökürdü) → seç →
 * doldur → yarat → "Yaratdığım"da görünür.
 *
 * Reproduksiya (fix-dən əvvəl): hər dropdown AÇILANDA
 * IllegalStateException atırdı — DropdownLine-ın açıq siyahısı
 * `verticalScroll().height(200.dp)` idi: scroll node XARİCDƏ qalıb
 * sheet-in verticalScroll-unun SONSUZ hündürlüyü ilə ölçülürdü.
 * Fix: `height(200.dp).verticalScroll(...)` — height XARİCDƏ.
 * (Tam dropdown matrisi: CreateSheetDirectTest — düz kompozisiyada.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CreateSheetTapAllTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()


    /**
     * D-149: demo düyməsi silindi — testlər seed-li engine inyeksiya edir
     * (QoshulApp(engineOverride)). signInDemo köhnə profil dəyərlərini
     * burada bərpa edir (D-050 semantikası: onboarding keçilib, dolu profil).
     */
    private fun seededEngine(): AppEngine {
        val e = AppEngine(dataSource = FakeQoshulDataSource)
        e.setProfileCreation(
            "Demo", "İstifadəçi", java.time.LocalDate.of(2000, 1, 1),
            gdr = "", bioText = "Qoshul demo — UI test seed.", photos = 1,
        )
        e.setInterests(listOf("Qəhvə", "Yürüş", "Stolüstü oyunlar", "Foto-gəzinti"))
        e.signIn()
        // signInDemo pariteti: onboarding KEÇİLMƏLİDİR (finishOnboarding
        // onboardedV=true edir + qeydiyyat XP + günlük giriş) — yoxsa
        // QoshulApp OnboardingScreen göstərir və "Sənin üçün" heç vaxt gəlmir
        e.finishOnboarding()
        return e
    }

    /**
     * Engine hazır + onboarding keçilib — köhnə ev („Sənin üçün") gözlə.
     * V0.99: ana tab ARTIQ AXINDIR (IG modeli, features/feed3) — köhnə
     * ev kompas „Kəşf et" ilə (Route.Discover) açılır; BİR dəfə klik
     * (çox-push qorunması), sonra köhnə hazır-gözləmə dəyişməzdir.
     */
    private fun signInWithSeededEngine() {
        compose.setContent { QoshulTheme { QoshulApp(engineOverride = seededEngine()) } }
        var tapped = false
        compose.waitUntil(timeoutMillis = 10_000) {
            if (!tapped) {
                try {
                    compose.onNodeWithContentDescription("Kəşf et").performClick()
                    tapped = true
                } catch (_: AssertionError) {
                    // Axın hələ render olunmayıb — sonrakı dövr
                }
            }
            try {
                compose.onNodeWithText("Sənin üçün").fetchSemanticsNode()
                true
            } catch (e: AssertionError) {
                false
            } catch (e: IllegalStateException) {
                false
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `yarat axini - dropdown acmaq crash vermir`() {
        signInWithSeededEngine()

        // mərkəzi Yarat düyməsi → sheet (istifadəçinin çökdüyü tab)
        compose.onNodeWithContentDescription("Yarat").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Birlikdə yeni plan quraq").assertExists()

        // ƏVVƏL BURADA ÇÖKÜRDÜ: kateqoriya sərinə toxunma → açılan siyahı
        // sonsuz constraint ilə ölçülürdü → IllegalStateException.
        compose.onAllNodesWithText("Qəhvə")[0].performScrollTo().performClick()
        compose.waitForIdle()
        // siyahı açıldı — 95 variantlı siyahıdan seçim
        compose.onNodeWithText("Futbol").assertExists()
        compose.onNodeWithText("Futbol").performClick()
        compose.waitForIdle()

        // form doldur + yarat
        compose.onNodeWithText("Məsələn, şənbə günü qəhvə görüşü").performTextInput("Sınaq görüşü")
        compose.onNodeWithText("Birlikdə nə edəcəyik?").performTextInput("Sınaq təsviri")
        compose.onNodeWithText("Planı Paylaş").performClick()
        compose.waitForIdle()

        // "Yaratdığım" tabında yeni tədbir
        compose.onAllNodesWithText("Tədbirlər")[0].performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Yaratdığım").performClick()
        compose.waitForIdle()
        // V2: tarix lenti kartı ilk composed pəncərədən aşağı sala bilər
        compose.onAllNodes(androidx.compose.ui.test.hasScrollAction())[0]
            .performScrollToNode(androidx.compose.ui.test.hasText("Sınaq görüşü"))
        compose.onNodeWithText("Sınaq görüşü").assertExists()
    }

    @Test
    fun `sheetde geri duymesu dismiss edir - crash yoxdur`() {
        signInWithSeededEngine()
        compose.onNodeWithContentDescription("Yarat").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Məsələn, şənbə günü qəhvə görüşü").performTextInput("Sınaq")
        compose.waitForIdle()
        compose.runOnUiThread {
            compose.activity.onBackPressedDispatcher.onBackPressed()
        }
        compose.waitForIdle()
        // tətbiq yaşayır, ana shell qayıdır
        compose.onNodeWithText("Sənin üçün").assertExists()
    }
}
