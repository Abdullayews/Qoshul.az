@file:Suppress("DEPRECATION")

package az.qoshul.app.core.backend

import android.content.Context
import androidx.core.graphics.scale
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import az.qoshul.app.BuildConfig
import az.qoshul.app.core.log.AppLog
import az.qoshul.app.core.log.LogFormat
import az.qoshul.app.core.log.SupabaseLogSink
import az.qoshul.app.core.log.appNetLog
import az.qoshul.app.core.safety.Safety
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.JsonPrimitive
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.providers.builtin.OTP
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.rpc
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.auth.SettingsSessionManager
import io.github.jan.supabase.logging.LogLevel
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds
import java.security.MessageDigest
import java.util.UUID

/**
 * D-151 (2026-11-25, direktiv: „demo məntiqi heç olmasın; supabase və
 * google login aktiv olsun“): VAHİD app-scope Supabase klienti.
 *
 * Əvvəlki arxitekturada iki ayrı client var idi — SupabaseAuth (yalnız
 * Auth modulu) və SupabaseSync (yalnız Postgrest) → login-dən sonra RPC-lər
 * ANON token ilə gedirdi, RLS „to authenticated“ siyasətləri hamısını
 * bloklayırdı. İndi: BİR client, hər iki modul — sessiya JWT-si bütün
 * RPC-lərə avtomatik düşür.
 *
 * Sessiya persistence (D-151): SettingsSessionManager (multiplatform-settings,
 * Android-də SharedPreferences) — app restart-dan sonra login QALIR; access
 * token auto-refresh auth-kt daxilindədir.
 *
 * versiya pin (D-166): V3 TƏMİZ — supabase-kt 3.9.0 + auth-kt 3.9.0 +
 * postgrest-kt 3.9.0, hamısı eyni versiya xətti; namespace
 * `io.github.jan.supabase.auth` (köhnə `.gotrue` qatı 2.6.1 TAM silindi —
 * DEX-də iki paralel auth qatı yaşayırdı, z35 serializer konfliktinin
 * mənbəyi idi).
 *
 * Təhlükəsizlik (qayda 3/D-080): yalnız ANON_KEY; SERVICE_ROLE_KEY
 * klientə heç vaxt düşmür.
 */
object SupabaseBackend {

    /** JVM testləri üçün açıq (şəbəkə çağırışı YOXDUR — yalnız konstruksiya). */
    // Loop 68: httpConfig SDK-nin daxili API-sidir (@SupabaseInternal) —
    // yalnız NetLog plugin-ini quraşdırmaq üçün açılır; başqa heç nə dəyişmir.
    @OptIn(io.github.jan.supabase.annotations.SupabaseInternal::class)
    val client: SupabaseClient? = runCatching {
        require(BackendConfig.isConfigured) {
            "Supabase konfiqurasiyası tamamlanmayıb (SUPABASE_URL/ANON_KEY)"
        }
        createSupabaseClient(
            supabaseUrl = BackendConfig.supabaseUrl,
            supabaseKey = BackendConfig.supabaseAnonKey,
        ) {
            requestTimeout = 20.seconds // D-190: supabase-kt #861 — builder property-si (httpConfig HttpTimeout iqnor edilir)
            // Loop 68: diaqnostika loqu — hər HTTP sorğu/cavab (NetLogger) +
            // SDK-nin daxili hadisələri (sessiya yüklənməsi, token yenilənməsi).
            httpConfig { appNetLog("supabase") }
            defaultLogLevel = LogLevel.DEBUG
            defaultLoggingFactory = { _ -> SupabaseLogSink }
            install(Auth) {
                sessionManager = SettingsSessionManager(Settings())
            }
            install(Postgrest)
            // AND-001: "yazır" göstəricisi realtime kanallarından istifadə edir; plugin
            // quraşdırılmayıbsa kitabxana `client.realtime` çağırışında istisna atır.
            install(Realtime) {
                // DEBUG səviyyəsi hər mesajın payload-nı yazır; INFO = qoşulma,
                // yenidən qoşulma, xəta və xəbərdarlıqlar (typing broadcast sellənməsi yox).
                logLevel = LogLevel.INFO
            }
        }
    }.getOrElse {
        if (BackendConfig.isConfigured) {
            // Yalnız real konfiqurasiya xətası loglanır (fork PLACEHOLDER buildi səssizdir)
            Safety.onCaught?.invoke("SupabaseBackend", it)
        }
        null
    }

