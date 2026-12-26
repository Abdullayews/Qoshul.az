@file:Suppress("DEPRECATION")

package az.qoshul.app



import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.theme.QoshulTheme
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.Route
import az.qoshul.app.features.partners.PartnersScreen
import az.qoshul.app.features.settings.SettingsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * D-131 (v0.44.0): „şəkildəki bölmədən biznes ilə əlaqəli yerləri çıxart,
 * yalnız ayarlarda biznes hesabına keçiləndə olsun“ sertifikatı:
 *   1) Tərəfdaşlar ekranında biznes CTA-ları YOXDUR („Öz məkanını əlavə et“,
 *      „Biznes rejimi“) — yalnız məkanlar + „Görüş təşkil et“;
 *   2) Ayarlar → „Şirkət hesabına keç“ → „Biznes rejimini aç“ →
 *      BusinessModeSheet AÇILIR (biznesin yeganə giriş nöqtəsi).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class PartnersBiznesRemovedTest {

    @get:Rule
    val compose = createComposeRule()

    private fun engine(): EngineGraph {
        val e = EngineGraph(dataSource = az.qoshul.app.core.data.FakeQoshulDataSource, scope = CoroutineScope(Dispatchers.Unconfined))
        e.auth.signIn()
        return e
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(600)
        compose.waitForIdle()
    }

    @Test
    fun `tərəfdaşlarda biznes CTA-ları yoxdur — məkanlar və görüş qalır`() {
        val e = engine()
        compose.setContent {
            QoshulTheme {
                PartnersScreen(e.venue,  nav = NavState(), onOpenCreateAtVenue = {})
            }
        }
        settle()
        // qalanlar: məkan siyahısı + istifadəçi (host) axını
        compose.onNodeWithText("Görüş təşkil et — Qoşul Coin qazan").assertIsDisplayed()
        compose.onNodeWithText("Sevdiyin məkanlar").assertIsDisplayed()
        // ləğv edilənlər: biznes CTA kartları
        assertEquals(
            "„Öz məkanını əlavə et“ Tərəfdaşlarda olmamalıdır",
            0, compose.onAllNodesWithText("Öz məkanını əlavə et").fetchSemanticsNodes().size,
        )
        assertEquals(
            "„Biznes rejimi — XP endirimi ver“ Tərəfdaşlarda olmamalıdır",
            0, compose.onAllNodesWithText("Biznes rejimi — Coin endirimi ver").fetchSemanticsNodes().size,
        )
    }

    @Test
    fun `sirket axini muraciet formasindan isci rejimini acir`() {
        // Loop 29 (direktiv 1.1): „Şirkət hesabına keç“ artıq DİREKT
        // müraciət formasını açır (köhnə D-115 dialoqu ləğv); işçi rejimi
        // (D-131) girişi formanın altdakı keçidə köçürülüb.
        val e = engine()
        val nav = NavState()
        compose.setContent {
            QoshulTheme { az.qoshul.app.features.admin.AdminApplyScreen(e.profile, e.venue, e.xp, e.admin,  nav = nav) }
        }
        settle()
        // Müraciət forması açılır — birbaşa admin panelə keçid YOX
        compose.onNodeWithText("Məkan qeydiyyatı").assertIsDisplayed()
        // İşçi rejimi keçidi formanın SONUNA yaxındır — sürüşdür
        // dikey forma sütunu + şəkil sətri (üfüqi) — BİRİNCİ scrollable
        compose.onAllNodes(hasScrollAction())[0]
            .performScrollToNode(hasText("İşçisən? Biznes (işçi) rejimini aç"))
        compose.onNodeWithText("İşçisən? Biznes (işçi) rejimini aç").performClick()
        settle()
        // BusinessModeSheet açılır — işçi modunun başlığı görünür
        compose.onNodeWithText("Biznes rejimi — Coin endirimi").assertIsDisplayed()
        assertEquals("Route stackində Settings qalır", 0, nav.stack.size)
    }
}
