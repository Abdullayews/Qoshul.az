package az.qoshul.app

import android.graphics.Color
import android.os.Bundle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import az.qoshul.app.core.engine.EngineGraph
import io.github.jan.supabase.auth.auth
import az.qoshul.app.core.model.EventProposal
import az.qoshul.app.core.model.Partner
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.parseAssistantEvent
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.ChatFocusState
import az.qoshul.app.core.ui.GlassNavHost
import az.qoshul.app.core.ui.MapFocusState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.rememberNavState
import az.qoshul.app.core.theme.QoshulTheme
import dev.chrisbanes.haze.hazeSource
import az.qoshul.app.features.assistant.AssistantScreen
import az.qoshul.app.features.auth.AuthScreen
import az.qoshul.app.features.coupons.CouponsScreen
import az.qoshul.app.features.events.CreateEventSheet
import az.qoshul.app.features.events.FinishActivitySheet
import az.qoshul.app.features.match.MatchScreen
import az.qoshul.app.features.people.PeopleScreen
import az.qoshul.app.features.media.ImageEditorScreen
import az.qoshul.app.features.media.ImageEditorKind
import az.qoshul.app.features.notifications.NotificationsScreen
import az.qoshul.app.features.onboarding.OnboardingScreen
import az.qoshul.app.features.partners.PartnersScreen
import az.qoshul.app.features.profile.PersonalityQuizScreen
import az.qoshul.app.features.profile.TaskCenterScreen
import az.qoshul.app.features.profile.ProfileEditScreen
import az.qoshul.app.features.reservations.ReservationsScreen
import az.qoshul.app.features.safety.SafetyScreen
import az.qoshul.app.features.settings.SettingsScreen
import az.qoshul.app.features.shell.AppShell
import az.qoshul.app.features.venues.VenueDetailScreen
import az.qoshul.app.features.xp.XpCardScreen
import kotlinx.coroutines.Dispatchers

