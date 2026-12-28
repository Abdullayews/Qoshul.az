@file:Suppress("DEPRECATION")

package az.qoshul.app.features.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.backend.BackendConfig
import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.engine.AuthEngine
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.LogoMark
import kotlinx.coroutines.launch

/*
 * ════════════════════════════════════════════════════════════════════
 * DAXIL OL / QEYDİYYAT — LOOP 60 TAM YENİDƏNQURMA (sahib direktivi
 * 2026-12-17: „bu projedə olan login stilinin tamamilə eynisini yarat,
 * fərqlər stilin qoşul üçün olması, azərbaycanca olması və login
 * formatının ya mail yada google olmasıdır“).
 *
 * DİZAYN MƏNBƏYİ: Figma „Log In, Registration, Onboarding…“ community
 * faylı (1358076679903181574) — „Log into account“ / „Create new
 * account“ ekranlarının dili, QOŞUL rəng tokenləri ilə:
 *  • SAHƏLƏR: underline (alt-xətt) — kassa YOX, label ÜSTƏ, göz ikonu
 *    parol sağ ucunda; xətt vəziyyəti: qırmızı (xəta) → Q.destructive,
 *    fokus → Q.primary, default → Q.border;
 *  • PAROL CHECKLİSTİ (qeydiyyat): 8 simvol / 1 rəqəm / 1 xüsusi —
 *    canlı yaşıl ✓ / boz dairə (Figma „Create your password“ dili);
 *  • DÜYMƏLƏR: tam-en 52dp, radius 12 (Figma düymə dili — kapsul YOX),
 *    vəziyyətlər: disabled (Q.muted + Q.mutedFg) → enabled (Q.primary
 *    + Q.primaryFg) → error (Q.destructive) → loading (spinner);
 *  • SOSİAL: outline (ağ fon, 1dp Q.border, radius 12, ikon solda) —
 *    YALNIZ Google (Apple/Facebook formatda yoxdur — sahib direktivi);
 *  • „və ya“ ayırıcı: xətt + boz mətn (Figma dili);
 *  • LINKLƏR: „Şifrəni unutmusan?“ / „Hesabın yoxdur?…“ — primaryText.
 *
 * MƏNTİQ BİRBİRU EYNİ (D-151/D-165/D-188/D-191/P0.3 qorunur): yalnız
 * real GoTrue axını, 15 s / 60 s timeout-lar, Google Credential Manager
 * (AuthManager vahid axın), identity_already_exists və NoCredential
 * aydın mesajları, signUp Boolean (autoconfirm halı ayrı OTP ekranına).
 * ════════════════════════════════════════════════════════════════════
 */
private enum class AuthMode { ENTER, UP }

// P0.3 (D-182): auth vaxtaşımları — konfiqurasiya olunan sabitlər.
// 15 s: şəbəkə əməliyyatları (GoTrue, m4 /config). 60 s: Google dialoqu +
// IDToken grant (istifadəçi hesab seçimi vaxtı ŞƏBƏKƏ timeout-una daxil
// deyil — amma sonsuz da dayana bilməz).
private const val AUTH_TIMEOUT_MS = 15_000L
private const val AUTH_UI_TIMEOUT_MS = 60_000L

