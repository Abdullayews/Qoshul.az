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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.features.chats.ChatsScreen
import az.qoshul.app.features.map.MapScreen
import az.qoshul.app.features.profile.ProfileScreen
import az.qoshul.app.core.glass.LiquidGlassSurface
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
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBar
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBarDefaults
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBarInlineBehavior
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBarScrollConnection
import az.qoshul.app.core.ui.floatingtabbar.rememberFloatingTabBarScrollConnection
import az.qoshul.app.core.model.QoshulEvent
// — D-107: əsl liquid glass (Echo-Music recipesi, Kyant0/backdrop) —
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import az.qoshul.app.core.glass.LocalAppBackdrop
import az.qoshul.app.core.glass.NavPalette
import az.qoshul.app.core.glass.isLiquidGlassAvailable
import az.qoshul.app.core.glass.liquidGlassNavBar
import az.qoshul.app.core.glass.navFallbackPalette
import az.qoshul.app.core.glass.navGlassPalette
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

/**
 * Əsas tətbiq qabığı — 4 tab: Kəşf · Xəritə · [Yarat] · Söhbətlər · Profil.
 * Kəşf = ana ekran; içində "Sənin üçün | Tədbirlər" daxili tabları.
 * Edge-to-edge (D-031): məzmun şəffaf barların altından axır.
 *
 * D-050: [focus] — xəritə fokus istəyi → Xəritə tabı ("Yol göstər/tap").
 * D-055: [chatFocus] — söhbət fokusunda Söhbətlər tabına keçid.
 *
 * UI-7 (D-098, direktiv 2026-11-08) — NAV AUTO-HIDE:
 *  - Söhbətlər tabına girişdə nav gizlənir və orada GİZLİ QALIR
 *    (yuxarı sürüşdərmə belə göstərmir — söhbət immersivdir);
 *  - digər tablarda: aşağı sürüşdürmə → gizlənir, yuxarı → qayıdır
 *    ("hover" hərəkəti — spring slide + fade);
 *  - Söhbətlərdən çıxış: sistem GERİ → Kəşf (açıq çatın öz
 *    BackHandler-i ChatsScreen-də prioritetli qalır);
 *  - mexanizm: NestedScrollConnection qabıq səviyyəsində — HEÇ bir
 *    ekrana toxunmur, bütün scrollable nəvələrin deltasını görür.
 *
 * D-102 (v0.35.0): ADAPTİV NAVİGASİYA — pəncərə eni ≥600dp (Medium/
 * Expanded — planşet, qatlanan açıq) alt panel əvəzinə solda
 * şaquli LiquidRail; Compact (telefon) davranışı BİT-BİT eyni qalır.
 * Rail rejimində auto-hide bağlanır (rail məzmunu örtmür, gizlənmə
 * mənasızdır); tab keçidləri tween əvəzinə spring fizikasına keçir.
 *
 * D-105 (v0.37.0, direktiv 2026-11-09: "göndərdiyim navigation bar
 * stilini implementasiya et; yığılmış haldakı sağ və solda olan
 * düymələr home və chat düyməsi olsun"): Compact alt panel artıq
 * FloatingTabBar-dır (iOS 26 dili — vendored core/ui/floatingtabbar).
 * D-106 (v0.38.0, direktiv 2026-11-09: „açıq halda hamsı eyni pill
 * içində olmalıdır, bağlandıqda isə home və mesajlar öz yerlərində,
 * ortada yox“):
 *  - AÇIQ: VAHİD PILL [Kəşf · Xəritə · Yarat · Profil · Söhbətlər
 *    dairəsi] — hamsı eyni həbin içində;
 *  - YIĞILMIŞ: [Kəşf həbi SOL KƏNARDA] [Söhbətlər dairəsi SAĞ
 *    KƏNARDA] — mərkəzdə klaster YOX;
 *  - aşağı sürüşmə = yığılma, yuxarı = açılma (14dp — D-098 həddi,
 *    gizlətmə YERİNƏ yığılma — bar həmişə əlçatandır);
 *  - Söhbətlər tabında nav gizli qalır (D-098/7 immersive), çıxışda
 *    AÇIQ vəziyyətdə qayıdır.
 */