/**
 * Tək Activity (D-036): bütün UI Compose; naviqasiya öz back-stack
 * abstraksiyasıdır (Flutter Navigator pariteti — qərar docs/decisions.md D-036).
 *
 * Edge-to-edge (D-031 pariteti): enableEdgeToEdge — məzmun şəffaf status/nav
 * barların altından axır; insetlər statusBarsPadding/navigationBarsPadding ilə.
 *
 * D-104 (2026-11-09, istifadəçi direktivi: „saat, internet, şarj ilə iç içə
 * girir“): arqumentsiz enableEdgeToEdge() SystemBarStyle.auto — SİSTEMİN
 * qaranlıq rejiminə baxır; tətbiq isə yalnız İŞIQ temadır (D-023, Q.background
 * #F8FAFC). Sistem tünd olanda status/nav ikonları AĞ düşürdü və açıq fonda
 * oxunmurdu. Həll: hər iki barın görünüşü İŞİQ kimi SABİTLƏNİR (tünd ikonlar,
 * scrim şəffaf) — sistem temasından asılılıq aradan qalxır; edge-to-edge
 * (D-031) və cutout (D-051) dili dəyişmir. Paralel təsdiq: QoshulTheme
 * (SideEffect) — konfiqurasiya dəyişikliyində belə görünüşü yenidən qoyur.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT,
            ),
        )
        super.onCreate(savedInstanceState)
        // Loop 65: crash report yükləmələri login JWT-si ilə gedir (anonim
        // halda Bearer olmur — m4 yenə qəbul edir, cihaz session ID ilə).
        az.qoshul.app.core.safety.CrashReporter.jwtProvider = {
            az.qoshul.app.core.backend.SupabaseBackend.currentJwt()
        }
        // D-051: full-screen sizing — çentikli (cutout) ekranlarda məzmun
        // bütün displeyə yayılır (default letterbox/qara zolaqlar əvəzinə).
        // AND-010: bu sahə yalnız Android 9-dan (API 28) etibarən mövcuddur; 27 yazılışı
        // Android 7.1-də (API 27) tətbiqi başlanğıcda bağlayır.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        setContent {
            // 0.96 (istifadəçi direktivi): DPI CLAMP 400–550 — sistem
            // density-si nə olursa olsun tətbiq BU aralıqda render edir:
            //   < 400dpi → 400 · > 550dpi → 550 · aralıqda dəyişməz.
            // Nəticə: çox sıx/kicik ekranlarda elementlər böyüyür, çox
            // iriləşdirilmiş cihazlarda kiçilir — vahid dizayn miqyası.
            // FontScale istifadəçi tərcihəsi kimi SAXLANILIR.
            val sysDensity = androidx.compose.ui.platform.LocalDensity.current
            val sysDpi = (sysDensity.density * 160f).toInt()
            val clampedDpi = sysDpi.coerceIn(400, 550)
            val appDensity = if (clampedDpi != sysDpi) {
                androidx.compose.ui.unit.Density(clampedDpi / 160f, sysDensity.fontScale)
            } else {
                sysDensity
            }
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides appDensity,
            ) {
                QoshulTheme {
                    // Loop 73: HAZE KÖKÜ — app məzmunu hazeSource kimi qeyd
                    // olunur (bütün hazeGlass istehlakçıları bunun üzərində
                    // refraksiyalı şüşə çəkir; Robolectric-də avtomatik
                    // tint-fallback). Sənəd pattern-i: „avoid threading
                    // HazeState through many composables — provide it via
                    // compositionLocalOf“.
                    val hazeState = az.qoshul.app.core.glass.rememberQoshulHazeState()
                    androidx.compose.runtime.CompositionLocalProvider(
                        az.qoshul.app.core.glass.LocalHazeState provides hazeState,
                    ) {
                        Box(
                            androidx.compose.ui.Modifier
                                .fillMaxSize()
                                .hazeSource(hazeState)
                        ) {
                            QoshulApp()
                        }
                    }
                }
            }
        }
    }
}

/**
 * Kök — Flutter main.dart portu: Auth → Onboarding → AppShell (4 tab).
 * Mühərrik tətbiq miqyasındadır (composition-da bir dəfə yaradılır);
 * push-ekranlar GlassNavHost ilə (GlassPageRoute pariteti).
 * D-050: xəritə fokus vəziyyəti (MapFocusState) burada sahiblənir —
 * AppShell (tab keçidi) və push-ekranlar (VenueDetail "Yol tap") paylaşır.
 * D-055: [chatFocus] — Söhbətlər tabına keçid siqnalı (MapFocus pariteti);
 * onFinishActivity — EventDetail → FinishActivitySheet (əvvəl kəsılırdı,
 * bitirmə axını bütün 695 sətirlik sheet UI-dan əlçatmaz idi).
 */
