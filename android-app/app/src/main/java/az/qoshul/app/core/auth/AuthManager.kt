package az.qoshul.app.core.auth

import android.content.Context
import az.qoshul.app.core.backend.BackendConfig
import az.qoshul.app.core.backend.SupabaseBackend
import com.russhwolf.settings.Settings
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * D-188 (2026-11-28, direktiv: „giriş sistemini tam sıfırdan yarat; „giriş
 * yoxlanılır“ / „profil yüklənir“ ekranlarını tam sil; Google ilə girişdə
 * ana menyu direkt gəlsin; mövcud hesab sahibi onboarding suallarını
 * yenidən GÖRMƏMƏLİDİR“): VAHİD qərar mərkəzi.
 *
 * AXIN (loading ekranları YOXDUR):
 *   app start → disk sessiyası (AuthManager.start, sinxron + collector) →
 *     sessiya yoxdur → AuthScreen (dərhal)
 *     sessiya var  → SignedIn(cachedOnboarded):
 *        cached=true  → ANA MENYU birbaşa (restart, keşdən)
 *        cached=null  → tematik fon (<1 s, mətn/spinner YOX) → profil
 *                       gəlir → onboarded=true → ANA MENYU; false → onboarding
 *
 * Giriş (Google/email/OTP) → eyni qərar zənciri. Mövcud istifadəçi heç
 * vaxt onboarding suallarını görmür: onboarding YALNIZ serverdən
 * onboarded=false gələndə açılır.
 *
 * ONBOARDED KEŞİ (restart ani açılışı üçün): Settings("qoshul_auth")-də
 * saxlanılır; onProfileLoaded(true) yazır, resetToSignedOut təmizləyir.
 * Keş köhnə olsa (hesab dəyişikliyi) profil gələndə özünü düzəltməyə
 * davam edir — SignedIn(onboarded) serverdən gələnlə əvəz olunur.
 *
 * Google axını rəsmi sənəd pariteti (supabase.com/docs/guides/auth/
 * social-sign-in/auth-google — Kotlin): raw nonce (UUID) → SHA-256 hex →
 * Google-a HASHED, Supabase-a RAW; WEB client ID (setServerClientId)
 * m4 /config-dən dinamik. Xətalar burada UDULMUR — AuthScreen göstərir.
 */
object AuthManager {

    /**
     * UI qərarı. [onboarded]=null → profil qərarı gözlənilir (tematik fon,
     * loader YOX); true → ana menyu; false → onboarding (yalnız yeni hesab).
     */
    sealed interface Phase {
        data object SignedOut : Phase
        data class SignedIn(val onboarded: Boolean?) : Phase
    }

    data class AuthUiState(val phase: Phase? = null)

    private val stateV = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = stateV

    /**
     * Onboarded keşi (restart ani ana menyu). Android-də SharedPreferences
     * (multiplatform-settings-no-arg). LAZY + müdafiəli: JVM unit testlərində
     * settings-no-arg jar native hissəsi olmadığından sinif inicializatoru
     * ExceptionInInitializerError verirdi (bütün AuthManager istifadə edən
     * testlər sınyırdı) — beləliklə class-load təmizdir, xəta halında
     * yalnız in-memory keş qalır (funksional davranış, restart keşi yox).
     */
    private val cache: Settings? by lazy { runCatching { Settings() }.getOrNull() }
    // 0009 (sahib direktivi: „hesab yaradılarkən səhvən ana ekranın
    // görünməsi ehtimalını aradan qaldır“): keş ARTIQ İSTİFADƏÇİYƏ AİDDİR.
    // Əvvəl „onboarded=true“ keşi qlobal idi — əvvəlki hesabdan qalan keş
    // YENİ qeydiyyatda SignedIn(true) verirdi → ana menyu GÖRÜNÜRDÜ, sonra
    // profil gələndə onboarding-ə düşürdü (flash). İndi keş user-id ilə
    // yazılır; başqa hesabın sessiyası açılanda keş ETİBARSIZDIR (null →
    // profil qərarı gözlənilir, ana ekran YOX).
    @Volatile private var memOnboarded: Pair<String, Boolean>? = null // (userId, true)