@Composable
fun AppShell(
    engine: AppEngine,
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
        index = to
    }

    // Loop 28 (direktiv 1.3): axtarış çubuğu HEADER-in mərkəzindədir — state
    // AppShell səviyyəsində hoist olunub, FeedScreen-ə ötürülür (D-125-in
    // „axtarış məzmunla birgə sürüşür“ dili bağlanır — axtarış artıq üst
    // paneldədir). Başqa tabda yazılanda istifadəçi Ana menyuya keçir.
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
    // serverdən təzə məlumatla əvəz edir (feed/tədbirlər/partnyorlar/
    // insanlar/çat siyahısı hamısı). Qoruma: paralel çağırış refreshingV
    // bayrağı ilə udulur (AppEngine) — tab tez-tez dəyişsə belə həddindən
    // artıq sorğu yoxdur.
    // 0046 (keş rejimi): hər tab açılışında TAM load_home DEYİL — 45 saniyə
    // keçibsə yenilənir. Pull-to-refresh və yazma əməliyyatları dərhal
    // refresh tələb edir (refreshFromServer çağırışları qorunur); taksonomiya
    // versiyası TaxonomyRemote ilə ayrıca idarə olunur (yalnız fərq olanda).
    val lastTabRefreshAt = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableLongStateOf(0L)
    }
    LaunchedEffect(index) {
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastTabRefreshAt.longValue > 45_000) {
            lastTabRefreshAt.longValue = nowMs
            engine.refreshFromServer()
        }
    }

    // D-105: collapse/expand scroll keçidi — komponentin öz
    // NestedScrollConnection-ı. 14dp hədd — D-098/7 tuningi miras alınır;
    // istiqamət dəyişəndə akkumulyator sıfırlanır (komponent daxilində).
    // Aşağı delta = YIĞ (inline), yuxarı delta = AÇ (expanded) — köhnə
    // "gizlət/göstər" ƏVƏZİNƏ: bar həmişə görünür, yalnız forma dəyişir.
    val navScroll = rememberFloatingTabBarScrollConnection(
        initialIsInline = false,
        scrollThreshold = 14.dp,
        inlineBehavior = FloatingTabBarInlineBehavior.OnScrollDown,
    )

    // UI-7 (D-098) + D-105: Söhbətlər = immersiv (nav gizli, həmişə);
    // çıxışda nav AÇIQ vəziyyətdə qayıdır (yığılmış yox — tam tab dili
    // ilə qarşılama; wasChats keçidi proses ölümündən bərpa olunur).
    LaunchedEffect(index) {
        if (index == 2) {
            navHidden = true; wasChats = true
        } else {
            navHidden = false
            if (wasChats) {
                navScroll.expand()
                wasChats = false
            }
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

    // D-102: adaptiv rejim — Compact = alt panel (əvvəlki axın),
    // Medium/Expanded = sol rail. navHidden yalnız alt panel üçün doğrudur.
    val widthClass = rememberWindowWidthClass()
    val rail = widthClass != WindowWidthClass.Compact

    // U2.4 (UI-11): badge state-dən törəmədir (st.unreadCount) — Header
    // zəngi + D-105 Söhbətlər dairəsi nöqtəsi eyni mənbəyi paylaşır
    val st by engine.state.collectAsStateWithLifecycle()

    // — D-107: app backdrop — şüşə pill-ın nümunə götürdüyü qat. Yalnız
    // Compact məzmun qutusu qeydə alınır (rail rejimində glass istehlakçı
    // yoxdur — qeydə alma modifier-i tətbiq olunmur, xərc sıfır). Qeydə
    // alma qutu çəkməsindən SONRA baş verir (LayerBackdropNode.draw:
    // drawContent + recordLayer) — bar özünü nümunə ala bilməz (overlay
    // Row-dan KƏNARDA qurulur).
    val appBackdrop = rememberLayerBackdrop {
        drawRect(Q.background)
        drawContent()
    }

    CompositionLocalProvider(LocalAppBackdrop provides appBackdrop) {
    Row(Modifier.fillMaxSize().background(Q.background)) {
        // — D-102: LiquidRail (yalnız geniş pəncərələrdə) —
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
            // D-115 (direktiv: „xəritə modunda qoşul.az headerini gizlət“
            // + „yenə xəritədəki kimi qoşul.az barını gizlət“ — söhbətlərdə
            // də): Xəritə (1) və Söhbətlər (2) tablarında baş bar GİZLİDİR —
            // məzmun status barın altından başlayır (tam-ekran dili).
            //
            // Loop 33 (direktiv 3.1: „Profil səhifəsinin ən yuxarısında görünən
            // tətbiq loqosunu və bildiriş (zəng) ikonunu bu səhifədən ləğv et.
            // Həmin elementlər yalnız Ana menyuda görünməlidir“): baş bar
            // (loqo + zəng) YALNIZ Ana menyuda (index 0) görünür — profil tabında
            // tam gizlidir.
            //
            // Loop 28 (direktiv 1.5: „scroll edildikdə ... bütün üst panel və
            // axtarış çubuğu da eyni axıcı animasiya ilə gizlənir“): navScroll
            // .isInline başlığı da idarə edir (aşağı scroll → nav yığılır +
            // başlıq yuxarı üzür; yuxarı scroll → hər ikisi qayıdır).
            AnimatedVisibility(
                visible = index == 0 && !navScroll.isInline,
                // Loop 28: scroll gizlənməsi — FloatingNav enter/exit ilə EYNİ
                // parametrlər (eyni axıcılıq); tab keçidi D-122 sıralı dili qalır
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
                    // Loop 37 (direktiv 5.2): DİNAMİK başlıq — vaxta görə
                    // salamlaşma + ad + səviyyə/Coin; klik → Profil.
                    firstName = st.firstName,
                    rankSub = "${st.rank} · ${st.xp} Coin",
                    hour = engine.now().hour,
                    onOpenProfile = { switchTab(3) },
                    onCreate = onOpenCreate,
                )
            }
            // D-102 + D-105: collapse/expand keçidi yalnız alt panel
            // rejimində qurulur (rail məzmunu örtmür — yığılma mənasızdır).
            // D-107: məzmun qutusu eyni zamanda glass-un geribesleme
            // qaynağıdır (layerBackdrop — ekran çəkildikdən sonra qat
            // qeydə alınır; nav pill bu qatdan nümunə götürür).
            Box(
                if (rail) Modifier.weight(1f)
                else Modifier.weight(1f).nestedScroll(navScroll)
                    .layerBackdrop(appBackdrop)
            ) {
                // D-113 (direktiv: „tablar arası keçiş animasiyasını dəyişdir,
                // xəritədən ana menyuya keçəndə xəritə bir neçə saniyəlik
                // görünür“): spring-slide əvəzinə SÜRƏTLİ FADE.
                // D-122 (direktiv 2026-11-10: „animasiyaların iç içə girməsini
                // düzəlt, sırala“): keçid artıq 2 FAZALIDIR — (1) köhnə tab
                // 140ms-də tam çıxır, (2) yeni tab yalnız SONRA girir (220ms,
                // 140ms gecikmə ilə). Crossfade-in „iç içə girməsi“ (iki tabın
                // eyni anda görünməsi — xəritə yeni ekranın altında görünür
                // qalırdı) ləğv olunub; keçid ardıcıl, təmiz oxunur.
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        (fadeIn(tween(220, delayMillis = 140, easing = Motion.ease)))
                            .togetherWith(fadeOut(tween(140)))
                    },
                    label = "tabs",
                ) { i ->
                    when (i) {
                        // V3 (istifadəçi direktivi: IG/TikTok modeli): Ana tab
                        // ARTIQ AXINDIR — stories bar + sonsuz cursor feed
                        // (features/feed3). V0.104: köhnə Kəşf (FeedScreen)
                        // SİLİNDİ — ana səth yalnız V3 Axındır (BackHandler
                        // „əvvəlcə təmizlə“ dili qorunur).
                        // V0.103 (Faza 5): axtarış Axın DAXİLİNDƏ (V3 search —
                        // köhnə Kəşfə yönləndirmə ləğv; BackHandler
                        // „əvvəlcə təmizlə“ dili qorunur)
                        0 -> az.qoshul.app.features.feed3.AxinScreen(
                            nav = nav,
                            engine = engine,
                            search = search,
                            onSearchChange = {
                                search = it
                                if (it.isNotEmpty() && index != 0) switchTab(0)
                            },
                            onOpenChatWith = { personId, name ->
                                engine.openDmWith(personId, name)
                                switchTab(2)
                            },
                        )
                        1 -> MapScreen(engine, nav, focus)
                        2 -> ChatsScreen(engine, chatFocus)
                        // 0.96: alt panelin „Tədbirlər“ slotu — Tədbirlər
                        // ekranına BİRBAŞA açılır (ana menyu tabları bu
                        // ekranda GÖRÜNMÜR — tam müstəqil görünüş)
                        4 -> az.qoshul.app.features.events.EventsScreen(
                            engine, nav, focus,
                            onFinishActivity = onFinishActivity,
                            onOpenChat = onOpenChat,
                            onCreate = onOpenCreate,
                        )
                        // Loop 21: tab-4 (Məkanlar) LƏĞV — məkanlar əvvəlki
                        // yerə qaytarıldı (header ikonu → Tərəfdaşlar)
                        else -> ProfileScreen(engine, nav, onFinishActivity, onOpenChat)
                    }
                }
            }
        }
    }

    // — D-105: iOS 26 üslublu üzən alt panel (FloatingTabBar) — yalnız
    // Compact pəncərələrdə (rail rejimində ikinci naviqasiya ola bilməz)
    if (!rail) {
        Box(Modifier.fillMaxSize()) {
            FloatingNav(
                index = index,
                hidden = navHidden,
                connection = navScroll,
                unread = st.unreadCount,
                onChanged = { switchTab(it) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
    // — D-111/D-130: AI FAB (direktiv 2026-11-10: „ai düyməsini navigation
    // barın üstündə sağ tərəfdə floating button kimi et“ + direktiv
    // 2026-11-11: „ai düyməsini dairədə, liquid glass, nav barın üstündə
    // sağda, yalnız xəritə və chat-da gizli“) — sağ altda, nav pill
    // zone-unun dəqiq üstündə (96dp), Xəritə (1) və Söhbətlər (2) tabları
    // xaricində HƏR YERDƏ görünür (Ana menyunun hər iki görünüşü + Profil);
    // push-ekranlar AppShell-i tam əvəz etdiyindən orada avtomatik gizlidir.
    // Üzlük: nav bar ilə EYNİ liquid glass recipesi.
    // Loop 28 (direktiv 1.5: scroll-da alt naviqasiya elementləri —
    // üzən dairə („günəş“) daxil — üst panel ilə BİRLİKDƏ gizlənir):
    // navScroll.isInline (nav yığılanda) FAB-i DA gizlədir — ekranda
    // maksimum təmizlik; yuxarı scroll-da hər şey eyni axıcı dillə qayıdır.
    Box(Modifier.fillMaxSize()) {
        AiFab(
            visible = index != 1 && index != 2 && !navScroll.isInline,
            onClick = { nav.push(Route.Assistant) },
            modifier = Modifier.align(Alignment.BottomEnd),
        )
    }
    } // CompositionLocalProvider (D-107 app backdrop)
}

/**
 * D-111: AI üzən düyməsi — 54dp dairə, nav barın üstündə sağda; görünəndə
 * pop (scale+fade), yox olanda yığılır.
 * D-130 (direktiv 2026-11-11: „ai düyməsini dairədə, nav bardakı kimi
 * liquid glass stilində“): üzlük nav bar ilə EYNİ Echo-Music liquid glass
 * recipesidir (liquidGlassNavBar — app backdrop-unu nümunə götürür, işıq
 * məzmun üstündə işıq şüşə, tünd üstündə tünd); ikon glass monoxromu
 * (navGlassPalette().selected). Fallback (API <31 / Robolectric): köhnə
 * brend qradiyenti (primary→primaryDeep) + primaryFg ikon.
 * D-121: pressable (pressScale + haptik + indication=null).
 * D-122: GİRİŞ 220ms gecikir — tab keçidinin 2-ci fazası (yeni tabın
 * girişi) bitəndən sonra pop edir; keçid animasiyaları ilə iç-içə girmir.
 */
@Composable
private fun AiFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    // D-130: glass gate — FloatingNav ilə eyni qayda (backdrop + API 31+)
    val glassOn = isLiquidGlassAvailable() && LocalAppBackdrop.current != null
    val iconTint = if (glassOn) navGlassPalette().selected else Q.primaryFg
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
                // nav pill zone-unun üstü (pill + 10 + 24dp qədər)
                .padding(bottom = 96.dp)
                .pressable(interaction, onClick = onClick)
                .size(54.dp)
                .then(
                    if (glassOn) {
                        // D-130: liquid glass dairə — nav bar recipesi (Shadow
                        // və highlight glass boru xəttindən gəlir)
                        Modifier.liquidGlassNavBar(CircleShape)
                    } else {
                        Modifier
                            .shadow(
                                9.dp, CircleShape,
                                ambientColor = Q.primary.copy(alpha = 0.32f),
                                spotColor = Q.primary.copy(alpha = 0.38f),
                            )
                            .background(
                                // §2 (Green Campus spec): yaşıl qradiyent YOX —
                                // bitişik neytral düymə dili (shared token).
                                Q.card,
                                CircleShape,
                            )
                    }
                )
                .semantics { contentDescription = "AI köməkçi" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.SmartToy, null, tint = iconTint, modifier = Modifier.size(24.dp))
        }
    }
}

