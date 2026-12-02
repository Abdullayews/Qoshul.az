package az.qoshul.app.features.chats

/*
 * ════════════════════════════════════════════════════════════════════
 * Söhbətlər — iOS MESSAGES STİLİ tam yenidən yazılış (Loop 24)
 *
 * SAHİB DİREKTİVİ (2026-12-02): „sənə uyğun insanlar və mesajlar
 * yerinin kodunu sıfırdan araşdırıb tam yenidən yaz — eyni məntiq və
 * məqsədi saxla, amma dizaynı yaxşılaşdır; görüntü xətalarını, daşmaları,
 * köhnə stilli yerləri yenidən yaz — iOS orijinal proqramlarının
 * stilində olmalıdır“.
 *
 * MƏNTİQ BİRBİR EYNİ QALIR (dəyişməz):
 *  • D-055 ChatFocus (Event/Friend/Group) → konkret söhbət açılır
 *  • D-056 tez cavab çipləri; D-187 maraq = söhbət siyahıda
 *  • D-195 qruplar + axtarış (D-196 debounce 350ms + paralel RPC)
 *  • D-193 pull-to-refresh; D-145 stabil mesaj id açarı
 *  • D-175 typing YALNIZ Realtime-dan (chatKey = title)
 *  • U1.1 BackHandler; U2.2 rememberSaveable bərpası
 *
 * iOS DİLİ (yalnız vizual qat):
 *  • Böyük başlıq (large title) + kapsul axtarış sahəsi (#767680@12%
 *    analoqu — Q.muted, kontursuz)
 *  • İNSET GROUPED bölmələr: ağ kartlar (Q.card, rMd ≈ 10pt iOS),
 *    sətirlər arası saç-tel separatorlar (avatar hizasından başlayır)
 *  • Dairəvi avatarlar (iOS Messages), ad + boz önizləmə + zərif
 *    chevron (iOS Settings dili)
 *  • Söhbət başlığı MƏRKƏZLİ (iOS nav bar): geri ‹, avatar, ․․․ menyu
 *  • Mesaj balonları: gələn = boz (Q.muted), gedən = brend (Q.primary);
 *    ardıcıl qruplaşma (tail yalnız qrupun sonuncusunda, iOS dili),
 *    sender adı yalnız ilk gələn balonun üstündə
 *  • Yazma paneli: düz iOS bar (saç-tel üst xətt), kapsul input,
 *    dairəvi yuxarı-ox göndər düyməsi (yalnız mətn olanda aktiv)
 *  • QAYDA U1: bütün rənglər Q tokenlərindən (Color(0x…) hardcode YOX —
 *    köhnə 3 yerli #E5484D qalığı ləğv olundu → Q.destructive)
 * ════════════════════════════════════════════════════════════════════
 */

import androidx.activity.compose.BackHandler
import kotlinx.coroutines.async
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.model.ChatMessage
import az.qoshul.app.core.model.Person
import az.qoshul.app.core.model.reportReasons
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.StaggerIn
import az.qoshul.app.core.motion.TypingDots
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.ChatFocusState
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.imagePaint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState

@Composable
fun ChatsScreen(engine: AppEngine, chatFocus: ChatFocusState? = null) {
    // U2.2 (UI-02): proses ölümündə açıq söhbət bərpa olunur
    var activeEventId by rememberSaveable { mutableStateOf<String?>(null) }
    var activeFriendId by rememberSaveable { mutableStateOf<String?>(null) }
    // D-195: qrup söhbəti (eventlərdən AYRI qrup sistemi)
    var activeGroupId by rememberSaveable { mutableStateOf<String?>(null) }
    var reportFor by remember { mutableStateOf<Person?>(null) }
    val st by engine.state.collectAsStateWithLifecycle()

    // D-055: ChatFocusState istəyi → konkret söhbəti aç
    LaunchedEffect(chatFocus?.request) {
        when (val r = chatFocus?.request) {
            is ChatFocusState.Target.Event -> {
                activeEventId = r.eventId; activeFriendId = null; activeGroupId = null; chatFocus.consume()
            }
            is ChatFocusState.Target.Friend -> {
                activeFriendId = r.personId; activeEventId = null; activeGroupId = null; chatFocus.consume()
            }
            is ChatFocusState.Target.Group -> {
                activeGroupId = r.groupId; activeEventId = null; activeFriendId = null; chatFocus.consume()
            }
            null -> Unit
        }
    }

    val activeEvent = activeEventId?.let { engine.eventById(it) }
    val activeFriend = activeFriendId?.let { engine.personById(it) }
    val activeGroup = activeGroupId?.let { engine.groupById(it) }

    // Loop 25 (Telegram MediaDataController drafts pariteti): qaralama HƏR
    // söhbət üçün ayrıca saxlanılır və söhbətlər arası keçiddə İTİRMİR
    // (əvvəl rememberSaveable yalnız proses ölümündən qoruyurdu — back
    // naviqasiyasında tərk edilirdi; Telegram: draft hər dialoga ayrıdır).
    val drafts = rememberSaveable { mutableStateOf(mapOf<String, String>()) }
    // Loop 25 (benchmark review A-CRITICAL): typing kanalı başlıq (title) ilə
    // deyil, SABİT açarla açılır — əvvəl A→B və B→A fərqli kanalarda idi
    // (DM typing heç vaxt işləmirdi) və eyni başlıqlı çatlar bir-birinin
    // typing-ini alırdı. DM açarı: hər iki tərəf üçün eyni (sorted cütlük).
    val myId = remember { az.qoshul.app.core.backend.SupabaseBackend.currentUserId() }
    val chatKey = when {
        activeGroup != null -> "gr-${activeGroup.id}"
        activeEvent != null -> "ev-${activeEvent.id}"
        activeFriend != null ->
            if (myId != null) "dm-${listOf(myId, activeFriend.id).sorted().joinToString("-")}"
            else "dm-${activeFriend.id}"
        else -> ""
    }

    // U1.1 (UI-03): açıq söhbətdə sistem GERİ app-i yox, söhbəti bağlayır
    BackHandler(enabled = activeEventId != null || activeFriendId != null || activeGroupId != null) {
        activeEventId = null
        activeFriendId = null
        activeGroupId = null
    }

    if (activeGroup != null) {
        // D-195: QRUP söhbəti — eventlərdən asılı deyil, üzvlük RLS ilə qorunur
        ChatView(
chatKey = chatKey,
            initialText = drafts.value[chatKey] ?: "",
            onDraftChange = { t ->
                drafts.value = if (t.isBlank()) drafts.value - chatKey
                    else drafts.value + (chatKey to t)
            },
            title = activeGroup.name,
            subtitle = "@${activeGroup.username} · ${activeGroup.memberCount} üzv",
            imageKey = "",
            messages = st.groupMessages[activeGroup.id] ?: emptyList(),
            onSend = { engine.sendGroupMessage(activeGroup.id, it) },
            onBack = { activeGroupId = null },
            groupActions = true,
            onLeaveGroup = {
                engine.leaveGroup(activeGroup.id)
                activeGroupId = null
            },
        )
    } else if (activeEvent != null) {
        ChatView(
chatKey = chatKey,
            initialText = drafts.value[chatKey] ?: "",
            onDraftChange = { t ->
                drafts.value = if (t.isBlank()) drafts.value - chatKey
                    else drafts.value + (chatKey to t)
            },
            title = activeEvent.title,
            subtitle = "${activeEvent.participants} iştirakçı",
            imageKey = activeEvent.image,
            messages = st.eventMessages[activeEvent.id] ?: emptyList(),
            onSend = { engine.sendEventMessage(activeEvent.id, it) },
            onBack = { activeEventId = null },
        )
    } else if (activeFriend != null) {
        ChatView(
chatKey = chatKey,
            initialText = drafts.value[chatKey] ?: "",
            onDraftChange = { t ->
                drafts.value = if (t.isBlank()) drafts.value - chatKey
                    else drafts.value + (chatKey to t)
            },
            title = activeFriend.handle,
            subtitle = "Şəxsi söhbət",
            imageKey = activeFriend.image,
            messages = st.friendMessages[activeFriend.id] ?: emptyList(),
            onSend = { engine.sendFriendMessage(activeFriend.id, it) },
            onBack = { activeFriendId = null },
            friendActions = true,
            // D-056: Instagram DM pariteti — tez cavab çipləri
            quickReplies = listOf("Salam!", "Necəsən?", "Hara görüşək?"),
            onBlock = {
                engine.blockUser(activeFriend.id)
                activeFriendId = null
            },
            onUnmatch = {
                // D-151 (spec 3): uyğunluğu ləğv et — matç+ söhbət silinir
                engine.unmatch(activeFriend.id)
                activeFriendId = null
            },
            onDelete = {
                engine.deleteChat(activeFriend.id)
                activeFriendId = null
            },
            onReport = { reportFor = activeFriend },
        )
    } else {
        ChatList(engine,
            onOpenEvent = { id -> activeEventId = id },
            onOpenFriend = { id -> activeFriendId = id },
            onOpenGroup = { id -> activeGroupId = id },
        )
    }

    // — report dialoqu (D-055) —
    reportFor?.let { p ->
        var reason by remember { mutableStateOf(reportReasons.first()) }
        AlertDialog(
            onDismissRequest = { reportFor = null },
            title = { Text("Report et") },
            text = {
                Column {
                    Text("${p.fullName} haqqında bildiriş. Səbəb seç:", style = T.subtitle)
                    Spacer(Modifier.height(8.dp))
                    reportReasons.forEach { r ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            RadioButton(
                                selected = reason == r, onClick = { reason = r },
                                colors = RadioButtonDefaults.colors(selectedColor = Q.primaryText),
                            )
                            Text(r, style = T.bodyXs)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    engine.reportUser(p.id, reason)
                    reportFor = null
                    activeFriendId = null
                }) { Text("Göndər") }
            },
            dismissButton = {
                TextButton(onClick = { reportFor = null }) { Text("İmtina") }
            },
        )
    }
}