    private fun currentUserId(): String? = runCatching {
        SupabaseBackend.client?.auth?.currentUserOrNull()?.id
    }.getOrNull()

    private var cachedOnboarded: Boolean?
        get() {
            val uid = currentUserId() ?: return null
            val mem = memOnboarded
            if (mem != null) return if (mem.first == uid) mem.second else null
            return cache?.let {
                runCatching {
                    if (!it.hasKey("onboarded")) return null
                    val cachedUser = if (it.hasKey("onboarded_user")) it.getString("onboarded_user", "") else ""
                    // başqa istifadəçinin keşi → etibarsız
                    if (cachedUser == uid) true else null
                }.getOrNull()
            }
        }
        set(v) {
            val uid = currentUserId()
            memOnboarded = if (v == true && uid != null) uid to true else null
            val _r1 = runCatching {
                if (v == true && uid != null) {
                    cache?.putBoolean("onboarded", true)
                    cache?.putString("onboarded_user", uid)
                } else {
                    cache?.remove("onboarded")
                    cache?.remove("onboarded_user")
                }
            }
        }

    /** App-scope collector — yalnız İLK qərar üçün (sonra özünü dayandırır).
     *  LAZY: JVM unit testlərində Dispatchers.Main yoxdur — statik init
     *  partlamasın (yalnız start() çağırılanda yaranır, testlər keçir). */
    private val scope: CoroutineScope by lazy {
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }
    private var decideJob: kotlinx.coroutines.Job? = null

    /** Loop 21: profil reload retry qaynağı — MainActivity engine-i bura
     *  bağlayır (AuthManager → AppEngine asılılığı YARADILMIR; tərs
     *  asılılığı hook kəsir — böyük layihə taktikası: service locator
     *  əvəzinə callback injection). */
    @Volatile var onRetryProfile: (() -> Unit)? = null

    /** Loop 21: profil reload retry sayğacı (onProfileLoaded sıfırlayır). */
    @Volatile private var profileRetries: Int = 0

    /** App start-da BİR dəfə çağırılır (MainActivity).
     *  Loop 21: `started` bayrağı — activity recreate-də İKİNCİ decideJob
     *  + ikinci collector yaranırdı (eyni status iki dəfə emal olunurdu).
     *  Qərar proses-səviyyəlidir; bir dəfə qərar verildi, təkrar YOX. */
    @Volatile private var started = false

