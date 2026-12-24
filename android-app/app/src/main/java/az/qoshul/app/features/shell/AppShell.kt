package az.qoshul.app.features.shell

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.ChatBubble
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
// Loop 77 — liquid glass nav (D-107 bərpası):
import az.qoshul.app.core.glass.LiquidGlassSurface
import az.qoshul.app.core.glass.LocalAppBackdrop
import az.qoshul.app.core.glass.NavPalette
import az.qoshul.app.core.glass.isLiquidGlassAvailable
import az.qoshul.app.core.glass.liquidGlassNavBar
import az.qoshul.app.core.glass.navFallbackPalette
import az.qoshul.app.core.glass.navGlassPalette
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBar
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBarDefaults
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBarInlineBehavior
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBarScrollConnection
import az.qoshul.app.core.ui.floatingtabbar.rememberFloatingTabBarScrollConnection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.EngineGraph
import az.qoshul.app.features.chats.ChatsScreen
import az.qoshul.app.features.map.MapScreen
import az.qoshul.app.features.profile.ProfileScreen
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.motion.rememberHaptic
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.ChatFocusState
import az.qoshul.app.core.ui.MapFocusState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.QoshulLogo
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.WindowWidthClass
import az.qoshul.app.core.ui.rememberWindowWidthClass
import az.qoshul.app.core.model.QoshulEvent

/*
 * ════════════════════════════════════════════════════════════════════
 * ƏSAS TƏTBİQ QABIGI — LOOP 60 ALT NAVİQASİYA YENİDƏNQURMASI
 * (sahib direktivi 2026-12-17: „dizayn olaraq alt naviqasiya barı
 * stilini … tamamilə burdakı kimi et“ — göndərilən UI-lərdəki klassik
 * bottom bar dili).
 *
 * LOOP 60 NAV BAR (şəkillərdəki dil, Qoşul rəngləri):
 *  • TAM-EN AĞ BAR (Q.card) + üst 1dp haçiyə — üzən iOS-26 pill deyil;
 *  • 5 slot: Ana səhifə · Tədbirlər · Xəritə · Söhbətlər · Profil;
 *  • AKTİV: dolu (filled) ikon + brend rəngi (primaryText) + W700
 *    etiket; QEYRİ-AKTİV: kontur ikon + boz (mutedFg) + W500 etiket;
 *  • Söhbətlər slotunda oxunmamış nöqtə badge;
 *  • geniş pəncərə (≥600dp): solda eyni dildə şaquli RAIL (D-102).
 *
 * QORUNAN DAVRANIŞLAR:
 *  • 4 tab: Kəşf · Xəritə · Söhbətlər · Profil + Tədbirlər slotu;
 *  • D-098/7: Söhbətlər tabına girişdə nav GİZLƏNİR və orada qalır
 *    (söhbət immersivdir), çıxışda AÇIQ qayıdır;
 *  • Loop 28: aşağı scroll → nav + başlıq GİZLƏNİR, yuxarı → qayıdır
 *    (sadə 14dp həddli nestedScroll keçidi — pill-collapse əvəzinə);
 *  • §5.1 GERİ gələn tab-a qayıdır; 0.96 GERİ ana menyuda fona salır;
 *  • Loop 39: tab açılışında 45s keşlə canlı yeniləmə.
 * ════════════════════════════════════════════════════════════════════
 */