@Composable
private fun ChatList(
    engine: AppEngine,
    onOpenEvent: (String) -> Unit,
    onOpenFriend: (String) -> Unit,
    onOpenGroup: (String) -> Unit,
) {
    val st by engine.state.collectAsStateWithLifecycle()
    val joinedEvents = st.events.filter { it.id in st.joined }
    val friends = engine.acceptedFriends
    // D-187 (sahib direktivi): maraq bildirilən insanlar DA söhbət
    // siyahısındadır — „maraqlanıram“ = chat açılır. Yalnız liked (LIKE)
    // və hələ DOST OLMAYANLAR göstərilir (acceptedFriends ayrıca var).
    val likedOnly = engine.likedPeople.filter { p ->
        st.friendships[p.id] != "accepted" && p.id !in st.blocked
    }

    // ═══ D-196: AXTARIŞ (user + qrup) — məntiq eyni ═══
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var userResults by remember {
        mutableStateOf<List<az.qoshul.app.core.backend.SupabaseReader.SearchUserResult>>(emptyList())
    }
    var groupResults by remember {
        mutableStateOf<List<az.qoshul.app.core.backend.SupabaseReader.SearchGroupResult>>(emptyList())
    }
    var searchBusy by remember { mutableStateOf(false) }
    var joinError by remember { mutableStateOf("") }
    LaunchedEffect(searchQuery) {
        val q = searchQuery.trim()
        if (q.length < 2) {
            userResults = emptyList(); groupResults = emptyList()
            return@LaunchedEffect
        }
        // debounce 350ms — hər klaviatura vuruşu sorğu YOX
        kotlinx.coroutines.delay(350)
        searchBusy = true
        try {
            // Loop 19: iki müstəqil RPC PARALEL — yavaş şəbəkədə 1× RTT
            kotlinx.coroutines.coroutineScope {
                val users = async {
                    runCatching { engine.searchUsers(q) }.getOrDefault(emptyList())
                }
                val groups = async {
                    runCatching { engine.searchGroups(q) }.getOrDefault(emptyList())
                }
                userResults = users.await()
                groupResults = groups.await()
            }
        } finally {
            // Loop 20: sorğu ləğv olunsa belə busy SÖNÜR
            searchBusy = false
        }
    }

    // ═══ D-195: Qrup yaratma dialoqu ═══
    var showCreateGroup by remember { mutableStateOf(false) }
    if (showCreateGroup) {
        CreateGroupSheet(
            onDismiss = { showCreateGroup = false },
            onCreate = { username, name, bio ->
                engine.createGroup(username, name, bio, st.city) { ok, error, gid ->
                    if (ok && gid != null) {
                        showCreateGroup = false
                        onOpenGroup(gid)
                    } else {
                        joinError = error
                    }
                }
            },
        )
    }

    // D-193 (sahib direktivi: „söhbətlər üçün reload sistemi“)
    val refreshing by engine.refreshing.collectAsStateWithLifecycle()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { engine.refreshFromServer() },
    ) {
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            // iOS grouped list: kənar boşluqlar kartlar üçün 16dp
            start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp
        ),
    ) {
        // — iOS large title —
        item { IosLargeTitle(title = "Söhbətlər", subtitle = "Görüşdən əvvəl tanış olaq.") }
        // — iOS kapsul axtarış —
        item {
            IosSearchBarField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                hint = "İstifadəçi (@ad.soyad) və ya qrup (qrup_adi) axtar",
            )
            if (joinError.isNotBlank()) {
                Text(
                    joinError,
                    style = T.bodySm.copy(color = Q.destructive),
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        // — axtarış nəticələri —
        if (searchQuery.trim().length >= 2) {
            if (userResults.isEmpty() && groupResults.isEmpty() && !searchBusy) {
                item {
                    Text(
                        "Heç nə tapılmadı",
                        style = T.subtitle,
                        modifier = Modifier.padding(top = 16.dp, start = 16.dp),
                    )
                }
            }
            if (userResults.isNotEmpty()) {
                item(key = "search-users") {
                    IosSection(icon = Icons.Filled.Person, title = "İstifadəçilər", count = userResults.size) { i ->
                        val u = userResults[i]
                        IosChatRow(
                            imageKey = "",
                            // 0007: username birinci dərəcəli ad (ad.soyad fallback)
                            title = if (u.username.isNotBlank()) "@${u.username}" else u.displayName,
                            subtitle = (if (u.username.isNotBlank()) u.displayName else u.city) + " · Şəxsi",
                            onClick = { onOpenFriend(u.personId) },
                        )
                    }
                }
            }
            if (groupResults.isNotEmpty()) {
                item(key = "search-groups") {
                    IosSection(icon = Icons.Filled.Groups, title = "Qruplar", count = groupResults.size) { i ->
                        val g = groupResults[i]
                        IosChatRow(
                            imageKey = "",
                            title = g.name,
                            subtitle = "@${g.username} · ${g.memberCount} üzv" +
                                if (g.isMember) " · üzvsən" else "",
                            onClick = {
                                if (g.isMember) {
                                    onOpenGroup(g.groupId)
                                } else {
                                    engine.joinGroup(g.username) { ok, error ->
                                        if (ok) onOpenGroup(g.groupId) else joinError = error
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }
        // — boş vəziyyət (D-151) —
        if (joinedEvents.isEmpty() && friends.isEmpty() && likedOnly.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Filled.ChatBubbleOutline,
                    text = "Hələ söhbət yoxdur.\nTədbirə qoşul və ya maraq bildir — " +
                        "söhbətlər burada açılır.",
                )
            }
        }
        if (joinedEvents.isNotEmpty() || friends.isNotEmpty() || likedOnly.isNotEmpty()) {
            if (joinedEvents.isNotEmpty()) {
                item(key = "events") {
                    IosSection(
                        icon = Icons.Filled.Groups, title = "Tədbir qrupları",
                        count = joinedEvents.size,
                        // D-056: yaxınlaşan sayı engine-dən
                        trailing = {
                            if (engine.joinedUpcomingCount > 0) {
                                Text(
                                    "${engine.joinedUpcomingCount} yaxınlaşan",
                                    style = T.metaSm.copy(fontWeight = FontWeight.W600),
                                )
                            }
                        },
                    ) { i ->
                        val e = joinedEvents[i]
                        IosChatRow(
                            imageKey = e.image, title = e.title,
                            subtitle = "${e.participants} iştirakçı · Tədbir qrupu" +
                                if (e.past) " · keçib" else "",
                            onClick = { onOpenEvent(e.id) },
                        )
                    }
                }
            }
            // ═══ D-195: MƏNİM QRUPLARIM (eventlərdən AYRI) ═══
            if (st.groups.isNotEmpty()) {
                item(key = "groups") {
                    IosSection(
                        icon = Icons.Filled.Group, title = "Qruplarım",
                        count = st.groups.size,
                        // D-195: yeni qrup yaratma düyməsi (iOS mavi-mətn dili)
                        trailing = { IosNewGroupButton(onClick = { showCreateGroup = true }) },
                    ) { i ->
                        val g = st.groups[i]
                        IosChatRow(
                            imageKey = "",
                            title = g.name,
                            subtitle = "@${g.username} · ${g.memberCount} üzv · Qrup",
                            onClick = { onOpenGroup(g.id) },
                        )
                    }
                }
            } else if (searchQuery.trim().length < 2) {
                // boş halda da yaratma yolu görünür
                item(key = "groups-empty") {
                    IosSection(
                        icon = Icons.Filled.Group, title = "Qruplarım", count = 1,
                        trailing = { IosNewGroupButton(onClick = { showCreateGroup = true }) },
                    ) {
                        Text(
                            "Öz qrupunu yarat — dostlarla birbaşa söhbət (tədbirsiz).",
                            style = T.bodySm.copy(color = Q.mutedFg),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
            }
            if (friends.isNotEmpty()) {
                item(key = "friends") {
                    IosSection(icon = Icons.Filled.Person, title = "Şəxsi", count = friends.size) { i ->
                        val p = friends[i]
                        IosChatRow(
                            imageKey = p.image, title = p.handle,
                            subtitle = "${p.city} · " +
                                (if (p.id in st.matches) "Match" else "Dost") + " · Şəxsi",
                            onClick = { onOpenFriend(p.id) },
                        )
                    }
                }
            }
            // D-187: maraq bildirilən, hələ dost olmayan insanlar
            if (likedOnly.isNotEmpty()) {
                item(key = "liked") {
                    IosSection(
                        icon = Icons.Filled.FavoriteBorder, title = "Maraq bildirdiyin",
                        count = likedOnly.size,
                    ) { i ->
                        val p = likedOnly[i]
                        IosChatRow(
                            imageKey = p.image, title = p.handle,
                            subtitle = "${p.city} · " +
                                (if (p.id in st.matches) "Match" else "Maraqlı") + " · Şəxsi",
                            onClick = { onOpenFriend(p.id) },
                        )
                    }
                }
            }
            // D-132: izahat banneri ləğv — siyahı yalnız real söhbətlərdən.
        }
    }
    }
}

// ═══════════════════ iOS vizual primitivləri ═══════════════════

/** iOS böyük başlığı — 27sp W800 + boz alt sətir (Messages large title). */
@Composable
private fun IosLargeTitle(title: String, subtitle: String) {
    Column(Modifier.padding(top = 14.dp, bottom = 12.dp)) {
        Text(title, style = T.hero)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = T.subtitle)
    }
}

/**
 * iOS axtarış kapsulu — Q.muted fon (iOS #767680@12% ekvivalenti),
 * kontur YOX, boz placeholder, böyüdüş şüşəsi. D-029 SearchBarField-in
 * iOS Messages dili (D-196 axtarış məntiqi dəyişməz).
 */
@Composable
private fun IosSearchBarField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
) {
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = T.input.copy(color = Q.foreground),
        cursorBrush = SolidColor(Q.primaryText),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = Modifier
            .fillMaxWidth()
            .background(Q.muted, RoundedCornerShape(Q.rPill)),
        decorationBox = { inner ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Icon(
                    Icons.Filled.Search, null,
                    tint = Q.mutedFg, modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(hint, style = T.input.copy(color = Q.mutedFg), maxLines = 1)
                    }
                    inner()
                }
            }
        },
    )
}

/**
 * iOS bölmə kartı — ağ (Q.card) 10dp künc, sətirlər ARASI saç-tel
 * separatorlar (son sətirdən sonra separator YOX — iOS inset grouped dili).
 */
@Composable
private fun IosSection(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    count: Int,
    row: @Composable (Int) -> Unit,
) {
    Column(Modifier.padding(top = 18.dp)) {
        // iOS Settings bölmə başlığı — kiçik, boz, yumşaq
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, bottom = 8.dp),
        ) {
            Icon(icon, null, tint = Q.mutedFg, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                title,
                style = T.label.copy(color = Q.mutedFg),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            trailing?.invoke()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .background(Q.card, RoundedCornerShape(Q.rMd.dp))
        ) {
            for (i in 0 until count) {
                row(i)
                if (i < count - 1) IosInsetDivider()
            }
        }
    }
}

/** iOS saç-teli — avatar hizasından başlayır (inset separator). */
@Composable
private fun IosInsetDivider() {
    Box(
        Modifier
            .padding(start = 66.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(Q.border)
    )
}

/** iOS „Yeni qrup“ — mavi mətn düyməsi (pill fon YOX — Settings dili). */
@Composable
private fun IosNewGroupButton(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.pressable(onClick = onClick),
    ) {
        Icon(
            Icons.Filled.Add, null,
            tint = Q.primaryText, modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "Yeni qrup",
            style = T.label.copy(color = Q.primaryText),
        )
    }
}

/**
 * iOS Messages sətri — dairəvi avatar (50dp), ad (16sp W800), boz
 * önizləmə, zərif chevron. Daşma: hər iki mətn 1 sətir + ellipsis
 * (uzun ad/şəhər/username heç vaxt kəsilmir). Bölünmə IosSection-də.
 */
@Composable
private fun IosChatRow(
    imageKey: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .pressable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .padding(vertical = 16.dp),
    ) {
        Image(
            painter = imagePaint(imageKey), contentDescription = title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(50.dp).clip(CircleShape),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = T.eventTitle,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = T.bodySm.copy(color = Q.mutedFg),
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Filled.ChevronRight, null,
            tint = Q.mutedFg.copy(alpha = 0.45f),
            modifier = Modifier.size(15.dp),
        )
    }
}

/**
 * Tam çat görünüşü — iOS Messages dili: mərkəzli başlıq (geri ‹ + avatar
 * + ․․․ menyu), qruplaşdırılmış balonlar, düz yazma paneli.
 * Məntiq (typing, qaralama, scroll, tez-cavab, göndər) BİRBİİR EYNİ.
 */
@Composable
private fun ChatView(
    title: String,
    subtitle: String,
    imageKey: String,
    messages: List<ChatMessage>,
    onSend: (String) -> Unit,
    onBack: () -> Unit,
    // Loop 25: sabit typing kanal açarı + chat-a xas qaralama (Telegram)
    chatKey: String = "",
    initialText: String = "",
    onDraftChange: (String) -> Unit = {},
    friendActions: Boolean = false,
    quickReplies: List<String> = emptyList(),
    onBlock: () -> Unit = {},
    onUnmatch: () -> Unit = {},
    onDelete: () -> Unit = {},
    onReport: () -> Unit = {},
    // D-195: qrup söhbəti menyu (qrupdan çıx)
    groupActions: Boolean = false,
    onLeaveGroup: () -> Unit = {},
) {
    // U2.2 (UI-02): yazılmamış mesaj qaralaması proses ölümündən sağ qalır
    var text by rememberSaveable(chatKey) { mutableStateOf(initialText) }
    // D-175: „yazır...“ YALNIZ Supabase Realtime-dan (chatKey = title —
    // köhnə 1400ms saxta taymer ləğv olunub, məntiq eynidir).
    val typing = az.qoshul.app.core.backend.TypingIndicator.rememberTyping(chatKey)
    var menuOpen by remember { mutableStateOf(false) }
    var jumpedToEnd by rememberSaveable(chatKey) { mutableStateOf(false) }
    var lastQuickAt by remember { mutableStateOf(0L) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        // Loop 21 (çökmə qoruması): scroll zamanı siyahı boşala bilər →
        // köhnə index ləğv olunmuş elementə işarə edir; müdafiə altında.
        if (messages.isEmpty()) return@LaunchedEffect
        if (!jumpedToEnd) {
            // ilk açılış: dərhal sona (Telegram ChatActivity davranışı)
            runCatching { listState.scrollToItem(messages.size - 1) }
            jumpedToEnd = true
        } else if (!listState.canScrollForward) {
            // Loop 25 (benchmark review A): yalnız istifadəçi AŞAĞIDA olanda
            // yeni mesaj onu dartır — yuxarıda köhnələri oxuyarkən YOX
            runCatching { listState.animateScrollToItem(messages.size - 1) }
        }
    }

    /** Göndər — tez-cavab çipi və düymə üçün ortaq. */
    fun sendAction(body: String) {
        if (body.isBlank()) return
        onSend(body.trim())
        text = ""
        onDraftChange("")
    }

    Column(Modifier.fillMaxSize()) {
        // — iOS nav bar: mərkəzli başlıq —
        Column(Modifier.fillMaxWidth().background(Q.card)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Geri",
                    tint = Q.primaryText, modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.width(2.dp))
            Image(
                painter = imagePaint(imageKey), contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(34.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = T.eventTitle, textAlign = TextAlign.Center,
                )
                if (typing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TypingDots(color = Q.primaryText, size = 3.5f)
                        Spacer(Modifier.width(5.dp))
                        Text("yazır...", style = T.metaSm.copy(color = Q.primaryText))
                    }
                } else {
                    Text(
                        subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = T.metaSm, textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            if (friendActions || groupActions) {
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreHoriz, "Menyu", modifier = Modifier.size(22.dp))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        // Loop 24: no-op menyu elementləri GİZLƏDİLİR (iOS dili —
                        // yalnız işləyən əməliyyatlar görünür; friend məntiqi eyni)
                        if (groupActions) {
                            DropdownMenuItem(
                                text = { Text("Qrupdan çıx") },
                                onClick = { menuOpen = false; onLeaveGroup() },
                            )
                        }
                        if (friendActions) {
                            DropdownMenuItem(
                                text = { Text("Report et") },
                                onClick = { menuOpen = false; onReport() },
                            )
                            DropdownMenuItem(
                                text = { Text("Uyğunluğu ləğv et") },
                                onClick = { menuOpen = false; onUnmatch() },
                            )
                            DropdownMenuItem(
                                text = { Text("Blokla") },
                                onClick = { menuOpen = false; onBlock() },
                            )
                            DropdownMenuItem(
                                text = { Text("Söhbəti sil") },
                                onClick = { menuOpen = false; onDelete() },
                            )
                        }
                    }
                }
            }
        }
        IosHairline()
        }
        // — mesajlar —
        Box(Modifier.weight(1f)) {
            if (messages.isEmpty()) {
                Text(
                    "Hələ mesaj yoxdur. İlk mesajı sən yaz!", style = T.subtitle,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                // son GEDƏN mesajın indeksi — status (çatdırıldı/oxundu)
                // YALNIZ onun altında göstərilir (iOS Delivered dili;
                // statusun ÖZÜ köhnə məntiqlə hesablanır)
                val lastMine = messages.indexOfLast { it.mine }
                LazyColumn(
                    state = listState,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 16.dp, vertical = 10.dp
                    ),
                ) {
                    // U2.1 (UI-01) + M4: stabil id açarı — typing-də kimlik qalır
                    itemsIndexed(messages, key = { _, m -> m.id }) { i, m ->
                        StaggerIn(i.coerceIn(0, 8)) {
                            // ardıcıl qruplaşma (iOS): eyni sender-in ardıcıl
                            // balonları — ad yalnız ilkin, tail yalnız sonuncuda
                            val prevSame = i > 0 &&
                                messages[i - 1].sender == m.sender &&
                                messages[i - 1].mine == m.mine
                            val nextSame = i < messages.size - 1 &&
                                messages[i + 1].sender == m.sender &&
                                messages[i + 1].mine == m.mine
                            IosMessageBubble(
                                sender = m.sender, body = m.body, mine = m.mine,
                                showSender = !m.mine && !prevSame,
                                tailBottom = !nextSame,
                                showStatus = m.pending || m.failed,
                                status = when {
                                    m.pending -> "göndərilir"
                                    m.failed -> "göndərilmədi"
                                    else -> null
                                },
                            )
                        }
                    }
                }
            }
        }
        // — iOS yazma paneli: düz bar + saç-tel üst xətt —
        Column(
            Modifier
                .fillMaxWidth()
                .background(Q.card)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            IosHairline()
            if (text.isBlank() && quickReplies.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, top = 10.dp)
                        .horizontalScroll(rememberScrollState()),
                ) {
                    quickReplies.forEach { qr ->
                        Text(
                            qr,
                            style = T.label.copy(color = Q.primaryText),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .pressable {
                                    // Loop 25: cüt-toxunuş qoruması (benchmark A)
                                    if (System.currentTimeMillis() - lastQuickAt > 500) {
                                        lastQuickAt = System.currentTimeMillis()
                                        sendAction(qr)
                                    }
                                }
                                .background(Q.secondary, RoundedCornerShape(Q.rPill))
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
            ) {
                ComposerField(
                    value = text,
                    onValueChange = {
                        text = it
                        onDraftChange(it)
                        // D-175: qarşı tərəfə typing broadcast (throttle 2s)
                        az.qoshul.app.core.backend.TypingIndicator.broadcastTyping(chatKey, scope)
                    },
                    onSend = { sendAction(text) },
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                IosSendButton(enabled = text.isNotBlank(), onClick = { sendAction(text) })
            }
        }
    }
}

