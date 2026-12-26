@file:Suppress("DEPRECATION")

package az.qoshul.app



import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import az.qoshul.app.core.data.Taxonomy
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.core.theme.QoshulTheme
import az.qoshul.app.core.ui.MultiSearchDropDown
import az.qoshul.app.core.ui.SearchDropDown
import az.qoshul.app.core.ui.StatusDependentFields
import az.qoshul.app.core.ui.azSearchKey
import az.qoshul.app.core.ui.filterOptions
import az.qoshul.app.core.ui.statusEducationLabel
import az.qoshul.app.core.ui.statusWorkLabel
import az.qoshul.app.features.onboarding.AboutStep
import az.qoshul.app.features.onboarding.PersonalityStep
import az.qoshul.app.features.onboarding.PermissionsStep
import az.qoshul.app.features.onboarding.PreferencesStep
import az.qoshul.app.features.onboarding.ProfileStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * LOOP 22 — 6 FAZALI SERTİFİKAT DƏSTİ (sahib direktivi 2026-12-01).
 *
 * I. Qeydiyyat: məcburi consent checkbox + „oxudum” linki + imtinas bəndi
 * II. Profil şəkli: tək qutu + məcburi pop-up + passiv davam düyməsi
 * III. Axtarışlı drop-down (filter canlı, axtarış çubuğu açılışda fokusda)
 * IV. Statusa bağlı dinamik sahələr (Məktəbli→Məktəb, Tələbə→Universitet)
 * V. Universitet bazası: Qarabağ Universiteti VAR, Qafqaz Universiteti YOX
 * VI. Şəxsiyyət testi: 60 sual qarşılanma + Sonraya saxla / Keç + müsaitlik
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-420dpi")
class Loop22PhasesTest {

    @get:Rule
    val compose = createComposeRule()

    private fun newEngine() = EngineGraph(
        dataSource = az.qoshul.app.core.data.FakeQoshulDataSource,
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(700)
        compose.waitForIdle()
    }

    // ═══════════════════ FAZA V: universitet bazası ═══════════════════

    @Test
    fun `F5 Qarabağ Universiteti siyahıda VAR`() {
        assertTrue(
            "Qarabağ Universiteti mütləq daxil edilməli (sahib direktivi)",
            Taxonomy.universities.contains("Qarabağ Universiteti"),
        )
    }

    @Test
    fun `F5 Qafqaz Universiteti siyahıda YOXDUR`() {
        assertFalse(
            "fəaliyyətini dayandırmış Qafqaz Universiteti silinməli",
            Taxonomy.universities.any { it.contains("Qafqaz") },
        )
    }

    @Test
    fun `F5 bağlı universitetlərin heç biri siyahıda deyil`() {
        val closed = listOf(
            "Qafqaz Universiteti", "Bakı Qızlar Universiteti",
            "\"Naxçıvan\" Universiteti", "Təfəkkür Universiteti",
            "Bakı Asiya Universiteti", "Azərbaycan Beynəlxalq Universiteti",
        )
        for (c in closed) {
            assertFalse("bağlı müəssisə: $c", Taxonomy.universities.any { it.contains(c.removeSurrounding("\"")) })
        }
    }

    @Test
    fun `F5 baza bütün AZ ali təhsil müəssisələrini əhatə edir`() {
        assertTrue("ən azı 45 real müəssisə", Taxonomy.universities.size >= 45)
        // dövlət nümayəndələri (nazirlik siyahısından)
        listOf(
            "Bakı Dövlət Universiteti", "Azərbaycan Tibb Universiteti",
            "ADA Universiteti", "Azərbaycan Dövlət Neft və Sənaye Universiteti",
            "Gəncə Dövlət Universiteti", "Naxçıvan Dövlət Universiteti",
        ).forEach { u ->
            assertTrue("dövlət HEI yoxdur: $u", u in Taxonomy.universities)
        }
        // özəl 8-lik (nazirliyin rəsmi siyahısı)
        listOf(
            "Qərbi Kaspi Universiteti", "Xəzər Universiteti",
            "Azərbaycan Universiteti", "Odlar Yurdu Universiteti",
            "Bakı Avrasiya Universiteti", "Bakı Biznes Universiteti",
            "Azərbaycan Kooperasiya Universiteti",
            "Azərbaycan Əmək və Sosial Münasibətlər Akademiyası",
        ).forEach { u ->
            assertTrue("özəl HEI yoxdur: $u", u in Taxonomy.universities)
        }
        assertEquals("təkrarsız siyahı", Taxonomy.universities.distinct().size, Taxonomy.universities.size)
        assertTrue("çıxış yolu: Digər", "Digər" in Taxonomy.universities)
    }

    @Test
    fun `F4 məktəb və iş sahəsi siyahıları hazırdır`() {
        assertTrue(Taxonomy.schools.isNotEmpty())
        assertTrue("məktəb siyahısı çıxış yolunu saxlayır", "Digər" in Taxonomy.schools)
        assertTrue(Taxonomy.workFields.isNotEmpty())
        assertTrue("iş sahələri siyahısı çıxış yolunu saxlayır", "Digər" in Taxonomy.workFields)
    }