/**
 * .app-header — Loop 28 yenidənqurma → Loop 33 (direktiv 1.1 + 3.1):
 *  • SOL KÜNC: dairəvi çərçivə daxilində Qoşul loqosu (QoshulLogo) — tətbiqin
 *    adı („Qoşul.az“ / „.az“ uzantısı) interfeysdən TAMAMİLƏ silinir
 *    (Wordmark ləğv — D-144 brend mətn dili bağlanır);
 *  • MƏRKƏZ: Loop 33-də qlobal axtarış çubuğu LƏĞV EDİLDİ (direktiv 1.1:
 *    axtarış şəhər seçimi həbinin yanına — Feed-də vahid kompakt panelə
 *    keçdi; state AppShell-də hoist qalır, FeedScreen-ə ötürülür);
 *  • SAĞ: bildirişlər ikonu (oxunmamış sayı ilə — dəyişməz);
 *  • Loop 33 (direktiv 3.1): baş bar YALNIZ Ana menyuda görünür — profil
 *    səhifəsində loqo + zəng ikonu LƏĞV (görünüş AnimatedVisibility-də
 *    index == 0 qapısı ilə idarə olunur);
 *  • tərəfdaşlar Storefront ikonu LƏĞV (Loop 28 direktivi 2.1 — tam siyahı
 *    əsas səhifənin „Partnyor endirimləri“ blokundan açılır).
 */
