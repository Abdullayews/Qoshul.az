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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBarInlineBehavior
import az.qoshul.app.core.ui.floatingtabbar.FloatingTabBarScrollConnection
import az.qoshul.app.core.ui.floatingtabbar.rememberFloatingTabBarScrollConnection
import az.qoshul.app.core.model.QoshulEvent
import androidx.compose.ui.graphics.Color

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
    var index by rememberSaveable { mutableStateOf(0) }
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
    LaunchedEffect(index) { engine.refreshFromServer() }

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

    // v0.110 „Sistem Dili“: glass backdrop LƏĞV — iOS bərabər səthlər
    // (opaque tab bar / kartlar; blur yalnız status qatının öz dili).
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
            IosTabBar(
                index = index,
                hidden = navHidden,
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
    // v0.110 iOS: solid tint dairə — Apple dili (tint dolgu + ağ ikon +
    // yumşaq kölgə); glass ləğv. Mövqe/davranış dəyişməz (D-111/D-130).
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
                // standart tab barın üstü (bar 56 + 16dp boşluq)
                .padding(bottom = 72.dp)
                .pressable(interaction, onClick = onClick)
                .size(50.dp)
                .shadow(
                    5.dp, CircleShape,
                    ambientColor = Q.primary.copy(alpha = 0.28f),
                    spotColor = Q.primary.copy(alpha = 0.34f),
                )
                .background(Q.primary, CircleShape)
                .semantics { contentDescription = "AI köməkçi" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.SmartToy, null, tint = Q.primaryFg, modifier = Modifier.size(23.dp))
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
    // v0.110 iOS: large-title başlıq — böyük W800 salamlaşma (Title dili),
    // alt sətir mutedFg; sağda tint bar-düymələri (Apple bar button dili);
    // alt kənar hairline (separator). Loqo sol küncdə qalır (Loop 28).
    Column(
        Modifier
            .fillMaxWidth()
            .background(Q.background)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
        ) {
            QoshulLogo(size = 32.dp)
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .pressable(onClick = onOpenProfile),
            ) {
                Text(
                    headerGreeting(hour, firstName),
                    style = T.h2.copy(
                        fontWeight = FontWeight.W800,
                        color = Q.foreground,
                    ),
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
            IconButton(onClick = onCreate) {
                Icon(
                    Icons.Filled.AddCircleOutline, "Yarat",
                    tint = Q.primaryText, modifier = Modifier.size(23.dp),
                )
            }
            Box {
                IconButton(onClick = onBell) {
                    Icon(
                        Icons.Filled.NotificationsNone, "Bildirişlər",
                        tint = Q.primaryText, modifier = Modifier.size(23.dp),
                    )
                }
                if (unread > 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 5.dp, end = 5.dp)
                    ) {
                        PopIn {
                            Text(
                                "$unread",
                                color = Q.primaryFg,
                                style = T.badge,
                                modifier = Modifier
                                    .background(Q.destructive, CircleShape)
                                    .border(1.dp, Q.card, CircleShape)
                                    .padding(3.5.dp),
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        // iOS hairline separator
        Box(
            Modifier
                .fillMaxWidth()
                .height(0.5.dp)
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
private fun IosTabBar(
    index: Int,
    hidden: Boolean,
    unread: Int,
    onChanged: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // v0.110 „Sistem Dili“: FloatingTabBar (iOS-26 liquid pill) TAM ƏVƏZ —
    // KLASSİK iOS alt tab bar: tam-en opaque Q.card panel, üst kənarında
    // 0.5dp hairline, 5 slot (ikon 23dp + 11sp etiket), aktiv = tint
    // (Q.primaryText), qeyri-aktiv = Q.mutedFg; Söhbətlər slotunda oxunmamış
    // nöqtəsi. Davranış dili qorunur: D-098/7 (Söhbətlər tabında panel
    // GİZLİDİR — immersive), D-121 haptik, D-111 slot sırası.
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
        Column(
            Modifier
                .fillMaxWidth()
                .background(Q.card)
                .navigationBarsPadding()
                // a11y: adaptiv test qarmağı (rail/alt panel identikliyi)
                .semantics { contentDescription = "Alt naviqasiya paneli" },
        ) {
            // iOS hairline (üst kənar)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(Q.border)
            )
            Row(Modifier.fillMaxWidth().height(54.dp)) {
                IosTabItem(
                    label = "Ana səhifə", inactive = Icons.Outlined.Home,
                    active = Icons.Rounded.Home, selected = index == 0,
                    onClick = { haptic(); onChanged(0) },
                )
                IosTabItem(
                    label = "Tədbirlər", inactive = Icons.Outlined.Event,
                    active = Icons.Rounded.Event, selected = index == 4,
                    onClick = { haptic(); onChanged(4) },
                )
                IosTabItem(
                    label = "Xəritə", inactive = Icons.Outlined.Map,
                    active = Icons.Rounded.Map, selected = index == 1,
                    onClick = { haptic(); onChanged(1) },
                )
                IosTabItem(
                    label = "Söhbətlər", inactive = Icons.Outlined.ChatBubble,
                    active = Icons.Rounded.ChatBubble, selected = index == 2,
                    unread = unread,
                    onClick = { haptic(); onChanged(2) },
                )
                IosTabItem(
                    label = "Profil", inactive = Icons.Outlined.Person,
                    active = Icons.Rounded.Person, selected = index == 3,
                    onClick = { haptic(); onChanged(3) },
                )
            }
        }
    }
}

/** v0.110 iOS tab slot — bərabər en, ikon + etiket, aktiv tint. */
@Composable
private fun RowScope.IosTabItem(
    label: String,
    inactive: ImageVector,
    active: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    unread: Int = 0,
) {
    val interaction = remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        targetValue = if (selected) Q.primaryText else Q.mutedFg,
        animationSpec = tween(Motion.D2), label = "tabTint",
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .pressable(interaction, onClick = onClick),
    ) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.BottomCenter) {
            Icon(
                if (selected) active else inactive, label,
                tint = tint, modifier = Modifier.size(23.dp),
            )
            if (unread > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(start = 14.dp)
                        .size(8.dp)
                        .background(Q.destructive, CircleShape)
                )
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = T.metaSm.copy(
                fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
                color = tint,
            ),
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
    }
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

    // v0.110 iOS: glass rail → KLASSİK sidebar — opaque Q.card səth,
    // sağ kənarda hairline; davranış (slot sırası, Yarat FAB) dəyişməz.
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .width(84.dp)
            .background(Q.card)
            // iOS hairline (sağ kənar)
            .border(0.5.dp, Q.border, RoundedCornerShape(0.dp))
            .semantics { contentDescription = "Yan naviqasiya paneli" },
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
                    5.dp, CircleShape,
                    ambientColor = Q.primary.copy(alpha = 0.28f),
                    spotColor = Q.primary.copy(alpha = 0.34f),
                )
                .background(Q.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, "Yarat", tint = Q.primaryFg, modifier = Modifier.size(21.dp))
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