    fun start() {
        if (started) return
        started = true
        profileRetries = 0
        val client = SupabaseBackend.client
        if (client == null) {
            // Konfiqurasiya yoxdur (fork PLACEHOLDER build) → AuthScreen
            az.qoshul.app.core.log.AppLog.auth("start: Supabase klienti yoxdur → SignedOut")
            stateV.value = AuthUiState(phase = Phase.SignedOut)
            return
        }
        // (a) DƏRHAL yoxla — diskdən bərpa olunan sessiya adətən hazır olur:
        //     keş onboarded=true → ANA MENYU birbaşa (heç bir gözləmə yox).
        val st = client.auth.sessionStatus.value
        if (st is SessionStatus.Authenticated) {
            val cached = cachedOnboarded
            az.qoshul.app.core.log.AppLog.auth(
                "start: disk sessiyası hazır → SignedIn(onboarded=$cached) · status=$st",
            )
            stateV.value = AuthUiState(phase = Phase.SignedIn(cached))
            return
        }
        az.qoshul.app.core.log.AppLog.auth("start: disk sessiyası hazır deyil · status=$st → awaitInitialization")
        // (b) D-192 (sahib direktivi: „girişdən sonra kəsdə yazılması,
        //     sonrakı açılışda hesabdan ÇIXMAMASI“): SDK `init()`-i
        //     storage-dən asinxron yükləyir; boş storage-də status
        //     `Initializing`-də QALIR (supabase-kt 3.9.0 AuthImpl:
        //     `NotAuthenticated` yalnız `clearSession`-də qoyulur —
        //     `loadFromStorage` uğursuz olanda status DƏYİŞMİR!).
        //     Köhnə collect bunu gözləyib relationship-də ilişirdi.
        //     Həll: awaitInitialization() (SDK-nin öz API-si — status
        //     `Initializing`-dən çıxana qədər gözləyir), SONRA:
        //       Authenticated → SignedIn (keşlə) — restart davamı;
        //       digər hal     → SignedOut (həqiqətən sessiya yoxdur).
        //     `Initializing` pəncərəsində UI-da loader YOX (tematik fon).
        if (decideJob?.isActive == true) return
        decideJob = scope.launch {
            try {
                // storage yükləməsi bitənə qədər (adətən <200 ms).
                // 5 s müdafiə timeout-u: zəif şəbəkədə SDK-ın init-time
                // refresh retry loop-u statusu `Initializing`-də saxlaya
                // bilər — sonsuz gözləmə YOX, aşağıdakı yoxlama qərar verir.
                kotlinx.coroutines.withTimeoutOrNull(5_000L) {
                    client.auth.awaitInitialization()
                }
            } catch (_: Exception) { /* SDK init xətası — aşağıdakı yoxlama öz qərarını verir */ }
            val final = client.auth.sessionStatus.value
            val next = if (final is SessionStatus.Authenticated) {
                Phase.SignedIn(cachedOnboarded)
            } else if (final is SessionStatus.Initializing &&
                client.auth.currentSessionOrNull() != null
            ) {
                // D-192: status hələ `Initializing`-dir, amma diskdən sessiya
                // GƏLİB (refresh loop-da) — istifadəçini ÇIXARMA (sessiya
                // var!); engine RPC-ləri SDK auto-refresh-inə güvənir.
                Phase.SignedIn(cachedOnboarded)
            } else {
                Phase.SignedOut
            }
            // Loop 68: ilk qərar diaqnostika loqunda — „niyə onboarding-ə
            // düşdü / niyə ana menyu açıldı“ sualının cavabı budur.
            az.qoshul.app.core.log.AppLog.auth(
                "start qərarı: status=$final · disk sessiyası=" +
                    (client.auth.currentSessionOrNull() != null) + " · phase=$next",
            )
            stateV.value = AuthUiState(phase = next)
            // D-192: daimi gözətçi — İLK qərardan SONRA gələn real
            // `NotAuthenticated` (server session_missing → clearSession,
            // və ya ayarlardan çıxış) UI-a DƏRHAL çatır; `Initializing`
            // qarışıklığı yoxdur (yalnız qərarlı statuslara baxır).
            client.auth.sessionStatus.collect { s ->
                az.qoshul.app.core.log.AppLog.auth("sessiya statusu → $s")
                if (s is SessionStatus.NotAuthenticated) {
                    resetToSignedOut()
                }
            }
        }
    }

    /**
     * Google girişi — tam axın (credential + IDToken grant + e-poçt
     * yoxlaması SupabaseBackend-də). Xəta atılır (AuthScreen göstərir);
     * uğurda phase=SignedIn(cachedOnboarded).
     */
    suspend fun signInWithGoogle(context: Context) {
        SupabaseBackend.signInWithGoogle(context, requireClientId())
        onSessionOpened()
    }

    /**
     * D-188: AuthScreen email/OTP/signup yolları sessiyanı ÖZLƏRİ açır
     * (SupabaseBackend.signUp/signIn/verifyOtp) — bura yalnız qərar üçün
     * gəlirlər. Google yolu ilə eyni phase keçidi.
     */
    fun onEmailSignedIn() {
        onSessionOpened()
    }