@Composable
fun AuthScreen(
    onSignedIn: () -> Unit,
    engine: AuthEngine? = null,
    // Loop 31: OTP axınları AYRI ekranlarda (sahib direktivi)
    onOpenVerify: (String) -> Unit = {},
    onOpenReset: () -> Unit = {},
) {
    // U2.2 (UI-02): forma/mode proses ölümündən sağ qalır (enum — Serializable)
    var mode by rememberSaveable { mutableStateOf(AuthMode.ENTER) }
    var email by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var msg by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // D-151: vahid SupabaseBackend (app-scope, sessiya persistence ilə).
    val isServer = BackendConfig.isConfigured

    // D-165: /m4/config proaktiv istiləşdirmə — googleAvailable gate-indən
    // ƏVVƏL dinamik WEB ID gəlsin. Köhnə axında fetch yalnız googleSignIn
    // daxilində idi, googleSignIn isə yalnız googleAvailable=true olanda
    // çağırılırdı → BuildConfig boş olanda toy-toyum: düymə heç vaxt
    // fetch-i çağıra bilmir, „hələ konfiqurasiya olunmayıb“ deyirdi.
    LaunchedEffect(isServer) {
        if (isServer) {
            val _r1 = runCatching { SupabaseBackend.fetchGoogleConfig() }
        }
    }

    /**
     * D-150 → D-156 → D-165 → D-188: Google Credential Manager axını.
     * WEB client ID m4 /config-dən dinamik gəlir (serverdə dəyişilir,
     * APK yenilənmir); uğunsuzsa BuildConfig dəyəri. 28444 = Console-da
     * Web klient ID hələ yaradılmayıb — istifadəçiyə dəqiq deyilir.
     */
    /**
     * Loop 85: server/şəbəkə xətalarının İSTİFADƏÇİ DİLİNDƏ göstərilşi.
     * Raw exception dump-ı („Unauthorized“, „URL: …“, „Headers: {…}“)
     * skrinşotda sübut edilib — ekranda GÖSTƏRİLMƏZ. Ktor/Rest
     * mesajlarının sanitizasiyası: URL/Headers saxlayan mesaj
     * tamamilə gizlədilir; qalan qısa saxlanır (120 simvol).
     */
    private fun friendlyServerMsg(raw: String, generic: String): String {
        if (raw.isBlank()) return generic
        // texniki dump (URL/Headers/body hash) — istifadəçiyə lazım deyil
        if (raw.contains("URL:") || raw.contains("Headers:") ||
            raw.contains("{") && raw.contains("}")) return generic
        return raw.take(120).ifBlank { generic }
    }

    fun googleSignIn() {
        scope.launch {
            busy = true; error = null
            try {
                // P0.3 (D-182): 15 s TIMEOUT — zəif şəbəkədə fetchGoogleConfig
                // (m4 /config HTTP) və ya GoTrue çağırışı asılı qalanda
                // spinner sonsuz dayanmır; TimeoutCancellationException
                // aşağıdakı catch-ə düşür, busy=false, aydın mesaj çıxır
                kotlinx.coroutines.withTimeoutOrNull(AUTH_TIMEOUT_MS) {
                    SupabaseBackend.fetchGoogleConfig()
                } ?: run {
                    error = "Şəbəkə yavaşdır (m4 konfiqurasiya xətası). " +
                        "Yenidən cəhd et."
                    busy = false
                    return@launch
                }
                val clientId = BackendConfig.activeGoogleClientId ?: run {
                    error = "Google girişi hələ konfiqurasiya olunmayıb " +
                        "(Web klient ID gözlənilir). İndi e-poçt və ya " +
                        "təsdiq kodu ilə daxil ola bilərsən."
                    busy = false
                    return@launch
                }
                // P0.3: Google dialoqu + GoTrue IDToken grant — 60 s
                // (istifadəçi hesab seçimini 15 s-də tamamlamalı deyil;
                // yalnız ŞƏBƏKƏ əməliyyatları üçün 15 s tətbiq olunur —
                // getCredential istifadəçi dialoqudur, öz timeout-u yoxdur)
                kotlinx.coroutines.withTimeoutOrNull(AUTH_UI_TIMEOUT_MS) {
                    // D-188: vahid AuthManager axını — credential + sessiya +
                    // profil qərarı bir yerdə; engine.signIn() ayrıca lazım deyil
                    az.qoshul.app.core.auth.AuthManager.signInWithGoogle(context)
                } ?: run {
                    error = "Giriş vaxtaşımına uğradı. Yenidən cəhd et."
                    busy = false
                    return@launch
                }
                // D-188: AuthManager özü phase=SignedIn verir — əlavə
                // engine.signIn() çağırışına ehtiyac yoxdur (MainActivity
                // AuthManager.state-i izləyir, profil gələndə ana menyu açılır)
                busy = false
            } catch (t: Throwable) {
                busy = false
                val msg = t.message ?: ""
                error = when {
                    msg.contains("28444") || msg.contains("console is not set up", ignoreCase = true) ->
                        "Google konsolunda „Web application“ tipli OAuth klient ID " +
                            "hələ yaradılmayıb (xəta 28444). Yaradılan kimi bu düymə " +
                            "avtomatik işləyəcək — APK yenilənməsi lazım deyil."
                    msg.contains("DEVELOPER_ERROR", ignoreCase = true) || msg.contains("10") && msg.contains("ApiException") ->
                        "Google konsolunda Web klient ID düzgün qurulmayıb " +
                            "(DEVELOPER_ERROR). Paket adı və SHA-1 imzasını yoxla."
                    // D-190: 422 identity_already_exists — bu e-poçt artıq
                    // BAŞQA üsulla (e-poçt/şifrə) qeydiyyatdan keçib; GoTrue
                    // identitetləri avtomatik birləşdirmir (supabase.com/docs
                    // /guides/auth/auth-identity-linking). Aydın yol göstər.
                    msg.contains("identity_already_exists") || msg.contains("Identity already exists") ->
                        "Bu e-poçtla hesab artıq mövcuddur (e-poçt və ya şifrə ilə " +
                            "qeydiyyatdan keçibsən). Əvvəlcə e-poçtla daxil ol — " +
                            "sonra Ayarlar → Hesab bölməsindən Google-ı bağlaya bilərsən."
                    // D-190: NoCredential fallback-u da nəticə vermədikdə —
                    // cihazda Google hesabı yoxdursa Google öz UI-ı xəta verir
                    msg.contains("NoCredential") ->
                        "Cihazda Google hesabı tapılmadı. Telefonun ayarlarından " +
                            "(Hesablar → Hesab əlavə et → Google) hesab əlavə et və " +
                            "yenidən cəhd et, ya da e-poçtla davam et."
                    // Loop 85: 401 Unauthorized — skrinşot sübutu: raw
                    // „Unauthorized / URL: … / Headers: {…}“ dump-ı ekranda
                    // görünürdü. 401 = server açarı rədd etdi (APK↔server
                    // açar uyğunsuzluğu) — texniki təfərrüat istifadəçiyə
                    // GÖSTƏRİLMİR; aydın nəticə + yol göstərilir.
                    msg.contains("Unauthorized", true) ||
                        msg.contains("Invalid API key", true) ||
                        msg.contains("401") ->
                        "Server girişi rədd etdi (401). Proqramı yeni versiyaya " +
                            "yenilə (tətbiq açarı ilə server açarı uyğun gəlmir) " +
                            "və yenidən cəhd et; e-poçtla giriş də işləyir."
                    else -> friendlyServerMsg(msg, "Google girişi alınmadı. Bir az sonra yenidən cəhd et.")
                }
            }
        }
    }

    /**
     * Göndər — rejimə görə real GoTrue axını. Xətalar göstərilir
     * (busy saxlanılır, istifadəçi düzəldib təkrar göndərir).
     */
    fun submit() {
        error = null
        msg = null
        if (pass.length < 8) {
            error = "Şifrə ən azı 8 simvol olmalıdır."
            return
        }
        if (mode == AuthMode.UP && pass != repeat) {
            error = "Şifrələr eyni deyil."
            return
        }
        if (email.isBlank() || !email.contains("@")) {
            error = "Düzgün e-poçt ünvanı yaz."
            return
        }
        if (!isServer) {
            // D-151: konfiqurasiya yoxdursa səssiz demo YOXDUR — açıq xəta
            error = "Server konfiqurasiyası tamamlanmayıb. Sonra yenidən cəhd et."
            return
        }
        scope.launch {
            busy = true
            try {
                // P0.3 (D-182): bütün GoTrue çağırışlarına 15 s timeout —
                // zəif şəbəkədə busy sonsuz qalmır; TimeoutCancellation-
                // Exception catch-ə düşür, istifadəçiyə aydın mesaj
                kotlinx.coroutines.withTimeout(AUTH_TIMEOUT_MS) {
                when (mode) {
                    AuthMode.UP -> {
                        // D-191 (spec §2A): autoconfirm OFF olanda GoTrue
                        // sessiya qaytarmır → „e-poçtunu təsdiqlə“ mesajı;
                        // sessiya AÇILANDA (autoconfirm on) dərhal daxil.
                        val sessionOpened = SupabaseBackend.signUp(email, pass, name.ifBlank { null })
                        if (sessionOpened) {
                            az.qoshul.app.core.auth.AuthManager.onEmailSignedIn()
                            engine?.signIn()
                        } else {
                            // Loop 31: e-poçt təsdiqi AYRI OTP ekranına
                            onOpenVerify(email)
                        }
                    }
                    AuthMode.ENTER -> {
                        SupabaseBackend.signIn(email, pass)
                        az.qoshul.app.core.auth.AuthManager.onEmailSignedIn()
                        engine?.signIn()
                    }
                }
                }
            } catch (t: Throwable) {
                val m = t.message ?: ""
                error = when {
                    t is kotlinx.coroutines.TimeoutCancellationException ->
                        "Şəbəkə yavaşdır — vaxtaşımı (15 s). Yenidən cəhd et."
                    // D-191 (spec §9): GoTrue xətalarının aydın tərcüməsi —
                    // raw exception mesajı istifadəçiyə GÖSTƏRİLMİR.
                    m.contains("already registered") || m.contains("already exists", true) ->
                        "Bu e-poçt ilə hesab artıq mövcuddur. Daxil ol " +
                            "düyməsindən istifadə et və ya şifrəni yenilə."
                    m.contains("Password should be at least") ->
                        "Şifrə çox qısadır — ən azı 8 simvol yaz " +
                            "(hərf + rəqəm qarışığı daha etibarlıdır)."
                    m.contains("Invalid login credentials") ->
                        "E-poçt və ya şifrə yanlışdır. Yenidən yoxla " +
                            "və ya „Şifrəni unutmusan?“ ilə sıfırla."
                    m.contains("Email not confirmed") ->
                        "E-poçt ünvanın hələ təsdiqlənməyib. " +
                            "Göndərilən təsdiq linkinə kliklə, sonra daxil ol."
                    m.contains("rate limit", true) || m.contains("Too many", true) ->
                        "Çoxlu cəhd — bir az gözlə və yenidən yoxla."
                    // Loop 85: e-poçt yolu üçün də 401 tərcüməsi (eyni
                    // səbəb — açar uyğunsuzluğu; raw dump YOX).
                    m.contains("Unauthorized", true) || m.contains("Invalid API key", true) ->
                        "Server girişi rədd etdi (401). Proqramı yeni versiyaya " +
                            "yenilə və yenidən cəhd et."
                    else -> friendlyServerMsg(m, "Əməliyyat alınmadı. İnternet bağlantını yoxla " +
                        "və yenidən cəhd et.")
                }
            } finally {
                busy = false
            }
        }
    }

    // — Loop 60: parol checklisti (qeydiyyat) — canlı vəziyyətlər
    val passLongEnough = pass.length >= 8
    val passHasDigit = pass.any { it.isDigit() }
    val passHasSpecial = pass.any { !it.isLetterOrDigit() }
    // — düymə aktivliyi: ENTER → hər iki sahə dolu; UP → checklist tam + təkrar eyni
    val formValid = when (mode) {
        AuthMode.ENTER -> email.contains("@") && pass.isNotEmpty()
        AuthMode.UP -> email.contains("@") && name.isNotBlank() &&
            passLongEnough && passHasDigit && passHasSpecial && pass == repeat
    }

    val title = when (mode) {
        AuthMode.ENTER -> "Xoş gəldin!"
        AuthMode.UP -> "Hesab yarat"
    }
    val subtitle = when (mode) {
        AuthMode.ENTER -> "Yeni insanlara, yeni planlara qoşul."
        AuthMode.UP -> "Pulsuz hesabını yarat — bir dəqiqə çəkmir."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Q.background)
            // D-051 fix: məzmun status barın altında çəkilirdi — inset əlavə olundu
            .statusBarsPadding()
            // D-053 fix: aşağıdakı məzmun giriş düyməsinin altında qalırdı — navbar inseti
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp)
            .imePadding(),
    ) {
        // Loop 28 (direktiv: ad mətni interfeysdən silinir) — yalnız dairəvi loqo
        Spacer(Modifier.height(28.dp))
        LogoMark(size = 52.dp)
        Spacer(Modifier.height(24.dp))
        // — Figma dili: başlıq SOLDA, alt-mətn boz —
        Text(title, style = T.h1)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = T.bodySm.copy(color = Q.mutedFg))
        Spacer(Modifier.height(26.dp))

        // — SAHƏLƏR (Figma underline dili) —
        if (mode == AuthMode.UP) {
            QoshulAuthField(
                label = "Ad və soyad", value = name, onValueChange = { name = it },
                hint = "Ayla Məmmədova",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            Spacer(Modifier.height(16.dp))
        }
        QoshulAuthField(
            label = "E-poçt", value = email, onValueChange = { email = it; error = null },
            hint = "ayla@mail.com",
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = if (mode == AuthMode.UP) ImeAction.Next else ImeAction.Done,
            ),
            onImeAction = if (mode != AuthMode.UP) { { if (!busy) submit() } } else null,
        )
        Spacer(Modifier.height(16.dp))
        QoshulAuthField(
            label = "Şifrə", value = pass, onValueChange = { pass = it },
            hint = if (mode == AuthMode.UP) "Şifrəni yaz" else "Şifrən",
            passwordToggle = true, // D-191: görünürlük keçidi (göz ikonu)
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = if (mode == AuthMode.UP) ImeAction.Next else ImeAction.Done,
            ),
            onImeAction = if (mode != AuthMode.UP) { { if (!busy) submit() } } else null,
        )
        // — PAROL CHECKLİSTİ (yalnız qeydiyyatda — Figma „Create your password“ dili) —
        if (mode == AuthMode.UP) {
            Spacer(Modifier.height(12.dp))
            ChecklistRow("Ən azı 8 simvol", done = passLongEnough)
            ChecklistRow("1 rəqəm", done = passHasDigit)
            ChecklistRow("1 xüsusi simvol", done = passHasSpecial)
            Spacer(Modifier.height(16.dp))
            QoshulAuthField(
                label = "Şifrəni təkrarla", value = repeat, onValueChange = { repeat = it },
                hint = "Şifrəni yenidən yaz",
                passwordToggle = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                onImeAction = { if (!busy) submit() },
            )
        }

        // — XƏTA / MESAJ (sahələrin altında, qırmızı — Figma error dili) —
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = T.bodySm.copy(color = Q.destructive))
        }
        msg?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = T.bodySm.copy(color = Q.mutedFg))
        }

        // — ƏSAS DÜYMƏ (radius 12, vəziyyət dolğuları) —
        Spacer(Modifier.height(22.dp))
        QoshulAuthButton(
            text = when (mode) {
                AuthMode.ENTER -> "Daxil ol"
                AuthMode.UP -> "Qeydiyyatdan keç"
            },
            enabled = formValid && !busy,
            busy = busy,
            hasError = error != null,
        ) { if (!busy) submit() }

        // — „Şifrəni unutmusan?“ (yalnız girişdə — Figma link dili) —
        if (mode == AuthMode.ENTER) {
            Spacer(Modifier.height(14.dp))
            Text(
                "Şifrəni unutmusan?",
                style = T.button.copy(color = Q.primaryText, fontSize = 13.sp),
                modifier = Modifier
                    .clickable(onClick = onOpenReset)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }

        // — „və ya“ AYIRICI (Figma dili) —
        Spacer(Modifier.height(18.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(Modifier.weight(1f).height(1.dp).background(Q.border))
            Spacer(Modifier.width(12.dp))
            Text("və ya", style = T.bodySm.copy(color = Q.mutedFg))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f).height(1.dp).background(Q.border))
        }
        Spacer(Modifier.height(18.dp))

        // — GOOGLE (yalnız format: mail VƏ Google — sahib direktivi) —
        // D-152: düymə HƏMİŞƏ görünür; WEB client ID yoxdursa basılanda
        // aydın təlimat çıxır — gizlənmir. D-161: rəsmi brand stili.
        // D-165: klik həmişə googleSignIn-ə gedir (fetch daxildədir).
        QoshulGoogleButton(busy = busy) { if (!busy) googleSignIn() }

        // — REJİM KEÇİDİ (səhifənin dibi) —
        Spacer(Modifier.height(20.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp),
        ) {
            when (mode) {
                AuthMode.ENTER -> {
                    TextButton(onClick = { mode = AuthMode.UP; msg = null; error = null }) {
                        Text("Hesabın yoxdur? Qeydiyyatdan keç", style = qTextButton())
                    }
                }
                else -> {
                    TextButton(onClick = { mode = AuthMode.ENTER; msg = null; error = null }) {
                        Text("Hesabın var? Daxil ol", style = qTextButton())
                    }
                }
            }
        }
    }
}