    /** Loop 65: aktiv sessiya JWT-si (crash report yükləməsi üçün) —
     *  oturum yoxdursa null. Sinxron, main-thread təhlükəsizdir
     *  (yalnız lokal cache oxunur). */
    fun currentJwt(): String? = runCatching {
        client?.auth?.currentAccessTokenOrNull()
    }.getOrNull()

    private fun requireClient(): SupabaseClient =
        client ?: error("Supabase client hazır deyil (SUPABASE_URL/ANON_KEY yoxlan)")

    // ── Autentifikasiya (GoTrue) ──

    /**
     * Qeydiyyat — email+şifrə. Autoconfirm on olduğu üçün sessiya dərhal
     * açılır; profil adı raw_user_meta_data-ya düşür (profiles cədvəli
     * auth.users triggeri ilə yaradılır — 0002 sxemi).
     *
     * D-191 (spec §2A „email verification, if enabled“): return dəyəri
     * göstərir ki, sessiya AÇILDI, yoxsa e-poçt təsdiqi GÖZLƏNİLİR.
     * autoconfirm OFF olanda GoTrue sessiya qaytarmır (`null` session) —
     * UI bu halda „e-poçtunu təsdiqlə“ state-inə keçir, səssiz SignedOut
     * YOX (istifadəçi nə baş verdiyini bilməli idi).
     */
    suspend fun signUp(email: String, password: String, fullName: String?): Boolean {
        AppLog.auth("qeydiyyat email=$email ad=${!fullName.isNullOrBlank()}")
        try {
            requireClient().auth.signUpWith(Email) {
                this.email = email
                this.password = password
                if (!fullName.isNullOrBlank()) {
                    data = buildJsonObject { put("full_name", fullName) }
                }
            }
        } catch (t: Throwable) {
            AppLog.auth("qeydiyyat UĞURSUZ: ${LogFormat.throwable(t, 3)}")
            throw t
        }
        // SessionStatusAuthenticated → dərhal sessiya; NotAuthenticated →
        // e-poçt təsdiqi gözlənilir (autoconfirm off) və ya signup rədd edildi
        val authed = client?.auth?.sessionStatus?.value is SessionStatus.Authenticated
        AppLog.auth("qeydiyyat cavabı: sessiya=${if (authed) "açıldı" else "açılmadı (e-poçt təsdiqi gözlənilir)"}")
        return authed
    }

    /** Giriş — email + şifrə. */
    suspend fun signIn(email: String, password: String) {
        AppLog.auth("giriş email=$email")
        try {
            requireClient().auth.signInWith(Email) {
                this.email = email
                this.password = password
            }
        } catch (t: Throwable) {
            AppLog.auth("giriş UĞURSUZ: ${LogFormat.throwable(t, 3)}")
            throw t
        }
        AppLog.auth("giriş OK · user=${currentUserId()}")
    }

    /** 6 rəqəmli email OTP göndər (mövcud hesab üçün; yenisi yaradılmır). */
    suspend fun sendEmailOtp(email: String) {
        AppLog.auth("OTP göndərildi email=$email")
        requireClient().auth.signInWith(OTP) {
            this.email = email
            createUser = false
        }
    }

    /** OTP təsdiqi — Email.EMAIL həm MAGIC_LINK, həm SIGNUP kodlarını əhatə edir. */
    suspend fun verifyOtp(email: String, code: String) {
        AppLog.auth("OTP təsdiqi email=$email")
        requireClient().auth.verifyEmailOtp(
            type = OtpType.Email.EMAIL, email = email, token = code,
        )
    }

    /**
     * Loop 31 (sahib direktivi: „email və şifrə sıfırlama yerlərində otp
     * kod sisteminə keçirt“): ŞİFRƏ SIFIRLAMA OTP-si — EMAIL_RECOVERY kodu
     * təsdiqlənir, sessiya açılır; yeni şifrə [updatePassword] ilə qoyulur.
     */
    suspend fun verifyOtpForRecovery(email: String, code: String) {
        AppLog.auth("şifrə sıfırlama OTP təsdiqi email=$email")
        requireClient().auth.verifyEmailOtp(
            type = OtpType.Email.RECOVERY, email = email, token = code,
        )
    }

    /** Loop 31: e-poçt təsdiq kodunu YENİDƏN göndər (resend, 60s cooldown serverdə). */
    suspend fun resendEmailVerification(email: String) {
        AppLog.auth("təsdiq kodu yenidən göndərilir email=$email")
        requireClient().auth.resendEmail(
            type = OtpType.Email.EMAIL, email = email,
        )
    }