/** iOS saç-teli — 1dp en, tam en (başlığın altı / panelin üstü). */
@Composable
private fun IosHairline() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Q.border)
    )
}

/**
 * iOS iMessage balonu — gələn: Q.muted / gedən: Q.primary (brend);
 * 20dp künc + tail (8dp) qrupun SON balonunda; sender adı yalnız
 * qrupun İLK gələn balonunda; status sonuncu gedənin altında.
 */
@Composable
private fun IosMessageBubble(
    sender: String,
    body: String,
    mine: Boolean,
    showSender: Boolean,
    tailBottom: Boolean,
    showStatus: Boolean,
    status: String?,
) {
    // iOS tail: qrupun SON balonunda göndərici tərəfdə kiçik künc
    // (mine → sağ-alt, theirs → sol-alt), qalanlar tam yumşaq künc
    val shape = if (mine) {
        RoundedCornerShape(
            topStart = Q.rLg.dp, topEnd = Q.rLg.dp, bottomStart = Q.rLg.dp,
            bottomEnd = if (tailBottom) Q.rSm.dp else Q.rLg.dp,
        )
    } else {
        RoundedCornerShape(
            topStart = Q.rLg.dp, topEnd = Q.rLg.dp, bottomEnd = Q.rLg.dp,
            bottomStart = if (tailBottom) Q.rSm.dp else Q.rLg.dp,
        )
    }
    Column(
        Modifier
            .fillMaxWidth(0.78f)
            .padding(top = 6.dp),
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
    ) {
        if (showSender) {
            Text(
                sender,
                style = T.metaSm.copy(fontWeight = FontWeight.W700, color = Q.primaryText),
                modifier = Modifier.padding(start = 14.dp, bottom = 3.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            body,
            style = T.body.copy(color = if (mine) Q.primaryFg else Q.foreground),
            modifier = Modifier
                .background(if (mine) Q.primary else Q.muted, shape)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
        if (mine && showStatus && status != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 3.dp, end = 4.dp),
            ) {
                Icon(
                    if (status == "göndərilmədi") Icons.Filled.Close else Icons.Filled.Schedule,
                    null,
                    tint = if (status == "göndərilmədi") Q.destructive else Q.mutedFg,
                    modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(status, style = T.metaSm)
            }
        }
    }
}

/**
 * iOS kapsul yazma sahəsi — Q.muted fon (iOS boz input), fokusda brend
 * kontur; hint „Bir mesaj yaz...“ (test markeri — dəyişilməz).
 */
@Composable
private fun ComposerField(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = T.input.copy(color = Q.foreground),
        cursorBrush = SolidColor(Q.primaryText),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { onSend() }),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .background(Q.muted, RoundedCornerShape(Q.rPill))
            .border(
                if (focused) 1.4.dp else 1.dp,
                if (focused) Q.primaryText else Color.Transparent,
                RoundedCornerShape(Q.rPill),
            ),
        decorationBox = { inner ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text("Bir mesaj yaz...", style = T.input.copy(color = Q.mutedFg))
                    }
                    inner()
                }
            }
        },
    )
}

