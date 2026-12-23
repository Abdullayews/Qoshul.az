package az.qoshul.app.core.v3

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File

/**
 * V3 offline keş (docs/V3_ARCHITECTURE.md §A qayda 1: offline-first).
 * Faza-1 implementasiyası: JSON fayl keşi (filesDir/v3/) — Room faza 2-də
 * EYNİ interfeys arxasında dəyişilə bilər (repository interfeysə bağlıdır).
 *
 * SAXLAMA STRATEGİYASI: posts XAM JSON kimi saxlanılır (server formuna
 * yaxın forma) — bərpada eyni V3Json.posts() parseri işlənir; ikinci
 * serializasiya qatı yoxdur (parse yeri birdir → bug yeri birdir).
 * Yazmalar atomikdir (tmp + rename) və IO dispatcherdə.
 */
interface V3Cache {
    suspend fun loadFeed(): CachedFeed?
    suspend fun saveFeed(posts: List<FeedPost>, nextCursor: String?, atMs: Long)
    suspend fun loadStories(): List<SnapStory>
    suspend fun saveStories(stories: List<SnapStory>)
    suspend fun clear()
}

/** Keşdə saxlanan axın — ekrana ANINDA göstərilir (offline). */
data class CachedFeed(
    val posts: List<FeedPost>,
    val nextCursor: String?,
    val savedAtMs: Long,
)

/** JSON fayl implementasiyası — atomik yazma (tmp + rename). */
class JsonFileV3Cache(context: Context) : V3Cache {
    private val dir = File(context.filesDir, "v3").apply { mkdirs() }
    private val feedFile = File(dir, "feed.json")
    private val storiesFile = File(dir, "stories.json")
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun loadFeed(): CachedFeed? = withContext(Dispatchers.IO) {
        runCatching {
            if (!feedFile.exists()) return@withContext null
            val o = json.parseToJsonElement(feedFile.readText()).jsonObject
            val arr = o["posts"] as? JsonArray
            CachedFeed(
                posts = V3Json.posts(arr),
                nextCursor = str(o["next_cursor"]),
                savedAtMs = o["saved_at_ms"]?.jsonPrimitive?.longOrNull ?: 0L,
            )
        }.getOrNull()
    }

    override suspend fun saveFeed(posts: List<FeedPost>, nextCursor: String?, atMs: Long) {
        withContext(Dispatchers.IO) {
            runCatching {
                val text = buildJsonObject {
                    put("posts", postsRaw(posts))
                    put("next_cursor", nextCursor)
                    put("saved_at_ms", atMs)
                }.toString()
                val tmp = File(dir, "feed.tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(feedFile)) {
                    feedFile.writeText(text)
                    tmp.delete()
                }
            }
        }
    }

    override suspend fun loadStories(): List<SnapStory> = withContext(Dispatchers.IO) {
        runCatching {
            if (!storiesFile.exists()) return@withContext emptyList<SnapStory>()
            V3Json.stories(json.parseToJsonElement(storiesFile.readText()))
        }.getOrDefault(emptyList())
    }

    override suspend fun saveStories(stories: List<SnapStory>) {
        withContext(Dispatchers.IO) {
            runCatching { storiesFile.writeText(storiesRaw(stories).toString()) }
        }
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) {
            runCatching { feedFile.delete(); storiesFile.delete() }
        }
    }

    // ── model → xam JSON (server forması) ─────────────────────────────
    private fun postsRaw(posts: List<FeedPost>): JsonArray = buildJsonArray {
        posts.forEach { p ->
            add(buildJsonObject {
                put("id", p.id)
                put("author_id", p.authorId)
                put("author_name", p.authorName)
                p.authorAvatar?.let { put("author_avatar", it) }
                put("author_username", p.authorUsername)
                put("author_mbti", p.authorMbti)
                put("content_text", p.contentText)
                put("media_urls", buildJsonArray {
                    p.mediaUrls.forEach { add(JsonPrimitive(it)) }
                })
                p.linkedEventId?.let { put("linked_event_id", it) }
                p.linkedVenueId?.let { put("linked_venue_id", it) }
                put("likes_count", p.likesCount)
                put("replies_count", p.repliesCount)
                put("reposts_count", p.repostsCount)
                put("liked_by_me", p.likedByMe)
                put("bookmarked_by_me", p.bookmarkedByMe)
                put("created_at", p.createdAt)
                put("cur", p.cur)
            })
        }
    }

    private fun storiesRaw(stories: List<SnapStory>): JsonArray = buildJsonArray {
        stories.forEach { s ->
            add(buildJsonObject {
                put("sender_id", s.senderId)
                put("sender_name", s.senderName)
                s.senderAvatar?.let { put("sender_avatar", it) }
                put("is_me", s.isMe)
                put("unviewed_count", s.unviewedCount)
                put("items", buildJsonArray {
                    s.items.forEach { i ->
                        add(buildJsonObject {
                            put("id", i.id)
                            put("media_url", i.mediaUrl)
                            put("caption", i.caption)
                            put("viewed", i.viewed)
                            put("expires_at", i.expiresAt)
                        })
                    }
                })
            })
        }
    }

    private fun str(el: kotlinx.serialization.json.JsonElement?): String? =
        runCatching { el?.jsonPrimitive?.contentOrNull }.getOrNull()
}
