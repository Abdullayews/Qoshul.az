package az.qoshul.app

import az.qoshul.app.core.v3.CachedFeed
import az.qoshul.app.core.v3.FeedPage
import az.qoshul.app.core.v3.PostReply
import az.qoshul.app.core.v3.FeedPost
import az.qoshul.app.core.v3.FeedRepository
import az.qoshul.app.core.v3.SnapItem
import az.qoshul.app.core.v3.SnapStory
import az.qoshul.app.core.v3.V3Cache
import az.qoshul.app.core.v3.V3Json
import az.qoshul.app.core.v3.V3Source
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * V3 (Instagram/TikTok modeli) qoruyucu testləri — mənbə:
 * docs/V3_ARCHITECTURE.md + docs/V3_DOMAIN_SPEC.md (istifadəçi direktivi:
 * „funksiyaların məntiqini başa düşüb yadda saxla, hərşeyi sıfırdan
 * yarat, IG/TikTok server+app məntiqi ilə“).
 *
 *  1) SERVER KONTRAKTI: 0042 cursor RPC-ləri (keyset, mikrosaniya cursor,
 *     snaps_bar qruplaşması);
 *  2) MEMARLIQ QAYDALARI: Axın tab-ı V3 qatından işləyir; UI suspend
 *     çağırmır; xəta udulmur; offline keş;
 *  3) V3Json: canlı server formasından (0042 auditdən) tipli modellərə;
 *  4) FeedRepository: cursor davamı, dedup, optimistik like revert.
 */
class V3AuditTest {

    private fun repoDir(): File {
        var d = File(System.getProperty("user.dir"))
        while (d != null && !File(d, "supabase/migrations").isDirectory) {
            d = d.parentFile
        }
        return checkNotNull(d) { "repo kökü tapılmadı" }
    }

    private fun read(rel: String): String = File(repoDir(), rel).readText()
    private val main: String get() = "android-app/app/src/main/java/az/qoshul/app"

    // ═══ 1. SERVER KONTRAKTI (0042) ═══

    @Test
    fun `V0042 feed_page keyset cursor ile sehirler sabitdir`() {
        val sql = read("supabase/migrations/0042_v3_feed_cursor.sql")
        assertTrue("keyset müqayisəsi", sql.contains("(p.created_at, p.id) < (c_ts, c_id)"))
        // canlı auditdə tapılan bug: to_char saniyə kəsirdi → eyni saniyədəki
        // postlar cursor-dən gələcək sayılırdı → səhifə 2 BOŞ qayıdırdı
        assertTrue("cursor MİKROSONİYA daşımalı", sql.contains("HH24:MI:SS.US"))
        assertTrue("has_more + next_cursor", sql.contains("has_more") && sql.contains("next_cursor"))
        assertFalse("OFFSET yoxdur", sql.contains(" offset "))
    }

    @Test
    fun `V0042 snaps_bar gonderene gore qruplasir ve media_url qaytarir`() {
        val sql = read("supabase/migrations/0042_v3_feed_cursor.sql")
        assertTrue("group by göndərən", sql.contains("group by s.sender_id"))
        assertTrue("media_url tray-də", sql.contains("'media_url', s.media_url"))
        assertTrue("öz snap-larım birinci", sql.contains("order by is_me desc"))
    }

    // ═══ 2. MEMARLIQ QAYDALARI ═══

    @Test
    fun `V3 tab 0 axindir - axtarisda kef gorunusu qalir`() {
        val shell = read("$main/features/shell/AppShell.kt")
        // V0.103 (Faza 5): tab 0 HƏMİŞƏ AxinScreen — axtarış nəticələri
        // Axın daxilində (köhnə Kəşfə yönləndirmə ləğv olundu)
        assertTrue(
            "tab 0 həmişə AxinScreen (axtarış rejimi daxildə)",
            !shell.contains("0 -> if (search.isEmpty()) {") &&
                shell.contains("feed3.AxinScreen("),
        )
        assertTrue(
            "Axında axtarış paneli var (köhnə evə keçid — regressiya YOX)",
            read("$main/features/feed3/AxinScreen.kt").contains("SearchBarField"),
        )
        // V0.104 (Faza 6): köhnə Kəşf SİLİNDİ — Route.Discover yoxdur,
        // ana səth yalnız V3 Axındır (ölü kod təmizliyi)
        val nav = read("$main/core/ui/Nav.kt")
        assertTrue(
            "Route.Discover silindi",
            !nav.contains("data object Discover"),
        )
        val mainAct = read("$main/MainActivity.kt")
        assertTrue(
            "Discover handler silindi",
            !mainAct.contains("Route.Discover ->"),
        )
        assertTrue(
            "köhnə ev paketi tam silindi",
            !java.io.File("$main/features/feed/FeedScreen.kt").exists(),
        )
    }