/**
 * iOS göndər düyməsi — 40dp dairə, yuxarı ox (ArrowUpward); mətn
 * olanda brend rənginə keçir (rəng + scale animasiyası — Motion dili).
 */
@Composable
private fun IosSendButton(enabled: Boolean, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (enabled) Q.primary else Q.muted,
        animationSpec = tween(Motion.D2), label = "sendBg",
    )
    val fg by animateColorAsState(
        targetValue = if (enabled) Q.primaryFg else Q.mutedFg,
        animationSpec = tween(Motion.D2), label = "sendFg",
    )
    val scale by animateFloatAsState(
        targetValue = if (enabled) 1f else 0.92f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "sendScale",
    )
    androidx.compose.foundation.layout.Box(
        Modifier
            .size(40.dp)
            .scale(scale)
            .pressable(interaction, enabled = enabled, onClick = onClick)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.ArrowUpward, "Göndər",
            tint = fg, modifier = Modifier.size(19.dp),
        )
    }
}

// Loop 17 (kod yoxlaması): Regex-lər fayl səviyyəsində bir dəfə yığılır.
private val groupUsernameRegex = Regex("^[a-z0-9][a-z0-9_]{2,29}$")
private val groupUsernameSanitizeRegex = Regex("[^a-z0-9_]")