    /** „Şifrəni unutdum“ — e-poçta yeniləmə linki (SITE_URL-a yönlənir). */
    suspend fun resetPassword(email: String) {
        AppLog.auth("şifrə yeniləmə linki email=$email")
        requireClient().auth.resetPasswordForEmail(email)
    }

    /**
     * Google native sign-in (D-150 → D-155) — Credential Manager.
     *
     * D-155 (2026-11-25, „konfiqurasiya xətası“ diaqnozu): Google rəsmi
     * sənədlərinə görə setServerClientId yalnız WEB tipli ID qəbul edir;
     * istifadəçinin yaratdığı ANDROID tipli ID burada DEVELOPER_ERROR
     * verirdi. Həll: Credential Manager ilə aud=ANDROID_ID token alınır,
     * doğrulamani M4 servisi edir (Google JWKS RS256 + nonce), sessiya
     * GoTrue admin API ilə açılır → importSession.
     *
     * Nonce qaydası: raw nonce (UUID) → SHA-256 HEX → Google-a HASHED gedir
     * (setNonce), M4-ə RAW gedir — server hash edib token-in nonce claim-i
     * ilə yoxlayır (replay qoruması).
     *
     * @param serverClientId ANDROID client ID (Google Cloud „Android“ tipli
     *   OAuth klienti, paket+SHA-1 ilə). Web klient gələcəkdə yaradılarsa
     *   bu axın dəyişməz qalır — M4 aud siyahısına WEB ID də qəbul edir.
     */
    suspend fun signInWithGoogle(context: Context, serverClientId: String) {
        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = sha256Hex(rawNonce)

        // D-156 (28444 xətası): setServerClientId yalnız WEB tipli ID
        // qəbul edir. serverClientId parametri WEB ID olmalıdır — dinamik
        // olaraq m4 /config-dən gəlir (fetchGoogleConfig).
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(serverClientId)
            .setNonce(hashedNonce)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        // D-192 (sahib direktivi: „girişdən sonra kəsdə yazılması, sonrakı
        // açılışda hesabdan çıxmaması“): girişdən ƏVVƏL könüllü signOut
        // SİLİNDİ. Köhnə D-182 yanaşması zərərli idi — istifadəçi Google
        // dialoqunu LƏĞV ETSƏ (GetCredentialCancellationException) yeni
        // sessiya AÇILMIR, amma köhnə sessiya ARTIQ SİLİNMİŞDİ → növbəti
        // açılışda istifadəçi hesabdan çıxmış görünürdü. Artıq:
        //   * dialoq ləğvi → köhnə sessiya toxunulmaz qalır;
        //   * uğurlu yeni giriş → SDK `signInWith(IDToken)` yeni sessiyanı
        //     SettingsSessionManager-ə AVTOMATİK yazır (autoSaveToStorage),
        //     köhnə session eyni açarla overwrite olur — e-poçt müqayisəsi
        //     (aşağıda) yanlış hesabı yoxlayır və uyğunsuzluqda xəta atır.

        // D-190: FƏRQLƏNDİRİLMİŞ xəta emalı + fallback. Rəsmi sənəd
        // (developer.android.com/identity/sign-in/credential-manager-
        // troubleshooting-guide) və supabase-kt #659 üzrə:
        //   NoCredentialException → cihazda istifadə oluna bilən Google
        //     hesabı/sessiyası yoxdur → GetSignInWithGoogleOption (button
        //     flow) ilə TƏKRAR — həmişə Google öz UI-ni göstərir;
        //   GetCredentialInterruptedException → istifadəçi ayarlara keçib
        //     qayıdıb → təhlükəsiz retry (eyni opsiya);
        //   GetCredentialCancellationException → istifadəçi ÖZÜ bağladı →
        //     retry YOX (səssiz qayıt), auto-retry təkrar dialoqu doğur.
        val cm = CredentialManager.create(context)
        AppLog.auth("Google girişi: Credential Manager açılır (serverClientId var=${serverClientId.isNotBlank()})")
        val result = try {
            cm.getCredential(context = context, request = request)
        } catch (e: NoCredentialException) {
            AppLog.auth("Google girişi: hesab tapılmadı → „Sign in with Google“ düymə axını")
            val buttonRequest = GetCredentialRequest.Builder()
                .addCredentialOption(
                    GetSignInWithGoogleOption.Builder(serverClientId)
                        .setNonce(hashedNonce)
                        .build(),
                )
                .build()
            cm.getCredential(context = context, request = buttonRequest)
        } catch (e: GetCredentialInterruptedException) {
            // yalnız 1 dəfə — istifadəçi ayarlar səhifəsindən qayıdıb
            AppLog.auth("Google girişi: kəsildi (ayarlar) → təkrar sınaq")
            cm.getCredential(context = context, request = request)
        }
        val googleIdTokenCredential = GoogleIdTokenCredential
            .createFrom(result.credential.data)
        val googleIdToken = googleIdTokenCredential.idToken
        AppLog.auth("Google ID token alındı → GoTrue IDToken grant")

        // D-190: IDToken grant RETRY (supabase-kt #861 — flaky şəbəkədə
        // HttpRequestTimeoutException). Grant idempotentdir (GoTrue-da
        // nonce yoxlaması stateless claim müqayisəsidir) → eyni
        // idToken+nonce cütlüyü ilə təkrar təhlükəsizdir. Yalnız şəbəkə
        // xətalarında (timeout/connect) retry; 4xx biznes xətaları YOX.
        var lastNetErr: Exception? = null
        for (attempt in 1..3) {
            try {
                requireClient().auth.signInWith(IDToken) {
                    idToken = googleIdToken
                    provider = Google
                    nonce = rawNonce
                }
                lastNetErr = null
                break
            } catch (e: Exception) {
                // Biznes xətaları (400/422/401 RestException və s.) —
                // retry-ilə düzəlməz, yuxarıya buraxılır.
                if (!isRetryableNetError(e)) {
                    AppLog.auth("Google IDToken grant XƏTA (biznes): ${LogFormat.throwable(e, 3)}")
                    throw e
                }
                AppLog.auth("Google IDToken grant şəbəkə xətası (cəhd $attempt/3): ${e.javaClass.simpleName}")
                lastNetErr = e
                if (attempt < 3) kotlinx.coroutines.delay(500L * attempt)
            }
        }
        if (lastNetErr != null) throw IllegalStateException(
            "Şəbəkə xətası — Google girişi təsdiqlənə bilmədi (3 cəhd). " +
                "İnternet bağlantısını yoxla və yenidən cəhd et.",
        )

        // P0.2 (D-182): E-POÇT MÜQAYİSƏSİ — seçilmiş Google hesabının
        // e-poçtu ilə GoTrue sessiyasının e-poçtu UYĞUN OLMALIDIR.
        // Uyuşmazlıq = köhnə session/qüsur → sessiya LƏĞV edilir və
        // aydın xəta atılır (səssiz yanlış hesab açılmır).
        // Qeyd: `id` = hesabın e-poçtu (rəsmi sənəd: developers.google.com
        // /identity/android-credential-manager/android/reference/.../
        // GoogleIdTokenCredential — `id` deprecated email sahəsi; googleid
        // 1.2.1-də mövcud, yeni `email` propertisi yeni versiyalardadır).
        val sessionEmail = client?.auth?.currentUserOrNull()?.email
        val googleEmail = googleIdTokenCredential.id
        if (sessionEmail != null && !sessionEmail.equals(googleEmail, ignoreCase = true)) {
            try {
                client.auth.signOut()
            } catch (_: Exception) { }
            throw IllegalStateException(
                "Giriş yoxlanılamadı: seçilmiş hesab ($googleEmail) ilə " +
                    "açılan sessiya ($sessionEmail) uyğunsuzdur. Təkrar cəhd et."
            )
        }
    }