    @Test
    fun `V3 UI suspend cagirmir - ViewModel patern`() {
        val screen = read("$main/features/feed3/AxinScreen.kt")
        assertTrue("state collectAsStateWithLifecycle ilə", screen.contains("collectAsStateWithLifecycle()"))
        assertTrue(
            "owner yoxdanda adapter fallback (test mühiti)",
            screen.contains("FeedControllerAdapter"),
        )
        assertTrue("double-tap like var", screen.contains("onDoubleTap"))
        assertFalse(
            "UI-da birbaşa rpcNow yoxdur",
            screen.contains("rpcNow"),
        )
        val vm = read("$main/features/feed3/FeedViewModel.kt")
        assertTrue("ViewModel viewModelScope istifadə edir", vm.contains("viewModelScope"))
        assertTrue("state stateIn ilə yayılır", vm.contains("stateIn"))
    }

    @Test
    fun `V3 repository optimistik revert ve cursor saxlayir`() {
        val repo = read("$main/core/v3/FeedRepository.kt")
        assertTrue("optimistik like + revert", repo.contains("restore(postId, before)"))
        assertTrue("cursor saxlanılır", repo.contains("nextCursor = page.nextCursor"))
        assertTrue("dedup müdafiəsi", repo.contains("seen.add(it.id)"))
        // udulan xəta YOXDUR — bütün API çağırışları Result tiplidir
        assertFalse("runCatching ilə xəta udulmamalı", repo.contains("runCatching {"))
    }

    @Test
    fun `V3 offline kes var`() {
        val app = read("$main/QoshulApplication.kt")
        assertTrue("V3Graph init", app.contains("V3Graph.init(this)"))
        val cache = read("$main/core/v3/V3Cache.kt")
        assertTrue("atomik yazma (tmp+rename)", cache.contains("renameTo"))
    }

    // ═══ 3. V3Json PARSE (canlı server forması) ═══

    @Test
    fun `V3Json feedPage canli formadan tipli modele cevrilir`() {
        // 0042 canlı auditdən gələn REAL forma (snake_case, liked_by_me bool)
        val raw = """
        {"items":[{"id":"pst1","author_id":"u1","author_name":"Aysel Məmmədli",
        "author_avatar":"https://x/a.jpg","author_username":"aysel.m","author_mbti":"ESFJ",
        "content_text":"Salam dünya","media_urls":["https://x/1.jpg"],
        "linked_event_id":null,"linked_venue_id":null,
        "likes_count":3,"replies_count":1,"reposts_count":0,
        "liked_by_me":true,"bookmarked_by_me":false,
        "created_at":"2026-12-10T23:32:48Z","cur":"2026-12-10T23:32:48.654429Z"}],
        "next_cursor":"2026-12-10T23:32:48.654429Z|pst1","has_more":true}
        """.trimIndent()
        val page = V3Json.feedPage(Json.parseToJsonElement(raw))
        assertEquals(1, page.items.size)
        assertEquals("pst1", page.items[0].id)
        assertEquals("Aysel Məmmədli", page.items[0].authorName)
        assertEquals(listOf("https://x/1.jpg"), page.items[0].mediaUrls)
        assertTrue(page.items[0].likedByMe)
        assertTrue(page.hasMore)
        assertEquals("2026-12-10T23:32:48.654429Z|pst1", page.nextCursor)
    }