@Composable
fun AppShell(
    eng: EngineGraph,
    nav: NavState,
    onOpenCreate: () -> Unit,
    focus: MapFocusState = remember { MapFocusState() },
    chatFocus: ChatFocusState? = null,
    onFinishActivity: (QoshulEvent) -> Unit = {},
    onOpenChat: (QoshulEvent) -> Unit = {},
) {
    // U2.2 (UI-02): aktiv tab + nav gizlilik proses ölümündən bərpa olunur
    var index by rememberSaveable { mutableIntStateOf(0) }
    var navHidden by rememberSaveable { mutableStateOf(false) }
    var wasChats by rememberSaveable { mutableStateOf(false) }
    // §5.1 (Green Campus spec): GERİ həmişə Home-a YOX — gələn tab-a
    // qayıdır (Profile-dən Söhbətlərə keçib GERİ → Profile). Tarixçə
    // son 10 keçidi saxlayır; boşdursa Home, onda da fona.
    var tabBackHistory by androidx.compose.runtime.saveable.rememberSaveable {
        androidx.compose.runtime.mutableStateOf(listOf<Int>())
    }
    fun switchTab(to: Int) {
        if (to != index) tabBackHistory = (tabBackHistory + index).takeLast(10)
        // Loop 68: tab keçidi diaqnostika loqunda (əvvəlki → yeni)
        az.qoshul.app.core.log.AppLog.nav(
            "tab → ${tabLogName(to)} (əvvəlki: ${tabLogName(index)})",
        )
        index = to
    }

    // Loop 28 (direktiv 1.3): axtarış çubuğu HEADER-in mərkəzindədir — state
    // AppShell səviyyəsində hoist olunub, FeedScreen-ə ötürülür. Başqa
    // tabda yazılanda istifadəçi Ana menyuya keçir.
    var search by rememberSaveable { mutableStateOf("") }

    // U1.1 (UI-03 pattern): GERİ əvvəlcə axtarış mətnini təmizləyir (yalnız
    // Ana menyuda — xəritə/söhbət/profil öz back məntiqinə sahib qalır)
    BackHandler(enabled = search.isNotEmpty() && index == 0) { search = "" }

    // "Yol göstər / Yol tap" → xəritə tabına keç (D-050)
    LaunchedEffect(focus.request) {
        if (focus.request != null) switchTab(1)
    }

    // "Qrup söhbətinə bax / Söhbətə keç" → Söhbətlər tabına keç (D-055)
    LaunchedEffect(chatFocus?.request) {
        if (chatFocus?.request != null) switchTab(2)
    }

    // Loop 39 (sahib direktivi: „user hansı pəncərəni açsa anlıq olaraq
    // ordakı fielddən databaseyə de ki info versin“): HƏR TAB AÇILIŞINDA
    // canlı DB sorğusu — refreshFromServer keşdən DƏRHAL UI verib sonra
    // serverdən təzə məlumatla əvəz edir. 0046 (keş rejimi): hər tab
    // açılışında TAM load_home DEYİL — 45 saniyə keçibsə yenilənir.
    val lastTabRefreshAt = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableLongStateOf(0L)
    }
    LaunchedEffect(index) {
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastTabRefreshAt.longValue > 45_000) {
            lastTabRefreshAt.longValue = nowMs
            eng.sync.refreshFromServer()
        }
    }

    // ── Loop 77: LIQUID GLASS SCROLL DİLİ (D-105/D-107 bərpası) ──
    // Aşağı delta = YIĞ (inline pill kənar həblərə), yuxarı delta = AÇ
    // (expanded vahid pill) — bar HƏMİŞƏ görünür, yalnız forma dəyişir
    // (iOS 26 dili). 14dp hədd — D-098 tuningi mirası. navHidden (Söhbətlər
    // immersivliyi + başlıq gizlənməsi) ayrıca qalır.
    val navScroll = rememberFloatingTabBarScrollConnection(
        initialIsInline = false,
        scrollThreshold = 14.dp,
        inlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown,
    )

    // D-098/7: Söhbətlər = immersiv (nav gizli, həmişə); çıxışda nav
    // AÇIQ vəziyyətdə qayıdır (wasChats keçidi proses ölümündən bərpa olunur).
    LaunchedEffect(index) {
        if (index == 2) {
            navHidden = true; wasChats = true
        } else if (wasChats) {
            navHidden = false
            // D-107: çıxışda nav AÇIQ (expanded pill) qayıdır — yığılmış yox
            navScroll.expand()
            wasChats = false
        }
    }

    // 0.96 (istifadəçi direktivi): sistem GERİ düyməsi tətbiqdən ÇIXMIR —
    //   · push-ekran açıqdırsa → GlassNavHost pop edir (bu handler sönülü)
    //   · axtarış doludursa → yuxarıdakı axtarış-təmizləmə handler-i qalib
    //   · başqa tabda → ANA MENYUYA qayıdış
    //   · ana menyudaysa → tətbiqi FONA salır (öldürmür)
    val shellCtx = androidx.compose.ui.platform.LocalContext.current
    // §5.1 (Green Campus spec): GERİ həmişə Home-a YOX — gələn tab-a qayıdır.
    BackHandler(
        enabled = !nav.canPop && (index != 0 || search.isEmpty()),
    ) {
        when {
            tabBackHistory.isNotEmpty() -> index = tabBackHistory.last().also {
                tabBackHistory = tabBackHistory.dropLast(1)
            }
            index != 0 -> index = 0
            else -> (shellCtx as? android.app.Activity)?.moveTaskToBack(true)
        }
    }

    // D-102: adaptiv rejim — Compact = alt bar, Medium/Expanded = sol rail.
    val widthClass = rememberWindowWidthClass()
    val rail = widthClass != WindowWidthClass.Compact

    // U2.4 (UI-11): badge state-dən törəmədir (st.unreadCount) — Header
    // zəngi + Söhbətlər slotu nöqtəsi eyni mənbəyi paylaşır
    val st by eng.state.collectAsStateWithLifecycle()

    // — Loop 77 / D-107: app backdrop — şüşə pill-ın nümunə götürdüyü
    // qat. Yalnız Compact məzmun qutusu qeydə alınır (rail rejimində
    // glass istehlakçı yoxdur). Qeydə alma qutu çəkməsindən SONRA
    // baş verir (LayerBackdropNode.draw) — bar özünü nümunə ala bilməz
    // (overlay Row-dan KƏNARDA qurulur).
    val appBackdrop = rememberLayerBackdrop {
        drawRect(Q.background)
        drawContent()
    }

    CompositionLocalProvider(LocalAppBackdrop provides appBackdrop) {
    // Loop 78 (D-131 reqressiya duzeliwi): mezmun + overlay qatlari. Loop 77-de
    // FloatingNav ve AI FAB Box-lari ROW-usagi idi - greedy qeyri-weighted
    // ushaqlar (fillMaxSize) weighted mezmun Column-ini 0 genishliye sixirdi:
    // butun ekranlar bosh render olunurdu (probe + PNG subut: probe-home,
    // probe-events-overlay, probe-map-filter - yalniz nav bar gorunurdu).
    // Overlay-ler indi ust Box-un qardashlaridir - her ushaq tam olchu ile
    // olchulur ve ust-uste chekilir (Compose overlay idiomu).
    Box(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxSize().background(Q.background)) {
        // — D-102: şaquli rail (yalnız geniş pəncərələrdə) —
        if (rail) {
            LiquidRail(
                index = index,
                onChanged = { switchTab(it) },
                onCreate = onOpenCreate,
            )
        }
        Column(
            Modifier
                .weight(1f)
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // D-115: Xəritə (1) və Söhbətlər (2) tablarında baş bar GİZLİDİR.
            // Loop 33: baş bar (loqo + zəng) YALNIZ Ana menyuda görünür.
            // Loop 28: scroll edildikdə üst panel də eyni axıcı animasiya
            // ilə gizlənir (navHidden — Loop 60 keçidi).
            AnimatedVisibility(
                visible = index == 0 && !navHidden,
                enter = fadeIn(tween(200, easing = Motion.ease)) +
                    slideInVertically(
                        spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
                    ) { -it / 2 } +
                    expandVertically(tween(180, delayMillis = 140, easing = Motion.ease)),
                exit = fadeOut(tween(140)) +
                    slideOutVertically(tween(220, easing = Motion.ease)) { -it } +
                    shrinkVertically(tween(220, easing = Motion.ease)),
            ) {
                Header(
                    onBell = { nav.push(Route.Notifications) },
                    unread = st.unreadCount,
                    firstName = st.firstName,
                    rankSub = "${st.rank} · ${st.xp} Coin",
                    hour = eng.now().hour,
                    onOpenProfile = { switchTab(3) },
                    onCreate = onOpenCreate,
                )
            }
            Box(
                if (rail) Modifier.weight(1f)
                else Modifier.weight(1f).nestedScroll(navScroll)
            ) {
                // D-113/D-122: tab keçidi 2 FAZALIDIR — köhnə tab 140ms-də
                // tam çıxır, yeni tab yalnız SONRA girir (220ms, 140ms
                // gecikmə ilə) — iç-içə girmə yoxdur.
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        (fadeIn(tween(220, delayMillis = 140, easing = Motion.ease)))
                            .togetherWith(fadeOut(tween(140)))
                    },
                    label = "tabs",
                ) { i ->
                    when (i) {
                        // V3: Ana tab ARTIQ AXINDIR — stories bar + sonsuz
                        // cursor feed (features/feed3).
                        0 -> az.qoshul.app.features.feed3.AxinScreen(
                            nav = nav,
                            people = eng.people, venue = eng.venue, ecosystem = eng.ecosystem,
                            search = search,
                            onSearchChange = {
                                search = it
                                if (it.isNotEmpty() && index != 0) switchTab(0)
                            },
                            onOpenChatWith = { personId, name ->
                                eng.chat.openDmWith(personId, name)
                                switchTab(2)
                            },
                        )
                        1 -> MapScreen(eng.profile, eng.events, eng.people, eng.venue, eng.notif, eng.ecosystem, eng.qr, nav, focus)
                        2 -> ChatsScreen(eng.people, eng.chat, eng.ecosystem, eng.sync, chatFocus)
                        // 0.96: „Tədbirlər“ slotu — birbaşa açılır
                        4 -> az.qoshul.app.features.events.EventsScreen(
                            eng.profile, eng.events, eng.venue, eng.tour, eng.notif, eng.ecosystem, eng.qr, nav, focus,
                            onFinishActivity = onFinishActivity,
                            onOpenChat = onOpenChat,
                            onCreate = onOpenCreate,
                        )
                        else -> ProfileScreen(eng.profile, eng.events, eng.people, eng.chat, eng.venue, eng.notif, eng.ecosystem, eng.qr, eng.sync, nav, onFinishActivity, onOpenChat)
                    }
                }
        }
    }
    } // Row (Loop 78: yalniz rail + weighted mezmun sutunu - overlay-ler Row-dan kenarara cixarildi)

    // ── Loop 77: LIQUID GLASS ALT NAV BAR (D-107 bərpası — sahib
    // direktivi: „navigation barını update 90larda olan liquid glass
    // sisteminə geri qayıt“). Yalnız Compact; rail rejimində ikinci
    // naviqasiya ola bilməz. Yerləşmə dili D-105/D-106: AÇIQ = vahid
    // pill (5 slot + Yarat action), YIĞILMIŞ = kənar həblər. ──
    if (!rail) {
        Box(Modifier.fillMaxSize()) {
            FloatingNav(
                index = index,
                hidden = navHidden,
                connection = navScroll,
                unread = st.unreadCount,
                onChanged = { switchTab(it) },
                onCreate = onOpenCreate,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
    // — D-111/D-130: AI FAB — nav barın üstündə sağda; Xəritə (1) və
    // Söhbətlər (2) tabları xaricində HƏR YERDƏ görünür; nav gizlənəndə
    // (scroll / söhbətlər) FAB də gizlənir.
    Box(Modifier.fillMaxSize()) {
        AiFab(
            visible = index != 1 && index != 2 && !navHidden,
            onClick = { nav.push(Route.Assistant) },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
    } // Box (Loop 78: mezmun + overlay konteyneri)
    } // CompositionLocalProvider (Loop 77/D-107: LocalAppBackdrop)
}

/**
 * Loop 77 — LIQUID GLASS ALT NAV (D-107 „əsl liquid glass nav bar“
 * bərpası; sahib direktivi: „navigation barını update 90larda olan
 * liquid glass sisteminə geri qayıt“). Yerləşmə dili D-105/D-106:
 *  - AÇIQ (expanded): VAHİD PILL — Ana səhifə · Tədbirlər · Xəritə ·
 *    Yarat (action) · Profil + Söhbətlər dairəsi həbin sağ ucunda;
 *    seçili slotun arxasında Q.secondary kapsul sürüşür (spring).
 *  - YIĞILMIŞ (inline): [Ana səhifə həbi SOL KƏNARDA] [Söhbətlər
 *    dairəsi SAĞ KƏNARDA] — mərkəzdə klaster YOX.
 *  - GÖRÜNÜŞ (D-107 Echo-Music liquid glass): API 31+ + backdrop →
 *    şəffaf fon + liquidGlassNavBar(percent 50) effect (şüşə özü
 *    çəkir: vibrancy ×1.5, blur 8dp, lens 24dp+aberasiya, Shadow.
 *    Default glass pipeline-dan); API <31 → D-103 solid fallback
 *    (Q.card fon, primary/mutedFg, Q.secondary kapsul).
 */
@Composable
private fun FloatingNav(
    index: Int,
    hidden: Boolean,
    connection: FloatingTabBarScrollConnection,
    unread: Int,
    onChanged: (Int) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // D-107: glass gate — backdrop təmin olunubsa və cihaz dəstəkləyirsə
    val glassOn = isLiquidGlassAvailable() && LocalAppBackdrop.current != null
    val pal = if (glassOn) navGlassPalette() else navFallbackPalette()
    AnimatedVisibility(
        visible = !hidden,
        modifier = modifier,
        enter = fadeIn(tween(200, easing = Motion.ease)) +
            slideInVertically(
                spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
            ) { it / 2 },
        exit = fadeOut(tween(160)) +
            slideOutVertically(tween(220, easing = Motion.ease)) { it },
    ) {
        FloatingTabBar(
            selectedTabKey = index,
            // D-122 (Loop 78 bərpası): contentKey = index — vendored lib
            // remember(contentKey) ilə scope-u dondurur; açarsız tab content-i
            // İLK kompozisiyada qalır (Ana səhifə ikonu həmişə yaşıl — PNG
            // sübut: probe-home). Loop 60 həllinin Loop 77-də itmişi.
            contentKey = index,
            scrollConnection = connection,
            // D-107: glass rejimi — şəffaf fon + effect modifier;
            // solid fallback D-103 dilində qalır
            colors = FloatingTabBarDefaults.colors(
                backgroundColor = if (glassOn) Color.Transparent else Q.card,
                accessoryBackgroundColor = if (glassOn) Color.Transparent else Q.card,
                selectedIndicatorColor = pal.indicator,
            ),
            tabBarContentModifier =
                if (glassOn) Modifier.liquidGlassNavBar(RoundedCornerShape(percent = 50))
                else Modifier,
            shapes = FloatingTabBarDefaults.shapes(
                tabBarShape = RoundedCornerShape(100),
                tabShape = RoundedCornerShape(100),
                standaloneTabShape = CircleShape,
                accessoryShape = RoundedCornerShape(100),
            ),
            sizes = FloatingTabBarDefaults.sizes(
                tabBarContentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                tabInlineContentPadding = PaddingValues(12.dp),
                tabExpandedContentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
                componentSpacing = 8.dp,
                tabSpacing = 0.dp,
            ),
            elevations = FloatingTabBarDefaults.elevations(
                // D-107: glass rejimində Compose kölgəsi sıfır — yumşaq
                // kölgəni Shadow.Default (glass pipeline) verir
                inlineElevation = if (glassOn) 0.dp else 6.dp,
                expandedElevation = if (glassOn) 0.dp else 10.dp,
            ),
            modifier = Modifier
                .padding(horizontal = 8.dp)
                .padding(bottom = 10.dp)
                .navigationBarsPadding()
                .semantics { contentDescription = "Alt naviqasiya paneli" },
        ) {
            // — həb: Ana səhifə · Tədbirlər · Xəritə · Yarat · Profil —
            tab(
                key = 0,
                title = { NavLabel("Ana səhifə", index == 0, pal) },
                icon = { NavIcon(Icons.Outlined.Home, Icons.Rounded.Home, index == 0, "Ana səhifə", pal) },
                onClick = { onChanged(0) },
            )
            tab(
                key = 4,
                title = { NavLabel("Tədbirlər", index == 4, pal) },
                icon = { NavIcon(Icons.Outlined.Event, Icons.Rounded.Event, index == 4, "Tədbirlər", pal) },
                onClick = { onChanged(4) },
            )
            tab(
                key = 1,
                title = { NavLabel("Xəritə", index == 1, pal) },
                icon = { NavIcon(Icons.Outlined.Map, Icons.Rounded.Map, index == 1, "Xəritə", pal) },
                onClick = { onChanged(1) },
            )
            tab(
                // action-slot: seçim DƏYİŞMİR (D-088 „selectable=false“ dili)
                key = "create",
                title = { NavLabel("Yarat", false, pal) },
                icon = { NavIcon(Icons.Filled.Add, Icons.Filled.Add, false, "Yarat", pal) },
                onClick = onCreate,
            )
            tab(
                key = 3,
                title = { NavLabel("Profil", index == 3, pal) },
                icon = { NavIcon(Icons.Outlined.Person, Icons.Rounded.Person, index == 3, "Profil", pal) },
                onClick = { onChanged(3) },
            )
            // — standalone dairə: Söhbətlər — AÇIQ: həbin içində sağda;
            // YIĞILMIŞ: sağ kənar düyməsi (D-106 dilindən)
            standaloneTab(
                key = 2,
                icon = {
                    val tint by animateColorAsState(
                        targetValue = if (index == 2) pal.selected else pal.unselected,
                        animationSpec = tween(Motion.D2), label = "chatTint",
                    )
                    Box {
                        Icon(
                            if (index == 2) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubble,
                            "Söhbətlər", tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                        if (unread > 0) {
                            // nöqtə dili: dairə clip-i daxilində qalır
                            PopIn {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .size(9.dp)
                                        .background(Q.accent, CircleShape)
                                        .border(1.dp, Q.card, CircleShape)
                                )
                            }
                        }
                    }
                },
                onClick = { onChanged(2) },
            )
        }
    }
}

/**
 * D-105: həb etiketi — D-103 rəng dili (aktiv primary/W700, qeyri-aktiv
 * mutedFg/W500); D-107: [pal] glass monoxromu və ya fallback dili.
 */
@Composable
private fun NavLabel(label: String, active: Boolean, pal: NavPalette) {
    Text(
        label,
        style = T.metaSm.copy(
            fontWeight = if (active) FontWeight.W700 else FontWeight.W500,
            color = if (active) pal.selected else pal.unselected,
        ),
        maxLines = 1,
    )
}

/** D-105: həb ikonu — aktiv/qeyri-aktiv variant + rəng keçidi (tween D2); D-107: [pal].
 * Loop 78: hər slot üçün sabit contentDescription — yığılmış (inline)
 * halda NavLabel gizlənir; testlər/a11y CD ilə slotu tapır. */
@Composable
private fun NavIcon(
    inactive: androidx.compose.ui.graphics.vector.ImageVector,
    active: androidx.compose.ui.graphics.vector.ImageVector,
    isActive: Boolean,
    desc: String,
    pal: NavPalette,
    modifier: Modifier = Modifier,
) {
    val tint by animateColorAsState(
        targetValue = if (isActive) pal.selected else pal.unselected,
        animationSpec = tween(Motion.D2), label = "navTint",
    )
    Icon(
        if (isActive) active else inactive,
        desc,
        tint = tint,
        // Loop 78: desc onsuz da Icon-un contentDescription-ıdır —
        // əlavə semantics dublikat node yaradır; yığılmış həb ikonu
        // slotu a11y/testlərə CD ilə təqdim edir
        modifier = modifier.size(20.dp),
    )
}
@Composable
private fun AiFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(160, delayMillis = 220, easing = Motion.ease)) +
            scaleIn(
                initialScale = 0.55f,
                animationSpec = spring(
                    dampingRatio = Motion.dipDamping,
                    stiffness = Motion.dipStiffness,
                ),
            ),
        exit = fadeOut(tween(130)) +
            scaleOut(targetScale = 0.6f, animationSpec = tween(130)),
    ) {
        Box(
            Modifier
                .padding(end = 16.dp)
                .navigationBarsPadding()
                // nav bar zone-unun üstü (49dp HIG bar + 12dp + 12dp)
                .padding(bottom = 73.dp)
                .pressable(interaction, onClick = onClick)
                .size(54.dp)
                .shadow(
                    9.dp, CircleShape,
                    ambientColor = Q.primary.copy(alpha = 0.32f),
                    spotColor = Q.primary.copy(alpha = 0.38f),
                )
                .background(
                    Brush.linearGradient(listOf(Q.primary, Q.primaryDeep)),
                    CircleShape,
                )
                .semantics { contentDescription = "AI köməkçi" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.SmartToy, null, tint = Q.primaryFg, modifier = Modifier.size(24.dp))
        }
    }
}