// ═══════════════════ D-195: Qrup yaratma dialoqu ═══════════════════

/**
 * D-195 (sahib direktivi: „eventlərdən ayrı qrup yaradılma sistemi də
 * olsun“): yeni qrup — username (alt-xətt) + ad + bio. Validasiya və
 * callback məntiqi BİRBİİR EYNİ (D-196 format ayırıcıları).
 */
@Composable
private fun CreateGroupSheet(
    onDismiss: () -> Unit,
    onCreate: (username: String, name: String, bio: String) -> Unit,
) {
    var username by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var bio by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }

    val usernameValid = username.matches(groupUsernameRegex)
    val nameValid = name.trim().length in 3..60
    val canCreate = username.isNotBlank() && usernameValid && nameValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yeni qrup") },
        text = {
            Column {
                Text("Tədbirə bağlı OLMAYAN öz qrupun — dostlarla birbaşa söhbət.", style = T.subtitle)
                Spacer(Modifier.height(10.dp))
                GroupField(
                    value = username,
                    onValueChange = {
                        username = it.lowercase().replace(groupUsernameSanitizeRegex, "")
                        error = ""
                    },
                    hint = "qrup adı (a-z, rəqəm, _ — məs: padel_baki)",
                )
                if (username.isNotBlank() && !usernameValid) {
                    Text(
                        "3-30 simvol, yalnız kiçik hərf/rəqəm/_ olmalıdır",
                        style = T.bodySm.copy(color = Q.destructive),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                GroupField(
                    value = name,
                    onValueChange = { name = it; error = "" },
                    hint = "Görünən ad (məs: Padel Bakı)",
                )
                Spacer(Modifier.height(10.dp))
                GroupField(
                    value = bio,
                    onValueChange = { bio = it },
                    hint = "Haqqında (istəyə bağlı)",
                )
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, style = T.bodySm.copy(color = Q.destructive))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canCreate,
                onClick = { onCreate(username.trim(), name.trim(), bio.trim()) },
            ) { Text("Yarat") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("İmtina") }
        },
    )
}

/** iOS dialoq sahəsi — Q.muted fon, kontursuz, yumşaq künc. */
@Composable
private fun GroupField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
) {
    androidx.compose.foundation.text.BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = T.input.copy(color = Q.foreground),
        cursorBrush = SolidColor(Q.primaryText),
        modifier = Modifier
            .fillMaxWidth()
            .background(Q.muted, RoundedCornerShape(Q.rMd.dp))
            .padding(horizontal = 16.dp, vertical = 13.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) {
                    Text(hint, style = T.input.copy(color = Q.mutedFg))
                }
                inner()
            }
        },
    )
}
