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
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "supabase/migrations").isDirectory) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()

    private val main: String get() = "android-app/app/src/main/java/az/qoshul/app"

    // ═══ 1. Brend splash ═══

    @Test
    fun `V2 splash window fonu ağ flaşı bağlayır`() {
        val themes = read("android-app/app/src/main/res/values/themes.xml")
        val drawable = read("android-app/app/src/main/res/drawable/splash_brand.xml")
        assertTrue(
            "themes.xml windowBackground splash_brand-ə bağlı olmalıdır",
            themes.contains("android:windowBackground\">@drawable/splash_brand"),
        )
        assertTrue(
            "v0.110 iOS: splash_brand #F2F2F7 düz səthdən başlamalıdır",
            drawable.contains("#F2F2F7"),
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
        val engine = read("$main/core/engine/AppEngine.kt")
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
            "„+N“ pill-i olmalıdır (2026-12-12 dizayn direktivi)",
            profile.contains("interests.size - 6"),
        )
    }

    @Test
    fun `V2 profil Boy Çəki göstərmir Məqsəd Nişanı və linklər göstərir`() {
        val profile = read("$main/features/profile/ProfileScreen.kt")
        assertTrue(
            "Boy/Çəki vitrində TAM yoxdur (redaktorda qalır)",
            !profile.contains("heightCm") && !profile.contains("weightKg"),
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
    fun `V2 intent_badge və media karuseli daşıyır (v0-107 zənciri)`() {
        val schema = read("supabase/migrations/0101_schema.sql")
        val events = read("supabase/migrations/0107_functions_events.sql")
        assertTrue("intent_badge sütunu olmalıdır", Regex("intent_badge\\s+text",
            RegexOption.IGNORE_CASE).containsMatchIn(schema))
        assertTrue(
            "intent_badge 3 dəyərlik CHECK daşımalıdır",
            schema.contains("'Dostluq üçün buradayam'") &&
                schema.contains("'Tədbir axtarıram'") &&
                schema.contains("'Səyahət yoldaşı axtarıram'"),
        )
        assertTrue("social_links jsonb olmalıdır",
            Regex("social_links\\s+jsonb").containsMatchIn(schema))
        assertTrue("events.media_urls olmalıdır", schema.contains("media_urls"))
        assertTrue("events.video_url olmalıdır", schema.contains("video_url"))
        assertTrue(
            "create_event media parametrləri olmalıdır",
            events.contains("p_media_urls jsonb") && events.contains("p_video_url text"),
        )
        assertTrue("event-media bucket olmalıdır",
            read("supabase/migrations/0112_storage.sql").contains("'event-media'"))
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
