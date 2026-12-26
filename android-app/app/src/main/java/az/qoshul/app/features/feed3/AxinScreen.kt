package az.qoshul.app.features.feed3

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Storefront
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.PersonMiniCard
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.SectionLink
import az.qoshul.app.core.ui.VenueMiniCard
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.glass.glassCard
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.RemoteImages
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.V2Brand
import az.qoshul.app.core.v3.FeedPost
import az.qoshul.app.core.v3.FeedRepository
import az.qoshul.app.core.v3.SnapStory
import java.time.Duration
import java.time.Instant

/**
 * V3 AXIN — Instagram/TikTok modeli ilə SIFIRDAN yaradılmış əsas səth
 * (docs/V3_ARCHITECTURE.md §C Faza 1; istifadəçi direktivi: „hərşeyi
 * sıfırdan yarat, IG/TikTok məntiqi ilə“).
 *
 *  • STORIES BAR: öz snap-ların birinci (+ düyməsi), göndərənə görə
 *    qruplanmış halqalar; görünməmiş → brend qradiyent, görünmüş → boz.
 *  • SONSUZ FEED: cursor pagination (feed_page, 0042) — scroll sona
 *    yaxınlaşdıqca növbəti səhifə avtomatik gəlir.
 *  • OPTİMİSTİK LIKE: double-tap → ürək partlayışı + ani bəyənmə;
 *    server xətası geri qaytarır (repository zəmanəti).
 *  • OFFLINE-FIRST: keş — offline-da əvvəlki axın + status zolağı.
 */