    /**
     * D-190: retry YALNIZ şəbəkə tipli xətalar üçün (supabase-kt #861):
     * HttpRequestTimeoutException (Ktor), connect/resolve xətaları.
     * RestException (400/401/422...) və ləğvlər retry-ə DAXİL DEYİL —
     * idempotent deyillər və ya istifadəçi niyyətidir.
     */
    private fun isRetryableNetError(t: Throwable): Boolean {
        val name = t::class.qualifiedName ?: ""
        if (t is kotlinx.coroutines.CancellationException) return false
        if (name.contains("HttpRequestTimeout")) return true
        if (name.contains("ConnectTimeout") || name.contains("SocketTimeout")) return true
        if (name.contains("UnknownHost") || name.contains("ConnectException")) return true
        if (name.contains("IOException") && name.contains("EOF")) return true
        return false
    }

    /**
     * D-156: M4 /config — dinamik Google WEB klient ID (28444 həlli).
     * APK yeniləmədən sonra da ID serverdən gəlir; uğursuzluqda
     * BuildConfig dəyəri qalır (null isə googleReady=false).
     *
     * D-165: uğursuzluq ARTIQ SƏSSİZ deyil — [Safety.onCaught]-a düşür.
     * Köhnə `catch (_: Exception)` məhz 28444-ü gizlədirdi: repo secret-i
     * (GOOGLE_WEB_CLIENT_ID) vaxtından əvvəl — Web klient hələ yaradılmamış
     * — qoyulduğundan ANDROID tipli ID daşıyırdı; m4 fetch-i alınmayanda
     * app səssizcə ona düşürdü və Credential Manager 28444 qaytarırdı.
     *
     * @return true — /config-dən WEB ID gəldi ([BackendConfig]a yazıldı).
     */
    /**
     * P0.3 (D-182): m4 /config TTL cache — hər girişdə HTTP round-trip
     * YOX; 5 dəqiqə ərzində cache-lənmiş WEB klient ID istifadə olunur
     * (login gecikməsi azalır). Uğursuz fetch cache-lənmir (hər cəhd
     * yenidən şəbəkəyə gedir).
     */
    @Volatile private var googleConfigCachedAtMs = 0L
    private val GOOGLE_CONFIG_TTL_MS = 5 * 60 * 1000L

