package az.qoshul.app.core.v3

import android.content.Context

/**
 * V3 obyekt qrafı (yüngül DI — Hilt bu faza üçün ağır idi; faza 3-də
 * dəyişilə bilər, istifadə nöqtələri yalnız bu singleton-u görür).
 * QoshulApplication.onCreate-də bir dəfə başladılır.
 */
object V3Graph {

    @Volatile private var repoInternal: FeedRepository? = null
    private val lock = Any()

    /**
     * Production-da [init] (QoshulApplication.onCreate) FAYL keşi ilə
     * hazırlayır. init çağırılmayıbsa (Robolectric/preview mühiti —
     * Application.onCreate işləmir) keşsiz repo YARADILIR: UI render
     * oxşayır, şəbəkə çağrışları təbii xəta ilə boş state qaytarır.
     * Bu, 34 shell testinin AxinScreen üzərində partlamasını (V0.99
     * CI) aradan qaldırır — init gözləmək YOX, davam etmək VAR.
     */
    val repo: FeedRepository
        get() = repoInternal ?: synchronized(lock) {
            repoInternal ?: FeedRepository(
                api = V3Api,
                cache = RamV3Cache(),
            ).also { repoInternal = it }
        }

    fun init(context: Context) {
        if (repoInternal != null) return
        synchronized(lock) {
            if (repoInternal != null) return
            repoInternal = FeedRepository(
                api = V3Api,
                cache = JsonFileV3Cache(context.applicationContext),
            )
        }
    }
}

/** Yaddaş keşi — test/preview fallback-i (disk YOXDUR). */
private class RamV3Cache : V3Cache {
    private var feed: CachedFeed? = null
    private var stories: List<SnapStory> = emptyList()
    override suspend fun loadFeed(): CachedFeed? = feed
    override suspend fun saveFeed(posts: List<FeedPost>, nextCursor: String?, atMs: Long) {
        feed = CachedFeed(posts, nextCursor, atMs)
    }
    override suspend fun loadStories(): List<SnapStory> = stories
    override suspend fun saveStories(stories: List<SnapStory>) { this.stories = stories }
    override suspend fun clear() { feed = null; stories = emptyList() }
}