@Composable
fun AxinScreen(
    nav: NavState,
    // Loop 63: dar engine-lər (əvvəl vahid AppEngine; nullable — köhnə UI testləri üçün)
    people: az.qoshul.app.core.engine.PeopleEngine? = null,
    venue: az.qoshul.app.core.engine.VenueEngine? = null,
    ecosystem: az.qoshul.app.core.engine.EcosystemEngine? = null,
    /** Axtarış — AppShell-də hoist olunur; V0.103-dən etibarən nəticələr
     *  Axın DAXİLİNDƏ göstərilir (köhnə Kəşfə yönləndirmə ləğv). */
    search: String = "",
    onSearchChange: (String) -> Unit = {},
    /** Axtarış nəticəsindəki insana toxunuş → söhbət açılır (IG DM dili). */
    onOpenChatWith: (personId: String, name: String) -> Unit = { _, _ -> },
) {
    // V0.99 CI dərs: düz createComposeRule() mühitində ViewModelStoreOwner
    // YOXDUR — viewModel() orada IllegalStateException atır (34 shell
    // testi düşdü). KONTROLLER QƏRARI: owner var → ViewModel (MVVM);
    // yoxdursa → adapter (EYNİ V3Graph.repo, vahid həqiqət mənbəyi).
    val ctrl: FeedController =
        if (androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current != null) {
            viewModel<FeedViewModel>()
        } else {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            val repo = remember { az.qoshul.app.core.v3.V3Graph.repo }
            remember { FeedControllerAdapter(repo, scope) }
        }
    val st by ctrl.state.collectAsStateWithLifecycle()
    var storyOpen by remember { mutableStateOf<Int?>(null) }
    var commentsFor by remember { mutableStateOf<FeedPost?>(null) }
    // V0.102 (Faza 4): stories „+“ → CANLI SnapCameraSheet (əvvəl ölü
    // bəzək idi — V2 Addım 4 kamerası Axından artıq real yol açılır)
    var snapCameraOpen by remember { mutableStateOf(false) }
    // V0.103 (Faza 5): V3 AXIN AXTARIŞI — debounce 400ms; nəticələr Axın
    // daxilində (insanlar + postlar; köhnə Kəşfə yönləndirmə YOX)
    var results by remember {
        mutableStateOf(az.qoshul.app.core.v3.V3SearchResult())
    }
    var searchBusy by remember { mutableStateOf(false) }
    LaunchedEffect(search) {
        if (search.trim().length < 2) {
            results = az.qoshul.app.core.v3.V3SearchResult()
            searchBusy = false
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(400)
        searchBusy = true
        ctrl.search(search) { r ->
            results = r
            searchBusy = false
        }
    }

    // sonsuz scroll: son PAGE_TRIGGER elementə yaxınlaşınca növbəti səhifə
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) to info.totalItemsCount
        }.collect { (last, total) ->
            if (total > 2 && last >= total - FeedRepository.PAGE_TRIGGER) ctrl.loadNext()
        }
    }

    // ══ §2 (Green Campus spec): əvvəlki Ana səhifə bölmələri üçün data —
    // composable body-də hesablanır (LazyListScope non-composabledır). ══
    val eng = people
    val homeEst = if (eng != null) eng.state.collectAsStateWithLifecycle() else null
    val homeVenues = remember(homeEst?.value?.city, homeEst?.value?.version) {
        val est = homeEst?.value
        if (eng == null || est == null) emptyList()
        else venue?.partners?.filter { v -> est.city.isBlank() || v.city == est.city } ?: emptyList()
    }
    val homeOffersByVenue = remember(homeEst?.value?.version) {
        if (eng == null || venue == null) emptyMap() else venue.visibleOffers.groupBy { it.venueId }
    }
    // Loop 80 (warning=0): eng/people burada non-null sübutu (composer
    // üstündə ?: null-check ölü filial idi) — sadələşdirildi.
    val homePeople = remember(homeEst?.value?.version) {
        people?.matchCandidates ?: emptyList()
    }

    Column(Modifier.fillMaxSize().background(Q.background)) {
        // QƏSDƏN başlıq YOXDUR: AppShell-in Ana-menyu başlığı (salamlaşma +
        // Yarat + zəng) bu tab-ın ÜSTÜNDƏ dayanır — ikili başlıq dili
        // aradan qaldırıldı (V0.99 CI dərsi: Yarat axını shell-dədir).
        // AXtarış: Axının ilk elementi — yazılanda köhnə Kəşfə keçid.
        az.qoshul.app.core.ui.SearchBarField(
            value = search,
            onValueChange = onSearchChange,
            hint = "Məkan, insan və ya şəhər axtar...",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        PullToRefreshBox(
            isRefreshing = st.refreshing,
            onRefresh = { ctrl.refresh() },
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 132.dp),
            ) {
                if (search.trim().length >= 2) {
                    // ── V3 AXTARIŞ REJİMİ (insanlar + postlar; IG dili) ──
                    item(key = "search-status") {
                        Text(
                            if (searchBusy) "Axtarılır…"
                            else "${results.people.size} insan · ${results.posts.size} post",
                            style = T.label,
                            color = Q.mutedFg,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                    if (!searchBusy && results.people.isEmpty() && results.posts.isEmpty()) {
                        item(key = "search-empty") {
                            Text(
                                "Heç nə tapılmadı — başqa söz ilə axtar",
                                style = T.subtitle,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                    results.people.forEach { person ->
                        item(key = "person-" + person.id) {
                            PersonResultRow(
                                person,
                                onOpen = { onOpenChatWith(person.id, person.fullName) },
                            )
                        }
                    }
                    results.posts.forEach { post ->
                        item(key = "spost-" + post.id) {
                            PostCard(
                                post = post,
                                onLike = { ctrl.toggleLike(post.id) },
                                onBookmark = { ctrl.toggleBookmark(post.id) },
                                onComment = { commentsFor = post },
                            )
                        }
                    }
                    item(key = "search-tail") {
                        androidx.compose.foundation.layout.Spacer(Modifier.height(40.dp))
                    }
                } else if (st.stories.isNotEmpty()) {
                    item(key = "stories") {
                        StoriesBar(
                            stories = st.stories,
                            onOpen = { idx ->
                                // boş own story → izləyici yox, KAMERA (IG dili)
                                val s = st.stories.getOrNull(idx)
                                if (s != null && s.isMe && s.items.isEmpty()) {
                                    snapCameraOpen = true
                                } else {
                                    storyOpen = idx
                                }
                            },
                        )
                    }
                }
                // ══ §2 (Green Campus spec): ƏVVƏLKİ ANA SƏHİFƏ BÖLMƏLƏRİ
                // BƏRPA — „Partnyor endirimləri“ + „Sənə uyğun insanlar“
                // (Git: 90ac12c^ — features/feed/FeedScreen.kt; silinmiş
                // strukturu yaddaşdan YOX, tarixçədən bərpa). Yalnız adi
                // rejimdə (axtarış boş) göstərilir; real backend datası. ══
                if (people != null && venue != null && search.isEmpty()) {
                    item(key = "homePartnersHeading") {
                        // Loop 73 (VLM ritm): hər bölmə başlığından əvvəl VAHİD
                        // 24dp fasilə — əvvəl bölmələr arası 32/40px qeyri-bərabər idi
                        Spacer(Modifier.height(24.dp))
                        Box(Modifier.padding(horizontal = 20.dp)) {
                            SectionHeading(
                                title = "Partnyor endirimləri", icon = Icons.Filled.Storefront,
                                trailing = {
                                    SectionLink(
                                        text = "Hamısı", icon = Icons.Filled.NorthEast,
                                        onClick = { nav.push(Route.Partners) },
                                    )
                                },
                            )
                        }
                    }
                    if (homeVenues.isEmpty()) {
                        item(key = "homePartnersEmpty") {
                            Box(Modifier.padding(horizontal = 20.dp)) {
                                EmptyState(
                                    icon = Icons.Filled.Storefront,
                                    text = "Hazırda partnyor məkan yoxdur.",
                                )
                            }
                        }
                    } else {
                        item(key = "homePartnersRow") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                            ) {
                                items(homeVenues, key = { it.id }, contentType = { "partner-offer" }) { v ->
                                    PartnerOfferCard(
                                        venue = v,
                                        offers = homeOffersByVenue[v.id].orEmpty(),
                                        onClick = { nav.push(Route.VenueDetail(v.id)) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }

                    item(key = "homePeopleHeading") {
                        // Loop 73 (VLM ritm): eyni 24dp vahid bölmə fəsli
                        Spacer(Modifier.height(24.dp))
                        Box(Modifier.padding(horizontal = 20.dp)) {
                            SectionHeading(
                                title = "Sənə uyğun insanlar", icon = Icons.Filled.FavoriteBorder,
                                trailing = {
                                    SectionLink(
                                        text = "Hamısına bax", icon = Icons.Filled.NorthEast,
                                        onClick = { nav.push(Route.People) },
                                    )
                                },
                            )
                        }
                    }
                    if (homePeople.isEmpty()) {
                        item(key = "homePeopleEmpty") {
                            Box(Modifier.padding(horizontal = 20.dp)) {
                                EmptyState(
                                    icon = Icons.Filled.Search,
                                    text = "Yaxınlıqda yeni insan yoxdur.\nGörüşlərə qoşul, tanış ol!",
                                )
                            }
                        }
                    } else {
                        item(key = "homePeopleRow") {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
                            ) {
                                items(homePeople, key = { it.id }, contentType = { "person" }) { p ->
                                    PersonMiniCard(
                                        imageKey = p.image,
                                        name = p.firstName, age = p.age,
                                        distanceLabel = if (homeEst?.value?.showDistance == true) p.distanceLabel else p.city,
                                        matchPercent = p.match,
                                        onClick = { nav.push(Route.People) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }

                if (st.offline && st.posts.isNotEmpty()) {
                    item(key = "offline") { OfflineBar() }
                }
                if (st.posts.isEmpty() && st.loadingFirst) {
                    item(key = "skeleton") { FeedSkeleton() }
                }
                itemsIndexed(st.posts, key = { _, p -> p.id }) { _, post ->
                    PostCard(
                        post = post,
                        onLike = { ctrl.toggleLike(post.id) },
                        onBookmark = { ctrl.toggleBookmark(post.id) },
                        // V0.101: şərh artıq Discover-a yox — CommentsSheet açılır
                        onComment = { commentsFor = post },
                    )
                }
                item(key = "tail") { FeedTail(st) }
            }
        }
    }

    // V0.102: canlı kamera sheet-i — bağlananda stories yenilənir
    if (snapCameraOpen && ecosystem != null && people != null) {
        val est by people.state.collectAsStateWithLifecycle()
        val friendOptions = remember(est.friendships, est.version) {
            est.friendships.filterValues { it == "accepted" }.keys.mapNotNull { id ->
                val p = people.personById(id)
                id to (p?.firstName?.ifBlank { null } ?: "Dost")
                    .let { n -> "$n ${p?.lastName ?: ""}".trim() }
            }
        }
        az.qoshul.app.features.snaps.SnapCameraSheet(
            engine = ecosystem,
            friendIds = friendOptions,
            onDismiss = {
                snapCameraOpen = false
                // yeni snap bar-da görünsün — yenilə
                ctrl.refresh()
            },
        )
    }

    // V3 şərh səthi (V0.101 — əvvəl köhnə Kəşfə yönlənirdi: tamamlanmamış)
    commentsFor?.let { post ->
        CommentsSheet(post = post, ctrl = ctrl, onDismiss = { commentsFor = null })
    }

    // stories tam-ekran izləyici
    storyOpen?.let { idx ->
        StoryViewer(
            stories = st.stories,
            startIndex = idx,
            onDone = { storyOpen = null },
            onViewed = { ctrl.markStoryViewed(it) },
        )
    }
}

@Composable
private fun OfflineBar() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Icon(
            Icons.Filled.CloudOff, null,
            tint = Q.accent, modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text("Oflayn — keşdən göstərilir", style = T.label)
    }
}

/** Axın sonu / boş / yüklənir vəziyyətləri. */
@Composable
private fun FeedTail(st: FeedRepository.FeedState) {
    Box(
        Modifier.fillMaxWidth().padding(20.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            st.loadingMore -> Text("Daha çox yüklənir…", style = T.subtitle)
            st.endReached && st.posts.isNotEmpty() ->
                Text("Axının sonuna çatdın", style = T.subtitle)
            st.posts.isEmpty() && !st.loadingFirst -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                // Loop 73 (VLM): top 48→24dp — böyük səbəbsiz boşluq yaratmırdı
                modifier = Modifier.padding(top = 24.dp),
            ) {
                Icon(
                    Icons.Filled.Explore, null,
                    tint = Q.primaryText, modifier = Modifier.size(42.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text("Axın hələ boşdur", style = T.h2)
                Spacer(Modifier.height(4.dp))
                Text("İlk paylaşımı sən et — salamını ver!", style = T.subtitle)
            }
        }
    }
}

// ═══════════════════════ STORIES BAR ═══════════════════════

@Composable
private fun StoriesBar(stories: List<SnapStory>, onOpen: (Int) -> Unit) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(vertical = 8.dp),
    ) {
        itemsIndexed(stories, key = { _, s -> s.senderId }) { idx, story ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(70.dp)
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { onOpen(idx) },
            ) {
                Box(Modifier.size(70.dp), contentAlignment = Alignment.Center) {
                    StoryRing(unviewed = story.unviewedCount > 0) {
                        AvatarImage(
                            avatarKey = story.senderAvatar ?: "",
                            contentDescription = story.senderName,
                            modifier = Modifier.size(58.dp).clip(CircleShape),
                        )
                    }
                    if (story.isMe && story.items.isEmpty()) {
                        // „snap əlavə et“ (+) — yalnız BOŞ own story-də (IG dili)
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .background(V2Brand.amber, CircleShape)
                                .border(2.dp, Q.card, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.Add, "Snap əlavə et",
                                tint = Color(0xFF3A2B07),
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (story.isMe) "Sən" else story.senderName.substringBefore(' '),
                    style = T.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Story halqası — görünməmiş → brend qradiyent, görünmüş → boz. */
@Composable
private fun StoryRing(unviewed: Boolean, content: @Composable () -> Unit) {
    val ringAlpha by animateFloatAsState(
        targetValue = if (unviewed) 1f else 0.6f,
        animationSpec = tween(Motion.D2, easing = Motion.ease),
        label = "ringAlpha",
    )
    Box(contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(70.dp)) {
            val stroke = 3.dp.toPx()
            drawCircle(
                brush = if (unviewed) {
                    Brush.sweepGradient(
                        listOf(
                            V2Brand.emerald, V2Brand.amber,
                            V2Brand.emerald, V2Brand.amber, V2Brand.emerald,
                        ),
                    )
                } else {
                    Brush.sweepGradient(listOf(Q.border, Q.muted, Q.border))
                },
                radius = (size.minDimension - stroke) / 2,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
                alpha = ringAlpha,
            )
        }
        content()
    }
}

// ═══════════════════════ POST KARTI ═══════════════════════

@Composable
private fun PostCard(
    post: FeedPost,
    onLike: () -> Unit,
    onBookmark: () -> Unit,
    onComment: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .glassCard(RoundedCornerShape(22.dp)),
    ) {
        // müəllif sətri
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            AvatarImage(
                avatarKey = post.authorAvatar ?: "",
                contentDescription = post.authorName,
                modifier = Modifier.size(40.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        post.authorName.ifBlank { "Qoşulçu" },
                        style = T.subtitle.copy(fontWeight = FontWeight.W700),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (post.authorMbti.isNotBlank()) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            post.authorMbti,
                            style = T.label.copy(color = Q.primaryText, fontWeight = FontWeight.W800),
                            modifier = Modifier
                                .background(V2Brand.mint, RoundedCornerShape(6.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
                Text(relTime(post.createdAt), style = T.label)
            }
        }
        // mətn
        if (post.contentText.isNotBlank()) {
            Text(
                post.contentText,
                style = T.body,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        // media — birinci şəkil (çoxşəkilli postlar faza 2-də karusel)
        post.mediaUrls.firstOrNull()?.let { url ->
            Spacer(Modifier.height(8.dp))
            DoubleTapLikeMedia(url = url, onDoubleTap = onLike)
        }
        // aksiyonlar
        PostActions(post = post, onLike = onLike, onBookmark = onBookmark, onComment = onComment)
    }
}

/** Şəkil + double-tap ürək partlayışı (IG dili). */
@Composable
private fun DoubleTapLikeMedia(url: String, onDoubleTap: () -> Unit) {
    val bmp by produceState<ImageBitmap?>(initialValue = null, url) {
        value = RemoteImages.load(url)
    }
    val burst = remember { Animatable(0f) }
    var burstTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(burstTick) {
        if (burstTick > 0) {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(200, easing = Motion.enter))
            burst.animateTo(0f, tween(420, delayMillis = 260, easing = Motion.ease))
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(4f / 5f)
            .background(Q.muted)
            .pointerInput(url) {
                detectTapGestures(onDoubleTap = {
                    onDoubleTap()
                    burstTick++
                })
            },
    ) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = "Paylaşım şəkli",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (burst.value > 0.01f) {
            Icon(
                Icons.Filled.Favorite, null,
                tint = Color(0xFFFFFFFF).copy(alpha = (burst.value * 1.4f).coerceAtMost(1f)),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(96.dp)
                    .scale(burst.value),
            )
        }
    }
}

@Composable
private fun PostActions(
    post: FeedPost,
    onLike: () -> Unit,
    onBookmark: () -> Unit,
    onComment: () -> Unit,
) {
    val likeScale by animateFloatAsState(
        targetValue = if (post.likedByMe) 1.15f else 1f,
        animationSpec = tween(Motion.D1, easing = Motion.enter),
        label = "likeScale",
    )
    val context = androidx.compose.ui.platform.LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        IconButton(onClick = onLike) {
            Icon(
                if (post.likedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                "Bəyən",
                tint = if (post.likedByMe) Color(0xFFE11D48) else Q.foreground,
                modifier = Modifier.size(24.dp).scale(likeScale),
            )
        }
        Text("${post.likesCount}", style = T.subtitle)
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onComment) {
            Icon(
                Icons.Filled.ChatBubbleOutline, "Şərh",
                tint = Q.foreground, modifier = Modifier.size(22.dp),
            )
        }
        Text("${post.repliesCount}", style = T.subtitle)
        Spacer(Modifier.weight(1f))
        // V0.101: REPOST → sistem paylaşması (IG share dili; serverdə
        // posts_repost RPC gələcəkdə öz UI-nu alacaq — aldatan
        // comment-yönləndirməsi ləğv olundu)
        IconButton(onClick = {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                    android.content.Intent.EXTRA_TEXT,
                    post.authorName.ifBlank { "Qoşulçu" } + ": " + post.contentText,
                )
            }
            context.startActivity(android.content.Intent.createChooser(send, "Paylaş"))
        }) {
            Icon(
                Icons.Filled.Repeat, "Təkrar paylaş",
                tint = Q.foreground, modifier = Modifier.size(22.dp),
            )
        }
        IconButton(onClick = onBookmark) {
            Icon(
                if (post.bookmarkedByMe) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                "Əlfəcin",
                tint = if (post.bookmarkedByMe) Q.primaryText else Q.foreground,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

// ═══════════════════════ SKELETON ═══════════════════════

@Composable
private fun FeedSkeleton() {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(2) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Q.muted, RoundedCornerShape(22.dp)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(12.dp),
                ) {
                    Box(
                        Modifier.size(40.dp)
                            .background(Q.border.copy(alpha = 0.5f), CircleShape),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Box(
                            Modifier.width(120.dp).height(12.dp)
                                .background(Q.border.copy(alpha = 0.5f), RoundedCornerShape(6.dp)),
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier.width(70.dp).height(10.dp)
                                .background(Q.border.copy(alpha = 0.3f), RoundedCornerShape(5.dp)),
                        )
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth().aspectRatio(4f / 5f)
                        .background(Q.border.copy(alpha = 0.3f)),
                )
            }
        }
    }
}

// ═══════════════════════ YARDIMCI ═══════════════════════

/** „3 dəq əvvəl“ — feed_page ISO stringindən (azərbaycanca). */
/** Axtarış nəticəsi — insan sətri (IG dili: avatar + ad + @username). */
@Composable
internal fun PersonResultRow(
    person: az.qoshul.app.core.v3.Person3,
    onOpen: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        AvatarImage(
            avatarKey = person.avatar ?: "",
            contentDescription = person.fullName,
            modifier = Modifier.size(44.dp).clip(CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(person.fullName.ifBlank { "Qoşulçu" }, style = T.subtitle)
            Text(
                listOfNotNull(
                    person.username.ifBlank { null }?.let { "@$it" },
                    person.city.ifBlank { null },
                ).joinToString(" · "),
                style = T.label,
                color = Q.mutedFg,
            )
        }
    }
}

internal fun relTime(iso: String): String = runCatching {
    val t = Duration.between(Instant.parse(iso), Instant.now())
    when {
        t.isNegative -> "indi"
        t.toMinutes() < 1 -> "indi"
        t.toMinutes() < 60 -> "${t.toMinutes()} dəq əvvəl"
        t.toHours() < 24 -> "${t.toHours()} saat əvvəl"
        t.toDays() < 7 -> "${t.toDays()} gün əvvəl"
        else -> "${t.toDays() / 7} həftə əvvəl"
    }
}.getOrDefault("")


// ══ §2 (Green Campus spec): FeedScreen-dən (90ac12c^) BƏRPA — vahid
// partnyor kartı: məkan (VenueMiniCard) + təklif çipləri bir blokda. ══
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PartnerOfferCard(
    venue: az.qoshul.app.core.model.Partner,
    offers: List<az.qoshul.app.core.model.CouponOffer>,
    onClick: () -> Unit,
) {
    Column(Modifier.width(174.dp)) {
        VenueMiniCard(
            imageKey = venue.image, name = venue.name, category = venue.category,
            priceRange = venue.priceRange, rating = venue.rating,
            discount = venue.discountPercent,
            imageUrl = venue.imageUrl,
            onClick = onClick,
        )
        // Loop 72 (VLM audit 02-home): endirim iki dəfə göstərilirdi — kart
        // şəklinin üstündəki discount badge + bu offers zolağı. VenueMiniCard
        // discount badge-ini artıq daşıyır; offer çiplərini yalnız discount
        // YOXDURSA göstər (kupon/deal xəbərləri itmir, dublikat yox olur).
        if (offers.isNotEmpty() && venue.discountPercent == 0) {
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                offers.take(2).forEach { o ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(Q.secondary, RoundedCornerShape(8.dp))
                            .border(
                                1.dp,
                                Q.primaryText.copy(alpha = 0.25f),
                                RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            Icons.Filled.Percent, null,
                            tint = Q.primaryText, modifier = Modifier.height(11.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (o.percent > 0) "−${o.percent}%"
                            else if (o.autoByLevel) "${o.label} · səviyyə"
                            else "${o.label} · ${o.xpPrice} Coin",
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            style = T.chipXs.copy(color = Q.primaryText, fontWeight = androidx.compose.ui.text.font.FontWeight.W700),
                        )
                    }
                }
                if (offers.size > 2) {
                    Text(
                        "+${offers.size - 2}",
                        style = T.chipXs.copy(
                            color = Q.mutedFg,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.W700,
                        ),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
            }
        }
    }
}
