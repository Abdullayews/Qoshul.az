package az.qoshul.app.core.v3

import az.qoshul.app.core.backend.RpcCall
import az.qoshul.app.core.backend.SupabaseBackend
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * V3 API qatı (docs/V3_ARCHITECTURE.md §A): hər çağırış TİPLİ Result
 * qaytarır — xəta udulmur (V0.98-in dərsi: runCatching içində itən
 * xətalar „işləmir“ hissi yaradırdı).
 *
 * Transport: mövcud autentikliyalı supabase-kt client (JWT avtomatik);
 * memarlıq isə YENİ — ViewModel yalnız bu tipli API-yə görə işləyir.
 * IG/TikTok fərqi: cursor pagination (feed_page — 0042), qruplanmış
 * stories (snaps_bar — 0042).
 */
/** V3 API kontraktı — repository testlərində fake ilə əvəz olunur. */
interface V3Source {
    suspend fun feedPage(cursor: String?, limit: Int = 12): Result<FeedPage>
    suspend fun snapsBar(): Result<List<SnapStory>>
    suspend fun toggleLike(postId: String): Result<Boolean>
    suspend fun toggleBookmark(postId: String): Result<Boolean>
    suspend fun createPost(content: String, mediaUrls: List<String>): Result<String>
    suspend fun reply(postId: String, body: String): Result<JsonElement?>
    suspend fun replies(postId: String): Result<List<PostReply>>
    suspend fun searchPeople(query: String): Result<List<Person3>>
    suspend fun searchPosts(query: String): Result<List<FeedPost>>
    suspend fun markSnapViewed(snapId: String): Result<JsonElement?>
}

object V3Api : V3Source {

    /** Axın səhifəsi — keyset cursor (null/boş → ilk səhifə). */
    override suspend fun feedPage(cursor: String?, limit: Int): Result<FeedPage> =
        rpc("feed_page") {
            put("p_cursor", cursor ?: "")
            put("p_limit", limit)
        }.map { V3Json.feedPage(it) }

    /** Stories bar — öz snap-larım + gördüyüm göndərənlər qruplanmış. */
    override suspend fun snapsBar(): Result<List<SnapStory>> =
        rpc("snaps_bar") { }.map { V3Json.stories(it) }

    /**
     * Bəyən (toggle) — optimistik UI üçün: NƏTİCƏ yeni vəziyyətdir
     * (true = indi bəyənildi). Uğursuzluqda repository revert edir.
     */
    override suspend fun toggleLike(postId: String): Result<Boolean> =
        rpc("posts_like") { put("p_post_id", postId) }
            .map { el -> el.asBoolOrTrue() }

    /** Əlfəcin (toggle) — nəticə yeni vəziyyətdir. */
    override suspend fun toggleBookmark(postId: String): Result<Boolean> =
        rpc("posts_bookmark") { put("p_post_id", postId) }
            .map { el -> el.asBoolOrTrue() }

    /** Yeni post (mətn) — uğurda boş olmayan cavab. */
    override suspend fun createPost(content: String, mediaUrls: List<String>): Result<String> =
        rpc("posts_create") {
            put("p_content", content)
            put("p_media_urls", kotlinx.serialization.json.buildJsonArray {
                mediaUrls.forEach { add(JsonPrimitive(it)) }
            })
            put("p_linked_event_id", null as String?)
            put("p_linked_venue_id", null as String?)
        }.map { el -> el.toString() }

    /** Şərh. */
    override suspend fun reply(postId: String, body: String): Result<JsonElement?> =
        rpc("posts_reply") {
            put("p_post_id", postId)
            put("p_body", body)
        }

    /** Postun şərhləri (ASC — köhnədən yeni; replies_list). */
    override suspend fun replies(postId: String): Result<List<PostReply>> =
        rpc("replies_list") { put("p_post_id", postId) }
            .map { V3Json.replies(it) }

    /** İstifadəçi axtarışı (people_search_v3 — blok filtri serverdə). */
    override suspend fun searchPeople(query: String): Result<List<Person3>> =
        rpc("people_search_v3") { put("p_query", query) }
            .map { V3Json.people(it) }

    /** Post axtarışı (feed_search — sətir forması feed_page ilə eyni). */
    override suspend fun searchPosts(query: String): Result<List<FeedPost>> =
        rpc("feed_search") {
            put("p_query", query)
            put("p_limit", 20)
        }.map { V3Json.posts(it) }

    /** Snap-i baxılmış kimi işarələ (story izləyicisi). */
    override suspend fun markSnapViewed(snapId: String): Result<JsonElement?> =
        rpc("snaps_view") { put("p_snap_id", snapId) }

    // ── daxili ─────────────────────────────────────────────────────────
    /**
     * SƏRHƏD QAYDASI: istənilən növ xəta (client null — test/preview
     * mühiti, şəbəkə, JSON) BURADA Result.failure-a çevrilir; yuxarı
     * qatlar heç vaxt exception görmür (V0.99 CI dərsi: rpcNow-un
     * requireClient()-i runCatching XARİCİNDƏ idi → Robolectric-də
     * AxinScreen-in viewModel-i partlayırdı → 34 shell testi FAILED).
     */
    private suspend fun rpc(
        fn: String,
        params: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit,
    ): Result<JsonElement?> = runCatching {
        val call = RpcCall(fn, buildJsonObject(params))
        SupabaseBackend.rpcNow(call).getOrThrow()
    }

    private fun JsonElement?.asBoolOrTrue(): Boolean = when (this) {
        is JsonPrimitive -> booleanOrNull ?: (contentOrNull == "true")
        null, is JsonObject -> true // RPC uğurlu, boş cavab → təsdiq
        else -> true
    }
}