@Composable
fun QoshulApp(graph: EngineGraph? = null) {
    val scope = rememberCoroutineScope { Dispatchers.Main.immediate }
    // D-170: tək rejim — SupabaseSync (MOCK/NoopSync yoxdur).
    // D-149: graph — Robolectric UI testləri hazır eng verir
    // (demo düyməsi silindi; testlər onboarding-i ötürmək üçün seed-li
    // eng inyeksiya edir — istehsal kodu yolunu dəyişmir).
    val sync = remember { az.qoshul.app.core.backend.BackendSync.create(scope) }
    val eng = graph ?: remember { EngineGraph(scope = scope, syncSink = sync) }
    // I.4 (D-170): RPC xətaları → eng rollback + istifadəçiyə xəta
    // (D-188: artıq yuxarıdakı graph blokunda qurulmur — burada
    // qalır, çünki həm istehsal, həm test eng-i üçün işləməlidir)
    // Loop 25 (benchmark review F): DisposableEffect — Activity məhv olanda
    // statik callback təmizlənir (əvvəl ölü eng referansı sızırdı)
    androidx.compose.runtime.DisposableEffect(eng) {
        az.qoshul.app.core.backend.SupabaseBackend.onRpcError = { fn, t ->
            eng.reportFailure("sync:$fn", t)
        }
        onDispose { az.qoshul.app.core.backend.SupabaseBackend.onRpcError = null }
    }
    val st by eng.state.collectAsStateWithLifecycle()

    // D-151: SESSİYA BƏRPASI — restart-dan sonra login qalır (SettingsStorage);
    // serverdən data oxunur (demo data mənbəyi yoxdur). Yalnız istehsal
    // eng-ində (test graph gəlirsə keçilir).
    //
    // D-187 (BUG: „proqramı bağladıqda hesabdan çıxış edir“): əvvəl
    // LaunchedEffect bir dəfə işləyib `isSignedIn()` oxuyurdu. Restart-da
    // SettingsSessionManager hələ diskdən sessiyanı ASİNXRON yükləyir —
    // ilk çox millisaniyədə sessionStatus=NotAuthenticated → yalançı
    // „çıxış“ (AuthScreen). Həll: sessionStatus AXININI izlə — sessiya
    // diskdən gələnə qədər GÖZLƏ (Loading status), yalnız dəyər
    // qərarlaşanda qərar ver. refreshFromServer artıq signIn içindədir.
    // D-188 (2026-11-28, direktiv: „giriş yoxlanılır / profil yüklənir
    // hissələrini tam sil; Google ilə girişdə ana menyu birbaşa gəlsin“):
    // SESSİYA QƏRARI artıq AuthManager-dədir — loading ekranları YOXDUR.
    // App açılan kimi diskdən bərpa olunan sessiya yoxlanılır (adətən
    // <200 ms): sessiya varsa ANA MENYU, yoxdursa AuthScreen. Profil
    // oxunuşu arxa planda gedir; onboarded qərarı gələndə UI özü düzəlir.
    if (graph == null) {
        // D-188: sessiya qərarı — AuthManager (loading ekranı YOX)
        androidx.compose.runtime.LaunchedEffect(Unit) {
            // Loop 21: profil xətasında backoff retry — AuthManager qərarı
            // VERİR, eng İCRA EDİR (asılılıq hook-la kəsilib)
            az.qoshul.app.core.auth.AuthManager.onRetryProfile = { eng.sync.refreshFromServer() }
            az.qoshul.app.core.auth.AuthManager.start()
        }
    }
    // D-188: VAHİD giriş tetikleyicisi — AuthManager SignedIn olduqda
    // eng.auth.signIn() (data refresh; profil gələndə applyServerData →
    // AuthManager.onProfileLoaded → onboarded=true → ana menyu BİRBAŞA).
    // Restart (disk sessiyası), Google, email/OTP — hamısı bu BİR yerdən.
    // İkinci dəfə işləmir: eng onsuz da signedIn-dirsə şərt keçmir.
    // (Test rejimində graph != null → toplanır, amma istifadə
    // edilmir — şərt onsuz da graph yoxdursa tələb edir.)
    val authPhaseTrigger: az.qoshul.app.core.auth.AuthManager.Phase? =
        az.qoshul.app.core.auth.AuthManager.state.collectAsStateWithLifecycle().value.phase
    androidx.compose.runtime.LaunchedEffect(authPhaseTrigger) {
        if (graph == null &&
            authPhaseTrigger is az.qoshul.app.core.auth.AuthManager.Phase.SignedIn &&
            !eng.state.value.signedIn
        ) {
            eng.auth.signIn()
        }
    }
    // D-193 (sahib direktivi: „userin istifadə müddətində olan konumunu
    // databasede yaz“): APP-WIDE konum axını — giriş olduqca (aktiv tabdan
    // asılı olmayaraq) dəqiqlik/hərəkət filtrlənmiş fix-lər
    // update_location-a yazılır. MapScreen-in öz axını yalnız xəritə
    // dotu/kamerası üçündür; DB yazması buradan — TƏK yol.
    val appCtx = androidx.compose.ui.platform.LocalContext.current
    val signedInNow = graph == null &&
        authPhaseTrigger is az.qoshul.app.core.auth.AuthManager.Phase.SignedIn
    androidx.compose.runtime.LaunchedEffect(signedInNow) {
        if (signedInNow &&
            az.qoshul.app.core.location.QoshulLocation.hasPermission(appCtx)
        ) {
            az.qoshul.app.core.location.QoshulLocation.locationStream(appCtx)
                .collect { fix -> eng.profile.reportLocation(fix.lat, fix.lng) }
        }
    }
    val nav = rememberNavState()
    val focus = remember { MapFocusState() }
    val chatFocus = remember { ChatFocusState() }

    // modal sheet vəziyyətləri
    var createOpen by remember { mutableStateOf(false) }
    var createVenue by remember { mutableStateOf<Partner?>(null) }
    // Loop 31: OTP ayrı-ayrı ekranları (e-poçt təsdiqi / şifrə sıfırlama)
    var authVerifyEmail by remember { mutableStateOf<String?>(null) }
    var authResetOpen by remember { mutableStateOf(false) }
    // Loop 31: dəvət linki deep-link (https://qoshul.az/r/{kod})
    val linkCtx = androidx.compose.ui.platform.LocalContext.current
    val referralCode = remember(linkCtx) {
        val act = linkCtx as? android.app.Activity
        val data = act?.intent?.data
        // Loop 68: tətbiqi açan intent (deep-link / bildiriş / launcher) loqda
        if (act != null) {
            az.qoshul.app.core.log.AppLog.life(
                "intent: action=${act.intent?.action} · data=" +
                    az.qoshul.app.core.log.LogFormat.clip(data?.toString() ?: "-", 200) +
                    " · extras=" + (act.intent?.extras?.keySet()?.joinToString(",") ?: "-"),
            )
        }
        if (data?.host == "qoshul.az" && data.pathSegments.firstOrNull() == "r") {
            data.pathSegments.getOrNull(1)?.takeIf { it.isNotBlank() }
        } else null
    }
    androidx.compose.runtime.LaunchedEffect(referralCode) {
        referralCode?.let { eng.referral.claimReferralCode(it) }
    }
    var assistantProposal by remember { mutableStateOf<EventProposal?>(null) }
    var finishEvent by remember { mutableStateOf<QoshulEvent?>(null) }

    // U2.4 (UI-10): AppShell-ə ötürülən lambda-lar stabilləşdirilir —
    // yoxsa hər emit-də yeni instansiyalar AppShell-in tam recompose-unu
    // məcbur edirdi (audit UI-10). Closure delegate üzərindən oxuyur/yazır.
    val openCreate: () -> Unit = remember { { createOpen = true } }
    val finishActivity: (QoshulEvent) -> Unit = remember { { e -> finishEvent = e } }
    val openChat: (QoshulEvent) -> Unit = remember { { e -> chatFocus.event(e.id) } }

    // D-128 (direktiv 2026-11-11: „qara/AMOLED temalarda animasiyalar arasında
    // ağ səhifə problemi həll olsun, temaya uyğun rəngli keçid animasiyası da
    // əlavə et“): kök qat TEMAYA UYĞUN fon daşıyır — (1) GlassNavHost push/pop
    // keçidinin yarı-şəffaf anlarında (D-134 2-fazalı keçid) arxada AĞ window
    // fonu deyil, tema rəngi görünür; (2) dizayn modu dəyişəndə (Ağ↔Qara↔Amoled)
    // fon yumşaq KEÇİR (animateColorAsState 400ms — „temaya uyğun keçid
    // animasiyası“), qəflən snap YOX. Window-un öz fonu Theme.kt-də (SideEffect)
    // tema rənginə boyanır — ilk kadr öncəsi flaşın qarşısı.
    val rootBg by animateColorAsState(
        targetValue = Q.background,
        animationSpec = tween(400, easing = Motion.ease),
        label = "rootBg",
    )
    Box(Modifier.fillMaxSize().background(rootBg)) {
        // D-188 (2026-11-28, direktiv: „giriş yoxlanılır / profil yüklənir
        // hissələrini tam sil; Google ilə girişdə ana menyu birbaşa gəlsin“):
        // loading ekranları TAM SİLİNDİ. Qərar məntiqi:
        //   1) Test eng-i (graph) — köhnə qayda: signedIn/onboarded.
        //   2) İstehsal: AuthManager.phase — SignedOut → AuthScreen;
        //      SignedIn(onboarded=true) → ANA MENYU; SignedIn(onboarded=false)
        //      → onboarding (yalnız yeni hesab; profil gələndə phase yenilənir).
        // Restart-da disk sessiyası AuthManager.start ilə sinxron oxunur —
        // istifadəçi dərhal ana menyu görür, heç bir loader yoxdur.
        // V2 (Addım 1): qərar gözlənilən iki an (start + onboarded=null)
        // artıq BREND SPLASH göstərir — ağ ekran flaşı yoxdur; məlumat
        // yükləmə əvvəlki kimi arxa planda asinxron gedir (splash bloklamır).
        val phase = graph?.let {
            // test eng-i: köhnə signedIn/onboarded qapıları
            if (!st.signedIn) az.qoshul.app.core.auth.AuthManager.Phase.SignedOut
            else az.qoshul.app.core.auth.AuthManager.Phase.SignedIn(st.onboarded)
        } ?: authPhaseTrigger
        when (phase) {
            is az.qoshul.app.core.auth.AuthManager.Phase.SignedOut -> when {
                // Loop 31: e-poçt təsdiqi — AYRI OTP ekranı
                authVerifyEmail != null -> az.qoshul.app.features.auth.EmailVerifyScreen(
                    email = authVerifyEmail!!,
                    engine = eng.auth,
                    onBack = { authVerifyEmail = null },
                    onVerified = { authVerifyEmail = null },
                )
                // Loop 31: şifrə sıfırlama — AYRI OTP ekranı (3 mərhələ)
                authResetOpen -> az.qoshul.app.features.auth.PasswordResetScreen(
                    onBack = { authResetOpen = false },
                    onDone = { authResetOpen = false },
                )
                else -> AuthScreen(
                    onSignedIn = { eng.auth.signIn() },
                    engine = eng.auth,
                    onOpenVerify = { authVerifyEmail = it },
                    onOpenReset = { authResetOpen = true },
                )
            }
            is az.qoshul.app.core.auth.AuthManager.Phase.SignedIn -> when (phase.onboarded) {
                // null → profil qərarı gözlənilir. V2 (Addım 1): bu an
                // artıq BOŞ deyil — brend splash (maskot dueti + „Bir
                // salamla başla!“) göstərilir; profil sorğusu arxa planda
                // gedir (D-188-in „loader YOX“ dili V2 ilə brendləşdi —
                // məlumat yüklənməsi ASİNXRON qalır, sadəcə ağ ekran yox).
                null -> az.qoshul.app.core.ui.QoshulSplash()
                true -> MainShell(
                    eng = eng, nav = nav, focus = focus, chatFocus = chatFocus,
                    openCreate = openCreate, finishActivity = finishActivity,
                    openChat = openChat,
                    onOpenCreateAtVenue = { v -> createVenue = v; createOpen = true },
                    onOpenAssistantCreate = { p -> assistantProposal = p; createOpen = true },
                )
                // false → yalnız YENİ hesab (serverdən onboarded=false)
                false -> OnboardingScreen(eng.profile, eng.venue, nav)
            }
            // app start anı (<1 kadr — sessiya diskdən oxunur): V2 splash
            null -> az.qoshul.app.core.ui.QoshulSplash()
        }
        // D-176 (ikinci dalğa): sync xətaları Snackbar — BoxScope daxilində
        // 0046: retry action ilə (passiv xəta bildirişi YOX)
        SyncErrorSnackbar(st.syncError, onRetry = { eng.sync.refreshFromServer() })
    }

    // — Modal sheet-lər (yaratma / bitirmə) —
    if (createOpen) {
        CreateEventSheet(
            eng.profile, eng.events, eng.tour,
            onDismiss = {
                createOpen = false
                createVenue = null
                assistantProposal = null
            },
            initial = assistantProposal,
            venue = createVenue,
            // Loop 37 (direktiv 6.1/6.2): „Tur“ kateqoriyası → xüsusi tur
            // axını (tur şirkəti paneli: avtobus, oturacaq, marşrut, dayanacaqlar)
            onOpenTourFlow = {
                createOpen = false
                createVenue = null
                assistantProposal = null
                nav.push(Route.TourCompany)
            },
        )
    }
    // D-055: finishEvent axını İNDİ canlıdır — əvvəl heç kim bu state-i
    // yazmırdı (EventDetail onFinishActivity {} idi), FinishActivitySheet
    // (QR → şəkil → taq → XP) 695 sətirlik ölü kod idi.
    finishEvent?.let { ev ->
        FinishActivitySheet(profile = eng.profile, events = eng.events, venue = eng.venue,
                event = ev, onDismiss = { finishEvent = null })
    }


}