/**
 * .app-header — Loop 33 (direktiv 1.1 + 3.1):
 *  • SOL KÜNC: dairəvi çərçivə daxilində Qoşul loqosu (QoshulLogo);
 *  • Loop 37: dinamik salamlaşma + ad + səviyyə/Coin sətri; KLİK → Profil;
 *  • SAĞ: Yarat + bildirişlər ikonu (oxunmamış sayı ilə);
 *  • baş bar YALNIZ Ana menyuda görünür (AnimatedVisibility index == 0).
 */
@Composable
private fun Header(
    onBell: () -> Unit,
    unread: Int,
    /** V2 (Addım 8): „Yarat“ mərkəz slotundan başlığa köçdü. */
    onCreate: () -> Unit = {},
    firstName: String = "",
    rankSub: String = "",
    hour: Int = 12,
    onOpenProfile: () -> Unit = {},
) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(Q.card)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 12.dp),
        ) {
            // Loop 28: sol künc — dairəvi çərçivədə loqo (ad mətni YOX)
            QoshulLogo(size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .pressable(onClick = onOpenProfile),
            ) {
                Text(
                    headerGreeting(hour, firstName),
                    style = T.bodySm.copy(fontWeight = FontWeight.W800),
                    maxLines = 1,
                )
                if (rankSub.isNotBlank()) {
                    Text(
                        rankSub,
                        style = T.metaSm.copy(color = Q.mutedFg),
                        maxLines = 1,
                    )
                }
            }
            // SAĞ — Yarat + bildirişlər (badge Row-un üstündə üzür)
            Box {
                Row {
                    IconButton(onClick = onCreate) {
                        Icon(Icons.Filled.AddCircleOutline, "Yarat", tint = Q.foreground, modifier = Modifier.size(22.dp))
                    }
                    IconButton(onClick = onBell) {
                        Icon(Icons.Filled.NotificationsNone, "Bildirişlər", tint = Q.foreground, modifier = Modifier.size(22.dp))
                    }
                }
                if (unread > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 8.dp, end = 8.dp)
                    ) {
                        PopIn {
                            Text(
                                "$unread",
                                color = Q.primaryFg,
                                style = T.badge,
                                modifier = Modifier
                                    .background(Q.primary, CircleShape)
                                    .border(1.dp, Q.card, CircleShape)
                                    .padding(3.5.dp),
                            )
                        }
                    }
                }
            }
        }
        // alt haşiyə
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(Q.border)
        )
    }
}