    @Test
    fun `V3Json stories qruplasmasi parse olunur`() {
        val raw = """
        [{"sender_id":"s1","sender_name":"Rəsul","sender_avatar":"https://x/r.jpg",
        "is_me":false,"unviewed_count":2,
        "items":[{"id":"sn1","media_url":"https://x/s.jpg","caption":"Bağda",
        "viewed":false,"expires_at":"2026-12-12T10:00:00Z"}]}]
        """.trimIndent()
        val stories = V3Json.stories(Json.parseToJsonElement(raw))
        assertEquals(1, stories.size)
        assertEquals(2, stories[0].unviewedCount)
        assertEquals("https://x/s.jpg", stories[0].items[0].mediaUrl)
    }

    @Test
    fun `V3Json replies_list formasindan tipli modele cevrilir`() {
        // replies_list canlı forması (ASC sıra)
        val raw = """
        [{"id":"r1","author_id":"u9","author_name":"Nərmin Quliyeva",
        "author_avatar":"https://x/n.jpg","author_username":"nermin.q",
        "body":"Əla fikir!","created_at":"2026-12-11T09:15:00Z"},
        {"id":"r2","author_id":"u10","author_name":"Rəsul Əli",
        "author_avatar":null,"author_username":"",
        "body":"Mən də varım","created_at":"2026-12-11T10:00:00Z"}]
        """.trimIndent()
        val replies = V3Json.replies(Json.parseToJsonElement(raw))
        assertEquals(2, replies.size)
        assertEquals("Nərmin Quliyeva", replies[0].authorName)
        assertEquals("Rəsul Əli", replies[1].authorName)
        assertEquals(null, replies[1].authorAvatar)
        assertEquals("Mən də varım", replies[1].body)
    }

    // ═══ 4. FEEDREPOSITORY (fake API + keş) ═══

    /** Fake API — səhifələr əvvəlcədən hazırlanır; cursor → sonrakı səhifə. */
    private class FakeApi(
        private val pages: List<FeedPage>,
        var likeShouldFail: Boolean = false,
        private val stories: List<SnapStory> = emptyList(),
    ) : V3Source {
        var likeCalls = 0
        var lastCursor: String? = null
        override suspend fun feedPage(cursor: String?, limit: Int): Result<FeedPage> {
            lastCursor = cursor
            val page = if (cursor == null) {
                pages.firstOrNull()
            } else {
                // „cursor“ verən səhifədən SONRAKINI qaytar (real davranış:
                // next_cursor həmişə növbəti səhifəni göstərir)
                val i = pages.indexOfFirst { it.nextCursor == cursor }
                pages.getOrNull(i + 1)
            } ?: FeedPage(emptyList(), null, false)
            return Result.success(page)
        }
        override suspend fun snapsBar() = Result.success(stories)
        override suspend fun toggleLike(postId: String): Result<Boolean> {
            likeCalls++
            return if (likeShouldFail) Result.failure(Exception("şəbəkə")) else Result.success(true)
        }
        override suspend fun toggleBookmark(postId: String) = Result.success(true)
        override suspend fun createPost(content: String, mediaUrls: List<String>) =
            Result.success(content)
        override suspend fun reply(postId: String, body: String): Result<JsonElement?> =
            Result.success(JsonPrimitive(true))
        override suspend fun replies(postId: String): Result<List<PostReply>> =
            Result.success(emptyList())
        override suspend fun searchPeople(query: String): Result<List<az.qoshul.app.core.v3.Person3>> =
            Result.success(emptyList())
        override suspend fun searchPosts(query: String): Result<List<FeedPost>> =
            Result.success(emptyList())
        override suspend fun markSnapViewed(snapId: String): Result<JsonElement?> =
            Result.success(null)
    }

    /** Yaddaş keşi — yazmaları yoxlayır. */
    private class MemCache : V3Cache {
        var feed: CachedFeed? = null
        var stories: List<SnapStory> = emptyList()
        override suspend fun loadFeed() = feed
        override suspend fun saveFeed(posts: List<FeedPost>, nextCursor: String?, atMs: Long) {
            feed = CachedFeed(posts, nextCursor, atMs)
        }
        override suspend fun loadStories() = stories
        override suspend fun saveStories(s: List<SnapStory>) { stories = s }
        override suspend fun clear() { feed = null; stories = emptyList() }
    }