@Composable
private fun Header(
    onBell: () -> Unit,
    unread: Int,
    /** V2 (Addım 8): „Yarat“ mərkəz slotundan başlığa köçdü. */
    onCreate: () -> Unit = {},
    // Loop 37 (direktiv 5.2 — „Dinamik Başlıq/Loqo Sahəsi“): dinamik
    // salamlaşma + səviyyə sətri üçün mənbələr (aşağıda interaktiv blok).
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
            // ── Loop 37 (direktiv 5.2 — „yuxarı hissədəki boşluq
            // dəyərləndirilsin: statik yazı əvəzinə istifadəçiyə görə
            // dəyişən dinamik mətnlər və interaktiv elementlər“): vaxta
            // görə salamlaşma + ad; altında səviyyə/Coin sətri; KLİK →
            // Profil (interaktiv element). ──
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
            // SAĞ — bildirişlər
            Box {
                // V2 (Addım 8): YARAT — mərkəz slotu Xəritəyə verildi,
                // tədbir yaratma başlıq panelinə keçdi (5-slot alt panel).
                // QEYD: iki IconButton Row içində — Box-da üst-üstə düşər,
                // klik zəngə gedərdi (CI dərsi).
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
                            .padding(top = 7.dp, end = 7.dp)
                    ) {
                        PopIn {
                            Text(
                                "$unread",
                                // §10 (Green Campus spec): bildiriş aksenti
                                // TEMA primary rəngindən gəlir — narıncı
                                // hardcode SİL (U3.3 kontrast qaydası qorunur).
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

/**
 * FLOATING NAV — D-105 (v0.37.0, istifadəçi direktivi 2026-11-09: „bu
 * commitdən sonrakı commitdə göndərdiyim navigation bar stilini
 * implementasiya et; yığılmış haldakı sağ və solda olan düymələr home
 * və chat düyməsi olsun“): D-098 LiquidNav TAM əvəz olunur —
 * elyesmansour/compose-floating-tab-bar v1.0.1 (Apache-2.0, vendored:
 * core/ui/floatingtabbar) iOS 26 dili ilə. D-106 (v0.38.0, istifadəçi
 * direktivi 2026-11-09: „açıq halda hamsı eyni pill içində olmalıdır,
 * bağlandıqda isə home və mesajlar öz yerlərində, ortada yox“):
 *
 *  - AÇIQ (expanded): VAHİD PILL — [Kəşf · Xəritə · Yarat · Profil ·
 *    Söhbətlər dairəsi] hamısı EYNİ həbin içində; 4 slot weight(1f)
 *    ilə bərabər, dairə həbin sağ ucunda (içində — ayrı üzgü
 *    element YOX); seçili slotun arxasında Q.secondary kapsul
 *    sürüşür (spring 380/0.72).
 *  - YIĞILMIŞ (inline): [Kəşf həbi SOL KƏNARDA] [Söhbətlər dairəsi
 *    SAĞ KƏNARDA] — mərkəzdə klaster YOX (D-106 direktivi); sol həb
 *    HƏMİŞƏ Kəşf, sağ dairə HƏMİŞƏ Söhbətlər; keçid sharedElement
 *    morfudur (həb açılır, ikonlar yerini dəyişir).
 *  - Söhbətlər dairəsi: aktiv primary / qeyri-aktiv mutedFg ikon +
 *    oxunmamış sayı üçün Q.accent nöqtə (Header zəng badge-i ilə eyni
 *    mənbə — st.unreadCount; dairə clip-i daxilində, daşma yoxdur).
 *  - Yarat: həb içində action-slot (seçim dəyişməz — D-088 dili),
 *    create sheet-i açır.
 *  - D-103 rəng dili qorunur: aktiv ikon/mətn primary + W700,
 *    qeyri-aktiv mutedFg + W500 (rəng keçidi tween D2).
 *  - Gizlənmə (Söhbətlər immersive — D-098/7): „hover“ dili dəyişməz
 *    — spring slide + fade; 14dp scroll həddi D-098-dən miras (amma
 *    artıq gizlətmir — YIĞIR; bar həmişə əlçatandır).
 *
 * D-107 (v0.39.0, direktiv 2026-11-09: „olmursa echo music reposunun
 * koduna bax və yalnız liquid glass teması olan navigation bar stilini
 * tətbiq et. indiki versiyası heç yaxşı deyil“): barın GÖRÜNÜŞÜ
 * Echo-Music liquid glass dilinə keçir (yerləşmə D-105/D-106 dili
 * DƏYİŞMİR — pill/dairə/kənarlar qalır):
 *  - glass AÇIQ (API 31+ real cihaz): backgroundColor şəffaf,
 *    tabBarContentModifier = liquidGlassNavBar(percent 50 forma — həm
 *    həb, həm dairə üçün), məzmun monoxrom (seçili tam tünd, qeyri-seçili
 *    65% alfa), seçili kapsul ağ @ 0.25, kölgə glass Shadow.Default-dan
 *    (Compose shadow 0 — ikiqə kölgə yox);
 *  - glass BAĞLI (API <31, Robolectric): D-103 solid dili qalır
 *    (Q.card fon, primary/mutedFg, Q.secondary kapsul) — reqressiya yox.
 */
@Composable
private fun FloatingNav(
    index: Int,
    hidden: Boolean,
    connection: FloatingTabBarScrollConnection,
    unread: Int,
    onChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // D-107: glass gate — backdrop təmin olunubsa və cihaz dəstəkləyirsə
    val glassOn = isLiquidGlassAvailable() && LocalAppBackdrop.current != null
    val pal = if (glassOn) navGlassPalette() else navFallbackPalette()
    // D-121: haptik — hər tab klikində yüngül „tick“ (pressable istifadə
    // edə bilmirik — klik vendored FloatingTabBar-in combinedClickable-idir,
    // ona görə indication=null DSL parametri + rememberHaptic)
    val haptic = rememberHaptic()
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
            scrollConnection = connection,
            // D-122: scope tab keçidində yenidən qurulur — vendored
            // FloatingTabBar remember(contentKey) ilə tab obyektlərini
            // DONDRUR; sabit açarla slot content-i (ikon/etiket rəngi)
            // ilk kompozisiyanın görünüşündə qalırdı (v0.41.0 reqressiyası:
            // xəritə/profil tablarında Ana menyu aktif rəngdə, kapsul isə
            // düzgün slotda — piksel sübutu 24-map/05-profile). Açar=index
            // → hər keçiddə təzə lambdalar → slotlar recompose olunur.
            contentKey = index,
            // D-107: glass rejimi — Echo-Music inteqrasiya nümunəsi:
            // şəffaf fon + effect modifier (şüşə özü çəkir); solid
            // fallback D-103 dilində qalır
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
                // D-102: adaptiv test qarmağı + a11y — alt panel identikliyi
                .semantics { contentDescription = "Alt naviqasiya paneli" },
        ) {
            // — həb: Ana menyu · Xəritə · Yarat (action) · Profil · Söhbətlər —
            // D-111 (direktiv: „ana menyu, xəritə, yarat, profil və chat
            // düyməsi yan yana olsun, chat ayrıca yox“ + „kəşf adını
            // dəyişdir“): Söhbətlər ARTIQ həb daxilində adi slotdur (5 tab
            // yan-yana); standaloneTab yalnız YIĞILMIŞ halın sağ dairəsi
            // üçün qalır (FloatingTabBar D-111 modu).
            // (D-107: pal — glass monoxrom / D-103 solid fallback)
            tab(
                key = 0,
                title = { NavLabel("Ana səhifə", index == 0, pal) },
                icon = { NavIcon(Icons.Outlined.Home, Icons.Rounded.Home, index == 0, "Ana səhifə", pal) },
                onClick = { haptic(); onChanged(0) },
                indication = null,
            )
            tab(
                // V2 (Addım 8): TƏDBİRLƏR — Feed-in tədbir görünüşünə birbaşa
                key = 4,
                title = { NavLabel("Tədbirlər", index == 4, pal) },
                icon = { NavIcon(Icons.Outlined.Event, Icons.Rounded.Event, index == 4, "Tədbirlər", pal) },
                onClick = { haptic(); onChanged(4) },
                indication = null,
            )
            tab(
                // V2 (Addım 8): XƏRİTƏ — MƏRKƏZ slot (əvvəl Yarat idi;
                // yaratma başlığa köçdü)
                key = 1,
                title = { NavLabel("Xəritə", index == 1, pal) },
                icon = { NavIcon(Icons.Outlined.Map, Icons.Rounded.Map, index == 1, "Xəritə", pal) },
                onClick = { haptic(); onChanged(1) },
                indication = null,
            )
            tab(
                // D-111: chat — adi slot (etiketli)
                key = 2,
                title = { NavLabel("Söhbətlər", index == 2, pal) },
                icon = { NavIcon(Icons.Outlined.ChatBubble, Icons.Rounded.ChatBubble, index == 2, "Söhbətlər", pal) },
                onClick = { haptic(); onChanged(2) },
                indication = null,
            )
            tab(
                key = 3,
                title = { NavLabel("Profil", index == 3, pal) },
                icon = { NavIcon(Icons.Outlined.Person, Icons.Rounded.Person, index == 3, "Profil", pal) },
                onClick = { haptic(); onChanged(3) },
                indication = null,
            )
            // — standalone dairə: YALNIZ yığılmış hal üçün (sağ kənar) —
            // açıq halda Söhbətlər yuxarıdakı adi slotdur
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
                            // (say rəqəmi artıq Header zəngində görünür)
                            PopIn {
                                Box(
                                    Modifier
                                        .align(Alignment.TopEnd)
                                        .size(10.dp)
                                        .background(Q.primary, CircleShape)
                                        .border(1.dp, Q.card, CircleShape)
                                )
                            }
                        }
                    }
                },
                onClick = { haptic(); onChanged(2) },
                indication = null,
            )
        }
    }
}