    // D-190: WEB ID disk keşi — m4 /config alınmayanda (zəif şəbəkə)
    // əvvəlki DÜZGÜN dəyər istifadə olunur; fetch-in bloklanması
    // girişi dayandırmır (sahib direktivi: „Google login tam düzgün
    // işləməlidir“ — forum təcrübəsi: runtime ID fetch single-point-of-
    // failure-dır, azelle-android build-time sabit istifadə edir).
    private val cfgStore: Settings? by lazy { runCatching { Settings() }.getOrNull() }
    private const val CFG_KEY = "google_web_client_id"

    private fun cachedWebId(): String? = cfgStore?.let {
        runCatching {
            if (it.hasKey(CFG_KEY)) it.getString(CFG_KEY, "").ifBlank { null } else null
        }.getOrNull()
    }

    private fun storeWebId(id: String) {
        val _r1 = runCatching { cfgStore?.putString(CFG_KEY, id) }
    }

    suspend fun fetchGoogleConfig(): Boolean {
        // D-190: startupda disk keşindən qaldır — m4 zəif olanda belə
        // keçmiş düzgün ID ilə giriş mümkündür.
        if (BackendConfig.googleWebClientId == null) {
            cachedWebId()?.let { BackendConfig.adoptGoogleWebClientId(it) }
        }
        // P0.3: cache hələ isti olanda şəbəkəyə GETMƏ
        if (googleConfigCachedAtMs > 0 &&
            System.nanoTime() / 1_000_000 - googleConfigCachedAtMs < GOOGLE_CONFIG_TTL_MS &&
            BackendConfig.googleWebClientId != null
        ) return true
        // Loop 17: paylaşılan storageHttp — əvvəl hər fetch yeni klient açırdı
        return try {
            val resp = storageHttp.get(BackendConfig.m4Url + "/config") {
                header("apikey", BackendConfig.supabaseAnonKey)
            }
            if (resp.status.isSuccess()) {
                val el = Json.parseToJsonElement(resp.bodyAsText()).jsonObject
                val webId = (el["google_web_client_id"] as? JsonPrimitive)?.content
                BackendConfig.adoptGoogleWebClientId(webId)
                val ok = BackendConfig.googleWebClientId != null
                if (ok) {
                    googleConfigCachedAtMs = System.nanoTime() / 1_000_000
                    // D-190: disk keşinə yaz (offline fallback)
                    BackendConfig.googleWebClientId?.let { storeWebId(it) }
                }
                ok
            } else {
                if (BackendConfig.isConfigured) {
                    Safety.onCaught?.invoke(
                        "fetchGoogleConfig",
                        IllegalStateException("m4 /config HTTP ${resp.status.value}"),
                    )
                }
                false
            }
        } catch (t: Exception) {
            // Şəbəkə xətası — sessiya açıq deyil, BuildConfig qalır; amma
            // səssiz udma YOX (D-165): fork PLACEHOLDER buildi xaric loglanır.
            if (BackendConfig.isConfigured) {
                Safety.onCaught?.invoke("fetchGoogleConfig", t)
            }
            false
        }
    }

    /** Aktiv sessiya varmı (restart-dan sonra SettingsStorage-dən bərpa olunur). */
    fun isSignedIn(): Boolean =
        client?.auth?.sessionStatus?.value is SessionStatus.Authenticated