    private fun post(id: String, liked: Boolean = false, likes: Int = 0) = FeedPost(
        id = id, authorId = "a", authorName = "A", contentText = "mətn",
        likesCount = likes, likedByMe = liked, createdAt = "2026-12-10T10:00:00Z",
    )

    @Test
    fun `repository bootstrap keşden gosterir sonra server ile yenileyir`() = runTest {
        val cached = listOf(post("c1"), post("c2"))
        val cache = MemCache().apply { feed = CachedFeed(cached, null, 1L) }
        val fresh = listOf(post("f1"))
        val repo = FeedRepository(FakeApi(listOf(FeedPage(fresh, null, false))), cache)
        repo.bootstrap()
        // arxadan server yeniləməsi gəldi → keş əvəzləndi
        assertEquals(listOf("f1"), repo.state.value.posts.map { it.id })
        assertFalse(repo.state.value.offline)
        // keş YENİ məzmunla saxlanıldı
        assertEquals(listOf("f1"), cache.feed?.posts?.map { it.id })
    }

    @Test
    fun `offline-first - şebəkə öləndə keş qalir`() = runTest {
        val cached = listOf(post("c1"))
        val cache = MemCache().apply { feed = CachedFeed(cached, null, 1L) }
        // şəbəkə ÖLÜ: feedPage həmişə xəta qaytarır
        val deadNet = object : V3Source {
            override suspend fun feedPage(cursor: String?, limit: Int): Result<FeedPage> =
                Result.failure(Exception("offline"))
            override suspend fun snapsBar(): Result<List<SnapStory>> =
                Result.success(emptyList())
            override suspend fun toggleLike(postId: String): Result<Boolean> =
                Result.failure(Exception("offline"))
            override suspend fun toggleBookmark(postId: String): Result<Boolean> =
                Result.failure(Exception("offline"))
            override suspend fun createPost(
                content: String,
                mediaUrls: List<String>,
            ): Result<String> = Result.failure(Exception("offline"))
            override suspend fun reply(postId: String, body: String): Result<JsonElement?> =
                Result.failure(Exception("offline"))
            override suspend fun replies(postId: String): Result<List<PostReply>> =
                Result.failure(Exception("offline"))
            override suspend fun searchPeople(query: String): Result<List<az.qoshul.app.core.v3.Person3>> =
                Result.failure(Exception("offline"))
            override suspend fun searchPosts(query: String): Result<List<FeedPost>> =
                Result.failure(Exception("offline"))
            override suspend fun markSnapViewed(snapId: String): Result<JsonElement?> =
                Result.failure(Exception("offline"))
        }
        val repo = FeedRepository(deadNet, cache)
        repo.bootstrap()
        // keşdəki məzmun QALDI + offline bar görünür
        assertEquals(listOf("c1"), repo.state.value.posts.map { it.id })
        assertTrue(repo.state.value.offline)
    }

    @Test
    fun `loadNext cursor ile sehfeleri birlesdirir ve dedup edir`() = runTest {
        val p1 = FeedPage(listOf(post("a"), post("b")), nextCursor = "cur-1", hasMore = true)
        val p2 = FeedPage(listOf(post("c"), post("d")), nextCursor = "cur-2", hasMore = true)
        val p3 = FeedPage(listOf(post("c")), nextCursor = null, hasMore = false) // dup!
        val repo = FeedRepository(FakeApi(listOf(p1, p2, p3)), MemCache())
        repo.bootstrap()
        repo.loadNext()
        repo.loadNext() // p3-də dublikat „c“ gəlsə də əlavə OLMAZ
        assertEquals(listOf("a", "b", "c", "d"), repo.state.value.posts.map { it.id })
        assertTrue(repo.state.value.endReached)
    }