/** Loop 37 (direktiv 5.2): vaxta görə salamlaşma + ad (boş adda yalnız salam). */
private fun headerGreeting(hour: Int, firstName: String): String {
    val greet = when (hour) {
        in 5..10 -> "Səhər xeyir"
        in 11..16 -> "Gün ortası xeyir"
        in 17..22 -> "Axşam xeyir"
        else -> "Gecə xeyir"
    }
    return if (firstName.isBlank()) greet else "$greet, $firstName"
}

/** Loop 68: tab indeksi → diaqnostika loqunda oxuna bilən ad. */
private fun tabLogName(i: Int): String =
    when (i) {
        0 -> "Ana səhifə"
        1 -> "Xəritə"
        2 -> "Söhbətlər"
        3 -> "Profil"
        else -> "tab#$i"
    }

/**
 * LIQUID RAIL — D-102: geniş pəncərələrdə (≥600dp) sol şaquli
 * naviqasiya dəmiryolu. Loop 60: klassik ağ panel dili (Q.card fon +
 * sağ haşiyə), alt bar ilə EYNİ ikon/etiket dili; slot sırası da
 * eynidir: Ana səhifə · Tədbirlər · Xəritə · [Yarat] · Söhbətlər · Profil.
 */
@Composable
private fun LiquidRail(
    index: Int,
    onChanged: (Int) -> Unit,
    onCreate: () -> Unit,
) {
    data class RailItem(val icon: androidx.compose.ui.graphics.vector.ImageVector, val activeIcon: androidx.compose.ui.graphics.vector.ImageVector, val label: String, val tab: Int)
    val items = listOf(
        RailItem(Icons.Outlined.Home, Icons.Rounded.Home, "Ana səhifə", 0),
        RailItem(Icons.Outlined.Event, Icons.Rounded.Event, "Tədbirlər", 4),
        RailItem(Icons.Outlined.Map, Icons.Rounded.Map, "Xəritə", 1),
        RailItem(Icons.Outlined.ChatBubble, Icons.Rounded.ChatBubble, "Söhbətlər", 2),
        RailItem(Icons.Outlined.Person, Icons.Rounded.Person, "Profil", 3),
    )

    // Loop 77/D-102: D-107 dili geri — rail LIQUID GLASS səthidir
    // (0.35 intensity, yuvarlaq sağ kənarl 30dp; API <31 → fallback
    // fon Glass.kt daxilində təmin olunur)
    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxHeight()
            .width(84.dp)
            .semantics { contentDescription = "Yan naviqasiya paneli" },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(
            topEnd = 30.dp, bottomEnd = 30.dp
        ),
        intensity = 0.35f,
    ) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(vertical = 14.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(vertical = 16.dp),
        ) {
            // — slotlar: Ana səhifə, Tədbirlər, Xəritə, [Yarat], Söhbətlər, Profil —
            items.forEachIndexed { i, item ->
                if (i == 3) {
                    Spacer(Modifier.height(16.dp))
                    CreateFab(onCreate)
                    Spacer(Modifier.height(16.dp))
                }
                RailNavItem(
                    icon = item.icon,
                    activeIcon = item.activeIcon,
                    label = item.label,
                    active = index == item.tab,
                    onClick = { onChanged(item.tab) },
                    modifier = Modifier.width(64.dp),
                )
            }
        }
    }
    } // LiquidGlassSurface (Loop 77: rail şüşə səthi)
}

