package az.qoshul.app.core.v3

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * V3 (Instagram/TikTok modeli — docs/V3_ARCHITECTURE.md §A):
 * feed_page / snaps_bar RPC-lərinin (0042) TİPLİ modelləri.
 * Kod bazası konvensiyası: @Serializable kompilyator plugin-i tətbiq
 * EDİLMİR (build sistem toxunulmaz) — parse [V3Json] qatında, tək
 * yerdə, sərt (unknown açarlar problemsiz) gedir; UI yalnız tipli
 * modelləri görür.
 */

/** Axın postu — feed_page sətri. */
data class FeedPost(
    val id: String,
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String? = null,
    val authorUsername: String = "",
    val authorMbti: String = "",
    val contentText: String = "",
    val mediaUrls: List<String> = emptyList(),
    val linkedEventId: String? = null,
    val linkedVenueId: String? = null,
    val likesCount: Int = 0,
    val repliesCount: Int = 0,
    val repostsCount: Int = 0,
    val likedByMe: Boolean = false,
    val bookmarkedByMe: Boolean = false,
    /** „3 dəq əvvəl“ üçün UTC ISO (saniyə dəqiqliyi). */
    val createdAt: String = "",
    /** Cursor üçün mikrosaniyə dəqiqliyi (next_cursor round-trip). */
    val cur: String = "",
)

/** feed_page cavabı — keyset cursor pagination (OFFSET yox). */
data class FeedPage(
    val items: List<FeedPost> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

/** Stories bar elementi — snaps_bar qrupu (göndərənə görə). */
data class SnapStory(
    val senderId: String,
    val senderName: String = "",
    val senderAvatar: String? = null,
    val isMe: Boolean = false,
    val unviewedCount: Int = 0,
    val items: List<SnapItem> = emptyList(),
)

/** Story elementi (24 saatlıq Şip-Şak snap). */
data class SnapItem(
    val id: String,
    val mediaUrl: String = "",
    val caption: String = "",
    val viewed: Boolean = false,
    val expiresAt: String = "",
)

/** Axtarış nəticəsi — İSTİFADƏÇİ (people_search_v3 sətri). */
data class Person3(
    val id: String = "",
    val fullName: String = "",
    val username: String = "",
    val avatar: String? = null,
    val city: String = "",
)

/** V3 axtarış paketi (people + posts bir çağırışda). */
data class V3SearchResult(
    val people: List<Person3> = emptyList(),
    val posts: List<FeedPost> = emptyList(),
)

/** Şərh (post cavabı) — replies_list sətri (ASC sıra). */
data class PostReply(
    val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatar: String? = null,
    val authorUsername: String = "",
    val body: String = "",
    val createdAt: String = "",
)

/** V3 parse qatı — server JSON → tipli modellər (düşmənçil parse). */
object V3Json {

    fun feedPage(el: JsonElement?): FeedPage = runCatching {
        val o = el?.jsonObject ?: return FeedPage()
        FeedPage(
            items = posts(o["items"]?.jsonArray),
            nextCursor = str(o["next_cursor"])?.takeIf { it.isNotBlank() && it != "null" },
            hasMore = o["has_more"]?.jsonPrimitive?.booleanOrNull ?: false,
        )
    }.getOrDefault(FeedPage())

    /** Posts — feed_page item massivi (keş bərpası da buradan). */
    fun posts(el: JsonElement?): List<FeedPost> = (el as? JsonArray)?.mapNotNull { el ->
        runCatching {
            val o = el.jsonObject
            FeedPost(
                id = str(o["id"]) ?: return@mapNotNull null,
                authorId = str(o["author_id"]) ?: "",
                authorName = str(o["author_name"]) ?: "",
                authorAvatar = str(o["author_avatar"]),
                authorUsername = str(o["author_username"]) ?: "",
                authorMbti = str(o["author_mbti"]) ?: "",
                contentText = str(o["content_text"]) ?: "",
                mediaUrls = strArr(o["media_urls"]),
                linkedEventId = str(o["linked_event_id"])?.takeIf { it.isNotBlank() },
                linkedVenueId = str(o["linked_venue_id"])?.takeIf { it.isNotBlank() },
                likesCount = int(o["likes_count"]),
                repliesCount = int(o["replies_count"]),
                repostsCount = int(o["reposts_count"]),
                likedByMe = bool(o["liked_by_me"]),
                bookmarkedByMe = bool(o["bookmarked_by_me"]),
                createdAt = str(o["created_at"]) ?: "",
                cur = str(o["cur"]) ?: "",
            )
        }.getOrNull()
    } ?: emptyList()

    /** İstifadəçilər — people_search_v3 (blok/onboarded filtri serverdə). */
    fun people(el: JsonElement?): List<Person3> = runCatching {
        (el as? JsonArray)?.mapNotNull { e ->
            runCatching {
                val o = e.jsonObject
                Person3(
                    id = str(o["id"]) ?: return@mapNotNull null,
                    fullName = str(o["full_name"]) ?: "",
                    username = str(o["username"]) ?: "",
                    avatar = str(o["avatar"]),
                    city = str(o["city"]) ?: "",
                )
            }.getOrNull()
        } ?: emptyList()
    }.getOrDefault(emptyList())

    /** Şərhlər — replies_list (ASC — köhnədən yeni). */
    fun replies(el: JsonElement?): List<PostReply> = runCatching {
        (el as? JsonArray)?.mapNotNull { e ->
            runCatching {
                val o = e.jsonObject
                PostReply(
                    id = str(o["id"]) ?: return@mapNotNull null,
                    authorId = str(o["author_id"]) ?: "",
                    authorName = str(o["author_name"]) ?: "",
                    authorAvatar = str(o["author_avatar"]),
                    authorUsername = str(o["author_username"]) ?: "",
                    body = str(o["body"]) ?: "",
                    createdAt = str(o["created_at"]) ?: "",
                )
            }.getOrNull()
        } ?: emptyList()
    }.getOrDefault(emptyList())

    fun stories(el: JsonElement?): List<SnapStory> = runCatching {
        (el as? JsonArray)?.mapNotNull { e ->
            runCatching {
                val o = e.jsonObject
                SnapStory(
                    senderId = str(o["sender_id"]) ?: return@mapNotNull null,
                    senderName = str(o["sender_name"]) ?: "",
                    senderAvatar = str(o["sender_avatar"]),
                    isMe = bool(o["is_me"]),
                    unviewedCount = int(o["unviewed_count"]),
                    items = (o["items"] as? JsonArray)?.mapNotNull { i ->
                        runCatching {
                            val io = i.jsonObject
                            SnapItem(
                                id = str(io["id"]) ?: return@mapNotNull null,
                                mediaUrl = str(io["media_url"]) ?: "",
                                caption = str(io["caption"]) ?: "",
                                viewed = bool(io["viewed"]),
                                expiresAt = str(io["expires_at"]) ?: "",
                            )
                        }.getOrNull()
                    } ?: emptyList(),
                )
            }.getOrNull()
        } ?: emptyList()
    }.getOrDefault(emptyList())

    // ── mikro köməkçilər (null-davamlı) ──
    private fun str(el: JsonElement?): String? =
        runCatching { el?.jsonPrimitive?.contentOrNull }.getOrNull()
    private fun int(el: JsonElement?): Int =
        el?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
    private fun bool(el: JsonElement?): Boolean =
        el?.jsonPrimitive?.booleanOrNull ?: (el?.jsonPrimitive?.contentOrNull == "true")
    private fun strArr(el: JsonElement?): List<String> =
        (el as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
}