    @Test
    fun `optimistik like - server xetasinda revert olunur`() = runTest {
        val p1 = post("p1", liked = false, likes = 5)
        val cache = MemCache().apply { feed = CachedFeed(listOf(p1), null, 1L) }
        // server refresh-də DƏ eyni postu qaytarır (keş silinmir)
        val api = FakeApi(listOf(FeedPage(listOf(p1), null, false)), likeShouldFail = true)
        val repo = FeedRepository(api, cache)
        repo.bootstrap()
        repo.toggleLike("p1")
        // optimistik: anında bəyənildi...
        // ...amma server hər iki cəhd də uğursuz → REVERT
        assertEquals(false, repo.state.value.posts.first { it.id == "p1" }.likedByMe)
        assertEquals(5, repo.state.value.posts.first { it.id == "p1" }.likesCount)
        assertEquals(2, api.likeCalls) // 1 dərhal + 1 təkrar
    }

    @Test
    fun `optimistik like - server ok olanda qalir`() = runTest {
        val p1 = post("p1", liked = false, likes = 5)
        val cache = MemCache().apply { feed = CachedFeed(listOf(p1), null, 1L) }
        val api = FakeApi(listOf(FeedPage(listOf(p1), null, false)), likeShouldFail = false)
        val repo = FeedRepository(api, cache)
        repo.bootstrap()
        repo.toggleLike("p1")
        assertEquals(true, repo.state.value.posts.first { it.id == "p1" }.likedByMe)
        assertEquals(6, repo.state.value.posts.first { it.id == "p1" }.likesCount)
    }

    @Test
    fun `markStoryViewed halqani sondurur`() = runTest {
        val snap = SnapItem(id = "sn1", mediaUrl = "u", viewed = false)
        val story = SnapStory(
            senderId = "s1", senderName = "R",
            items = listOf(snap), unviewedCount = 1,
        )
        val repo = FeedRepository(FakeApi(emptyList(), stories = listOf(story)), MemCache())
        repo.bootstrap()
        // stories API-dən gəldi (refresh bootstrap içində işə düşdü)
        org.junit.Assert.assertNotNull(repo.state.value.stories.firstOrNull { it.senderId == "s1" })
        repo.markStoryViewed("sn1")
        assertEquals(0, repo.state.value.stories[0].unviewedCount)
        assertTrue(repo.state.value.stories[0].items[0].viewed)
    }

    // ═══ 5. V3 ŞƏRH SƏTHİ (V0.101 — IG pariteti) ═══

    @Test
    fun `serh duymesi Discover-a yonlendirmir — CommentsSheet acilir`() {
        val axin = read("$main/features/feed3/AxinScreen.kt")
        val sheet = read("$main/features/feed3/CommentsSheet.kt")
        assertTrue(
            "onComment artıq Discover push etmir — şərh səthi var",
            !axin.contains("onComment = { nav.push(Route.Discover) }") &&
                axin.contains("CommentsSheet("),
        )
        assertTrue("V3 şərh yüklənməsi V3Graph.repo-dan", sheet.contains("V3Graph.repo.replies"))
        assertTrue(
            "OPTİMİSTİK göndərmə — sətir anında görünür (PostReply append)",
            sheet.contains("optimistic + PostReply("),
        )
        assertTrue(
            "xətada mətn geri qayıdır (retry imkanı)",
            sheet.contains("input = body"),
        )
        assertTrue(
            "uğurda server siyahısı dedup ilə birləşir (dublikat yox)",
            sheet.contains("in serverKeys"),
        )
    }

    @Test
    fun `kontroller ve repository serh emrlərini dasiyir`() {
        val vm = read("$main/features/feed3/FeedViewModel.kt")
        val repo = read("$main/core/v3/FeedRepository.kt")
        val api = read("$main/core/v3/V3Api.kt")
        assertTrue("FeedController.loadComments/sendComment", vm.contains("fun loadComments(") && vm.contains("fun sendComment("))
        assertTrue("FeedRepository.replies/reply", repo.contains("suspend fun replies(") && repo.contains("suspend fun reply("))
        assertTrue("optimistik şərh sayı (bumpReplyCount)", repo.contains("fun bumpReplyCount("))
        assertTrue("V3Source.replies kontraktı", api.contains("suspend fun replies(postId: String): Result<List<PostReply>>"))
    }

    // ═══ 6. SNAPS GÖNDƏRMƏ (V0.102 — stories „+“ canlı yol) ═══