/**
 * D-188: ANA MENYU qabı — AppShell (4 tab) + push-ekran路由. Loading
 * ekranları silindi; AuthManager SignedIn(onboarded=true) verdikdə
 * birbaşa buraya düşülür.
 */
@Composable
private fun MainShell(
    eng: EngineGraph,
    nav: NavState,
    focus: MapFocusState,
    chatFocus: ChatFocusState,
    openCreate: () -> Unit,
    finishActivity: (QoshulEvent) -> Unit,
    openChat: (QoshulEvent) -> Unit,
    onOpenCreateAtVenue: (Partner) -> Unit,
    onOpenAssistantCreate: (EventProposal) -> Unit,
) {
    GlassNavHost(
        nav = nav,
        home = {
            AppShell(
                eng = eng,
                nav = nav,
                onOpenCreate = openCreate,
                focus = focus,
                chatFocus = chatFocus,
                onFinishActivity = finishActivity,
                onOpenChat = openChat,
            )
        },
    ) { route ->
        RouteScreen(
            route = route,
            eng = eng,
            nav = nav,
            focus = focus,
            chatFocus = chatFocus,
            onOpenCreateAtVenue = onOpenCreateAtVenue,
            onOpenAssistantCreate = onOpenAssistantCreate,
        )
    }
}