    // ═══════════════════ FAZA VI: müsaitlik geniş siyahı ═══════════════════

    @Test
    fun `F6 müsaitlik gün×saat matrisi 28 seçimdir`() {
        assertEquals(7, Taxonomy.availabilityDays.size)
        assertEquals(4, Taxonomy.availabilitySlots.size)
        assertEquals("7 gün × 4 saat intervalı", 28, Taxonomy.availabilityOptions.size)
        assertTrue(
            "gün-saat kombinasiyası formatda",
            Taxonomy.availabilityOptions.any { it.startsWith("Şənbə — axşam") },
        )
        assertTrue("qrup ölçüləri genişləndi", Taxonomy.groupSizes.size >= 5)
        assertTrue("büdcə limitləri genişləndi", Taxonomy.budgets.size >= 8)
    }

    // ═══════════════════ FAZA III: axtarış filtri məntiqi ═══════════════════

    @Test
    fun `F3 azSearchKey İ hərfini düz kiçikləşdirir`() {
        // D-181 dərsi: JVM „İ”.lowercase() iki kod nöqtəsi verir
        assertEquals("istanbul", azSearchKey("İstanbul"))
        assertEquals("bakı", azSearchKey("Bakı"))
        assertEquals("", azSearchKey("   "))
    }

    @Test
    fun `F3 filterOptions canlı filtrləyir`() {
        val cities = listOf("Bakı", "Gəncə", "Sumqayıt", "Balakən")
        assertEquals(cities, filterOptions(cities, ""))
        assertEquals(listOf("Bakı", "Balakən"), filterOptions(cities, "ba"))
        assertEquals(emptyList<String>(), filterOptions(cities, "zzz"))
    }

    // ═══════════════════ FAZA IV: statusa bağlı sahə etiketləri ═══════════════════

    @Test
    fun `F4 məktəbli yalnız məktəb sahəsi görür`() {
        assertEquals("Məktəb adı", statusEducationLabel("school"))
        assertNull(statusWorkLabel("school"))
    }

    @Test
    fun `F4 tələbə yalnız universitet sahəsi görür`() {
        assertEquals("Universitet adı", statusEducationLabel("student"))
        assertNull(statusWorkLabel("student"))
    }

    @Test
    fun `F4 iş statusları iş sahəsi görür`() {
        assertNull(statusEducationLabel("working"))
        assertEquals("İş sahəsi", statusWorkLabel("working"))
        assertEquals("İş sahəsi", statusWorkLabel("job_seeking"))
        assertEquals("Fəaliyyət sahəsi", statusWorkLabel("entrepreneur"))
        assertEquals("İş sahəsi", statusWorkLabel("freelancer"))
    }

    @Test
    fun `F4 digər status heç bir alt sahə görmür`() {
        assertNull(statusEducationLabel("other"))
        assertNull(statusWorkLabel("other"))
    }

    // ═══════════════════ FAZA III UI: axtarışlı drop-down ═══════════════════

    @Test
    fun `F3 axtarışlı drop-down açılır filtrləyir və seçir`() {
        var picked = ""
        compose.setContent {
            QoshulTheme {
                SearchDropDown(
                    label = "Şəhər",
                    options = listOf("Bakı", "Gəncə", "Sumqayıt", "Balakən"),
                    selected = "",
                    emptyLabel = "Şəhər seç",
                ) { picked = it }
            }
        }
        settle()
        // sahə toxunuşu menyu AÇIR, axtarış çubuğu görünür
        compose.onNodeWithText("Şəhər seç").performClick()
        settle()
        compose.onNodeWithText("Gəncə").assertExists()
        // yazdıqca siyahı AVTOMATİK FİLTRLƏNİR
        compose.onNode(hasSetTextAction()).performTextInput("ba")
        settle()
        compose.onNodeWithText("Gəncə").assertDoesNotExist()
        compose.onNodeWithText("Bakı").performClick()
        settle()
        assertEquals("Bakı", picked)
    }

    @Test
    fun `F3 çoxseçimli axtarışlı drop-down tamam ilə təsdiqlənir`() {
        var confirmed: List<String> = emptyList()
        compose.setContent {
            QoshulTheme {
                MultiSearchDropDown(
                    label = "Nə vaxt müsait olursan?",
                    options = Taxonomy.availabilityOptions,
                    selected = emptyList(),
                ) { confirmed = it }
            }
        }
        settle()
        compose.onNodeWithText("Seçilməyib").performClick()
        settle()
        // axtarış: „şənbə” yaz → yalnız Şənbə intervaları
        compose.onNode(hasSetTextAction()).performTextInput("şənbə")
        settle()
        // filtrlənmiş 4 Şənbə sətri görünəndəyə qədər gəl (lazy list)
        compose.onNodeWithText("Şənbə — axşam (17:00–22:00)")
            .performScrollTo()
            .performClick()
        compose.onNodeWithText("Şənbə — səhər (08:00–12:00)")
            .performScrollTo()
            .performClick()
        compose.onNodeWithText("Tamam").performClick()
        settle()
        assertEquals(2, confirmed.size)
        assertTrue("Şənbə — axşam (17:00–22:00)" in confirmed)
    }

