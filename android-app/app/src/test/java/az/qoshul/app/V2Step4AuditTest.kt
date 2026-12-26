package az.qoshul.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * V2 ADDIM 4 qoruyucu source-audit testi — mənbə:
 * docs/QOSHUL_V2_MASTER_SPEC.md (Addım 4/8 — Şip-Şak & Qeydlər).
 *
 *   1) Zolaq: axtarışın altında, tabların üstündə; öz kartı (24s qeyd +
 *      kamera nişanı) + dost kartları (gradient halqa + blur + „1x“);
 *   2) Canlı kamera (CameraX): 9:16, ön/arxa, flaş, çəkiliş → caption +
 *      auditoriya → „Şip-Şak Paylaş“ (qalereya YOX — yalnız canlı çəkiliş);
 *   3) 1x viewer: 6 saniyə progress, viewed_by (media bir dəfə),
 *      FLAG_SECURE + lifecycle gizlətmə, 6 emoji + „Cavab yaz...“;
 *   4) SQL: snaps_send +15 Coin (günün ilki), 24 saat expires (0035-də).
 */
class V2Step4AuditTest {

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

    @Test
    fun `V2 zolaq ChatsScreen-də axtarışın altında tabların üstündədir`() {
        val chats = read("$main/features/chats/ChatsScreen.kt")
        val tray = read("$main/features/snaps/SnapsUi.kt")
        // zolaq item-i axtarış item-indən SONRA, chatTabs-dən ƏVVƏL gəlir
        val iSearch = chats.indexOf("""item(key = "search")""")
        val iTray = chats.indexOf("""item(key = "snapsTray")""")
        val iTabs = chats.indexOf("""item(key = "chatTabs")""")
        assertTrue("snapsTray olmalıdır", iTray > 0)
        assertTrue(
            "zolaq axtarışdan sonra gəlməlidir",
            iSearch in 0 until iTray,
        )
        assertTrue(
            "zolaq tablardan əvvəl gəlməlidir",
            iTray < iTabs,
        )
        // öz kartı: qeyd + kamera nişanı
        assertTrue("qeyd balonu olmalıdır", tray.contains("24 saatlıq qeydin"))
        assertTrue(
            "zümrüd kamera nişanı olmalıdır",
            tray.contains("Şip-Şak çək") && tray.contains("Icons.Filled.CameraAlt"),
        )
        // dost kartı: gradient halqa + blur + 1x
        assertTrue(
            "zümrüd-narıncı gradient halqa olmalıdır",
            tray.contains("V2Brand.emerald") && tray.contains("V2Brand.amber"),
        )
        assertTrue("blur önizləmə olmalıdır", tray.contains(".blur("))
        assertEquals("„1x“ nişanı olmalıdır", true, tray.contains("\"1x\""))
    }

    @Test
    fun `V2 kamera yalnız canlı çəkiliş götürür və auditoriya seçir`() {
        val cam = read("$main/features/snaps/SnapCameraSheet.kt")
        assertTrue("CameraX asılılığı", true) // build.gradle-da (aşağıda)
        assertTrue(
            " ön/arxa kamera çevirici",
            cam.contains("DEFAULT_BACK_CAMERA") && cam.contains("DEFAULT_FRONT_CAMERA"),
        )
        assertTrue("flaş açarı", cam.contains("Icons.Filled.FlashOn"))
        assertTrue("çəkiliş callback-i", cam.contains("ImageCapture.OnImageSavedCallback"))
        assertTrue(
            "qalereya seçimi YOXDUR (yalnız canlı kamera — spec)",
            "PickVisualMedia" !in cam,
        )
        assertTrue(
            "auditoriya: Bütün Dostlarım / Seçilmiş",
            cam.contains("Bütün Dostlarım") && cam.contains("Seçilmiş"),
        )
        assertTrue("„Şip-Şak Paylaş“ düyməsi", cam.contains("Şip-Şak Paylaş"))
        assertTrue(
            "snaps bucket-ə yükləmə",
            cam.contains("bucket = \"snaps\""),
        )
        val toml = read("android-app/gradle/libs.versions.toml")
        val gradle = read("android-app/app/build.gradle.kts")
        assertTrue(
            "CameraX kataloqda olmalıdır",
            Regex("cameraX\\s*=\\s*\"[0-9.]+\"").containsMatchIn(toml) &&
                gradle.contains("libs.androidx.camera.core"),
        )
    }

    @Test
    fun `V2 viewer 1x kilidi ve anti-screenshot daşıyır`() {
        val v = read("$main/features/snaps/SnapViewer.kt")
        // 6 saniyə progress
        assertTrue(
            "6 saniyəlik progress xətti",
            v.contains("tween(6000") && v.contains("animateTo"),
        )
        // 1x: media serverdən BİR dəfə (viewSnap → ALREADY_VIEWED → kilid)
        assertTrue("viewSnap (1x) çağırılır", v.contains("engine.viewSnap(snap.id)"))
        assertTrue(
            "artıq baxılmış hal üçün kilid mətni",
            v.contains("1x kilidli"),
        )
        // anti-screenshot: FLAG_SECURE + lifecycle gizlətmə
        assertTrue("FLAG_SECURE olmalıdır", v.contains("FLAG_SECURE"))
        assertTrue(
            "lifecycle ON_STOP gizlətməsi",
            v.contains("Lifecycle.Event.ON_STOP"),
        )
        // 6 emoji + cavab sahəsi (V2 fix: emoji-lər RUNTIME codepoint-lərdən
        // qurulur — subset font auditinə mənbə kodda literal düşmür)
        assertEquals(
            "6 sürətli emoji (codepoint siyahısı)",
            6,
            listOf("0x1F602", "0x1F525", "0x2764", "0x1F60D", "0x1F44F", "0x1F62E")
                .count { v.contains(it) },
        )
        assertTrue("„Cavab yaz...“ sahəsi", v.contains("Cavab yaz..."))
        assertTrue(
            "reaksiya 1-on-1 çata gedir",
            v.contains("ChatBackend.send("),
        )
    }

    @Test
    fun `V2 SQL 1x semantikasi ve +15 Coin qaydasi`() {
        val sql = read("supabase/migrations/0035_v2_ecosystem.sql")
        // +15 Coin — günün ilki (idempotent açar)
        assertTrue(
            "+15 Coin ship-shak-<tarix> açarı",
            sql.contains("'ship-shak-' ||") && sql.contains("15"),
        )
        // viewed_by bir dəfə yazılır, media bir dəfə qayıdır
        assertTrue("ALREADY_VIEWED qaydası", sql.contains("ALREADY_VIEWED"))
        // ChatsScreen bağlantısı
        val chats = read("$main/features/chats/ChatsScreen.kt")
        assertTrue(
            "kamera + viewer qatları ChatsScreen-dədir",
            chats.contains("SnapCameraSheet(") && chats.contains("SnapViewerOverlay("),
        )
    }
}