    /**
     * Çıxış — sessiya ləğv olunur, refresh token revoke edilir, storage təmizlənir.
     *
     * P0.2 (D-182): `clearCredentialState` — Credential Manager-ın saxladığı
     * aktiv credential sessiyası da təmizlənir (rəsmi sənəd:
     * developer.android.com/identity/sign-in/credential-manager-siwg-implementation
     * — „Handle sign-out“). Əks halda provayder növbəti girişdə köhnə
     * aktiv credential-i prioritetləşdirə bilər. `filterByAuthorizedAccounts
     * = false` olduğundan bizdə auto-select yoxdur, amma təmizlik üçün
     * yenə də düzgün hərəkətdir. Google dialoqu zərər görmür.
     */
    suspend fun signOut(context: Context? = null) {
        val uid = currentUserId()
        AppLog.auth("çıxış (signOut) · user=$uid")
        client?.auth?.signOut()
        if (context != null) {
            try {
                CredentialManager.create(context)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (_: Exception) { /* Play Services yoxdursa — problem deyil */ }
        }
    }

    // ── Hesab idarəetməsi (D-167: istifadəçi yalnız ÖZÜNƏ aid olanı
    // dəyişə bilsin — mail, şifrə, profil) ──

    /** Cari istifadəçinin e-poçtu (GoTrue user obyektindən; yoxdursa null). */
    suspend fun currentEmail(): String? =
        client?.auth?.currentUserOrNull()?.email

    /**
     * Hesabda e-poçt/şifrə (email provider) identiteti VARMI?
     * Google ilə girişdə yalnız google identiteti olur — bu halda mail
     * QEYDİ (linkEmail) mümkündür; email identiteti varsa mail DƏYİŞMƏsi.
     */
    suspend fun hasEmailIdentity(): Boolean =
        client?.auth?.currentUserOrNull()
            ?.identities?.any { it.provider == "email" } == true

    /**
     * E-poçtu DƏYİŞTƏR (email identiteti olan — yəni şifrə ilə qeydiyyat
     * keçmiş — hesablar üçün). GoTrue təsdiq məktubu göndərir; secure
     * email change rejimində hər iki tərəf təsdiq edir.
     */
    suspend fun updateUserEmail(newEmail: String) {
        requireClient().auth.updateUser {
            email = newEmail
        }
    }

    /**
     * E-poçt QEYDİ (D-167: google ilə girişdə identitet yalnız google
     * olur — istifadəçi SONRA mail+şifrə əlavə edə bilər ki, eyni hesaba
     * həm Google, həm də e-poçt/şifrə ilə daxil olsun). GoTrue
     * `updateUser{email}` email identiteti olmayan hesabda yeni email
     * identiteti yaradır və təsdiq OTP göndərir.
     *
     * Nəticə: mail təsdiqlənəndən sonra `signIn(email, pass)` yolu
     * açılır (şifrə `updatePassword` ilə qoyulur).
     */
    suspend fun linkEmailIdentity(newEmail: String) {
        requireClient().auth.updateUser {
            email = newEmail
        }
    }

    /**
     * Şifrə qoy/dəyiş (email identiteti olan hesablar üçün; google-only
     * hesabda mail qeydindən SONRA işlənir — girişin ikinci yolu).
     */
    suspend fun updatePassword(newPassword: String) {
        requireClient().auth.updateUser {
            password = newPassword
        }
    }

    /**
     * Google düyməsi görünmə şərti (D-156): dinamik — m4 /config VEYA BuildConfig.
     * D-165: artıq GATE deyil (düymə həmişə görünür, googleSignIn fetch-i
     * öz içində çağırır) — yalnız cari vəziyyət göstəricisi.
     */
    val googleAvailable: Boolean
        get() = BackendConfig.isConfigured && BackendConfig.googleReady

    // ── RPC (Postgrest) — sessiya JWT-si avtomatik gedir ──

    /** Uğursuz RPC-lərin son N-i (debug/UI). */
    val lastErrors = kotlinx.coroutines.flow.MutableStateFlow<List<String>>(emptyList())

    /**
     * I.4 (D-170): sync xətası kanalı — engine optimistic rollback üçün
     * qeyd olunur (MainActivity qurulanda bağlanır).
     */
    @Volatile var onRpcError: ((fn: String, t: Throwable) -> Unit)? = null

    /** Asinxron RPC — [BackendSync.report] yolunun icrası. */
    fun rpcAsync(scope: CoroutineScope, call: BackendCall) {
        val c = client ?: return
        val start = System.nanoTime()
        AppLog.db("rpc → ${call.fn} ${LogFormat.clip(call.params.toString(), 300)}")
        scope.launch {
            // Loop 80 fix: supabase-kt 3.9.0 rpc() PostgrestResult qaytarır —
            // köhnə `as JsonElement?` cast ClassCastException verirdi
            // (skrinşotdakı xəta). Nəticə burada yalnız log üçündür.
            runCatching { c.postgrest.rpc(function = call.fn, parameters = call.params) }
                .onSuccess {
                    AppLog.db("rpc ← ${call.fn} OK · ${elapsedMs(start)} ms")
                }
                .onFailure { t ->
                    AppLog.err("rpc ← ${call.fn} XƏTA · ${elapsedMs(start)} ms", t)
                    Safety.onCaught?.invoke("sync:${call.fn}", t)
                    lastErrors.value =
                        (listOf("${call.fn}: ${t.message?.take(120)}") + lastErrors.value).take(20)
                    // I.4: engine rollback + istifadəçiyə aydın xəta
                    onRpcError?.invoke(call.fn, t)
                }
        }
    }

    /** Sinxron RPC (oxu yolu / test). */
    /**
     * D-193: hazırkı sessiyanın istifadəçi ID-si (HomeCache keş etiketi üçün)
     * — disk keşi yalnız EYNİ istifadəçi üçün oxunur.
     */
    fun currentUserId(): String? = runCatching {
        client?.auth?.currentUserOrNull()?.id
    }.getOrNull()

    suspend fun rpcNow(call: BackendCall): Result<JsonElement?> {
        val c = requireClient()
        val start = System.nanoTime()
        // Loop 80 fix: rpc() PostgrestResult qaytarır — decodeAs() ilə
        // JsonElement-ə düzgün çevrilir (cast əvəzinə; QoshulApi Loop 71
        // patterni ilə eyni). Boş body → null (JsonElement? kontraktı).
        return runCatching {
            val res = c.postgrest.rpc(function = call.fn, parameters = call.params)
            res.decodeAs<JsonElement>()
        }
            .onSuccess { AppLog.db("rpc ← ${call.fn} OK (sinxron) · ${elapsedMs(start)} ms") }
            .onFailure { AppLog.err("rpc ← ${call.fn} XƏTA (sinxron)", it) }
    }

    private fun elapsedMs(startNanos: Long): Long = (System.nanoTime() - startNanos) / 1_000_000

    // ── Storage (şəkil yükləmə — bucket-ə ÖZ qovluğuna) ──

    /**
     * Təməl qayda (2026-11-29 yenidənqurma): istifadəçi şəkli Supabase
     * Storage-də, `avatars/{uid}/...` (bucket `avatars`, public oxunuş;
     * yazma yalnız öz qovluğuna — RLS storage.objects siyasətləri).
     *
     * Yükləmə Storage REST API (PUT /storage/v1/object/{bucket}/{path}) —
     * yeni asılılıq YOXDUR (supabase-kt storage modulu əvəzinə mövcud ktor;
     * D-023 sıfır-əlavə-asılılıq qaydası). Sessiya JWT-si Bearer kimi gedir;
     * `x-upsert: true` — eyni adlı obyekt üstünə yazma (avatar yeniləmə).
     *
     * @param path bucket daxili yol: `avatars/{uid}/avatar-{ts}.jpg`
     * @return public URL (`/storage/v1/object/public/...`) — photo_urls[0]-a yazılır
     */
    suspend fun uploadPhoto(path: String, bytes: ByteArray): Result<String> {
        if (!path.startsWith("avatars/") && !path.startsWith("covers/") &&
            !path.startsWith("event-media/") && !path.startsWith("snaps/") &&
            !path.startsWith("posts/")
        ) {
            return Result.failure(IllegalArgumentException(
                "yalnız avatars/, covers/, event-media/, snaps/ və posts/ qovluqları"))
        }
        return uploadFile(path, bytes, "image/jpeg")
    }

    /**
     * V2 (Addım 1): ümumi fayl yükləmə — storage REST PUT.Foto və qısa
     * video (mp4) üçün; contentType parametri ilə. Yalnız V2 bucket
     * prefiksləri qəbul olunur (snaps/, posts/, event-media/).
     */
    suspend fun uploadFile(path: String, bytes: ByteArray, contentType: String): Result<String> {
        val c = requireClient()
        val allowed = listOf("avatars/", "covers/", "event-media/", "snaps/", "posts/")
        if (allowed.none { path.startsWith(it) }) {
            return Result.failure(IllegalArgumentException(
                "yalnız icazəli qovluqlar: ${allowed.joinToString()}"))
        }
        return runCatching {
            val token = c.auth.currentAccessTokenOrNull()
                ?: error("sessiya yoxdur — fayl yükləmək üçün giriş lazımdır")
            val base = BackendConfig.supabaseUrl.trimEnd('/')
            val resp = storageHttp.put("$base/storage/v1/object/$path") {
                header("Authorization", "Bearer $token")
                header("apikey", BackendConfig.supabaseAnonKey)
                header("x-upsert", "true")
                header("Content-Type", contentType)
                setBody(bytes)
            }
            check(resp.status.isSuccess()) {
                "storage upload HTTP ${resp.status.value}: ${runCatching { resp.bodyAsText().take(200) }.getOrDefault("")}"
            }
            "$base/storage/v1/object/public/$path"
        }
    }

    /**
     * Loop 17 (kod yoxlaması — cihaz yükü): Storage/m4 HTTP klienti BİR dəfə
     * yığılıb paylaşılır. Əvvəl hər fetchGoogleConfig/uploadPhoto yeni CIO
     * klienti qurub bağlayırdı — keep-alive hovuzu itirdiyindən hər şəkil
     * yükləməsi = yeni TLS əl sıxması. (Ktor: per-request timeout bu klientin
     * HttpTimeout quruluşu ilə idarə olunur — aşağıda 60 s.)
     */
    private val storageHttp: HttpClient by lazy {
        HttpClient(CIO) {
            // D-190: uzun yükləmələr üçün 60 saniyə (mobil şəbəkə)
            install(io.ktor.client.plugins.HttpTimeout) { requestTimeoutMillis = 60_000 }
            // Loop 68: hər sorğu/cavab diaqnostika loqunda
            appNetLog("m4")
        }
    }

    /**
     * Şəkli sıxıb yüklə — 1024 px qədər (en/uzun tərəf), JPEG ~85 keyfiyyət.
     * Nəticə: public URL (photo_urls[0] üçün).
     */
    suspend fun uploadUserPhoto(
        kind: String, // "avatar" | "cover"
        source: android.net.Uri,
        resolver: android.content.ContentResolver,
    ): Result<String> {
        val uid = currentUserId()
            ?: return Result.failure(IllegalStateException("sessiya yoxdur"))
        return runCatching {
            val bmp = android.graphics.BitmapFactory.decodeStream(
                resolver.openInputStream(source)
            ) ?: error("şəkil oxuna bilmədi")
            val maxSide = 1024
            val scale = if (maxOf(bmp.width, bmp.height) > maxSide)
                maxSide.toFloat() / maxOf(bmp.width, bmp.height) else 1f
            val scaled = if (scale < 1f)
                bmp.scale((bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
            else bmp
            try {
                val out = java.io.ByteArrayOutputStream()
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                val dir = if (kind == "cover") "covers" else "avatars"
                // cache-buster: yeni ad — client keşləri köhnə şəkli göstərməz
                val name = if (kind == "cover") "cover" else "avatar"
                uploadPhoto(
                    "$dir/$uid/$name-${System.currentTimeMillis()}.jpg",
                    out.toByteArray(),
                ).getOrThrow()
            } finally {
                // Loop 17: böyük mənbə bitmap-i dərhal azad edilir (əvvəl
                // GC-ə qalırdı — 12 MP foto = ~48 MB çöp bir yükləmədə)
                if (scaled !== bmp) bmp.recycle()
            }
        }
    }

    /** SHA-256 → hex (Google nonce formatı; rəsmi sənəd nümunəsi ilə eyni). */
    internal fun sha256Hex(raw: String): String =
        MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
            .joinToString("") { "%02x".format(it) }
}

/**
 * Sink — [SupabaseSync.mapEvent] çıxışını [SupabaseBackend.rpcAsync]-ə ötürür.
 */
class SupabaseSync(
    private val scope: CoroutineScope,
) : SyncSink {
    override fun report(event: SyncEvent) {
        val call = mapEvent(event) ?: return
        SupabaseBackend.rpcAsync(scope, call)
    }

    companion object {
        /** mapEvent — [SyncEvent] → RPC (test olunan xalis funksiya). */
        fun mapEvent(e: SyncEvent): BackendCall? = mapEventImpl(e)
    }
}

/** Yalnız main source-da istifadə — MainActivity bir sətirlə qurur. */
object BackendSync {
    fun create(scope: CoroutineScope): SyncSink =
        if (BackendConfig.isConfigured) SupabaseSync(scope)
        else SyncSink { /* konfiqurasiya yoxdursa güzgü getmir; xəta describe()-da görünür */ }
}
