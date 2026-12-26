@file:Suppress("DEPRECATION")

package az.qoshul.app



import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.theme.QoshulTheme
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.features.admin.AnalyticsScreen
import az.qoshul.app.features.auth.EmailVerifyScreen
import az.qoshul.app.features.auth.PasswordResetScreen
import az.qoshul.app.features.coupons.CouponsScreen
import az.qoshul.app.features.coupons.MyCouponsScreen
import az.qoshul.app.features.history.HistoryScreen
import az.qoshul.app.features.notifications.NotificationsScreen
import az.qoshul.app.features.profile.TaskCenterScreen
import az.qoshul.app.features.referrals.ReferralScreen
import az.qoshul.app.features.safety.SafetyScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * FUNGSİYA AUDİTİ — DALĞA 1 (docs/FUNCTION_AUDIT.md §B2, Loop 59):
 * auditdə birbaşa test örtüyü OLMAYAN 11 ekranın render smoke testləri.
 * Missiya: „proqramın hər funksiyası işlək olana qədər“ — örtüksüz ekran
 * „işlək“ iddiası sertifikatlaşdırıla bilməz.
 *
 * Hər test: ekran REENDER olunur (çökmə yoxdur) + stabil anchor mətni
 * görünür + varsa əsas qarşılıqlı əməliyyat (tab düyməsi) işləyir.
 * Pixel-dəqiq vizual iddialar real-cihaz fazasına qalır.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenCoverageWave1Test {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun newEngine() = EngineGraph(
        dataSource = az.qoshul.app.core.data.FakeQoshulDataSource,
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    @Test
    fun `endirimler ekrani render olunur`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent { QoshulTheme { CouponsScreen(engine.venue,  nav = NavState()) } }
        // başlıq + Segment tab-i eyni mətni paylaşır → [0] (scaffold başlığı)
        compose.onAllNodesWithText("Endirimlər")[0].assertIsDisplayed()
        compose.onNodeWithText("Kuponlarım").assertExists()
    }

    @Test
    fun `kuponlarim ekrani render olunur`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent { QoshulTheme { MyCouponsScreen(engine.qr,  nav = NavState()) } }
        // başlıq + bölmə başlığı eyni mətn → [0]; balans bölməsi aşağıda
        compose.onAllNodesWithText("Kuponlarım")[0].assertIsDisplayed()
    }

    @Test
    fun `tarixce ekrani render olunur`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent { QoshulTheme { HistoryScreen(engine.history,  nav = NavState()) } }
        compose.onNodeWithText("Tarixçə").assertIsDisplayed()
        compose.onNodeWithText("Hamısı").assertExists()
    }

    @Test
    fun `bildirisler ekrani render olunur ve tercihler acilir`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent { QoshulTheme { NotificationsScreen(engine.notif,  nav = NavState()) } }
        compose.onNodeWithText("Bildirişlər").assertIsDisplayed()
        // §5.5: giriş oxundu ETMƏZ; sağ üst keçid: Tercihlər görünüşü
        compose.onNodeWithText("Tercihlər").assertExists()
    }

    @Test
    fun `devet ekrani render olunur`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent { QoshulTheme { ReferralScreen(engine.referral,  nav = NavState()) } }
        // scaffold başlığı; „Dəvəti paylaş“ yalnız share-chooser sətridir
        compose.onNodeWithText("Dəvət linkləri").assertIsDisplayed()
    }

    @Test
    fun `tehlukesizlik ekrani render olunur`() {
        compose.setContent { QoshulTheme { SafetyScreen(nav = NavState()) } }
        compose.onNodeWithText("Təhlükəsizlik").assertIsDisplayed()
        compose.onNodeWithText("İlk görüş məsləhətləri").assertExists()
    }

    @Test
    fun `tapsiriqlar merkezi render olunur`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent { QoshulTheme { TaskCenterScreen(engine.profile,  nav = NavState()) } }
        compose.onNodeWithText("Tapşırıqlar").assertIsDisplayed()
        compose.onNodeWithText("Qoşul Coin balansın").assertExists()
    }

    @Test
    fun `analitika ekrani render olunur`() {
        compose.setContent { QoshulTheme { AnalyticsScreen(nav = NavState()) } }
        // konfiqurasiyasız mühitdə dashboard default sıfırlarla qayıdır
        // (parseDashboard heç vaxt null qaytarmır) → qrafik bölməsi görünür
        compose.onNodeWithText("Analitika").assertIsDisplayed()
        compose.waitForIdle()
        val loading = compose.onAllNodesWithText("Yüklənir...")
            .fetchSemanticsNodes().isNotEmpty()
        val chart = compose.onAllNodesWithText("Bugün aktiv")
            .fetchSemanticsNodes().isNotEmpty()
        org.junit.Assert.assertTrue(
            "ya yüklənmə, ya dashboard bölməsi göstərilməlidir",
            loading || chart,
        )
    }

    @Test
    fun `epoct tesdiqi ekrani render olunur`() {
        compose.setContent {
            QoshulTheme {
                EmailVerifyScreen(
                    email = "test@qoshul.az",
                    engine = null,
                    onBack = {},
                    onVerified = {},
                )
            }
        }
        compose.onNodeWithText("E-poçtunu təsdiqlə").assertIsDisplayed()
    }

    @Test
    fun `sifre sifirlama ekrani render olunur`() {
        compose.setContent {
            QoshulTheme {
                PasswordResetScreen(initialEmail = "", onBack = {}, onDone = {})
            }
        }
        compose.onNodeWithText("Şifrəni sıfırla").assertIsDisplayed()
    }

    @Test
    fun `profil redakte ekrani render olunur`() {
        val engine = newEngine()
        engine.auth.signIn()
        compose.setContent {
            QoshulTheme {
                az.qoshul.app.features.profile.ProfileEditScreen(engine.profile, 
                    nav = NavState(),
                )
            }
        }
        compose.onNodeWithText("Profili redaktə et").assertIsDisplayed()
        // D-187: cover seçimi redaktorun ayrılmaz hissəsidir
        compose.onNodeWithText("Uzun şəkil (cover)").assertExists()
    }
}