private fun qTextButton() = T.bodyXs.copy(color = Q.primaryText)

// ═══════════════════ LOOP 60 KOMPONENTLƏRİ (Figma dili) ═══════════════════

/**
 * Figma „underline“ giriş sahəsi — kassa YOX: label üst, alt-xətt 1dp.
 * Xətt vəziyyəti: xəta → destructive, fokus → primary, default → border.
 * [passwordToggle] — göz ikonu (D-191 görünürlük keçidi).
 */
@Composable
private fun QoshulAuthField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onImeAction: (() -> Unit)? = null,
    passwordToggle: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    // D-191: toggle yalnız aktivdirsə gözlənilən state saxlanılır
    var visible by remember(passwordToggle) { mutableStateOf(!passwordToggle) }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(label, style = T.label.copy(color = Q.foreground))
        Spacer(Modifier.height(6.dp))
        // Loop 75 — iOS HİG FORM DİLİ (mənbə: compose-cupertino
        // CupertinoTextField.kt + CupertinoSectionDefaults.kt, Apache-2.0):
        // sətir 44dp (UIKit form row), fon fill (Q.muted — systemGray6 dil),
        // radius 12dp (HIG medium). Underline LƏĞV — iOS-da form sahələri
        // dolğu fill konteynerdə gəlir. Loop 74 bərabərlik qorunur.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .height(44.dp)
                .fillMaxWidth()
                .background(Q.muted, RoundedCornerShape(Q.rMd.dp))
                .padding(horizontal = 16.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = T.input.copy(color = Q.foreground),
                cursorBrush = SolidColor(Q.primary),
                visualTransformation = if (passwordToggle && !visible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                keyboardOptions = keyboardOptions,
                keyboardActions = onImeAction?.let {
                    KeyboardActions(onDone = { it() })
                } ?: KeyboardActions.Default,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                decorationBox = { inner ->
                    Box {
                        if (value.isEmpty()) {
                            Text(hint, style = T.input.copy(color = Q.mutedFg))
                        }
                        inner()
                    }
                },
            )
            // D-191: göz ikonu — basanda şifrə görünür/gizlənir.
            // Loop 74: IconButton default 48dp touch target-i 36dp sahə
            // zonasına sığmır — 36dp ölçü + minimum toxunma padding-i ilə
            // (Material min touch 48dp kənara uzanır, sahə hündürlüyü
            // pozulmur; minimumUnspecifiedPadding).
            if (passwordToggle) {
                IconButton(
                    onClick = { visible = !visible },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        if (visible) Icons.Filled.VisibilityOff
                        else Icons.Filled.Visibility,
                        contentDescription = if (visible) "Şifrəni gizlət" else "Şifrəni göstər",
                        tint = Q.mutedFg,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        // Loop 75: underline silindi — HIG fill konteyner (üstə) onu əvəz
        // edir; fokus vəziyyəti placeholder rəngi + kursor ilə ötürülür.
    }
}

/**
 * Parol checklist sətri — boş dairə / yaşıl ✓ (Figma „Create your
 * password“ dili; yaşıl = Qoşul brend yaşılı).
 */
@Composable
private fun ChecklistRow(text: String, done: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp),
    ) {
        Icon(
            if (done) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
            contentDescription = if (done) "tələb ödənilib" else "tələb gözlənilir",
            tint = if (done) Q.primary else Q.border,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text,
            style = T.metaSm.copy(
                color = if (done) Q.primaryText else Q.mutedFg,
                fontWeight = if (done) FontWeight.W700 else FontWeight.W400,
            ),
        )
    }
}

