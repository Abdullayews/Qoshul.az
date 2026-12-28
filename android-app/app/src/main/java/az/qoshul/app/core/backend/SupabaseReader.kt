@file:Suppress("DEPRECATION")

package az.qoshul.app.core.backend

import az.qoshul.app.core.data.RemoteContent
import az.qoshul.app.core.data.VenueReview
import az.qoshul.app.core.model.AppNotification
import az.qoshul.app.core.model.ChatMessage
import az.qoshul.app.core.model.CouponOffer
import az.qoshul.app.core.model.NotifType
import az.qoshul.app.core.model.Partner
import az.qoshul.app.core.model.Person
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.Reservation
import az.qoshul.app.core.model.ResvStatus
import az.qoshul.app.core.model.UserCoupon
import az.qoshul.app.core.model.VenueXpAccount
import az.qoshul.app.core.model.VenueXpConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.Json
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * D-151 (2026-11-25): OXU YOLU (M2) — serverdən canlı data.
 *
 * Əvvəl tətbiq YALNIZ yazırdı (SyncEvent → RPC) və başlanğıc data fake idi.
 * İndi girişdən sonra bütün state serverdən oxunur: tədbirlər, məkanlar,
 * təkliflər, iştiraklar, matçlar, bloklar, mesajlar, bildirişlər, XP
 * hesabları, kuponlar, rezervlər. [AppEngine.applyServerData] engine-in
 * lokal state-ini bu məlumatla DOLDURUR — demo data mənbəyi YOXDUR.
 *
 * Oxu RLS ilə qorunur: hər cədvəl yalnız icazə verilən sətirləri qaytarır
 * (məs. başqasının kuponu GÖRÜNMÜR). PostgREST SELECT (RPC deyil) —
 * dəyişən parametrlərə ehtiyac yoxdur.
 *
 * Xəta toleransı: hər blok ayrıca runCatching — bir cədvəl xəta verəndə
 * digərləri yenə də yüklənir (offline təcrübə boş, amma crash yoxdur).
 */
object SupabaseReader {

    /** Serverdən oxunmuş vahid state (AppEngine.applyServerData-a ötürülür). */
    data class ServerData(
        val events: List<QoshulEvent> = emptyList(),
        val people: List<Person> = emptyList(),
        val partners: List<Partner> = emptyList(),
        val offers: List<CouponOffer> = emptyList(),
        val joinedEventIds: Set<String> = emptySet(),
        val pendingEventIds: Set<String> = emptySet(),  // D-169: approval gözləyənlər ayrıca
        val savedEventIds: Set<String> = emptySet(),
        val checkedInEventIds: Set<String> = emptySet(),
        val hostedEventIds: Set<String> = emptySet(),
        val matchIds: Set<String> = emptySet(),
        val friendMessagePeople: Map<String, List<ChatMessage>> = emptyMap(),
        val eventMessages: Map<String, List<ChatMessage>> = emptyMap(),
        val notifications: List<AppNotification> = emptyList(),
        val blockedIds: Set<String> = emptySet(),
        val myProfile: MyProfile? = null,
        /** I.2 (D-170): aktiv XP kartı (server CSPRNG nonce; null = yoxdur). */
        val xpCard: XpCard? = null,
        val venueXp: Map<String, VenueXpAccount> = emptyMap(),
        val coupons: List<UserCoupon> = emptyList(),
        val reservations: List<Reservation> = emptyList(),
        val venueReviews: Map<String, List<VenueReview>> = emptyMap(),
        val venueSlots: Map<String, List<String>> = emptyMap(),
        /** D-176: keçirilmiş kartlar (swipes) serverdən bərpa olunur. */
        val swipedPeople: Map<String, Boolean> = emptyMap(),
        /** D-176: dostluqlar (PENDING sorğu / ACCEPTED) serverdən. */
        val friendships: Map<String, String> = emptyMap(),
        /** D-177: venue rəy statusu — öz PENDING rəyi (dialoq birdəfəlik). */
        val myVenueReviews: Map<String, Boolean> = emptyMap(),
        /**
         * D-179: AI tövsiyə skorları serverdən (recommend_events).
         * NULL = RPC yoxdur/bos → „AI seçimi“ zolağı GİZLƏDİLİR.
         */
        val aiRecommendations: Map<String, Int>? = null,
        /** D-195: mənim qruplarım (eventlərdən AYRI qrup sistemi). */
        val groups: List<GroupInfo> = emptyList(),
        /** D-195: qrup söhbəti mesajları — groupId → mesajlar. */
        val groupMessages: Map<String, List<ChatMessage>> = emptyMap(),
    )

    /**
     * D-195: qrup (eventlərdən ayrı) — ad, username (alt-xətt formatı),
     * üzv sayı. Söhbət siyahısında və qrup söhbətində istifadə olunur.
     */
    data class GroupInfo(
        val id: String,
        val username: String,
        val name: String,
        val bio: String,
        val memberCount: Int,
    )

    /** D-196: axtarış nəticəsi — istifadəçi (username nöqtə formatı). */
    data class SearchUserResult(
        val personId: String,
        val username: String,
        val displayName: String,
        val city: String,
    )

    /** D-196: axtarış nəticəsi — qrup (username alt-xətt formatı). */
    data class SearchGroupResult(
        val groupId: String,
        val username: String,
        val name: String,
        val memberCount: Int,
        val isMember: Boolean,
    )

    /** Mənim profilim (profiles cədvəlim) — D-152: onboarding sahələri + maraqlar. */
    data class MyProfile(
        val id: String,
        val firstName: String,
        val lastName: String,
        val city: String,
        val bio: String,
        val xp: Int,
        val onboarded: Boolean,
        val photoCount: Int,
        val gender: String = "",
        val status: String = "",
        val university: String = "",
        val workField: String = "",
        val languages: List<String> = emptyList(),
        val goals: List<String> = emptyList(),
        val groupSize: String = "",
        val budget: String = "",
        val availability: List<String> = emptyList(),
        val interests: List<String> = emptyList(),
        /** D-196: username (ad.soyad nöqtə formatı; boş = təyin edilməyib). */
        val username: String = "",
        /** D-176: avatar açarı (photo_urls[0] — brend şəkil seçimi). */
        val avatar: String = "",
        /** D-187: cover (uzun şəkil) açarı — profil başlığı fonu. */
        val coverImageKey: String = "",
        /** 0014 (Loop 27): boy (sm) — Information bloku; null = doldurulmayıb. */
        val heightCm: Int? = null,
        /** 0014 (Loop 27): çəki (kq) — Information bloku; null = doldurulmayıb. */
        val weightKg: Int? = null,
        /** V2 (Addım 1): Məqsəd Nişanı („Dostluq üçün buradayam“...). */
        val intentBadge: String = "",
        /** V2 (Addım 1): sosial şəbəkə linkləri. */
        val socialLinks: az.qoshul.app.core.model.SocialLinks =
            az.qoshul.app.core.model.SocialLinks(),
    )

    private val DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE_TIME