/**
 * "Yarat" — D-088: barın İÇİNDƏ, daşma YOX; brend qradiyenti
 * (primary→primaryDeep) 42dp dairə, parlaq yaşıl kölgə, etiket altda.
 */
@Composable
private fun CreateFab(onCreate: () -> Unit) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pressable(interaction, onClick = onCreate)
            .padding(horizontal = 8.dp),
    ) {
        Box(
            Modifier
                .size(42.dp)
                .shadow(
                    9.dp, CircleShape,
                    ambientColor = Q.primary.copy(alpha = 0.32f),
                    spotColor = Q.primary.copy(alpha = 0.38f),
                )
                .background(
                    Brush.linearGradient(listOf(Q.primary, Q.primaryDeep)),
                    CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, "Yarat", tint = Q.primaryFg, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text("Yarat", style = T.metaSm.copy(fontWeight = FontWeight.W600))
    }
}

/**
 * Rail item — alt bar slotu ilə EYNİ rəng dili: aktiv = filled ikon +
 * primaryText + W700; qeyri-aktiv = outlined + mutedFg + W500; aktiv
 * ikon 2dp aşağı enir (spatial dip).
 */
@Composable
private fun RailNavItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    activeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val dip by animateDpAsState(
        targetValue = if (active) 2.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Motion.dipDamping,
            stiffness = Motion.dipStiffness,
        ),
        label = "railIconDip",
    )
    val tint by animateColorAsState(
        targetValue = if (active) Q.primaryText else Q.mutedFg,
        animationSpec = tween(Motion.D2), label = "railColor",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .pressable(interaction, onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Icon(
            if (active) activeIcon else icon, label, tint = tint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { translationY = dip.toPx() },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = T.metaSm.copy(
                fontWeight = if (active) FontWeight.W700 else FontWeight.W500,
                color = tint,
            ),
        )
    }
}
