package az.qoshul.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * V2 ADDIM 1 qoruyucu source-audit testi — mənbə:
 * docs/QOSHUL_V2_MASTER_SPEC.md (Addım 1/8). TokenAuditTest dili.
 *
 *   1) Brend splash: windowBackground + QoshulSplash + „Bir salamla başla!“
 *      + ağ ekran flaşının qarşısı (themes.xml windowBackground);
 *   2) Self-match: matchCandidates öz ID-ni mütləq süzür;
 *   3) „Birlikdə yeni plan quraq“: 92vh cap + sticky footer
 *      („Planı Paylaş“ + „Tədbiri AI ilə doldur“ birlikdə) + media uploader;
 *   4) Profil: maksimum 6 maraq teqi + „+N daha“; Boy/Çəki əsas vitrində
 *      YOX (null ötürülür); Məqsəd Nişanı + sosial linklər VAR;
 *   5) SQL 0034: intent_badge CHECK + social_links + media karuseli.
 */
class V2Step1AuditTest {

    // Loop33AuditTest dili: repo kökü — supabase/migrations qovluğunu saxlayan
    // qovluq (android-app DEYİL; test CWD = android-app).
    private fun repoDir(): File {
        // Loop 80 (warning=0): explicit File? — platform-null xətasız
        var d: File? = File(System.getProperty("user.dir") ?: ".")
        while (d != null && !File(d, "supabase/migrations").isDirectory) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()

    private val main: String get() = "android-app/app/src/main/java/az/qoshul/app"

    /** Loop 63 (V3 Faza 6b/7): AppEngine parçalandı — audit mənbəsi
     *  artıq BÜTÜN engine paketinin birləşmişidir (body-lər verbatim qorunub). */
    private fun engineAll(): String {
        val a = File(repoDir(), "app/src/main/java/az/qoshul/app/core/engine")
        val d = if (a.isDirectory) a else File(repoDir(), "android-app/app/src/main/java/az/qoshul/app/core/engine")
        return d.listFiles()!!.filter { it.name.endsWith(".kt") }
            .sortedBy { it.name }.joinToString("\n") { it.readText() }
    }

    @Test
    fun `V2 splash window fonu ağ flaşı bağlayır`() {
        val themes = read("android-app/app/src/main/res/values/themes.xml")
        val drawable = read("android-app/app/src/main/res/drawable/splash_brand.xml")
        assertTrue(
            "themes.xml windowBackground splash_brand-ə bağlı olmalıdır",
            themes.contains("android:windowBackground\">@drawable/splash_brand"),
        )
        assertTrue(
            "splash_brand zümrüdü-yaşıl qradientdən başlamalıdır (#059669)",
            drawable.contains("#059669"),
        )
    }

    @Test
    fun `V2 splash kompozisi maskot dueti və şüarı daşıyır`() {
        val splash = read("$main/core/ui/Splash.kt")
        val mainActivity = read("$main/MainActivity.kt")
        assertTrue("QoshulSplash kompozu olmalıdır", splash.contains("fun QoshulSplash"))
        assertTrue(
            "şüar „Bir salamla başla!“ olmalıdır",
            splash.contains("Bir salamla başla!"),
        )
        // hər iki qərar gözləmə fazası brend splash göstərir (ağ ekran YOX)
        assertTrue(
            "start fazasında splash olmalıdır",
            mainActivity.contains("null -> az.qoshul.app.core.ui.QoshulSplash()"),
        )
        assertTrue(
            "SignedIn(onboarded=null) fazasında splash olmalıdır",
            mainActivity.contains("null -> az.qoshul.app.core.ui.QoshulSplash()"),
        )
    }

    // ═══ 2. Self-match fix ═══

    @Test
    fun `V2 matchCandidates öz kartını süzür`() {
        val engine = engineAll()
        assertTrue(
            "matchCandidates öz ID filtri (p.id != myUserIdV) daşımalıdır",
            engine.contains("p.id != myUserIdV"),
        )
    }

    // ═══ 3. Create sheet: sticky footer + media uploader ═══

    @Test
    fun `V2 create sheet sticky footer Planı Paylaş daşıyır`() {
        val create = read("$main/features/events/CreateFinishSheets.kt")
        val scaffold = read("$main/core/ui/SheetScaffold.kt")
        assertTrue(
            "sticky footer „Planı Paylaş“ düyməsi olmalıdır",
            create.contains("\"Planı Paylaş\""),
        )
        assertTrue(
            "AI düyməsi footer-də olmalıdır (birlikdə sabit panel)",
            create.contains("Tədbiri AI ilə doldur") && create.contains("footer = {"),
        )
        assertTrue(
            "SheetScaffold 92vh cap daşımalıdır",
            scaffold.contains("0.92f"),
        )
        assertTrue(
            "media uploader (foto + video) olmalıdır",
            create.contains("Media (şəkillər + qısa video)") &&
                create.contains("PickVisualMedia.ImageOnly") &&
                create.contains("PickVisualMedia.VideoOnly"),
        )
    }

    // ═══ 4. Profil iyerarxiyası ═══

    @Test
    fun `V2 profil teqləri maksimum 6 + N daha göstərir`() {
        val profile = read("$main/features/profile/ProfileScreen.kt")
        assertTrue(
            "maraq teqləri take(6) ilə məhdudlaşmalıdır",
            profile.contains("interests.take(6)"),
        )
        assertTrue(
            "„+N daha“ açılan həbi olmalıdır",
            profile.contains("+\$hidden daha"),
        )
    }

    @Test
    fun `V2 profil Boy Çəki göstərmir Məqsəd Nişanı və linklər göstərir`() {
        val profile = read("$main/features/profile/ProfileScreen.kt")
        assertTrue(
            "InfoPanel-a Boy/Çəki null ötürülməlidir (vitrindən çıxarılıb)",
            profile.contains("heightCm = null") && profile.contains("weightKg = null"),
        )
        assertTrue(
            "Məqsəd Nişanı həbi olmalıdır",
            profile.contains("st.intentBadge.isNotBlank()"),
        )
        assertTrue(
            "sosial link çipləri olmalıdır",
            profile.contains("st.socialLinks.instagram.isNotBlank()"),
        )
        val edit = read("$main/features/profile/ProfileEditScreen.kt")
        assertTrue(
            "redaktorda Məqsəd Nişanı seçimi olmalıdır",
            edit.contains("Məqsəd Nişanı") && edit.contains("setIntentBadge"),
        )
        assertTrue(
            "redaktorda sosial link sahələri olmalıdır",
            edit.contains("setSocialLinks"),
        )
    }

    // ═══ 5. SQL 0034 ═══

    @Test
    fun `V2 miqrasiya 0034 intent_badge və media karuseli daşıyır`() {
        val sql = read("supabase/migrations/0034_v2_step1_profile_intent_event_media.sql")
        assertTrue("intent_badge sütunu olmalıdır", sql.contains("intent_badge text"))
        assertTrue(
            "intent_badge 3 dəyərlik CHECK daşımalıdır",
            sql.contains("'Dostluq üçün buradayam'") &&
                sql.contains("'Tədbir axtarıram'") &&
                sql.contains("'Səyahət yoldaşı axtarıram'"),
        )
        assertTrue("social_links jsonb olmalıdır", sql.contains("social_links jsonb"))
        assertTrue("events.media_urls olmalıdır", sql.contains("media_urls jsonb"))
        assertTrue("events.video_url olmalıdır", sql.contains("video_url text"))
        assertTrue(
            "create_event media parametrləri olmalıdır",
            sql.contains("p_media_urls jsonb") && sql.contains("p_video_url text"),
        )
        assertTrue("event-media bucket olmalıdır", sql.contains("'event-media'"))
    }

    // ═══ Model düzgünlüyü (kataloq = DB CHECK) ═══

    @Test
    fun `V2 intentBadgeOptions 3 dəyərdir və null boş qəbul olunmur`() {
        assertEquals(
            "kataloqda 3 Məqsəd Nişanı olmalıdır",
            3,
            az.qoshul.app.core.model.intentBadgeOptions.size,
        )
        assertTrue(
            "SocialLinks boş halda isEmpty olmalıdır",
            az.qoshul.app.core.model.SocialLinks().isEmpty,
        )
        assertFalse(
            "dolu halda isEmpty olmamalıdır",
            az.qoshul.app.core.model.SocialLinks(instagram = "aysel").isEmpty,
        )
    }
}
