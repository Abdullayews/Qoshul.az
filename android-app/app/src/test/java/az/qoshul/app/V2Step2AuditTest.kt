package az.qoshul.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * V2 ADDIM 2 qoruyucu source-audit testi — mənbə:
 * docs/QOSHUL_V2_MASTER_SPEC.md (Addım 2/8 — BÖLMƏ 02 sxemləri).
 *
 *   1) 0035 SQL: user_notes / ship_shak_snaps / community_posts(+replies,
 *      bookmarks) / coin_transactions / tours(+participants) + RLS;
 *   2) Məxfilik qaydası: snaps görüntüsü YALNIZ allowed_viewer_ids
 *      daxilində və expires_at > now(); viewed_by → 1x (media bir dəfə);
 *   3) Kotlin: mərkəzi Ecosystem modelləri + EcosystemBackend (boş siyahı
 *      qaydası) + SyncEvent/MapEvent RPC xəritəsi + engine axınları;
 *   4) Service: purge_expired_ecosystem jobu dövrə bağlanıb.
 */
class V2Step2AuditTest {

    private fun repoDir(): File {
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "supabase/migrations").isDirectory) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()

    private val main: String get() = "android-app/app/src/main/java/az/qoshul/app"

    // ═══ 1. SQL sxemləri ═══

    @Test
    fun `V2 cədvəlləri user_notes ship_shak_snaps community_posts tours daşıyır (v0-107)`() {
        val sql = read("supabase/migrations/0101_schema.sql") +
            read("supabase/migrations/0103_views.sql")
        assertTrue("user_notes cədvəli olmalıdır",
            Regex("create\\s+table\\s+public\\.user_notes", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("ship_shak_snaps cədvəli olmalıdır",
            Regex("create\\s+table\\s+public\\.ship_shak_snaps", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("community_posts olmalıdır",
            Regex("create\\s+table\\s+public\\.community_posts", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("community_post_replies olmalıdır",
            Regex("create\\s+table\\s+public\\.community_post_replies", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("community_post_bookmarks olmalıdır",
            Regex("create\\s+table\\s+public\\.community_post_bookmarks", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("tours cədvəli olmalıdır",
            Regex("create\\s+table\\s+public\\.tours", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("tour_participants olmalıdır",
            Regex("create\\s+table\\s+public\\.tour_participants", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("coin_transactions görünüşü olmalıdır",
            Regex("create\\s+view\\s+public\\.coin_transactions", RegexOption.IGNORE_CASE).containsMatchIn(sql))
        assertTrue("tours.chat_room_id (auto qrup çatı) olmalıdır",
            Regex("chat_room_id\\s+uuid").containsMatchIn(sql))
        // Green Campus §8.2 mükafat xəritələnməsi (v0.107 aktualləşdirilmiş)
        listOf("daily_login", "onboarding_complete", "mbti_test", "first_ship_shak",
               "first_photo", "body_info", "email_verify", "cover_set",
        ).forEach {
            assertTrue("coin_transactions action_type '\$it' xəritələnməlidir", sql.contains("'$it'"))
        }
    }


    // ═══ 2. Məxfilik qaydaları (spec: STRICT PRIVACY) ═══

    @Test
    fun `V2 snap məxfiliyi allowed viewers və 24 saat pəncərəsi ilə qorunur`() {
        val eco = read("supabase/migrations/0110_functions_ecosystem.sql")
        val schema = read("supabase/migrations/0101_schema.sql")
        assertTrue(
            "görüş qapısı: yalnız auditoriya üzvləri + göndərən oxuya bilər",
            eco.contains("auth.uid() = any (s.allowed_viewer_ids)") &&
                eco.contains("expires_at > now()"),
        )
        assertTrue(
            "1x: viewed_by-ya düşən bir daha aça bilməz (already_viewed)",
            eco.contains("'already_viewed'"),
        )
        assertTrue(
            "24 saat üst həddi (created_at + 24h CHECK)",
            schema.contains("created_at + interval '24 hours'"),
        )
        assertTrue(
            "günün ilk paylaşımına +3 Coin (Green Campus §8.2; idempotent açar)",
            eco.contains("'snap_' || to_char(public.az_today()") &&
                eco.contains("3, 'Şip-Şak göndərildi'"),
        )
    }


    // ═══ 3. Kotlin data qatı ═══

    @Test
    fun `V2 mərkəzi Ecosystem modelləri ixrac olunub`() {
        val eco = read("$main/core/model/Ecosystem.kt")
        assertTrue("UserNote modeli", eco.contains("data class UserNote"))
        assertTrue("SnapTrayItem modeli (unviewed bayrağı)", eco.contains("data class SnapTrayItem"))
        assertTrue("SnapViewResult modeli (1x media)", eco.contains("data class SnapViewResult"))
        assertTrue("CommunityPost modeli (MBTI + liked/bookmark)", eco.contains("data class CommunityPost"))
        assertTrue("PostReply modeli", eco.contains("data class PostReply"))
        assertTrue("CoinTransaction modeli", eco.contains("data class CoinTransaction"))
        assertTrue("TourEco modeli (routePill + spotsLeft)", eco.contains("val routePill"))
    }

    @Test
    fun `V2 EcosystemBackend boş siyahı qaydası ilə oxuyur`() {
        val backend = read("$main/core/backend/EcosystemBackend.kt")
        listOf(
            "notesTray", "snapsTray", "viewSnap", "postsFeed",
            "postsByAuthor", "repliesByAuthor", "repliesList", "tours",
        ).forEach {
            assertTrue("EcosystemBackend.$it olmalıdır", backend.contains(it))
        }
        // spec: bütün siyahı sorğuları xətada [] qaytarır
        assertTrue(
            "postsFeed xətada boş siyahı qaytarmalıdır",
            backend.contains("getOrDefault(emptyList())"),
        )
        assertTrue(
            "UUID qapısı — placeholder id ilə RPC getmir",
            backend.contains("isUuid(snapId)"),
        )
    }

    @Test
    fun `V2 sync xəritəsi bütün RPC-ləri daşıyır`() {
        val sync = read("$main/core/backend/Sync.kt")
        val mapEvent = read("$main/core/backend/MapEvent.kt")
        listOf(
            "NoteSetIntent" to "notes_set",
            "SnapSendIntent" to "snaps_send",
            "PostCreateIntent" to "posts_create",
            "PostLikeIntent" to "posts_like",
            "PostReplyIntent" to "posts_reply",
            "PostRepostIntent" to "posts_repost",
            "PostBookmarkIntent" to "posts_bookmark",
            "TourCreateIntent" to "tours_create",
            "TourJoinIntent" to "tours_join",
            "TourLeaveIntent" to "tours_leave",
            "CommunityChatJoinIntent" to "community_chat_join",
        ).forEach { (intent, rpc) ->
            assertTrue("SyncEvent.$intent olmalıdır", sync.contains(intent))
            assertTrue("MapEvent $rpc RPC-ni çağırmalıdır", mapEvent.contains("\"$rpc\""))
        }
    }

    @Test
    fun `V2 engine axınları state-ə bağlıdır`() {
        val engine = read("$main/core/engine/AppEngine.kt")
        assertTrue("refreshEcosystem olmalıdır", engine.contains("fun refreshEcosystem"))
        assertTrue("setNote (24h qeyd)", engine.contains("fun setNote"))
        assertTrue("viewSnap (1x baxış)", engine.contains("suspend fun viewSnap"))
        assertTrue("createPost", engine.contains("fun createPost"))
        assertTrue("likePost/replyPost/repostPost/bookmarkPost",
            engine.contains("fun likePost") && engine.contains("fun replyPost") &&
                engine.contains("fun repostPost") && engine.contains("fun bookmarkPost"))
        assertTrue("joinTourEco/leaveTourEco", engine.contains("fun joinTourEco"))
        assertTrue("communityChatJoin", engine.contains("fun communityChatJoin"))
    }

    // ═══ 4. Service təmizliyi ═══

    @Test
    fun `V2 service jobs dövrü ekosistem purge çağırır`() {
        val jobs = read("service/src/jobs.rs")
        val mainRs = read("service/src/main.rs")
        assertTrue(
            "run_ecosystem_purge funksiyası olmalıdır",
            jobs.contains("pub async fn run_ecosystem_purge") &&
                jobs.contains("purge_expired_ecosystem"),
        )
        assertTrue(
            "job dövrü təmizliyi işə salmalıdır",
            mainRs.contains("run_ecosystem_purge"),
        )
    }

    // ═══ Model davranışı (unit) ═══

    @Test
    fun `TourEco tutum riyaziyyatı və marşrut həbi düzgündür`() {
        val t = az.qoshul.app.core.model.TourEco(
            id = "tur1", organizerId = "u", title = "Şəki turu",
            routePoints = listOf("Bakı", "Şəki", "Qax"),
            maxParticipants = 20, participants = 14,
        )
        assertEquals("Bakı → Şəki → Qax", t.routePill)
        assertEquals(6, t.spotsLeft)
        assertFalse(t.isFull)
        val full = t.copy(participants = 20)
        assertTrue(full.isFull)
        assertEquals(0, full.spotsLeft)
    }
}
