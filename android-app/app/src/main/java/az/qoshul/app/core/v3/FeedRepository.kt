package az.qoshul.app.core.v3

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * V3 AXIN REPOSİTORİSİ (docs/V3_ARCHITECTURE.md §A qaydalar 1–3):
 *
 *  1. OFFLINE-FIRST: keş → ANINDA UI; sonra network yeniləməsi Flow
 *     ilə avtomatik yayılır (UI heç vaxt boş gözləmir).
 *  2. CURSOR PAGİNATİON: nextCursor saxlanılır; loadNext() sonrakı
 *     səhifəni APPEND edir (sıçrayış/overlap YOX — keyset zəmanəti).
 *  3. OPTİMİSTİK MUTASİYA: like/əlfəcin → anında UI dəyişir; server
 *     xətası → revert + 1 təkrar (IG dili; V0.98-in dərsi).
 *
 * Vahid həqiqət mənbəyi BURADADIR — ViewModel yalnız state oxuyur.
 */
class FeedRepository(
    private val api: V3Source = V3Api,
    private val cache: V3Cache,
) {

    /** UI vəziyyəti — birtərəfli axın (unidirectional data flow). */
    data class FeedState(
        val posts: List<FeedPost> = emptyList(),
        val stories: List<SnapStory> = emptyList(),
        val loadingFirst: Boolean = false,   // ilk açılış (keş yoxdur)
        val refreshing: Boolean = false,     // pull-to-refresh
        val loadingMore: Boolean = false,    // səhifə nəticəsi gəlir
        val endReached: Boolean = false,     // son — daha yox istəmə
        val offline: Boolean = false,        // keş göstərilir (şəbəkə yox)
    )

    private val m = MutableStateFlow(FeedState())
    val state: StateFlow<FeedState> = m.asStateFlow()

    private var nextCursor: String? = null
    private val pageMutex = Mutex()   // loadNext/refresh paralel çağrışmasın

    /** Açılış: keş → dərhal; sonra arxadan yenilə (offline-da yalnız keş). */
    suspend fun bootstrap() {
        val cached = cache.loadFeed()
        if (cached != null && cached.posts.isNotEmpty()) {
            nextCursor = cached.nextCursor
            m.value = m.value.copy(
                posts = cached.posts,
                stories = cache.loadStories(),
                offline = true,
            )
            refresh()
        } else {
            m.value = m.value.copy(loadingFirst = true)
            try {
                refresh()
            } finally {
                m.value = m.value.copy(loadingFirst = false)
            }
        }
    }

    /** Yenilə: ilk səhifə + stories (pull-to-refresh və başlanğıc). */
    suspend fun refresh() {
        if (m.value.refreshing) return
        m.value = m.value.copy(refreshing = true)
        try {
            // §2 (Green Campus spec): refresh SONSUZ DÖVR YOX — 20s timeout;
            // ləğv/paralel qoruması yuxarıdakı refreshing bayrağı ilə (single-flight).
            kotlinx.coroutines.withTimeoutOrNull(20_000L) {
            api.snapsBar().onSuccess { stories ->
                m.value = m.value.copy(stories = stories)
                cache.saveStories(stories)
            }
            api.feedPage(cursor = null, limit = FIRST_PAGE).onSuccess { page ->
                nextCursor = page.nextCursor
                m.value = m.value.copy(
                    posts = page.items,
                    endReached = !page.hasMore,
                    offline = false,
                )
                cache.saveFeed(page.items, page.nextCursor, System.currentTimeMillis())
            }.onFailure {
                // xəta: keşdəki vəziyyət qalır (ilk açılışda offline bar)
                if (m.value.posts.isEmpty()) m.value = m.value.copy(offline = true)
            }
            }
        } finally {
            m.value = m.value.copy(refreshing = false)
        }
    }

    /** Növbəti səhifə — sonsuz scroll (son elementə yaxınlaşınca). */
    suspend fun loadNext() {
        pageMutex.withLock {
            val s = m.value
            if (s.loadingMore || s.endReached || s.refreshing) return
            if (s.posts.isEmpty()) return refresh()
            m.value = s.copy(loadingMore = true)
            try {
                api.feedPage(cursor = nextCursor, limit = NEXT_PAGE).onSuccess { page ->
                    nextCursor = page.nextCursor
                    // dedup: server keyset zəmanəti verir, client də müdafiə
                    // olunur (restart sonrası double-yükləmə YOX)
                    val seen = m.value.posts.asSequence().map { it.id }.toHashSet()
                    val fresh = page.items.filter { seen.add(it.id) }
                    val merged = m.value.posts + fresh
                    m.value = m.value.copy(
                        posts = merged,
                        endReached = !page.hasMore,
                        offline = false,
                    )
                    cache.saveFeed(merged, page.nextCursor, System.currentTimeMillis())
                }
            } finally {
                m.value = m.value.copy(loadingMore = false)
            }
        }
    }

    /** OPTİMİSTİK like — anında UI; xətada revert + 1 təkrar. */
    suspend fun toggleLike(postId: String) {
        val before = m.value.posts.firstOrNull { it.id == postId } ?: return
        applyTransform(postId) { p ->
            p.copy(likedByMe = !p.likedByMe, likesCount = p.likesCount + if (p.likedByMe) -1 else 1)
        }
        api.toggleLike(postId).onFailure {
            if (api.toggleLike(postId).isFailure) restore(postId, before)
        }
    }

    /** OPTİMİSTİK əlfəcin — eyni model. */
    suspend fun toggleBookmark(postId: String) {
        val before = m.value.posts.firstOrNull { it.id == postId } ?: return
        applyTransform(postId) { it.copy(bookmarkedByMe = !it.bookmarkedByMe) }
        api.toggleBookmark(postId).onFailure {
            if (api.toggleBookmark(postId).isFailure) restore(postId, before)
        }
    }

    /** Yeni post → serverdən sonra axın yenilənir. */
    suspend fun createPost(content: String): Boolean =
        api.createPost(content, emptyList())
            .map { true }
            .getOrElse { false }
            .also { if (it) refresh() }

    /** V3 axtarış — insanlar + postlar (keşsiz, taze; IG dili).
     *  Result.getOrElse — runCatching YOX (xəta udma qadağası). */
    suspend fun search(query: String): V3SearchResult {
        val q = query.trim()
        if (q.length < 2) return V3SearchResult()
        val people = api.searchPeople(q).getOrElse { emptyList() }
        val posts = api.searchPosts(q).getOrElse { emptyList() }
        return V3SearchResult(people, posts)
    }

    /** Postun şərhləri (keşsiz — hər açılışda taze; IG dili). */
    suspend fun replies(postId: String): List<PostReply> =
        api.replies(postId).getOrElse { emptyList() }

    /** Şərh göndər → true (uğur); UI optimistik əlavə edir. */
    suspend fun reply(postId: String, body: String): Boolean =
        api.reply(postId, body).map { true }.getOrElse { false }

    /** Şərh uğurlu → post kartında sayı artır (optimistik). */
    fun bumpReplyCount(postId: String) {
        applyTransform(postId) { it.copy(repliesCount = it.repliesCount + 1) }
    }

    /** Story baxıldı → halqa sönsün (optimistik) + serverə fire. */
    suspend fun markStoryViewed(snapId: String) {
        m.value = m.value.copy(
            stories = m.value.stories.map { st ->
                val items = st.items.map { s ->
                    if (s.id == snapId) s.copy(viewed = true) else s
                }
                st.copy(items = items, unviewedCount = items.count { !it.viewed })
            },
        )
        api.markSnapViewed(snapId) // nəticə kritik deyil (fire-and-forget)
    }

    // ── daxili: optimistik transform / restore ──────────────────────────

    private fun applyTransform(postId: String, transform: (FeedPost) -> FeedPost) {
        m.value = m.value.copy(
            posts = m.value.posts.map { if (it.id == postId) transform(it) else it },
        )
    }

    private fun restore(postId: String, before: FeedPost) {
        m.value = m.value.copy(
            posts = m.value.posts.map { if (it.id == postId) before else it },
        )
    }

    companion object {
        const val FIRST_PAGE = 12
        const val NEXT_PAGE = 12
        const val PAGE_TRIGGER = 4   // sondan neçə element qalmışda yüklənsin
    }
}