    @Test
    fun `stories plus duymesi canli kamera acir — olu bizek deyil`() {
        val axin = read("$main/features/feed3/AxinScreen.kt")
        val shell = read("$main/features/shell/AppShell.kt")
        assertTrue(
            "SnapCameraSheet Axına bağlanıb (V2 Addım 4 kamerası)",
            axin.contains("SnapCameraSheet(") && axin.contains("snapCameraOpen = true"),
        )
        assertTrue(
            "boş own story toxunuşi izləyiciyə yox, kameraya gedir",
            axin.contains("s.isMe && s.items.isEmpty()") && axin.contains("snapCameraOpen = true"),
        )
        assertTrue(
            "kamera bağlananda stories yenilənir (yeni snap bar-da görünür)",
            axin.contains("ctrl.refresh()"),
        )
        assertTrue(
            "„+“ yalnız BOŞ own story-də (IG: dolu story-də plus yoxdur)",
            axin.contains("story.isMe && story.items.isEmpty())"),
        )
        assertTrue("AppShell engine ötürür", shell.contains("engine = engine,"))
    }

    // ═══ 7. V3 AXIN AXTARIŞI (V0.103 — Faza 5) ═══

    @Test
    fun `V3Json people_search_v3 formasindan tipli modele cevrilir`() {
        // people_search_v3 canlı forması (audit_44b ilə təsdiqləndi)
        val raw = """
        [{"id":"u-77","full_name":"Nərmin Quliyeva","username":"nermin.q",
        "avatar":"https://x/n.jpg","city":"Bakı"},
        {"id":"u-78","full_name":"Rəsul Əli","username":"resul.ali",
        "avatar":null,"city":"Gəncə"}]
        """.trimIndent()
        val people = V3Json.people(Json.parseToJsonElement(raw))
        assertEquals(2, people.size)
        assertEquals("Nərmin Quliyeva", people[0].fullName)
        assertEquals("Rəsul Əli", people[1].fullName)
        assertEquals(null, people[1].avatar)
        assertEquals("Gəncə", people[1].city)
    }

    @Test
    fun `axtaris Axin daxilindedir — kohne Kesfe yonlendirme legv`() {
        val shell = read("$main/features/shell/AppShell.kt")
        val axin = read("$main/features/feed3/AxinScreen.kt")
        assertTrue(
            "tab 0-da axtarış yazılanda FeedScreen YOX — həmişə AxinScreen",
            !shell.contains("0 -> if (search.isEmpty())"),
        )
        assertTrue(
            "Axın axtarış rejimi (min 2 simvol)",
            axin.contains("search.trim().length >= 2"),
        )
        assertTrue(
            "debounce 400ms (hər hərfdə sorğu YOX)",
            axin.contains("kotlinx.coroutines.delay(400)"),
        )
        assertTrue(
            "insan toxunuşu → söhbət (engine.openDmWith + tab 2)",
            shell.contains("engine.openDmWith(personId, name)") && shell.contains("index = 2"),
        )
    }

    @Test
    fun `V0044 server axtaris RPC kontrakti`() {
        val sql = read("supabase/migrations/0044_v3_search.sql")
        // post axtarışı — sətir forması feed_page ilə EYNİ (parserin təkrar istifadəsi)
        assertTrue(
            "feed_search feed_page alias-larını qaytarır",
            sql.contains("as author_name") && sql.contains("as author_avatar") &&
                sql.contains("as liked_by_me") && sql.contains("as bookmarked_by_me") &&
                sql.contains("as cur"),
        )
        // blok filtri hər ikisində
        assertTrue("feed_search blok-filtri", sql.contains("b.blocker_id = p.author_id"))
        assertTrue("people_search_v3 blok-filtri", sql.contains("b.blocker_id = p.id"))
        // min 2 simvol (boş sorğu qəbul olunmur)
        assertTrue("min uzunluq 2 (boş/1-simvol sorğu yox)", sql.contains("length(q) < 2"))
        // öz-özünü tapmır
        assertTrue("mən nəticədə deyiləm", sql.contains("p.id <> me"))
    }
}