/**
 * Figma düyməsi — tam-en 52dp, radius 12 (kapsul YOX). Vəziyyətlər:
 * disabled (muted/mutedFg) → enabled (primary/primaryFg) → error
 * (destructive) → loading (spinner içində).
 */
@Composable
private fun QoshulAuthButton(
    text: String,
    enabled: Boolean,
    busy: Boolean,
    hasError: Boolean,
    onClick: () -> Unit,
) {
    val bg = when {
        hasError -> Q.destructive
        enabled -> Q.primary
        else -> Q.muted
    }
    val fg = if (enabled || hasError) Q.primaryFg else Q.mutedFg
    androidx.compose.foundation.layout.Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .background(bg, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = fg, modifier = Modifier.size(18.dp))
        } else {
            Text(text, style = T.button.copy(color = fg))
        }
    }
}

/** Google outlined düyməsi — ağ fon, 1dp kontur, radius 12, ikon solda. */
@Composable
private fun QoshulGoogleButton(busy: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .border(1.dp, Q.border, RoundedCornerShape(12.dp))
            .background(Q.card, RoundedCornerShape(12.dp))
            .clickable(enabled = !busy, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(az.qoshul.app.R.drawable.ic_google_g),
                contentDescription = "Google",
                modifier = Modifier.height(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "Google ilə davam et",
                style = T.button.copy(color = Q.foreground, fontWeight = FontWeight.W600),
            )
        }
    }
}