    @Test
    fun `F4 məktəbli yalnız məktəb sahəsi komponentdə görünür`() {
        compose.setContent {
            QoshulTheme {
                StatusDependentFields(
                    status = "school",
                    education = "",
                    work = "",
                    onEducation = {},
                    onWork = {},
                )
            }
        }
        settle()
        // Məktəbli → YALNIZ „Məktəb adı”; universitet sahəsi YOX
        compose.onNodeWithText("Məktəb adı").assertExists()
        compose.onNodeWithText("Universitet adı").assertDoesNotExist()
        compose.onNodeWithText("İş sahəsi").assertDoesNotExist()
    }

    @Test
    fun `F4 tələbə yalnız universitet sahəsi komponentdə görünür`() {
        compose.setContent {
            QoshulTheme {
                StatusDependentFields(
                    status = "student",
                    education = "",
                    work = "",
                    onEducation = {},
                    onWork = {},
                )
            }
        }
        settle()
        compose.onNodeWithText("Universitet adı").assertExists()
        compose.onNodeWithText("Məktəb adı").assertDoesNotExist()
    }

    // ═══════════════════ FAZA I: consent + şərtlər ═══════════════════

    @Test
    fun `F1 qeydiyyat sonu dəqiq consent cümləsi və qapalı düymə`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { PermissionsStep(engine.profile) }
        }
        settle()
        // dəqiq tələb olunan cümlə („oxudum” link spanı daxil)
        compose.onNodeWithText("Məxfilik siyasəti və istifadə şərtlərini oxudum və qəbul edirəm")
            .assertExists()
        // consent İŞARƏLƏNMƏDƏN qeydiyyat tamamlanmır — düymə PASSİVDİR
        compose.onNodeWithText("Qoshula başla").assertIsNotEnabled()
    }

    @Test
    fun `F1 şərtlər mətnində məsuliyyət imtinası bəndi var`() {
        // TermsContent mənbəyində sözbəsöz bənd (Faza I tələbi)
        val tc = java.io.File(
            "src/main/java/az/qoshul/app/core/ui/TermsContent.kt",
        ).readText()
        assertTrue(tc.contains("Məsuliyyət imtinası"))
        assertTrue(tc.contains("heç bir hüquqi və ya maddi məsuliyyət daşımır"))
    }

    // ═══════════════════ FAZA II: tək şəkil + passiv davam ═══════════════════

    @Test
    fun `F2 tək profil şəkli qutusu və passiv davam düyməsi`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { ProfileStep(engine.profile,  onNext = {}) }
        }
        settle()
        // tək „Profil şəkli” yükləmə qutusu (6-lıq sayğac sahəsi YOXDUR)
        compose.onNodeWithText("Şəkil seç").assertExists()
        compose.onNodeWithText("Profil şəkli yüklə").assertExists()
        assertFalse(
            "onboarding-də 6-lıq sayğac yoxdur",
            compose.onAllNodesWithText("Şəkil (1/6)").fetchSemanticsNodes().isNotEmpty(),
        )
        // şəkil pop-up-da yadda saxlanmada davam düyməsi PASSİVDİR
        compose.onNodeWithText("Profil şəkli yüklə").assertIsNotEnabled()
    }

    // ═══════════════════ FAZA VI UI: 60 sual qarşılanması ═══════════════════

    @Test
    fun `F6 şəxsiyyət testi qarşılanması 60 sualı vurğulayır`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { PersonalityStep(engine.profile,  onNext = {}) }
        }
        settle()
        // qarşılanma ekranı: 60 sual AYDIN vurğulanır (tam cümlə daxilində)
        compose.onNodeWithText("60 SUALDAN", substring = true).assertExists()
        compose.onNodeWithText("Testə başla").assertExists()
        // seçim azadlığı — istənilən halda proses davam edir
        compose.onNodeWithText("Sonraya saxla / Keç").assertExists()
    }

    @Test
    fun `F6 tam test 60 sualdır və onboarding addımları axtarışlı DDL işlədir`() {
        // sual dəsti: TAM 60 (filterIndexed ləğv edilib)
        assertEquals(60, Taxonomy.personalityQuestions.size)
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { AboutStep(engine.profile, engine.venue,  onNext = {}) }
        }
        settle()
        // F3: şəhər/status axtarışlı drop-down kimi görünür
        compose.onNodeWithText("Şəhər seç").assertExists()
        compose.onNodeWithText("Status seç").assertExists()
    }

    @Test
    fun `F6 müsaitlik axtarışlı drop-down-la seçilir`() {
        val engine = newEngine()
        compose.setContent {
            QoshulTheme { PreferencesStep(engine.profile,  onNext = {}) }
        }
        settle()
        compose.onNodeWithText("Müsaitliyini seç").assertIsNotEnabled()
    }
}