/**
 * D-176: syncError Snackbar — shell daxilində xəta baş olanda (metadata
 * report xətası, kritik rollback) istifadəçiyə qısa bildiriş göstərir.
 * 0046 (dizayn-audit): xəta PASSİV GÖSTƏRİLMİR — „Yenidən cəhd et“
 * action-ı ilə gəlir (M3: error state həmişə bərpa yolunu təklif edir).
 * Xəta boş olanda heç nə göstərilmir; eyni mətn təkrar göstərilmir.
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.SyncErrorSnackbar(
    syncError: String,
    onRetry: () -> Unit,
) {
    if (syncError.isEmpty()) return
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    LaunchedEffect(syncError) {
        val result = snackbar.showSnackbar(
            syncError,
            actionLabel = "Yenidən cəhd et",
            duration = androidx.compose.material3.SnackbarDuration.Long,
        )
        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) onRetry()
    }
    androidx.compose.material3.SnackbarHost(
        hostState = snackbar,
        modifier = Modifier.align(Alignment.BottomCenter),
    )
}

/** Push-ekran yönləndirməsi. */
@Composable
private fun RouteScreen(
    route: Route,
    eng: EngineGraph,
    nav: NavState,
    focus: MapFocusState,
    chatFocus: ChatFocusState,
    onOpenCreateAtVenue: (Partner) -> Unit,
    onOpenAssistantCreate: (EventProposal) -> Unit,
) {
    // Loop 31: hər ekran baxışı analitikaya düşür (screen_view)
    androidx.compose.runtime.LaunchedEffect(route) {
        az.qoshul.app.core.analytics.Analytics.screen(
            route::class.simpleName ?: "Route",
        )
    }
    when (route) {
        // V3: köhnə Kəşf evi (axarın başlığından açılır — axtarış/tədbir kəşfi)
        Route.Partners -> PartnersScreen(eng.venue, nav, onOpenCreateAtVenue)
        Route.Assistant -> AssistantScreen(eng.assistant, nav,
            onOpenCreate = { lastProposal(eng)?.let(onOpenAssistantCreate) })
        Route.Notifications -> NotificationsScreen(eng.notif, nav)
        Route.Match -> MatchScreen(eng.people, eng.venue, nav,
            onOpenChat = { p -> chatFocus.friend(p.id) })
        // D-202: Sənə uyğun insanlar — SIFIRDAN server tərəfli ekran
        Route.People -> az.qoshul.app.features.people.PeopleScreen(
            eng.people, nav, onOpenChat = { id -> chatFocus.friend(id) })
        // D-203: şəkil editoru (kəs → təsdiq → kayd et → DB)
        is Route.ImageEditor -> az.qoshul.app.features.media.ImageEditorScreen(
            az.qoshul.app.features.media.ImageEditorKind.valueOf(route.kind),
            nav, eng.profile, eng.events, route.uri, route.eventId,
        )
        Route.Coupons -> CouponsScreen(eng.venue, nav)
        Route.Reservations -> ReservationsScreen(eng.venue, nav)
        Route.XpCard -> XpCardScreen(eng.venue, nav)
        Route.Settings -> SettingsScreen(eng.auth, eng.profile, eng.people, eng.xp, nav)
        Route.Safety -> SafetyScreen(nav)
        Route.Quiz -> PersonalityQuizScreen(eng.profile, nav) // D-056
        Route.TaskCenter -> TaskCenterScreen(eng.profile, nav) // D-155
        Route.MyCoupons -> az.qoshul.app.features.coupons.MyCouponsScreen(eng.qr, nav) // Loop 28
        Route.AdminApply -> az.qoshul.app.features.admin.AdminApplyScreen(eng.profile, eng.venue, eng.xp, eng.admin, nav) // Loop 29
        Route.AdminPanel -> az.qoshul.app.features.admin.AdminPanelScreen(eng.profile, eng.venue, eng.xp, eng.admin, nav) // Loop 29
        Route.TourCompany -> az.qoshul.app.features.tours.TourCompanyPanelScreen(eng.events, eng.tour, eng.admin, nav) // Loop 30
        is Route.TourDetail -> az.qoshul.app.features.tours.TourDetailScreen(eng.events, eng.tour, eng.admin, nav, route.tourId) // Loop 30
        Route.ProfileEdit -> ProfileEditScreen(eng.profile, nav) // D-112
        Route.History -> az.qoshul.app.features.history.HistoryScreen(eng.history, nav) // Loop 31
        Route.Referrals -> az.qoshul.app.features.referrals.ReferralScreen(eng.referral, nav) // Loop 31
        Route.Analytics -> az.qoshul.app.features.admin.AnalyticsScreen(nav) // Loop 31
        is Route.VenueDetail -> VenueDetailScreen(eng.events, eng.venue, eng.admin, eng.notif, eng.ecosystem, eng.qr, nav, route.venueId, focus)
        is Route.QrScanner -> az.qoshul.app.features.qr.QrScannerScreen(eng.qr, eng.sync, nav, route.purpose, route.ref) // Loop 33
    }
}

/** Assistant-dan son [TƏDBİR] təklifi (create sheet prefill). */
private fun lastProposal(eng: EngineGraph): EventProposal? {
    val lastAi = eng.state.value.assistantMsgs.lastOrNull { !it.mine } ?: return null
    return parseAssistantEvent(lastAi.body).proposal
}

