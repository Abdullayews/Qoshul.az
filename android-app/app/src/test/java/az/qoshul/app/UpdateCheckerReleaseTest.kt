package az.qoshul.app

import az.qoshul.app.core.safety.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Loop 86 (2026-12-29) — UpdateChecker KÖK DÜZƏLİŞİNİN testi.
 *
 * Bug (canlı sübut 29.12): GitHub `/releases/latest` YALNIZ qeyri-pre-release
 * buraxılış qaytarır (o an: v0.127.0), layihə qaydası isə BÜTÜN buraxılışlar
 * --prerelease (əsl son: v0.130.0) → self-update kanalı sönmüşdü.
 *
 * Testlər [UpdateChecker.parseBestRelease] saf funksiyası üzərində:
 *  1) prerelease-lər siyahıda GÖRÜNÜR və ən yeni seçilir;
 *  2) lokal köhnədirsə banner ÇIXIR (v0.130.0 → v0.131.0 VAR);
 *  3) lokal ən yenidir → banner YOX (bərabər versiya);
 *  4) draft buraxılışlar keçilir;
 *  5) APK asseti olmayan buraxılış update mənbəyi deyil;
 *  6) /releases/latest-in qaytardığı KÖHNƏ qeyri-prerelease (v0.127.0)
 *     yeni prerelease-lərin (v0.130.0) ardınca gəlsə də ən yeni qalır
 *     — köhnə „latest“ kanalının görmədiyi hal.
 */
class UpdateCheckerReleaseTest {

    /** /releases?per_page=10 cavabının kiçilmiş, realistik formaları. */
    private val json = """
        [
          {"tag_name":"v0.131.0","draft":false,"prerelease":true,
           "html_url":"https://github.com/Abdullayews/Qoshul.az/releases/tag/v0.131.0",
           "assets":[{"name":"Qoshul.az-v0.131.0.apk","size":17392816,
             "browser_download_url":"https://github.com/Abdullayews/Qoshul.az/releases/download/v0.131.0/Qoshul.az-v0.131.0.apk"}]},
          {"tag_name":"v0.130.0","draft":false,"prerelease":true,
           "html_url":"https://github.com/Abdullayews/Qoshul.az/releases/tag/v0.130.0",
           "assets":[{"name":"Qoshul.az-v0.130.0.apk","size":17392816,
             "browser_download_url":"https://github.com/Abdullayews/Qoshul.az/releases/download/v0.130.0/Qoshul.az-v0.130.0.apk"}]},
          {"tag_name":"v0.128.0","draft":false,"prerelease":true,
           "html_url":"https://github.com/Abdullayews/Qoshul.az/releases/tag/v0.128.0",
           "assets":[{"name":"Qoshul.az-v0.128.0.apk","size":17392816,
             "browser_download_url":"https://github.com/Abdullayews/Qoshul.az/releases/download/v0.128.0/Qoshul.az-v0.128.0.apk"}]},
          {"tag_name":"v0.127.0","draft":false,"prerelease":false,
           "html_url":"https://github.com/Abdullayews/Qoshul.az/releases/tag/v0.127.0",
           "assets":[{"name":"Qoshul.az-v0.127.0.apk","size":17392220,
             "browser_download_url":"https://github.com/Abdullayews/Qoshul.az/releases/download/v0.127.0/Qoshul.az-v0.127.0.apk"}]}
        ]
    """.trimIndent()

    @Test
    fun `prerelease en yeni secilir - lokal 129`() {
        // v0.129.0 istifadəçisi: siyahıda v0.131.0 (prerelease) ƏN YENİ
        val upd = UpdateChecker.parseBestRelease(json, "0.129.0")
        assertNotNull("prerelease-lər görülməlidir (kök bug)", upd)
        assertEquals("v0.131.0-nın tag-si seçilməli", "0.131.0", upd!!.versionName)
        assertEquals(
            "https://github.com/Abdullayews/Qoshul.az/releases/download/v0.131.0/Qoshul.az-v0.131.0.apk",
            upd.apkUrl,
        )
        assertEquals(17392816L, upd.apkSizeBytes)
    }

    @Test
    fun `prerelease en yeni secilir - lokal 127 (latest-in gorduyu)`() {
        // /releases/latest-in „gördüyü“ son qeyri-prerelease = v0.127.0
        // istifadəçisi: yeni axın v0.131.0-ı görməlidir.
        val upd = UpdateChecker.parseBestRelease(json, "0.127.0")
        assertNotNull(upd)
        assertEquals("0.131.0", upd!!.versionName)
    }

    @Test
    fun `lokal en yeni - banner yoxdur`() {
        // v0.131.0 istifadəçisi: banner OLMAMALI (bərabər versiya)
        assertNull(UpdateChecker.parseBestRelease(json, "0.131.0"))
    }

    @Test
    fun `lokal daha yeni - banner yoxdur`() {
        // v0.132.0 istifadəçisi (gələcəkdə): köhnə buraxılışlar YENİLƏMƏ deyil
        assertNull(UpdateChecker.parseBestRelease(json, "0.132.0"))
    }

    @Test
    fun `draft buraxilislar kecilir`() {
        val withDraft = """
            [
              {"tag_name":"v0.140.0","draft":true,"prerelease":true,
               "assets":[{"name":"Qoshul.az-v0.140.0.apk","size":1,
                 "browser_download_url":"https://x/v0.140.0.apk"}]},
              {"tag_name":"v0.131.0","draft":false,"prerelease":true,
               "assets":[{"name":"Qoshul.az-v0.131.0.apk","size":1,
                 "browser_download_url":"https://x/v0.131.0.apk"}]}
            ]
        """.trimIndent()
        val upd = UpdateChecker.parseBestRelease(withDraft, "0.130.0")
        assertNotNull("draft keçilməli", upd)
        assertEquals("0.131.0", upd!!.versionName)
    }

    @Test
    fun `apksiz buraxilis kecilir`() {
        val noApk = """
            [
              {"tag_name":"v0.140.0","draft":false,"prerelease":true,"assets":[]},
              {"tag_name":"v0.131.0","draft":false,"prerelease":true,
               "assets":[{"name":"notes.txt","size":5,
                 "browser_download_url":"https://x/notes.txt"}]}
            ]
        """.trimIndent()
        assertNull(UpdateChecker.parseBestRelease(noApk, "0.130.0"))
    }

    @Test
    fun `bosh siyahi - banner yoxdur`() {
        assertNull(UpdateChecker.parseBestRelease("[]", "0.130.0"))
    }
}