/**
 * D-105: həb etiketi — D-103 rəng dili (aktiv primary/W700, qeyri-aktiv
 * mutedFg/W500); D-107: [pal] glass monoxromu (seçili tam tünd / 65% alfa)
 * və ya fallback D-103 dili.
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

/** D-105: həb ikonu — aktiv/qeyri-aktiv variant + rəng keçidi (tween D2); D-107: [pal]. */
@Composable
private fun NavIcon(
    inactive: ImageVector,
    active: ImageVector,
    isActive: Boolean,
    desc: String,
    pal: NavPalette,
) {
    val tint by animateColorAsState(
        targetValue = if (isActive) pal.selected else pal.unselected,
        animationSpec = tween(Motion.D2), label = "navTint",
    )
    Icon(
        if (isActive) active else inactive,
        desc,
        tint = tint,
        modifier = Modifier.size(20.dp),
    )
}


/**
 * LIQUID RAIL — D-102 (v0.35.0): geniş pəncərələrdə (≥600dp) sol şaquli
 * naviqasiya dəmiryolu. D-105-dən sonra alt panel FloatingTabBar-dır —
 * rail şüşə nav dilinin (D-098/D-103: 0.35 intensity səth, rəng-seçim
 * dili — lentz kapsulu yoxdur, "Yarat" qradiyenti) yeganə daşıyıcısıdır;
 * D-111: slot sırası alt panel ilə eynidir: Ana menyu · Xəritə · [Yarat] ·
 * Profil · Söhbətlər. Planşet/qatlanan istifadəsində baş barmaq zonada
 * qalır, məzmun tam eni qazanır (alt panelin 82dp-i qaytarılır).
 *
 * Hündürlük: tam ekran (statusBar daxil — edge-to-edge D-031 dili);
 * en: 84dp (4 slot + FAB şaquli düzümdə rahat toxunma hədəfi 48dp+).
 */