// ═══════════════ PAYLAŞILAN SAHƏ KOMPONENTİ (9 ekran istifadə edir) ═══════════════
// Loop 60: AuthScreen özü Figma underline dilinə keçdi (QoshulAuthField),
// amma köhnə pill-sahə komponenti AssistantScreen, VenueDetailScreen,
// SettingsScreen, PartnersScreen, ProfileScreen, ProfileEditScreen,
// OnboardingScreen, EventDetailSheet, CreateFinishSheets tərəfindən
// istifadə olunduğundan imzası DƏYİŞMƏZ qalır (istifadəçi direktivi:
// işləyən funksiya pozulmaz).

/** Vahid mətn sahəsi (theme inputDecorationTheme portu). */
@Composable
fun QoshulTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation =
        androidx.compose.ui.text.input.VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    maxLines: Int = 1,
    hint: String? = null,
    onImeAction: (() -> Unit)? = null,
    // D-191 (spec §8): parol görünürlük keçidi — göz ikonu
    passwordToggle: Boolean = false,
) {
    // D-191: toggle yalnız aktivdirsə gözlənilən state saxlanılır
    var visible by remember(passwordToggle) { mutableStateOf(!passwordToggle) }
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = maxLines == 1,
        maxLines = maxLines,
        visualTransformation = if (passwordToggle && !visible) {
            androidx.compose.ui.text.input.PasswordVisualTransformation()
        } else {
            visualTransformation
        },
        keyboardOptions = keyboardOptions,
        keyboardActions = onImeAction?.let { KeyboardActions(onDone = { it() }) }
            ?: KeyboardActions.Default,
        modifier = modifier.fillMaxWidth(),
        placeholder = hint?.let {
            { Text(it, style = T.input.copy(color = Q.mutedFg)) }
        },
        textStyle = T.input,
        shape = RoundedCornerShape(Q.rPill),
        colors = qoshulTextFieldColors(),
        // D-191: göz ikonu — basanda şifrə görünür/gizlənir
        trailingIcon = if (passwordToggle) {
            {
                IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Filled.VisibilityOff
                        else Icons.Filled.Visibility,
                        contentDescription = if (visible) "Şifrəni gizlət" else "Şifrəni göstər",
                        tint = Q.mutedFg,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else null,
    )
}

/** Theme InputDecorationTheme portu: ağ fon, border, fokus yaşıl. */
@Composable
fun qoshulTextFieldColors() = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Q.card,
    unfocusedContainerColor = Q.card,
    focusedBorderColor = Q.primaryText,
    unfocusedBorderColor = Q.border,
    focusedTextColor = Q.foreground,
    unfocusedTextColor = Q.foreground,
    focusedPlaceholderColor = Q.mutedFg,
    unfocusedPlaceholderColor = Q.mutedFg,
)