    /**
     * V2 (Addım 1): {instagram, tiktok, telegram} jsonb → SocialLinks
     * (hostile-parse: qeyri-object/qeyri-string dəyərlər səssizcə düşür).
     */
    internal fun parseSocialLinks(el: kotlinx.serialization.json.JsonElement?):
        az.qoshul.app.core.model.SocialLinks {
        val o = el as? kotlinx.serialization.json.JsonObject ?: return az.qoshul.app.core.model.SocialLinks()
        fun s(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)
            ?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() } ?: ""
        return az.qoshul.app.core.model.SocialLinks(
            instagram = s("instagram"),
            tiktok = s("tiktok"),
            telegram = s("telegram"),
        )
    }

    /**
     * D-187 (profil yüklənmə sürəti): SORĞU PARALELLƏŞDİRMƏSİ.
     * Əvvəl ~20 sorğu SERIAL icra olunurdu (hər biri 1 RTT ~150-400 ms =
     * cəmi 3-8 saniyə „Profil yüklənir…“). İndi: koroutine-lər paralel
     * başlayır, `awaitAll` ilə gözlənilir — ümumi müddət ən YAVAX sorğunun
     * müddətinə düşür (~1 RTT). Xəta toleransı qorunur: hər blok ayrıca
     * runCatching — bir cədvəl xəta verəndə digərləri yenə yüklənir.
     *
     * Əlavə optimallaşdırma: readMyProfile əvvəl 3 dəfə çağırılırdı
     * (loadAll + readMatches + readFriendships) və readPartners 2 dəfə
     * (loadAll + readVenueXp) — indi BİR dəfə oxunur və nəticə paylaşılır.
     */
    suspend fun loadAll(now: LocalDateTime = LocalDateTime.now()): ServerData {
        // D-193 (sahib direktivi: „supabase çox gec cavab gəlir … kəskin
        // şəkildə azaldılmalıdır“): VAHİD RPC load_home (0021) — bütün
        // ana ekran datası BİR HTTP round-trip-də (əvvəl ~22 paralel
        // sorğu + asılılıq zəncirləri). Uğursuzsa (RPC yoxdur / şəbəkə
        // xətası) köhnə çoxsorğulu yol FALLBACK qalır — davranış sabitdir.
        runCatching { loadAllFast(now) }.onSuccess { return it }
        return loadAllLegacy(now)
    }

    /**
     * D-193: load_home cavabını birbaşa oxuyur, xam JSON-u disk keşinə
     * yazır (HomeCache — açılışda 0 RTT) və ServerData qaytarır.
     */
    private suspend fun loadAllFast(now: LocalDateTime): ServerData {
        val c = SupabaseBackend.client ?: error("client hazır deyil")
        // Loop 62: QoshulApi qatı (15 s timeout + retry + typed xəta);
        // boş/xəta → checkNotNull throw → loadAll runCatching → LEGACY yol
        // (davranış sabit qalır — boş data ilə „uğur“ YOX).
        val root: JsonObject = checkNotNull(
            rpcRead("load_home") as? JsonObject,
        ) { "load_home boş qayıtdı" }
        val data = parseHome(root, now)
        // D-193: uğurlu cavab → disk keşi (istifadəçi ID-si ilə)
        // Loop 18: disk yazısı + JSON serializasiyası IO threadində —
        // əvvəl main thread-də fayl yazılırdı (refresh scope = Main.immediate)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            HomeCache.save(
                Json.encodeToString(JsonObject.serializer(), root),
                data.myProfile?.id,
            )
        }
        return data
    }

    /**
     * D-193: keşlənmiş xam load_home JSON-u → ServerData (app açılışında
     * dərhal UI üçün; HomeCache.load buradan çağırılır).
     */
    fun fromHomeJson(raw: String, now: LocalDateTime = LocalDateTime.now()): ServerData? =
        runCatching {
            parseHome(Json.parseToJsonElement(raw).jsonObject, now)
        }.getOrNull()

    /**
     * D-193: load_home JSON köklərini ServerData-a çevirir — hər bölmə
     * legacy oxuyucularla EYNİ sütun adları/formalar üzrə (toEvent/toPartner
     * və s. birbaşa yenidən istifadə olunur — parser fərqi YOXDUR).
     */
    private fun parseHome(root: JsonObject, now: LocalDateTime): ServerData {
        // sender/host adları xəritəsi
        val names = HashMap<String, String>()
        root["names"]?.jsonArray?.forEach { el ->
            val o = el.jsonObject
            val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val fn = o["first_name"]?.jsonPrimitive?.contentOrNull ?: ""
            val ln = o["last_name"]?.jsonPrimitive?.contentOrNull ?: ""
            // 0007: username BİRİNCİ (ad.soyad fallback — username təyin edilməyibsə)
                val un = el.jsonObject["username"]?.jsonPrimitive?.contentOrNull ?: ""
                names[id] = un.ifBlank { "$fn $ln".trim() }
        }

        // mənim profilim + maraqlar
        val myProfile = (root["my_profile"] as? JsonObject)?.let { p ->
            runCatching {
                MyProfile(
                    id = p["id"]!!.jsonPrimitive.content,
                    firstName = p["first_name"]?.jsonPrimitive?.content ?: "",
                    lastName = p["last_name"]?.jsonPrimitive?.content ?: "",
                    username = p["username"]?.jsonPrimitive?.contentOrNull ?: "",
                    city = p["city"]?.jsonPrimitive?.content ?: "",
                    bio = p["bio"]?.jsonPrimitive?.content ?: "",
                    xp = p["xp"]?.jsonPrimitive?.intOrNull ?: 0,
                    onboarded = p["onboarded"]?.jsonPrimitive?.booleanOrNull ?: false,
                    photoCount = p["photo_count"]?.jsonPrimitive?.intOrNull ?: 0,
                    gender = p["gender"]?.jsonPrimitive?.contentOrNull ?: "",
                    status = p["status"]?.jsonPrimitive?.contentOrNull ?: "",
                    university = p["university"]?.jsonPrimitive?.contentOrNull ?: "",
                    workField = p["work_field"]?.jsonPrimitive?.contentOrNull ?: "",
                    languages = p["languages"]?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                    goals = p["goals"]?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                    groupSize = p["group_size"]?.jsonPrimitive?.contentOrNull ?: "",
                    budget = p["budget"]?.jsonPrimitive?.contentOrNull ?: "",
                    availability = p["availability"]?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                    interests = root["my_interests"]?.jsonArray
                        ?.mapNotNull { it.jsonObject["category_slug"]?.jsonPrimitive?.contentOrNull }
                        ?: emptyList(),
                    avatar = p["photo_urls"]?.jsonArray
                        ?.firstOrNull()?.jsonPrimitive?.contentOrNull ?: "",
                    coverImageKey = p["cover_image_key"]?.jsonPrimitive?.contentOrNull ?: "",
                    heightCm = p["height_cm"]?.jsonPrimitive?.intOrNull,
                    weightKg = p["weight_kg"]?.jsonPrimitive?.intOrNull,
                    intentBadge = p["intent_badge"]?.jsonPrimitive?.contentOrNull ?: "",
                    socialLinks = parseSocialLinks(p["social_links"]),
                )
            }.getOrNull()
        }

        val events = root["events"]?.jsonArray?.mapNotNull { el ->
            val o = el.jsonObject
            o.toEvent(now, names[o["host_profile_id"]?.jsonPrimitive?.contentOrNull])
        } ?: emptyList()
        val partners = root["partners"]?.jsonArray
            ?.mapNotNull { it.jsonObject.toPartner() } ?: emptyList()
        val offers = root["offers"]?.jsonArray?.mapNotNull { el ->
            val o = el.jsonObject
            runCatching {
                CouponOffer(
                    id = o["id"]!!.jsonPrimitive.content,
                    venueId = o["venue_id"]?.jsonPrimitive?.content ?: "",
                    venueName = "",
                    label = o["label"]?.jsonPrimitive?.content ?: "",
                    percent = o["percent"]?.jsonPrimitive?.intOrNull ?: 0,
                    fixedAzn = o["fixed_azn"]?.jsonPrimitive?.intOrNull ?: 0,
                    minRankIndex = o["min_rank_index"]?.jsonPrimitive?.intOrNull ?: 0,
                    xpPrice = o["xp_price"]?.jsonPrimitive?.intOrNull ?: 0,
                    validityDays = o["validity_days"]?.jsonPrimitive?.intOrNull ?: 14,
                    autoByLevel = o["auto_by_level"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            }.getOrNull()
        } ?: emptyList()
        val people = root["people"]?.jsonArray?.mapNotNull { el ->
            val p = el.jsonObject
            runCatching {
                Person(
                    id = p["id"]!!.jsonPrimitive.content,
                    mapLat = p["map_lat"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    lastSeenMin = p["last_seen_min"]?.jsonPrimitive?.intOrNull,
                    mapLng = p["map_lng"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                    firstName = p["first_name"]?.jsonPrimitive?.content ?: "",
                    lastName = p["last_name"]?.jsonPrimitive?.content ?: "",
                    username = p["username"]?.jsonPrimitive?.contentOrNull ?: "",
                    image = p["cover_image_key"]?.jsonPrimitive?.contentOrNull ?: "",
                    city = p["city"]?.jsonPrimitive?.content ?: "",
                    status = p["status"]?.jsonPrimitive?.content ?: "other",
                    org = p["university"]?.jsonPrimitive?.contentOrNull
                        ?: p["work_field"]?.jsonPrimitive?.contentOrNull ?: "",
                    interest = p["goals"]?.jsonArray?.joinToString(" · ") { it.jsonPrimitive.content } ?: "",
                    match = 0, reason = "", // 0046: saxta 50% SİLİNDİ — real skor (M3) gələndə doldurulacaq
                    intentBadge = p["intent_badge"]?.jsonPrimitive?.contentOrNull ?: "",
                )
            }.getOrNull()
        } ?: emptyList()

        // iştiraklar
        val joined = mutableSetOf<String>()
        val pending = mutableSetOf<String>()
        val checkedIn = mutableSetOf<String>()
        root["participations"]?.jsonArray?.forEach { el ->
            val r = el.jsonObject
            val ev = r["event_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            when (r["status"]?.jsonPrimitive?.contentOrNull) {
                "JOINED" -> joined.add(ev)
                "PENDING" -> pending.add(ev)
            }
            if (r["checked_in_at"]?.jsonPrimitive?.contentOrNull != null) checkedIn.add(ev)
        }
        val saved = root["saved"]?.jsonArray
            ?.mapNotNull { it.jsonObject["event_id"]?.jsonPrimitive?.contentOrNull }?.toSet()
            ?: emptySet()
        val hosted = root["hosted"]?.jsonArray
            ?.mapNotNull { it.jsonObject["id"]?.jsonPrimitive?.contentOrNull }?.toSet()
            ?: emptySet()

        val me = myProfile?.id
        val matchIds = root["matches"]?.jsonArray?.mapNotNull { m ->
            val a = m.jsonObject["a_id"]?.jsonPrimitive?.contentOrNull
            val b = m.jsonObject["b_id"]?.jsonPrimitive?.contentOrNull
            when (me) { a -> b; b -> a; else -> null }
        }?.toSet() ?: emptySet()
        // Loop 21 (çökmə qoruması): `?.jsonArray`/`it.jsonObject` ATICI
        // uzantılardır — skalyar/null element İSTİSNA atırdı. Safe cast.
        val blockedIds = (root["blocks"] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { el ->
                (el as? JsonObject)?.let { r ->
                    (r["blocked_id"] as? kotlinx.serialization.json.JsonPrimitive)
                        ?.contentOrNull
                }
            }?.toSet() ?: emptySet()

        // mesajlar (EVENT/PERSONAL + D-195 GROUP)
        val eventMsgs = mutableMapOf<String, MutableList<ChatMessage>>()
        val friendMsgs = mutableMapOf<String, MutableList<ChatMessage>>()
        val groupMsgs = mutableMapOf<String, MutableList<ChatMessage>>()
        // Loop 21 (çökmə qoruması — D-203 dərsi buraya gətirildi): hər
        // element/sahə SAFE CAST ilə — xarab element YALNIZ özü drop olur,
        // bütün mesaj bloku (və onunla birlikdə load_home) ÖLMÜR.
        (root["messages"] as? kotlinx.serialization.json.JsonArray)?.forEach { el ->
            val r = el as? JsonObject ?: return@forEach
            fun f(k: String): String? =
                (r[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            val body = f("body") ?: return@forEach
            val senderId = f("sender_id")
            val senderName = names[senderId] ?: "İstifadəçi"
            val mine = senderId == me
            when (f("kind") ?: return@forEach) {
                "EVENT" -> {
                    val ev = f("event_id") ?: return@forEach
                    eventMsgs.getOrPut(ev) { mutableListOf() }.add(ChatMessage(senderName, body, mine))
                }
                "GROUP" -> {
                    val gid = f("group_id") ?: return@forEach
                    groupMsgs.getOrPut(gid) { mutableListOf() }.add(ChatMessage(senderName, body, mine))
                }
                else -> {
                    val other = if (mine) f("recipient_id") ?: return@forEach
                    else senderId ?: return@forEach
                    friendMsgs.getOrPut(other) { mutableListOf() }.add(ChatMessage(senderName, body, mine))
                }
            }
        }

        // D-195: mənim qruplarım
        val groups = (root["my_groups"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { el ->
            val g = el.jsonObject
            runCatching {
                GroupInfo(
                    id = g["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                    username = g["username"]?.jsonPrimitive?.contentOrNull ?: "",
                    name = g["name"]?.jsonPrimitive?.contentOrNull ?: "",
                    bio = g["bio"]?.jsonPrimitive?.contentOrNull ?: "",
                    memberCount = g["member_count"]?.jsonPrimitive?.intOrNull ?: 0,
                )
            }.getOrNull()
        } ?: emptyList()
        // qrup mesajları ayrıca bölmədən (messages-də GROUP artıq yoxdur —
        // 0021-də ayrıca 'group_messages' bölməsi var; hər ikisi birləşir)
        (root["group_messages"] as? kotlinx.serialization.json.JsonArray)?.forEach { el ->
            val r = el as? JsonObject ?: return@forEach
            fun f(k: String): String? =
                (r[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            val gid = f("group_id") ?: return@forEach
            val senderId = f("sender_id")
            val body = f("body") ?: return@forEach
            groupMsgs.getOrPut(gid) { mutableListOf() }
                .add(ChatMessage(names[senderId] ?: "İstifadəçi", body, senderId == me))
        }

        // dostluqlar
        val friendships = mutableMapOf<String, String>()
        (root["friendships"] as? kotlinx.serialization.json.JsonArray)?.forEach { el ->
            val f = el as? JsonObject ?: return@forEach
            fun fv(k: String): String? =
                (f[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            val requester = fv("requester_id") ?: return@forEach
            val addressee = fv("addressee_id") ?: return@forEach
            val status = fv("status")
            when {
                requester == me && status == "PENDING" -> friendships[addressee] = "sent"
                requester == me && status == "ACCEPTED" -> friendships[addressee] = "accepted"
                addressee == me && status == "ACCEPTED" -> friendships[requester] = "accepted"
                addressee == me && status == "PENDING" -> friendships[requester] = "incoming"
            }
        }

        // bildirişlər
        val notifications = root["notifications"]?.jsonArray?.mapNotNull { el ->
            val n = el.jsonObject
            runCatching {
                AppNotification(
                    id = n["id"]!!.jsonPrimitive.content,
                    type = runCatching {
                        NotifType.valueOf(n["notif_type"]?.jsonPrimitive?.content ?: "MARKETING")
                    }.getOrElse { NotifType.MARKETING },
                    title = n["title"]?.jsonPrimitive?.content ?: "",
                    body = n["body"]?.jsonPrimitive?.content ?: "",
                    at = LocalDateTime.parse(n["created_at"]?.jsonPrimitive?.content?.substringBefore("+") ?: "", DATE_FMT),
                    read = n["read"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            }.getOrNull()
        } ?: emptyList()

        // venue XP (partner adları ilə) — Loop 17: partner axtarışı O(V×P)
        // firstOrNull əvəzinə BİR dəfə qurulmuş xəritə (O(V+P))
        val venueXp = HashMap<String, VenueXpAccount>()
        val partnerById = HashMap<String, Partner>(partners.size)
        for (p in partners) partnerById[p.id] = p
        root["venue_xp"]?.jsonArray?.forEach { el ->
            val r = el.jsonObject
            val vid = r["venue_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            val v = partnerById[vid]
            venueXp[vid] = VenueXpAccount(
                venueId = vid,
                venueName = v?.name ?: vid,
                balance = r["balance"]?.jsonPrimitive?.intOrNull ?: 0,
                config = v?.let {
                    VenueXpConfig(
                        xpPerAzn = it.xpPerAzn,
                        maxDiscountPercent = it.maxDiscountPercent,
                        minBillAzn = it.minBillAzn,
                    )
                } ?: VenueXpConfig(), // Loop 18: vahid sxem defaultu (20/25/0)
            )
        }

        // kuponlar
        val coupons = root["coupons"]?.jsonArray?.mapNotNull { el ->
            val u = el.jsonObject
            runCatching {
                UserCoupon(
                    id = u["id"]!!.jsonPrimitive.content,
                    offerId = u["offer_id"]?.jsonPrimitive?.content ?: "",
                    code = u["code"]?.jsonPrimitive?.content ?: "",
                    venueId = u["venue_id"]?.jsonPrimitive?.content ?: "",
                    venueName = u["venue_name"]?.jsonPrimitive?.content ?: "",
                    label = u["label"]?.jsonPrimitive?.content ?: "",
                    expiresAt = LocalDateTime.parse(
                        u["expires_at"]?.jsonPrimitive?.content?.substringBefore("+") ?: "", DATE_FMT),
                    purchasedAt = now,
                    used = u["status"]?.jsonPrimitive?.content == "USED",
                )
            }.getOrNull()
        } ?: emptyList()

        // rezervlər
        val reservations = root["reservations"]?.jsonArray?.mapNotNull { el ->
            val r = el.jsonObject
            runCatching {
                Reservation(
                    id = r["id"]!!.jsonPrimitive.content,
                    venueId = r["venue_id"]?.jsonPrimitive?.content ?: "",
                    venueName = r["venue_name"]?.jsonPrimitive?.content ?: "",
                    venueImage = r["venue_image"]?.jsonPrimitive?.content ?: "",
                    date = r["resv_date"]?.jsonPrimitive?.content ?: "",
                    time = r["resv_time"]?.jsonPrimitive?.content ?: "",
                    party = r["party"]?.jsonPrimitive?.intOrNull ?: 1,
                    note = r["note"]?.jsonPrimitive?.content ?: "",
                    couponCode = null,
                    qrCode = r["qr_code"]?.jsonPrimitive?.content ?: "",
                    createdAt = now,
                    status = runCatching {
                        ResvStatus.valueOf(r["status"]?.jsonPrimitive?.content ?: "PENDING")
                    }.getOrElse { ResvStatus.PENDING },
                )
            }.getOrNull()
        } ?: emptyList()

        // məkan rəyləri (view — APPROVED filtri klientdə, legacy ilə eyni)
        val venueReviews = mutableMapOf<String, MutableList<VenueReview>>()
        root["venue_reviews"]?.jsonArray?.forEach { el ->
            val r = el.jsonObject
            if (r["status"]?.jsonPrimitive?.contentOrNull != "APPROVED") return@forEach
            val vid = r["venue_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            venueReviews.getOrPut(vid) { mutableListOf() }.add(
                VenueReview(
                    author = r["author_name"]?.jsonPrimitive?.contentOrNull ?: "",
                    stars = r["stars"]?.jsonPrimitive?.intOrNull ?: 5,
                    text = r["body"]?.jsonPrimitive?.contentOrNull ?: "",
                )
            )
        }

        // slotlar
        val venueSlots = mutableMapOf<String, MutableList<String>>()
        root["venue_slots"]?.jsonArray?.forEach { el ->
            val r = el.jsonObject
            val vid = r["venue_id"]?.jsonPrimitive?.contentOrNull ?: return@forEach
            r["slot_time"]?.jsonPrimitive?.contentOrNull?.let {
                venueSlots.getOrPut(vid) { mutableListOf() }.add(it)
            }
        }
        venueSlots.values.forEach { it.sort() }

        // öz rəylərim
        val myVenueReviews = root["my_venue_reviews"]?.jsonArray
            ?.mapNotNull { it.jsonObject["venue_id"]?.jsonPrimitive?.contentOrNull }
            ?.associateWith { true } ?: emptyMap()

        // XP kartı
        val xpCard = (root["xp_card"] as? JsonObject)?.let {
            XpCard(
                nonce = it["nonce"]?.jsonPrimitive?.contentOrNull ?: return@let null,
                fallbackCode = it["fallback_code"]?.jsonPrimitive?.contentOrNull ?: "",
                venueId = it["venue_id"]?.jsonPrimitive?.contentOrNull ?: "",
                expiresAtIso = it["expires_at"]?.jsonPrimitive?.contentOrNull ?: "",
            )
        }

        // keçirilmiş kartlar + AI tövsiyələri
        val swipedPeople = root["swipes"]?.jsonArray?.mapNotNull { r ->
            r.jsonObject["person_id"]?.jsonPrimitive?.contentOrNull?.let { id ->
                id to (r.jsonObject["interested"]?.jsonPrimitive?.booleanOrNull ?: false)
            }
        }?.toMap() ?: emptyMap()
        val aiRecommendations = root["ai_recommendations"]?.jsonArray?.mapNotNull { r ->
            r.jsonObject["event_id"]?.jsonPrimitive?.contentOrNull?.let { id ->
                id to (r.jsonObject["score"]?.jsonPrimitive?.intOrNull ?: 0)
            }
        }?.toMap()

        return ServerData(
            events = events, people = people, partners = partners, offers = offers,
            myProfile = myProfile,
            joinedEventIds = joined, pendingEventIds = pending,
            savedEventIds = saved, checkedInEventIds = checkedIn, hostedEventIds = hosted,
            matchIds = matchIds, blockedIds = blockedIds,
            eventMessages = eventMsgs, friendMessagePeople = friendMsgs,
            groupMessages = groupMsgs,
            notifications = notifications, venueXp = venueXp,
            xpCard = xpCard,
            coupons = coupons, reservations = reservations,
            venueReviews = venueReviews, venueSlots = venueSlots,
            swipedPeople = swipedPeople, friendships = friendships,
            myVenueReviews = myVenueReviews,
            aiRecommendations = aiRecommendations,
            groups = groups,
        )
    }

    // ═══ D-196: axtarış RPC-ləri (söhbətlər axtarışı) ═══

    /** search_users — username prefiks + ad/soyad üzrə. */
    suspend fun searchUsers(query: String): List<SearchUserResult> {
        val call = RpcCall(
            "search_users",
            kotlinx.serialization.json.buildJsonObject {
                put("p_query", kotlinx.serialization.json.JsonPrimitive(query.trim()))
            },
        )
        return SupabaseBackend.rpcNow(call).getOrNull()
            ?.let { el ->
                // Loop 84 (0054): search_users RETURNS jsonb → {ok, users:[…]}
                // (köhnə TABLE-forması PGRST125-lə ölüydü).
                val rows = (el as? JsonObject)
                    ?.get("users") as? kotlinx.serialization.json.JsonArray
                    ?: (el as? kotlinx.serialization.json.JsonArray) // fallback: köhnə format
                rows?.mapNotNull { row ->
                    val r = row as? JsonObject ?: return@mapNotNull null
                    runCatching {
                        SearchUserResult(
                            personId = r["person_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                            username = r["username"]?.jsonPrimitive?.contentOrNull ?: "",
                            displayName = r["display_name"]?.jsonPrimitive?.contentOrNull ?: "",
                            city = r["city"]?.jsonPrimitive?.contentOrNull ?: "",
                        )
                    }.getOrNull()
                }
                // Loop 21 (çökmə): server dublikat sətri (JOIN artığı) eyni
                // personId-ni iki dəfə qaytara bilər → ChatsScreen
                // items(key="u-$personId") "Key was already used" İSTİSNASI
                // ilə ÇÖKÜR. distinctBy — LazyColumn açarı zəmanətli unikal.
                ?.distinctBy { it.personId }
            } ?: emptyList()
    }

    /** search_groups — username prefiks + ad üzrə; üzvlük statusu birlikdə. */
    suspend fun searchGroups(query: String): List<SearchGroupResult> {
        val call = RpcCall(
            "search_groups",
            kotlinx.serialization.json.buildJsonObject {
                put("p_query", kotlinx.serialization.json.JsonPrimitive(query.trim()))
            },
        )
        return SupabaseBackend.rpcNow(call).getOrNull()
            ?.let { el ->
                // Loop 84 (0054): search_groups RETURNS jsonb → {ok, groups:[…]}
                val rows = (el as? JsonObject)
                    ?.get("groups") as? kotlinx.serialization.json.JsonArray
                    ?: (el as? kotlinx.serialization.json.JsonArray) // fallback: köhnə format
                rows?.mapNotNull { row ->
                    val r = row as? JsonObject ?: return@mapNotNull null
                    runCatching {
                        SearchGroupResult(
                            groupId = r["group_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                            username = r["username"]?.jsonPrimitive?.contentOrNull ?: "",
                            name = r["name"]?.jsonPrimitive?.contentOrNull ?: "",
                            memberCount = r["member_count"]?.jsonPrimitive?.intOrNull ?: 0,
                            isMember = r["is_member"]?.jsonPrimitive?.booleanOrNull ?: false,
                        )
                    }.getOrNull()
                }
            } ?: emptyList()
    }

    /**
     * D-187 (profil yüklənmə sürəti): SORĞU PARALELLƏŞDİRMƏSİ.
     * İndi həqiqətən PARALELDİR: bütün `async`-lər VAHİD `coroutineScope`
     * içində başlayır. (Loop 17 kod yoxlaması: köhnə `fetchDef` hər çağırışda
     * öz `coroutineScope`-u açırdı — coroutineScope uşaqlar bitənə qədər
     * GÖZLƏYİR, ona görə ~22 sorğu SERIAL icra olunurdu; D-187 iddiası
     * pozulurdu. Ümumi müddət ən yavaş sorğuya düşür (~1 RTT).)
     */
    private suspend fun loadAllLegacy(now: LocalDateTime): ServerData = coroutineScope {
        val d = ServerData()

        // bütün sorğular vahid scope-da PARALEL başlayır (async birbaşa)

            // ön-yüklənən paylaşılan sorğular (tək dəfə, paralel)
            val profileDef = async { runCatching { readMyProfile() }.getOrNull() }
            val partnersDef = async { runCatching { readPartners() }.getOrElse { emptyList() } }
            val namesDef = async { runCatching { readPeopleNames() }.getOrElse { emptyMap() } }

            val eventsDef = async { runCatching { readEvents(now, namesDef) }.getOrElse { emptyList() } }
            val offersDef = async { runCatching { readOffers() }.getOrElse { emptyList() } }
            val peopleDef = async { runCatching { readPeople() }.getOrElse { emptyList() } }
            val participationsDef = async {
                runCatching { readParticipations() }
                    .getOrElse { Participation(emptySet(), emptySet(), emptySet(), emptySet()) }
            }
            val hostedDef = async { runCatching { readHostedEventIds() }.getOrElse { emptySet() } }
            val matchesDef = async { runCatching { readMatches(profileDef) }.getOrElse { emptySet() } }
            val blocksDef = async { runCatching { readBlocks() }.getOrElse { emptySet() } }
            val messagesDef = async {
                runCatching { readMessages(namesDef, profileDef) }
                    .getOrElse { emptyMap<String, List<ChatMessage>>() to emptyMap<String, List<ChatMessage>>() }
            }
            val notificationsDef = async { runCatching { readNotifications() }.getOrElse { emptyList() } }
            val venueXpDef = async { runCatching { readVenueXp(partnersDef) }.getOrElse { emptyMap() } }
            val couponsDef = async { runCatching { readCoupons(now) }.getOrElse { emptyList() } }
            val reservationsDef = async { runCatching { readReservations() }.getOrElse { emptyList() } }
            val reviewsDef = async { runCatching { readVenueReviews() }.getOrElse { emptyMap() } }
            val slotsDef = async { runCatching { readVenueSlots() }.getOrElse { emptyMap() } }
            val xpCardDef = async { runCatching { readActiveXpCard() }.getOrNull() }
            // D-176: swipes + dostluqlar serverdən bərpa olunur (restart-da
            // keçilmiş kartlar / dostluqlar İTİRDİ — indi server avtoriteti)
            val swipedPeopleDef = async { runCatching { readSwipedPeople() }.getOrElse { emptyMap() } }
            val friendshipsDef = async { runCatching { readFriendships(profileDef) }.getOrElse { emptyMap() } }
            val myVenueReviewsDef = async { runCatching { readMyVenueReviews() }.getOrElse { emptyMap() } }
            // D-179: AI tövsiyə RPC (yoxdursa null → zolaq gizlədilir)
            val aiRecommendationsDef = async { runCatching { readAiRecommendations() }.getOrNull() }

            d.copy(
                events = eventsDef.await(), partners = partnersDef.await(),
                offers = offersDef.await(), people = peopleDef.await(),
                myProfile = profileDef.await(),
                joinedEventIds = participationsDef.await().joined,
                pendingEventIds = participationsDef.await().pending,
                savedEventIds = participationsDef.await().saved,
                checkedInEventIds = participationsDef.await().checkedIn,
                hostedEventIds = hostedDef.await(),
                matchIds = matchesDef.await(), blockedIds = blocksDef.await(),
                eventMessages = messagesDef.await().first,
                friendMessagePeople = messagesDef.await().second,
                notifications = notificationsDef.await(), venueXp = venueXpDef.await(),
                xpCard = xpCardDef.await(),
                coupons = couponsDef.await(), reservations = reservationsDef.await(),
                venueReviews = reviewsDef.await(), venueSlots = slotsDef.await(),
                swipedPeople = swipedPeopleDef.await(), friendships = friendshipsDef.await(),
                myVenueReviews = myVenueReviewsDef.await(),
                aiRecommendations = aiRecommendationsDef.await(),
            )
    }

    /** D-187: paralel uşaq job — vahid coroutineScope daxilində (yuxarıda). */

    // ── Tədbirlər ──

    private suspend fun readEvents(
        now: LocalDateTime,
        namesDef: Deferred<Map<String, String>>,
    ): List<QoshulEvent> {
        val c = SupabaseBackend.client ?: return emptyList()
        val rows: List<JsonObject> = c.postgrest.from("events")
            .select(Columns.raw("id,title,category,city,location,location_geo,epoch_day,event_time,event_date,capacity,description,price_azn,age_limit,language,level,format,approval,recurring,tags,image,image_url,media_urls,video_url,host_profile_id,venue_id"))
            .decodeAs()
        // host adları ayrıca profillərdən (D-187: paylaşdırılmış sorğu)
        val hosts = namesDef.await()
        return rows.mapNotNull { it.toEvent(now, hosts[it["host_profile_id"]?.jsonPrimitive?.contentOrNull]) }
    }

    private fun JsonObject.toEvent(now: LocalDateTime, hostName: String? = null): QoshulEvent? = runCatching {        val epochDay = this["epoch_day"]?.jsonPrimitive?.longOrNull?.toInt() ?: return null
        val today = now.toLocalDate().toEpochDay().toInt()
        val date = LocalDate.ofEpochDay(epochDay.toLong())
        val dateLabel = when {
            epochDay == today -> "Bu gün"
            epochDay == today + 1 -> "Sabah"
            else -> "${date.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale("az"))} ${date.dayOfMonth}"
        }
        val geo = this["location_geo"]?.jsonPrimitive?.jsonObject
        val lat = geo?.get("coordinates")?.jsonArray?.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: 0.0
        val lng = geo?.get("coordinates")?.jsonArray?.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: 0.0
        QoshulEvent(
            id = this["id"]!!.jsonPrimitive.content,
            title = this["title"]?.jsonPrimitive?.content ?: "",
            category = this["category"]?.jsonPrimitive?.content ?: "Digər",
            // D-177 (ikinci dalğa): image fallback "friends" SİLİNDİ — boş
            // açar kateqoriyadan törəyir (imageForCategory; DataSource-da)
            image = this["image"]?.jsonPrimitive?.contentOrNull
                ?: az.qoshul.app.core.data.RemoteContent.imageKeyForCategory(
                    this["category"]?.jsonPrimitive?.contentOrNull ?: "",
                ),
            // D-202: istifadəçi tədbir şəkli (events.image_url, 0010)
            imageUrl = this["image_url"]?.jsonPrimitive?.contentOrNull ?: "",
            city = this["city"]?.jsonPrimitive?.content ?: "",
            location = this["location"]?.jsonPrimitive?.content ?: "",
            lat = lat, lng = lng, distance = 0.0,
            time = this["event_time"]?.jsonPrimitive?.content ?: "",
            date = dateLabel,
            epochDay = epochDay,
            past = epochDay < today,
            capacity = this["capacity"]?.jsonPrimitive?.intOrNull ?: 8,
            participants = 0, // iştirakçı sayı event_participants-dan gəlir (applyServerData)
            host = hostName ?: "",
            description = this["description"]?.jsonPrimitive?.content ?: "",
            price = this["price_azn"]?.jsonPrimitive?.intOrNull,
            ageLimit = this["age_limit"]?.jsonPrimitive?.contentOrNull,
            language = this["language"]?.jsonPrimitive?.contentOrNull,
            level = this["level"]?.jsonPrimitive?.contentOrNull,
            format = this["format"]?.jsonPrimitive?.content ?: "Oflayn",
            approval = this["approval"]?.jsonPrimitive?.booleanOrNull ?: false,
            recurring = this["recurring"]?.jsonPrimitive?.content ?: "Bir dəfəlik",
            tags = this["tags"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
            venueId = this["venue_id"]?.jsonPrimitive?.contentOrNull,
            // V2 (Addım 1): media karusel — photo_urls patterni ilə eyni
            // hostile-parse (qeyri-string elementlər SKIP)
            mediaUrls = runCatching {
                (this["media_urls"] as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { e ->
                        (e as? kotlinx.serialization.json.JsonPrimitive)
                            ?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
                    }
                    ?: emptyList()
            }.getOrDefault(emptyList()),
            videoUrl = this["video_url"]?.jsonPrimitive?.contentOrNull ?: "",
            durationMinutes = this["duration_minutes"]?.jsonPrimitive?.intOrNull ?: 60,
            participantAvatars = runCatching {
                (this["participant_avatars"] as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { el ->
                        val o = el as? JsonObject ?: return@mapNotNull null
                        az.qoshul.app.core.model.TourParticipantAvatar(
                            id = o["id"]?.jsonPrimitive?.contentOrNull ?: "",
                            name = o["name"]?.jsonPrimitive?.contentOrNull ?: "",
                            avatar = o["avatar"]?.jsonPrimitive?.contentOrNull ?: "",
                        )
                    } ?: emptyList()
            }.getOrDefault(emptyList()),
        )
    }.getOrNull()


    // ── Məkanlar ──

    private suspend fun readPartners(): List<Partner> {
        val c = SupabaseBackend.client ?: return emptyList()
        val rows: List<JsonObject> = c.postgrest.from("venues")
            .select(Columns.raw("id,name,category,address,city,deal,hours,image,image_url,price_range,auto_accept,rating,reviews_count,open_from,open_to,discount_percent,photo_urls,location,xp_per_azn,max_discount_percent,min_bill_azn"))
            .decodeAs()
        return rows.mapNotNull { it.toPartner() }
    }

    private fun JsonObject.toPartner(): Partner? = runCatching {
        val geo = this["location"]?.jsonPrimitive?.jsonObject
        val lng = geo?.get("coordinates")?.jsonArray?.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: 0.0
        val lat = geo?.get("coordinates")?.jsonArray?.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: 0.0
        // D-177: imageUrl = venues.image_url (NULL → kateqoriya ikonlu placeholder)
        val imageUrl = this["image_url"]?.jsonPrimitive?.contentOrNull
        // D-205: qalereya — photo_urls jsonb (string massiv; hostile-parse:
        // qeyri-string elementlər SKIP, boş → emptyList)
        val photoUrls = runCatching {
            (this["photo_urls"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { e ->
                    (e as? kotlinx.serialization.json.JsonPrimitive)
                        ?.takeIf { it.isString }?.contentOrNull?.takeIf { it.isNotBlank() }
                }
                ?: emptyList()
        }.getOrDefault(emptyList())
        Partner(
            id = this["id"]!!.jsonPrimitive.content,
            name = this["name"]?.jsonPrimitive?.content ?: "",
            category = this["category"]?.jsonPrimitive?.content ?: "",
            address = this["address"]?.jsonPrimitive?.content ?: "",
            city = this["city"]?.jsonPrimitive?.content ?: "",
            deal = this["deal"]?.jsonPrimitive?.contentOrNull,
            hours = this["hours"]?.jsonPrimitive?.content ?: "",
            // D-177: paket açarı boş olanda brendə düşmür — kateqoriya
            // ikonlu placeholder (imageForCategory) UI-da həll olunur
            image = this["image"]?.jsonPrimitive?.content ?: "",
            imageUrl = imageUrl,
            photoUrls = photoUrls,
            lat = lat, lng = lng,
            priceRange = this["price_range"]?.jsonPrimitive?.content ?: "₼₼",
            autoAccept = this["auto_accept"]?.jsonPrimitive?.booleanOrNull ?: true,
            rating = this["rating"]?.jsonPrimitive?.doubleOrNull ?: 4.5,
            reviewsCount = this["reviews_count"]?.jsonPrimitive?.intOrNull ?: 0,
            openFrom = this["open_from"]?.jsonPrimitive?.intOrNull ?: 9,
            openTo = this["open_to"]?.jsonPrimitive?.intOrNull ?: 22,
            discountPercent = this["discount_percent"]?.jsonPrimitive?.intOrNull ?: 0,
            // Loop 17: XP konfiqurasiyası serverdən (venues.* — 0001 sxemi)
            xpPerAzn = this["xp_per_azn"]?.jsonPrimitive?.intOrNull ?: 20,
            maxDiscountPercent = this["max_discount_percent"]?.jsonPrimitive?.intOrNull ?: 25,
            minBillAzn = this["min_bill_azn"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }.getOrNull()

    // ── Təkliflər ──

    private suspend fun readOffers(): List<CouponOffer> {
        val c = SupabaseBackend.client ?: return emptyList()
        val rows: List<JsonObject> = c.postgrest.from("coupons_offers")
            .select(Columns.raw("id,venue_id,label,percent,fixed_azn,min_rank_index,xp_price,validity_days,auto_by_level"))
            .decodeAs()
        return rows.mapNotNull { o ->
            runCatching {
                CouponOffer(
                    id = o["id"]!!.jsonPrimitive.content,
                    venueId = o["venue_id"]?.jsonPrimitive?.content ?: "",
                    venueName = "", // AppEngine applyServerData-da partner adı ilə doldurulur
                    label = o["label"]?.jsonPrimitive?.content ?: "",
                    percent = o["percent"]?.jsonPrimitive?.intOrNull ?: 0,
                    fixedAzn = o["fixed_azn"]?.jsonPrimitive?.intOrNull ?: 0,
                    minRankIndex = o["min_rank_index"]?.jsonPrimitive?.intOrNull ?: 0,
                    xpPrice = o["xp_price"]?.jsonPrimitive?.intOrNull ?: 0,
                    validityDays = o["validity_days"]?.jsonPrimitive?.intOrNull ?: 14,
                    autoByLevel = o["auto_by_level"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            }.getOrNull()
        }
    }

    // ── İnsanlar (matç kandidatları + dostlar) ──

    private suspend fun readPeople(): List<Person> {
        val c = SupabaseBackend.client ?: return emptyList()
        // V0.104.2 (0038): last_seen_min YENİ sütundur — produksiya DB hələ
        // 0038-ə miqrasiya olunmayıbsa görünüşdə bu sütun yoxdur və PostgREST
        // sorğusu 400/qeyri-mümkün olur. GERİ UYUMLUQ: ilkin sorğu xəta
        // versə KÖHNƏ sütun dəsti ilə təkrarlanır (lastSeenMin = null →
        // „onlayn“ filtri heç kəsi göstərmir — zərif dəyişmə, crash YOX).
        val base = "id,first_name,last_name,city,status,university,work_field,goals,xp,map_lat,map_lng,cover_image_key,intent_badge"
        val rows: List<JsonObject> = runCatching<List<JsonObject>> {
            c.postgrest.from("profile_cards")
                .select(Columns.raw("$base,last_seen_min"))
                .decodeAs()
        }.getOrElse {
            c.postgrest.from("profile_cards")
                .select(Columns.raw(base))
                .decodeAs<List<JsonObject>>()
        }
        return rows.mapNotNull { p ->
            runCatching {
                val id = p["id"]!!.jsonPrimitive.content
                // D-180: xəritə pini üçün REAL (yuvarlaqlaşdırılmış ~1.1km)
                // koordinat — 0013 profile_cards.map_lat/map_lng. Yoxdursa /
                // OFF-dursa (0,0) → MapScreen null-island filtri süzür
                // (əvvəl: hamı üçün sabit Bakı default — pinlər üst-üstə).
                val mapLat = p["map_lat"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                val mapLng = p["map_lng"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                // D-187: cover açarı (uzun şəkil) — kart üzünün fonu
                val cover = p["cover_image_key"]?.jsonPrimitive?.contentOrNull ?: ""
                Person(
                    id = id,
                    mapLat = mapLat,
                    mapLng = mapLng,
                    // V0.104.2 (0038): onlaynlıq — dəqiqə; OFF/hər hansı səbəbdən
                    // NULL → „məlum deyil“ (onlayn deyil kimi süzülür)
                    lastSeenMin = p["last_seen_min"]?.jsonPrimitive?.intOrNull,
                    firstName = p["first_name"]?.jsonPrimitive?.content ?: "",
                    lastName = p["last_name"]?.jsonPrimitive?.content ?: "",
                    username = p["username"]?.jsonPrimitive?.contentOrNull ?: "",
                    // D-177 (ikinci dalğa): sabit "friends" fallback SİLİNDİ —
                    // profil şəkli yoxdursa boş açar default avatara düşür
                    // (imagePaint-in else qolu — brend şəkil, kateqoriya deyil)
                    image = cover.ifBlank { "" },
                    city = p["city"]?.jsonPrimitive?.content ?: "",
                    status = p["status"]?.jsonPrimitive?.content ?: "other",
                    org = p["university"]?.jsonPrimitive?.contentOrNull
                        ?: p["work_field"]?.jsonPrimitive?.contentOrNull ?: "",
                    interest = p["goals"]?.jsonArray?.joinToString(" · ") { it.jsonPrimitive.content } ?: "",
                    match = 0, // 0046: saxta 50% SİLİNDİ (M3 real skoru gələndə doldurulacaq)
                    reason = "",
                    intentBadge = p["intent_badge"]?.jsonPrimitive?.contentOrNull ?: "",
                )
            }.getOrNull()
        }
    }

    // ── Mənim profilim ──

    private suspend fun readMyProfile(): MyProfile? {
        val c = SupabaseBackend.client ?: return null
        val uid = SupabaseBackend.currentUserId() ?: return null
        return readOwnProfile(c, uid)
    }

    /**
     * The profile row of the signed-in user [uid]. The read policy of
     * `profiles` also returns the rows of other visible people, so the own row
     * is asked for by its id. Without the filter the first row of that list was
     * used, which belongs to another user for everyone but the first account.
     * The client and the id are parameters so that a test can call this with a
     * client that talks to a local server.
     */
    internal suspend fun readOwnProfile(c: SupabaseClient, uid: String): MyProfile? {
        val rows: List<JsonObject> = c.postgrest.from("profiles")
            .select(Columns.raw("id,first_name,last_name,city,bio,xp,onboarded,photo_count," +
                "gender,status,university,work_field,languages,goals,group_size,budget,availability,photo_urls,cover_image_key," +
                "height_cm,weight_kg,intent_badge,social_links")) {
                filter {
                    eq("id", uid)
                }
                limit(1)
            }
            .decodeAs()
        val p = rows.firstOrNull() ?: return null
        // D-152: maraqlar (user_interests) ayrı cədvəldən oxunur
        val interests: List<String> = emptyList()
        // D-176: avatar açarı photo_urls[0]-dan (set_avatar orada yazır)
        val avatar = p["photo_urls"]?.jsonArray
            ?.firstOrNull()?.jsonPrimitive?.contentOrNull ?: ""
        val profile = runCatching {
            MyProfile(
                id = p["id"]!!.jsonPrimitive.content,
                firstName = p["first_name"]?.jsonPrimitive?.content ?: "",
                lastName = p["last_name"]?.jsonPrimitive?.content ?: "",
                    username = p["username"]?.jsonPrimitive?.contentOrNull ?: "",
                city = p["city"]?.jsonPrimitive?.content ?: "",
                bio = p["bio"]?.jsonPrimitive?.content ?: "",
                xp = p["xp"]?.jsonPrimitive?.intOrNull ?: 0,
                onboarded = p["onboarded"]?.jsonPrimitive?.booleanOrNull ?: false,
                photoCount = p["photo_count"]?.jsonPrimitive?.intOrNull ?: 0,
                gender = p["gender"]?.jsonPrimitive?.contentOrNull ?: "",
                status = p["status"]?.jsonPrimitive?.contentOrNull ?: "",
                university = p["university"]?.jsonPrimitive?.contentOrNull ?: "",
                workField = p["work_field"]?.jsonPrimitive?.contentOrNull ?: "",
                languages = p["languages"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                goals = p["goals"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                groupSize = p["group_size"]?.jsonPrimitive?.contentOrNull ?: "",
                budget = p["budget"]?.jsonPrimitive?.contentOrNull ?: "",
                availability = p["availability"]?.jsonArray
                    ?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                interests = interests,
                avatar = avatar,
                coverImageKey = p["cover_image_key"]?.jsonPrimitive?.contentOrNull ?: "",
                heightCm = p["height_cm"]?.jsonPrimitive?.intOrNull,
                weightKg = p["weight_kg"]?.jsonPrimitive?.intOrNull,
                intentBadge = p["intent_badge"]?.jsonPrimitive?.contentOrNull ?: "",
                socialLinks = parseSocialLinks(p["social_links"]),
            )
        }.getOrNull()
        // maraqlar ayrıca (yalnız profil uğurla oxulanda — əks halda boşdur)
        return profile?.copy(
            interests = runCatching {
                val irows: List<JsonObject> = c.postgrest.from("user_interests")
                    .select(Columns.raw("category_slug")).decodeAs()
                irows.mapNotNull { it["category_slug"]?.jsonPrimitive?.contentOrNull }
            }.getOrElse { emptyList() }
        )
    }

    /** I.2 (D-170): serverdən gələn aktiv XP kartı. */
    data class XpCard(
        val nonce: String, val fallbackCode: String,
        val venueId: String, val expiresAtIso: String,
    )

    private suspend fun readActiveXpCard(): XpCard? {
        val c = SupabaseBackend.client ?: return null
        return runCatching {
            val rows: List<JsonObject> = c.postgrest.from("xp_card_nonces")
                .select(Columns.raw("nonce,fallback_code,venue_id,expires_at")) {
                    filter {
                        eq("used_at", "null")
                        gt("expires_at", "now()")
                    }
                    order("issued_at", Order.DESCENDING)
                    limit(1)
                }.decodeAs()
            rows.firstOrNull()?.let {
                XpCard(
                    nonce = it["nonce"]?.jsonPrimitive?.contentOrNull ?: return null,
                    fallbackCode = it["fallback_code"]?.jsonPrimitive?.contentOrNull ?: "",
                    venueId = it["venue_id"]?.jsonPrimitive?.contentOrNull ?: "",
                    expiresAtIso = it["expires_at"]?.jsonPrimitive?.contentOrNull ?: "",
                )
            }
        }.getOrNull()
    }

    // ── İştiraklarım ──

    /** D-169: iştirak vəziyyəti — JOINED/PENDING/checkedIn/saved birlikdə. */
    data class Participation(
        val joined: Set<String>, val pending: Set<String>,
        val checkedIn: Set<String>, val saved: Set<String>,
    )

    private suspend fun readParticipations(): Participation {
        val c = SupabaseBackend.client ?: return Participation(emptySet(), emptySet(), emptySet(), emptySet())
        val rows: List<JsonObject> = c.postgrest.from("event_participants")
            .select(Columns.raw("event_id,status,checked_in_at"))
            .decodeAs()
        val joined = mutableSetOf<String>()
        val pending = mutableSetOf<String>()
        val checkedIn = mutableSetOf<String>()
        for (r in rows) {
            val ev = r["event_id"]?.jsonPrimitive?.contentOrNull ?: continue
            when (r["status"]?.jsonPrimitive?.contentOrNull) {
                "JOINED" -> joined.add(ev)
                "PENDING" -> pending.add(ev)  // D-169: approval gözləyənlər ayrıca
                // LEFT iştirak siyahısına düşmür (tarixçə yalnız serverdə)
            }
            if (r["checked_in_at"]?.jsonPrimitive?.contentOrNull != null) checkedIn.add(ev)
        }
        // D-169: saxlanılanlar ayrı cədvəldən (0009) — köhnə "SAVED" status
        // heç vaxt yazılmırdı; saved_events RLS ilə yalnız sahibi oxuyur.
        // (Ayrı suspend funksiya — runCatching+decodeAs inline tip çıxarışı
        // K2-də pozulurdu: "Cannot infer type for R")
        val saved = readSavedEventIds()
        return Participation(joined, pending, checkedIn, saved)
    }

    /** D-169: saved_events cədvərindən istifadəçinin saxladığı tədbirlər. */
    private suspend fun readSavedEventIds(): Set<String> {
        val c = SupabaseBackend.client ?: return emptySet()
        return runCatching {
            val rows: List<JsonObject> = c.postgrest.from("saved_events")
                .select(Columns.raw("event_id")).decodeAs()
            rows.mapNotNull { it["event_id"]?.jsonPrimitive?.contentOrNull }.toSet()
        }.getOrDefault(emptySet())
    }

    private suspend fun readHostedEventIds(): Set<String> {
        val c = SupabaseBackend.client ?: return emptySet()
        val rows: List<JsonObject> = c.postgrest.from("events")
            .select(Columns.raw("id")) {
                filter { eq("host_profile_id", "me()") }
            }.decodeAs()
        return rows.mapNotNull { it["id"]?.jsonPrimitive?.contentOrNull }.toSet()
    }

    // ── Matçlarım ──

    private suspend fun readMatches(
        profileDef: Deferred<MyProfile?>,
    ): Set<String> {
        val c = SupabaseBackend.client ?: return emptySet()
        val rows: List<JsonObject> = c.postgrest.from("matches")
            .select(Columns.raw("a_id,b_id")).decodeAs()
        val me = profileDef.await()?.id
        return rows.mapNotNull { m ->
            val a = m["a_id"]?.jsonPrimitive?.contentOrNull
            val b = m["b_id"]?.jsonPrimitive?.contentOrNull
            when (me) {
                a -> b; b -> a; else -> null
            }
        }.toSet()
    }

    // ── Bloklarımm ──

    private suspend fun readBlocks(): Set<String> {
        val c = SupabaseBackend.client ?: return emptySet()
        val rows: List<JsonObject> = c.postgrest.from("blocks")
            .select(Columns.raw("blocked_id")).decodeAs()
        return rows.mapNotNull { it["blocked_id"]?.jsonPrimitive?.contentOrNull }.toSet()
    }

    // ── Mesajlarım (hadisə + şəxsi) ──

    private suspend fun readMessages(
        namesDef: Deferred<Map<String, String>>,
        profileDef: Deferred<MyProfile?>,
    ): Pair<Map<String, List<ChatMessage>>, Map<String, List<ChatMessage>>> {
        val c = SupabaseBackend.client ?: return emptyMap<String, List<ChatMessage>>() to emptyMap<String, List<ChatMessage>>()
        val me = profileDef.await() ?: return emptyMap<String, List<ChatMessage>>() to emptyMap<String, List<ChatMessage>>()
        val senderNames = namesDef.await()
        val rows: List<JsonObject> = c.postgrest.from("messages")
            .select(Columns.raw("id,kind,event_id,sender_id,recipient_id,body,created_at")) {
                order("created_at", Order.ASCENDING)
            }
            .decodeAs()
        val eventMsgs = mutableMapOf<String, MutableList<ChatMessage>>()
        val friendMsgs = mutableMapOf<String, MutableList<ChatMessage>>()
        for (r in rows) {
            // Loop 21 (çökmə qoruması): safe cast — xarab sətir yalnız özü
            // drop olur (atıcı jsonPrimitive istisnası bütün axını öldürürdü)
            fun f(k: String): String? =
                (r[k] as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
            val body = f("body") ?: continue
            val senderId = f("sender_id")
            val senderName = senderNames[senderId] ?: "İstifadəçi"
            val mine = senderId == me.id
            val kind = f("kind") ?: continue
            if (kind == "EVENT") {
                val ev = f("event_id") ?: continue
                eventMsgs.getOrPut(ev) { mutableListOf() }.add(ChatMessage(senderName, body, mine))
            } else {
                val other = if (mine) f("recipient_id") ?: continue
                else senderId ?: continue
                friendMsgs.getOrPut(other) { mutableListOf() }.add(ChatMessage(senderName, body, mine))
            }
        }
        return eventMsgs to friendMsgs
    }

    // ── Bildirişlər ──

    /** Sender adları — mesaj oxunan zaman doldurulur (bir sorğu). */
    private suspend fun readPeopleNames(): Map<String, String> {
        val c = SupabaseBackend.client ?: return emptyMap()
        val rows: List<JsonObject> = c.postgrest.from("profiles")
            .select(Columns.raw("id,first_name,last_name")).decodeAs()
        return rows.mapNotNull { p ->
            val id = p["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val fn = p["first_name"]?.jsonPrimitive?.contentOrNull ?: ""
            val ln = p["last_name"]?.jsonPrimitive?.contentOrNull ?: ""
            id to "$fn $ln".trim()
        }.toMap()
    }

    // ── Bildirişlər ──

    private suspend fun readNotifications(): List<AppNotification> {
        val c = SupabaseBackend.client ?: return emptyList()
        val rows: List<JsonObject> = c.postgrest.from("notifications")
            .select(Columns.raw("id,notif_type,title,body,read,created_at")) {
                order("created_at", Order.DESCENDING)
                limit(50)
            }
            .decodeAs()
        return rows.mapNotNull { n ->
            runCatching {
                AppNotification(
                    id = n["id"]!!.jsonPrimitive.content,
                    type = runCatching {
                        NotifType.valueOf(n["notif_type"]?.jsonPrimitive?.content ?: "MARKETING")
                    }.getOrElse { NotifType.MARKETING },
                    title = n["title"]?.jsonPrimitive?.content ?: "",
                    body = n["body"]?.jsonPrimitive?.content ?: "",
                    at = LocalDateTime.parse(n["created_at"]?.jsonPrimitive?.content?.substringBefore("+") ?: "", DATE_FMT),
                    read = n["read"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            }.getOrNull()
        }
    }

    // ── Venue XP hesablarım ──

    private suspend fun readVenueXp(
        partnersDef: Deferred<List<Partner>>,
    ): Map<String, VenueXpAccount> {
        val c = SupabaseBackend.client ?: return emptyMap()
        val rows: List<JsonObject> = c.postgrest.from("venue_xp_accounts")
            .select(Columns.raw("venue_id,balance")).decodeAs()
        // konfiqurasiya (xp_per_azn və s.) venues cədvəlindən gəlir
        // (D-187: paylaşdırılmış sorğu — 2-ci dəfə fetch YOX).
        // Loop 17: partner axtarışı O(V×P) firstOrNull əvəzinə xəritə (O(V+P)).
        val venues = partnersDef.await()
        val venueById = HashMap<String, Partner>(venues.size)
        for (v in venues) venueById[v.id] = v
        return rows.mapNotNull { r ->
            val vid = r["venue_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val balance = r["balance"]?.jsonPrimitive?.intOrNull ?: 0
            val v = venueById[vid]
            vid to VenueXpAccount(
                venueId = vid,
                venueName = v?.name ?: vid,
                balance = balance,
                config = v?.let {
                    VenueXpConfig(
                        xpPerAzn = it.xpPerAzn,
                        maxDiscountPercent = it.maxDiscountPercent,
                        minBillAzn = it.minBillAzn,
                    )
                } ?: VenueXpConfig(xpPerAzn = 20, maxDiscountPercent = 25, minBillAzn = 0),
            )
        }.toMap()
    }

    // ── Kuponlarım ──

    private suspend fun readCoupons(now: LocalDateTime): List<UserCoupon> {
        val c = SupabaseBackend.client ?: return emptyList()
        val rows: List<JsonObject> = c.postgrest.from("user_coupons")
            .select(Columns.raw("id,offer_id,code,venue_id,venue_name,label,status,expires_at,purchased_at,used_at"))
            .decodeAs()
        return rows.mapNotNull { u ->
            runCatching {
                UserCoupon(
                    id = u["id"]!!.jsonPrimitive.content,
                    offerId = u["offer_id"]?.jsonPrimitive?.content ?: "",
                    code = u["code"]?.jsonPrimitive?.content ?: "",
                    venueId = u["venue_id"]?.jsonPrimitive?.content ?: "",
                    venueName = u["venue_name"]?.jsonPrimitive?.content ?: "",
                    label = u["label"]?.jsonPrimitive?.content ?: "",
                    expiresAt = LocalDateTime.parse(
                        u["expires_at"]?.jsonPrimitive?.content?.substringBefore("+") ?: "", DATE_FMT),
                    purchasedAt = now,
                    used = u["status"]?.jsonPrimitive?.content == "USED",
                )
            }.getOrNull()
        }
    }

    // ── Rezervlərim ──

    private suspend fun readReservations(): List<Reservation> {
        val c = SupabaseBackend.client ?: return emptyList()
        val rows: List<JsonObject> = c.postgrest.from("reservations")
            .select(Columns.raw("id,venue_id,venue_name,venue_image,resv_date,resv_time,party,note,qr_code,status,created_at")) {
                order("created_at", Order.DESCENDING)
            }
            .decodeAs()
        return rows.mapNotNull { r ->
            runCatching {
                Reservation(
                    id = r["id"]!!.jsonPrimitive.content,
                    venueId = r["venue_id"]?.jsonPrimitive?.content ?: "",
                    venueName = r["venue_name"]?.jsonPrimitive?.content ?: "",
                    venueImage = r["venue_image"]?.jsonPrimitive?.content ?: "",
                    date = r["resv_date"]?.jsonPrimitive?.content ?: "",
                    time = r["resv_time"]?.jsonPrimitive?.content ?: "",
                    party = r["party"]?.jsonPrimitive?.intOrNull ?: 1,
                    note = r["note"]?.jsonPrimitive?.content ?: "",
                    couponCode = null,
                    qrCode = r["qr_code"]?.jsonPrimitive?.content ?: "",
                    createdAt = LocalDateTime.now(),
                    status = runCatching {
                        ResvStatus.valueOf(r["status"]?.jsonPrimitive?.content ?: "PENDING")
                    }.getOrElse { ResvStatus.PENDING },
                )
            }.getOrNull()
        }
    }

    // ── Məkan rəyləri ──

    private suspend fun readVenueReviews(): Map<String, List<VenueReview>> {
        val c = SupabaseBackend.client ?: return emptyMap()
        // D-187 BUG DÜZƏLİŞİ: əvvəl venue_reviews cədvərindən author_name/body
        // oxunurdu — bu sütunlar orada YOXDUR (author_id/text). Rəylər heç vaxt
        // yüklənmirdi. İndi: venue_reviews_public görünüşü (0017) — author_name
        // profillərdən birləşdirilir, APPROVED status filtri görünüşdədir.
        val rows: List<JsonObject> = c.postgrest.from("venue_reviews_public")
            .select(Columns.raw("venue_id,author_name,stars,body,status"))
            .decodeAs()
        return rows.filter { it["status"]?.jsonPrimitive?.contentOrNull == "APPROVED" }
            .groupBy(
                { it["venue_id"]?.jsonPrimitive?.contentOrNull ?: "" },
                {
                    VenueReview(
                        author = it["author_name"]?.jsonPrimitive?.contentOrNull ?: "",
                        stars = it["stars"]?.jsonPrimitive?.intOrNull ?: 5,
                        text = it["body"]?.jsonPrimitive?.contentOrNull ?: "",
                    )
                },
            )
    }

    // ── Rezerv slotları ──

    private suspend fun readVenueSlots(): Map<String, List<String>> {
        val c = SupabaseBackend.client ?: return emptyMap()
        val rows: List<JsonObject> = c.postgrest.from("venue_slots")
            .select(Columns.raw("venue_id,slot_time,capacity"))
            .decodeAs()
        return rows.groupBy(
            { it["venue_id"]?.jsonPrimitive?.contentOrNull ?: "" },
            { it["slot_time"]?.jsonPrimitive?.contentOrNull ?: "" },
        ).mapValues { it.value.sorted() }
    }

    // ── D-176: keçirilmiş kartlar (swipes) — restart-da itmir ──

    /**
     * Mənim swipe hərəkətlərim (read_swipe RPC — həm LIKE, həm PASS).
     * Qaytarılan map: personId → interested. Boş = heç bir kart keçilməyib.
     */
    private suspend fun readSwipedPeople(): Map<String, Boolean> {
        val c = SupabaseBackend.client ?: return emptyMap()
        return runCatching {
            val rows: List<JsonObject> = decodeRows(rpcRead("read_swipes"))
            rows.mapNotNull { r ->
                val id = r["person_id"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                val interested = r["interested"]?.jsonPrimitive?.booleanOrNull ?: false
                id to interested
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    // ── D-176: dostluqlar (friendships) — serverdən bərpa ──

    /**
     * Dostluq vəziyyətləri: personId → status („sent“ = mən sorğu göndərmişəm
     * PENDING; „accepted“ = qəbul olunub). DECLINED göstərilmir (sanki yoxdur).
     */
    private suspend fun readFriendships(
        profileDef: Deferred<MyProfile?>,
    ): Map<String, String> {
        val c = SupabaseBackend.client ?: return emptyMap()
        return runCatching {
            val rows: List<JsonObject> = c.postgrest.from("friendships")
                .select(Columns.raw("requester_id,addressee_id,status")).decodeAs()
            val me = profileDef.await()?.id
            if (me == null) return@runCatching emptyMap()
            rows.mapNotNull { f ->
                val requester = f["requester_id"]?.jsonPrimitive?.contentOrNull
                val addressee = f["addressee_id"]?.jsonPrimitive?.contentOrNull
                val status = f["status"]?.jsonPrimitive?.contentOrNull
                when {
                    requester == me && status == "PENDING" ->
                        (addressee ?: return@mapNotNull null) to "sent"
                    requester == me && status == "ACCEPTED" ->
                        (addressee ?: return@mapNotNull null) to "accepted"
                    addressee == me && status == "ACCEPTED" ->
                        (requester ?: return@mapNotNull null) to "accepted"
                    addressee == me && status == "PENDING" ->
                        // mənə gələn sorğu — „incoming“ (UI cavab düymələri göstərir)
                        (requester ?: return@mapNotNull null) to "incoming"
                    else -> null
                }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    // ── D-178: öz məkan rəylərim (bir məkana bir rəy) ──

    /** venueId → rəy yazıbmı (istənilən statusda). Dialoq birdəfəlik açılır. */
    private suspend fun readMyVenueReviews(): Map<String, Boolean> {
        val c = SupabaseBackend.client ?: return emptyMap()
        return runCatching {
            val rows: List<JsonObject> = c.postgrest.from("venue_reviews")
                .select(Columns.raw("venue_id")).decodeAs()
            rows.mapNotNull { it["venue_id"]?.jsonPrimitive?.contentOrNull }
                .associateWith { true }
        }.getOrDefault(emptyMap())
    }

    // ── D-179: AI tövsiyə skorları — recommend_events RPC ──

    /**
     * Server skorları: eventId → score (2 = maraq uyğunluğu, 1 = yer qalığı).
     * RPC mövcud deyilsə və ya xəta verərsə NULL qayıdır → „AI seçimi“
     * zolağı GİZLƏDİLİR (klient tərəfli fallback skor YOXDUR).
     */
    private suspend fun readAiRecommendations(): Map<String, Int>? {
        val c = SupabaseBackend.client ?: return null
        return runCatching {
            val rows: List<JsonObject> = decodeRows(rpcRead("recommend_events"))
            rows.mapNotNull { r ->
                val id = r["event_id"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapNotNull null
                val score = r["score"]?.jsonPrimitive?.intOrNull ?: 0
                id to score
            }.toMap()
        }.getOrNull()
    }

    // ═══ Loop 31 (sahib direktivi 2026-12-04): ÇAT V2 + TARİXÇƏ +
    // REFERAL + ANALİTİKA oxunuşları — hamısı hostile-parse qoruməlidir
    // (xəta → boş siyahı, çökmə YOX). ═══

    /** Çat V2 — mənim söhbət siyahım (chat_conversations RPC). */
    suspend fun readConversations(): List<az.qoshul.app.core.model.ChatConversation> {
        val c = SupabaseBackend.client ?: return emptyList()
        return runCatching {
            val rows: List<JsonObject> = decodeRows(rpcRead("chat_conversations"))
            rows.mapNotNull { r ->
                fun f(k: String): String = r[k]?.jsonPrimitive?.contentOrNull ?: ""
                val id = f("id")
                if (id.isBlank()) return@mapNotNull null
                az.qoshul.app.core.model.ChatConversation(
                    id = id,
                    kind = f("kind").ifEmpty { "DM" },
                    title = f("title").ifEmpty { "Söhbət" },
                    avatarUrl = f("avatar_url"),
                    otherId = f("other_id"),
                    eventId = f("event_id").ifBlank { null },
                    groupId = f("group_id").ifBlank { null },
                    lastMessage = f("last_message"),
                    lastMine = r["last_mine"]?.jsonPrimitive?.booleanOrNull ?: false,
                    lastAt = f("last_at"),
                    unread = r["unread"]?.jsonPrimitive?.intOrNull ?: 0,
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Çat V2 — mesaj tarixçəsi kursorla (chat_history RPC, əvvələ). */
    suspend fun readChatHistory(
        conversationId: String,
        before: Long? = null,
        limit: Int = 50,
    ): List<az.qoshul.app.core.model.ChatMsg> {
        val c = SupabaseBackend.client ?: return emptyList()
        return runCatching {
            val rows: List<JsonObject> = decodeRows(
                rpcRead(
                    "chat_history",
                    kotlinx.serialization.json.buildJsonObject {
                        put("p_conversation_id", conversationId)
                        if (before == null) put("p_before", kotlinx.serialization.json.JsonNull)
                        else put("p_before", before)
                        put("p_limit", limit)
                    },
                ),
            )
            rows.mapNotNull { r ->
                val id = r["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                az.qoshul.app.core.model.ChatMsg(
                    id = id,
                    senderId = r["sender_id"]?.jsonPrimitive?.contentOrNull ?: "",
                    senderName = r["sender_name"]?.jsonPrimitive?.contentOrNull ?: "İstifadəçi",
                    body = r["body"]?.jsonPrimitive?.contentOrNull ?: "",
                    mine = r["mine"]?.jsonPrimitive?.booleanOrNull ?: false,
                    createdAt = r["created_at"]?.jsonPrimitive?.contentOrNull ?: "",
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Universal tarixçə — list_activity RPC (kateqoriya filtri ilə). */
    suspend fun readActivity(
        limit: Int = 50,
        before: Long? = null,
        category: String = "",
    ): List<az.qoshul.app.core.model.ActivityEntry> {
        val c = SupabaseBackend.client ?: return emptyList()
        return runCatching {
            val rows: List<JsonObject> = decodeRows(
                rpcRead(
                    "list_activity",
                    kotlinx.serialization.json.buildJsonObject {
                        put("p_limit", limit)
                        if (before == null) put("p_before", kotlinx.serialization.json.JsonNull)
                        else put("p_before", before)
                        put("p_category", category)
                    },
                ),
            )
            rows.mapNotNull { r ->
                val id = r["id"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
                az.qoshul.app.core.model.ActivityEntry(
                    id = id,
                    category = az.qoshul.app.core.model.ActivityCategory.from(
                        r["category"]?.jsonPrimitive?.contentOrNull,
                    ),
                    action = r["action"]?.jsonPrimitive?.contentOrNull ?: "",
                    entityType = r["entityType"]?.jsonPrimitive?.contentOrNull ?: "",
                    entityId = r["entityId"]?.jsonPrimitive?.contentOrNull ?: "",
                    createdAt = r["created_at"]?.jsonPrimitive?.contentOrNull ?: "",
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Referal linklərim + iddiaların tarixçəsi (my_referral_links RPC). */
    suspend fun readReferralLinks(): List<az.qoshul.app.core.model.ReferralLink> {
        val c = SupabaseBackend.client ?: return emptyList()
        return runCatching {
            val rows: List<JsonObject> = decodeRows(rpcRead("my_referral_links"))
            rows.mapNotNull { r ->
                val code = r["code"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val claims = (r["claims"] as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { cl -> cl as? JsonObject }
                    ?.mapNotNull { cl ->
                        val cid = cl["claim_id"]?.jsonPrimitive?.contentOrNull
                            ?: return@mapNotNull null
                        az.qoshul.app.core.model.ReferralClaim(
                            claimId = cid,
                            inviteeName = cl["invitee_name"]?.jsonPrimitive?.contentOrNull ?: "İstifadəçi",
                            status = cl["status"]?.jsonPrimitive?.contentOrNull ?: "PENDING",
                            claimedAt = cl["claimed_at"]?.jsonPrimitive?.contentOrNull ?: "",
                            confirmedAt = cl["confirmed_at"]?.jsonPrimitive?.contentOrNull ?: "",
                        )
                    } ?: emptyList()
                az.qoshul.app.core.model.ReferralLink(
                    id = r["id"]?.jsonPrimitive?.contentOrNull ?: "",
                    code = code,
                    createdAt = r["created_at"]?.jsonPrimitive?.contentOrNull ?: "",
                    claims = claims,
                )
            }
        }.getOrDefault(emptyList())
    }

    /** Ləğv edilmiş insanlar tarixçəsi (read_pass_history RPC). */
    suspend fun readPassHistory(): List<az.qoshul.app.core.model.PassedPerson> {
        val c = SupabaseBackend.client ?: return emptyList()
        return runCatching {
            val rows: List<JsonObject> = decodeRows(rpcRead("read_pass_history"))
            rows.mapNotNull { r ->
                val pid = r["person_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                az.qoshul.app.core.model.PassedPerson(
                    personId = pid,
                    name = r["name"]?.jsonPrimitive?.contentOrNull ?: "İstifadəçi",
                    city = r["city"]?.jsonPrimitive?.contentOrNull ?: "",
                    photoUrl = r["photo_url"]?.jsonPrimitive?.contentOrNull ?: "",
                    passedAt = r["passed_at"]?.jsonPrimitive?.contentOrNull ?: "",
                )
            }
        }.getOrDefault(emptyList())
    }
}


// ═══ Loop 62 (sahib inventarı: „QoshulApi-ya Reader/ChatBackend keçidi“):
// bütün RPC oxuları QOSHUL API vahid qatından keçir — 15 s timeout (P0.3),
// idempotent retry, typed xətalar. İctimai API-lər dəyişmir (QoshulApi
// planının mətninə uyğun). Legacy `.from(...)` oxuları (fallback yolu)
// toxunulmadı — onlar loadAllLegacy-nin bir hissəsidir. ═══

/** QoshulApi oxu RPC — xəta → null (kallerin mövcud null-idarəsi işləyir). */
private suspend fun rpcRead(
    fn: String,
    params: kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.buildJsonObject { },
): kotlinx.serialization.json.JsonElement? =
    az.qoshul.app.core.backend.QoshulApi.rpc(fn, params, idempotent = true).getOrNull()

/** JsonElement → List<JsonObject> (hostile-parse: massiv / data-lı obyekt / başqa → boş). */
private fun decodeRows(
    el: kotlinx.serialization.json.JsonElement?,
): List<kotlinx.serialization.json.JsonObject> = when (el) {
    is kotlinx.serialization.json.JsonArray ->
        el.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
    is kotlinx.serialization.json.JsonObject ->
        (el["data"] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { it as? kotlinx.serialization.json.JsonObject }
            ?: emptyList()
    else -> emptyList()
}