@Composable
private fun LiquidRail(
    index: Int,
    onChanged: (Int) -> Unit,
    onCreate: () -> Unit,
) {
    // V2 (Addım 8): rail sırası YENİ alt panel ilə eynidir — Ana səhifə ·
    // Tədbirlər · Xəritə · [Yarat] · Söhbətlər · Profil (5-slot paritet;
    // Loop 21: Məkanlar tab-4 ləğv — məkanlar əvvəlki yerdə)
    data class RailItem(val icon: ImageVector, val activeIcon: ImageVector, val label: String, val tab: Int)
    val items = listOf(
        RailItem(Icons.Outlined.Home, Icons.Rounded.Home, "Ana səhifə", 0),
        RailItem(Icons.Outlined.Event, Icons.Rounded.Event, "Tədbirlər", 4),
        RailItem(Icons.Outlined.Map, Icons.Rounded.Map, "Xəritə", 1),
        RailItem(Icons.Outlined.ChatBubble, Icons.Rounded.ChatBubble, "Söhbətlər", 2),
        RailItem(Icons.Outlined.Person, Icons.Rounded.Person, "Profil", 3),
    )

    LiquidGlassSurface(
        modifier = Modifier
            .fillMaxHeight()
            .width(84.dp)
            // D-102: adaptiv test qarmağı + a11y — rail identikliyi
            .semantics { contentDescription = "Yan naviqasiya paneli" },
        shape = RoundedCornerShape(topEnd = 30.dp, bottomEnd = 30.dp),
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
            // — slotlar: Ana səhifə, Tədbirlər, Xəritə, [Yarat], Söhbətlər, Profil —
            // (D-103: fon kapsulu yoxdur — yalnız rəng dili)
            items.forEachIndexed { i, item ->
                if (i == 3) {
                    Spacer(Modifier.height(14.dp))
                    CreateFab(onCreate)
                    Spacer(Modifier.height(14.dp))
                }
                LiquidNavItem(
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
}

/**
 * "Yarat" — UI-7 (D-098): marka qradiyentli (primary→primaryDeep)
 * 42dp dairə, parlaq yaşıl kölgə, etiket altda. D-088 qərarı:
 * barın İÇİNDƏ, daşma YOX.
 */
@Composable
private fun CreateFab(onCreate: () -> Unit) {
    // D-121: pressable — pressScale + haptik + indication=null
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .pressable(interaction, onClick = onCreate)
            .padding(horizontal = 6.dp),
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
 * Alt nav item — UI-7 (D-098) + D-103: item özü NEYTRALDIR — fon tinti
 * və arxa kapsul YOXDUR; seçim YALNIZ rəng dili ilə ifadə olunur
 * (aktiv ikon/mətn primary + ikon 2dp aşağı enir; qeyri-aktiv mutedFg).
 */
@Composable
private fun LiquidNavItem(
    icon: ImageVector,
    activeIcon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    // D-102: dip artıq spring (mikro bounce — spatial=spring qaydası;
    // tween 150ms qopuq gəlirdi, spring toxunuşa "cavab" hissi verir)
    val dip by animateDpAsState(
        targetValue = if (active) 2.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Motion.dipDamping,
            stiffness = Motion.dipStiffness,
        ),
        label = "navIconDip",
    )
    val tint by androidx.compose.animation.animateColorAsState(
        targetValue = if (active) Q.primaryText else Q.mutedFg,
        animationSpec = tween(Motion.D2), label = "navColor",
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
                color = if (active) Q.primaryText else Q.mutedFg,
            ),
        )
    }
}