    /**
     * Profil oxundu — AppEngine.applyServerData çağırır. Serverdən gələn
     * [onboarded] keşi yazır və phase-i final qərarına salır: true → ana
     * menyu, false → onboarding (yalnız yeni hesab). Mövcud istifadəçi
     * (onboarded=true) onboarding suallarını heç vaxt görmür.
     */
    fun onProfileLoaded(onboarded: Boolean) {
        profileRetries = 0
        az.qoshul.app.core.log.AppLog.auth(
            "profil yükləndi · onboarded=$onboarded → " +
                (if (onboarded) "ana menyu" else "onboarding"),
        )
        if (onboarded) cachedOnboarded = true
        stateV.value = AuthUiState(phase = Phase.SignedIn(onboarded))
    }

    /**
     * Profil oxunmadı (şəbəkə xətası) — engine refresh onFailure çağırır.
     *
     * Loop 21 (sahib direktivi: „səhvən və ya yenidən başlatmada hesabdan
     * çıxış etməyin olmadığına əmin ol“): sessiya CANLI (Authenticated)
     * ikən onboarding-ə dərhal düşmək istifadəçiyə „hesabdan çıxdım“
     * görünüşü verirdi. İndi: onboarded keşi yoxdursa belə, əvvəlcə
     * backoff ilə RETRY (2s/4s/8s; tematik fon qalır, mətn/spinner YOX);
     * 3 uğursuz cəhddən sonra klassik fallback (onboarding öz RPC
     * yoxlaması ilə yenidən cəhd imkanı verir). Keş onboarded=true
     * olsa ana menyu onsuz da qalır (optimist; xəta Snackbar-la görünür).
     */
    fun onProfileLoadFailed() {
        val cur = stateV.value.phase
        if (cur is Phase.SignedIn && cur.onboarded == null) {
            if (profileRetries < 3 && sessionAuthenticated()) {
                profileRetries++
                az.qoshul.app.core.log.AppLog.auth(
                    "profil yüklənmədi · ${2000L * profileRetries} ms sonra yenidən cəhd " +
                        "($profileRetries/3) · phase dəyişmir",
                )
                scope.launch {
                    kotlinx.coroutines.delay(2000L * profileRetries)
                    onRetryProfile?.invoke()
                }
                return // phase DƏYİŞMİR — tematik fon, onboarding YOX
            }
            profileRetries = 0
            az.qoshul.app.core.log.AppLog.auth(
                "profil yüklənmədi · cəhdlər bitdi → onboarding fallback (phase=$cur)",
            )
            stateV.value = AuthUiState(phase = Phase.SignedIn(false))
        }
    }

    /** Sessiya realca canlıdırmı (diskdən bərpa edilmiş access/refresh). */
    private fun sessionAuthenticated(): Boolean = runCatching {
        val st = SupabaseBackend.client?.auth?.sessionStatus?.value
        st is SessionStatus.Authenticated
    }.getOrDefault(false)

    /** Çıxış — AuthScreen-ə qaytar; onboarded keşini də təmizlə. */
    suspend fun signOut(context: Context? = null) {
        try {
            SupabaseBackend.signOut(context)
        } finally {
            resetToSignedOut()
        }
    }

    /** Engine.signOut / uğursuz girişlər üçün — keş təmizliklə birlikdə. */
    fun resetToSignedOut() {
        cachedOnboarded = null
        az.qoshul.app.core.log.AppLog.auth("phase → SignedOut")
        stateV.value = AuthUiState(phase = Phase.SignedOut)
    }

    // ── daxili ──

    private fun onSessionOpened() {
        val cur = SupabaseBackend.client?.auth?.sessionStatus?.value
        val authed = cur is SessionStatus.Authenticated
        val cached = cachedOnboarded
        az.qoshul.app.core.log.AppLog.auth(
            "sessiya açıldı · status=$cur · onboarded keşi=$cached → " +
                (if (authed) "SignedIn" else "SignedOut"),
        )
        stateV.value = if (authed) {
            AuthUiState(phase = Phase.SignedIn(cached))
        } else {
            AuthUiState(phase = Phase.SignedOut)
        }
    }

    private suspend fun requireClientId(): String {
        SupabaseBackend.fetchGoogleConfig()
        return BackendConfig.activeGoogleClientId
            ?: error("Google girişi konfiqurasiya olunmayıb (Web klient ID yoxdur)")
    }
}
