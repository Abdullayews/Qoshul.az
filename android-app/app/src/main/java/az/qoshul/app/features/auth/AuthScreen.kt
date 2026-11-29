package az.qoshul.app.features.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.backend.BackendConfig
import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.OpenSans
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.FormFieldX
import az.qoshul.app.core.ui.LogoMark
import az.qoshul.app.core.ui.Wordmark
import kotlinx.coroutines.launch

/**
 * Daxil ol / Qeydiyyat — Flutter auth_screen.dart portu (ROL B, Addım 2).
 *
 * D-151 (2026-11-25, direktiv: „demo məntiqi heç olmasın“): MOCK/lokal
 * fallback TAMAMEN SİLİNDİ — yalnız real GoTrue axını var. [SupabaseBackend]
 * (vahid client, sessiya persistence) üzərindən: qeydiyyat (autoconfirm on →
 * dərhal sessiya), giriş, email OTP, şifrə bərpası, Google native sign-in
 * (Credential Manager + IDToken grant). Konfiqurasiya tamamlanmayıbsa
 * xəta açıq göstərilir (səssiz demo yoxdur).
 */
private enum class AuthMode { ENTER, UP, FORGOT, CODE }

// P0.3 (D-182): auth vaxtaşımları — konfiqurasiya olunan sabitlər.
// 15 s: şəbəkə əməliyyatları (GoTrue, m4 /config). 60 s: Google dialoqu +
// IDToken grant (istifadəçi hesab seçimi vaxtı ŞƏBƏKƏ timeout-una daxil
// deyil — amma sonsuz da dayana bilməz).
private const val AUTH_TIMEOUT_MS = 15_000L
private const val AUTH_UI_TIMEOUT_MS = 60_000L

@Composable
fun AuthScreen(onSignedIn: () -> Unit, engine: AppEngine? = null) {
    // U2.2 (UI-02): forma/mode proses ölümündən sağ qalır (enum — Serializable)
    var mode by rememberSaveable { mutableStateOf(AuthMode.ENTER) }
    var email by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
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
            runCatching { SupabaseBackend.fetchGoogleConfig() }
        }
    }

    /**
     * D-150 → D-156 → D-165: Google Credential Manager axını. WEB client ID
     * m4 /config-dən dinamik gəlir (serverdə dəyişilir, APK yenilənmir);
     * uğunsuzsa BuildConfig dəyəri. D-165: fetch həmişə çağırılır —
     * googleAvailable gate-i fetch-dən əvvəl toy-toyum yaradırdı.
     * 28444 = Console-da Web klient ID hələ yaradılmayıb — istifadəçiyə
     * dəqiq deyilir, nə edəcəyi var.
     */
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
                    else -> msg.take(160).ifBlank {
                        "Google girişi alınmadı. Bir az sonra yenidən cəhd et."
                    }
                }
            }
        }
    }

    /**
     * Göndər — rejimə görə real / simulyasiya axını.
     * SUPABASE: GoTrue çağırışları (signup/login/OTP/reset); xətalar
     * göstərilir (busy saxlanılır, istifadəçi düzəldib təkrar göndərir).
     */
    fun submit() {
        error = null
        msg = null
        if (pass.length < 8 && mode != AuthMode.FORGOT && mode != AuthMode.CODE) {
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
                            msg = "Hesab yaradıldı! Daxil olmaq üçün $email " +
                                "ünvanına göndərilən təsdiq linkinə kliklə, " +
                                "sonra e-poçt və şifrə ilə daxil ol."
                        }
                    }
                    AuthMode.ENTER -> {
                        SupabaseBackend.signIn(email, pass)
                        az.qoshul.app.core.auth.AuthManager.onEmailSignedIn()
                        engine?.signIn()
                    }
                    AuthMode.CODE -> {
                        if (code.length != 6 || code.toIntOrNull() == null) {
                            error = "Kod 6 rəqəmdən ibarət olmalıdır."
                        } else {
                            SupabaseBackend.verifyOtp(email, code)
                            az.qoshul.app.core.auth.AuthManager.onEmailSignedIn()
                            engine?.signIn()
                        }
                    }
                    AuthMode.FORGOT -> {
                        SupabaseBackend.resetPassword(email)
                        msg = "Şifrəni yeniləmək üçün link e-poçtuna göndərildi."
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
                    else -> "Əməliyyat alınmadı. İnternet bağlantını yoxla " +
                        "və yenidən cəhd et."
                }
            } finally {
                busy = false
            }
        }
    }

    val title = when (mode) {
        AuthMode.ENTER -> "Xoş gəldin!"
        AuthMode.UP -> "Hesab yarat"
        AuthMode.CODE -> "E-poçtunu təsdiqlə"
        AuthMode.FORGOT -> "Şifrəni unutmusan?"
    }
    val subtitle = when (mode) {
        AuthMode.CODE -> "$email ünvanına göndərilən kodu yaz."
        AuthMode.FORGOT -> "E-poçtunu yaz, sənə yeniləmə linki göndərək."
        else -> "Yeni insanlara, yeni planlara qoşul."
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
            .padding(horizontal = 28.dp)
            .imePadding(),
    ) {
        // D-063: üst boşluq 44→36dp; marka ÜFYQİ lockup (logo + wordmark yan-yana)
        Spacer(Modifier.height(36.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(size = 46.dp)
            Spacer(Modifier.width(12.dp))
            Wordmark(fontSize = 26)
        }
        Spacer(Modifier.height(24.dp))
        Text(title, style = T.h1)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = T.subtitle)
        Spacer(Modifier.height(22.dp))

        if (mode == AuthMode.CODE) {
            FormFieldX("6 rəqəmli təsdiq kodu") {
                OutlinedTextField(
                    value = code,
                    onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (!busy) submit() }),
                    textStyle = T.statSm.copy(fontWeight = FontWeight.W700),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = qoshulTextFieldColors(),
                )
            }
        } else {
            // D-152: Google düyməsi HƏMİŞƏ görünür (istifadəçi tələbi: „google
            // ilə giriş tam silinib, işlək olmalı idi“). WEB client ID yoxdursa
            // düymə basıland aydın təlimat çıxır — gizlənmir.
            // Apple düyməsi silindi (mock idi; Apple developer hesabı yoxdur).
            // D-161: rəsmi Google brand stili — ağ fon, G loqosu, boz örtük.
            // D-165: klik həmişə googleSignIn-ə gedir (fetch orada, daxildədir)
            // — köhnə else budağı googleAvailable=false olanda fetch-i heç
            // çağırmırdı (toy-toyum).
            androidx.compose.material3.Button(
                onClick = {
                    if (!busy) {
                        googleSignIn()
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.googleBtnBg,
                    contentColor = Q.googleBtnFg,
                ),
                elevation = androidx.compose.material3.ButtonDefaults.buttonElevation(
                    defaultElevation = 0.dp,
                    pressedElevation = 0.dp,
                ),
            ) {
                Icon(
                    androidx.compose.ui.res.painterResource(
                        az.qoshul.app.R.drawable.ic_google_g
                    ),
                    contentDescription = "Google",
                    modifier = Modifier.height(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Google ilə davam et",
                    style = T.button.copy(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.W600
                    ),
                )
            }
            // D-063: "və ya" ayırıcısı — xətlərlə balanslı
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(1.dp)
                        .androidxAuthDivider(),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "və ya",
                    style = T.bodySm.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.width(12.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(1.dp)
                        .androidxAuthDivider(),
                )
            }
            Spacer(Modifier.height(12.dp))
            if (mode == AuthMode.UP) {
                FormFieldX("Ad və soyad") {
                    QoshulTextField(value = name, onValueChange = { name = it },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                }
            }
            FormFieldX("E-poçt") {
                QoshulTextField(
                    value = email, onValueChange = { email = it },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = if (mode == AuthMode.UP) ImeAction.Next else ImeAction.Done,
                    ),
                    onImeAction = if (mode != AuthMode.UP) { { if (!busy) submit() } } else null,
                )
            }
            if (mode != AuthMode.FORGOT) {
            FormFieldX("Şifrə") {
                QoshulTextField(
                    value = pass, onValueChange = { pass = it },
                    passwordToggle = true, // D-191: görünürlük keçidi
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (mode == AuthMode.UP) ImeAction.Next else ImeAction.Done,
                    ),
                    onImeAction = if (mode != AuthMode.UP) { { if (!busy) submit() } } else null,
                )
            }
            }
            if (mode == AuthMode.UP) {
                FormFieldX("Şifrəni təkrarla") {
                    QoshulTextField(
                        value = repeat, onValueChange = { repeat = it },
                        passwordToggle = true, // D-191: görünürlük keçidi
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        onImeAction = { if (!busy) submit() },
                    )
                }
            }
        }

        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                it,
                style = T.bodySm.copy(color = Q.destructive),
            )
        }
        msg?.let {
            Spacer(Modifier.height(8.dp))
            Text(
                it,
                style = T.bodySm.copy(color = Q.mutedFg),
            )
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { if (!busy) submit() },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(Q.rPill),
            colors = ButtonDefaults.buttonColors(
                containerColor = Q.primary, contentColor = Q.primaryFg
            ),
        ) {
            if (busy) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp, color = Q.primaryFg,
                    modifier = Modifier.height(16.dp).width(16.dp),
                )
            } else {
                Text(
                    when (mode) {
                        AuthMode.ENTER -> "Daxil ol"
                        AuthMode.UP -> "Qeydiyyatdan keç"
                        AuthMode.CODE -> "Təsdiqlə"
                        AuthMode.FORGOT -> "Link göndər"
                    },
                    style = T.button,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 28.dp),
        ) {
            when (mode) {
                AuthMode.ENTER -> {
                    TextButton(onClick = { mode = AuthMode.FORGOT }) {
                        Text("Şifrəni unutmusan?", style = qTextButton())
                    }
                    TextButton(onClick = {
                        // D-151: OTP yolu aktivləşdi (əvvəl ölü kod idi)
                        if (email.contains("@")) {
                            scope.launch {
                                busy = true; error = null
                                try {
                                    // P0.3 (D-182): OTP göndərmə də 15 s
                                    // timeout-a düşür
                                    kotlinx.coroutines.withTimeout(AUTH_TIMEOUT_MS) {
                                        SupabaseBackend.sendEmailOtp(email)
                                    }
                                    mode = AuthMode.CODE
                                } catch (t: Throwable) {
                                    error = if (t is kotlinx.coroutines.TimeoutCancellationException)
                                        "Şəbəkə yavaşdır — vaxtaşımı (15 s). Yenidən cəhd et."
                                    else t.message?.take(160)
                                        ?: "Kod göndərilə bilmədi. E-poçtunu yoxla."
                                }
                                busy = false
                            }
                        } else {
                            error = "Əvvəlcə e-poçtunu yaz, sonra kodla davam et."
                        }
                    }) {
                        Text("Kodla daxil ol", style = qTextButton())
                    }
                    TextButton(onClick = { mode = AuthMode.UP; msg = null }) {
                        Text("Hesabın yoxdur? Qeydiyyatdan keç", style = qTextButton())
                    }
                }
                AuthMode.CODE -> {
                    TextButton(onClick = {
                        // D-151: real OTP yenidən göndərişi
                        scope.launch {
                            busy = true
                            try {
                                SupabaseBackend.sendEmailOtp(email)
                                msg = "Yeni kod göndərildi."
                            } catch (t: Throwable) {
                                error = t.message?.take(160) ?: "Kod göndərilə bilmədi."
                            }
                            busy = false
                        }
                    }) {
                        Text("Kod gəlmədi? Yenidən göndər", style = qTextButton())
                    }
                }
                else -> {
                    TextButton(onClick = { mode = AuthMode.ENTER; msg = null }) {
                        Text("Hesabın var? Daxil ol", style = qTextButton())
                    }
                }
            }
        }
    }
}

private fun qTextButton() = T.bodyXs.copy(color = Q.primaryText)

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
    // D-191 (spec §8): parol görünürlük keçidi — göz ikonu ilə
    // göstər/gizlət (istifadəçi səhv yazdığını yoxlaya bilsin).
    passwordToggle: Boolean = false,
) {
    // D-191: toggle yalnız aktivdirsə gözlənilən state saxlanılır
    var visible by androidx.compose.runtime.remember(passwordToggle) {
        androidx.compose.runtime.mutableStateOf(!passwordToggle)
    }
    OutlinedTextField(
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
                androidx.compose.material3.IconButton(onClick = { visible = !visible }) {
                    Icon(
                        if (visible) Icons.Filled.VisibilityOff
                        else Icons.Filled.Visibility,
                        contentDescription = if (visible) "Şifrəni gizlət" else "Şifrəni göstər",
                        tint = Q.mutedFg,
                        modifier = Modifier.height(18.dp),
                    )
                }
            }
        } else null,
    )
}

/** Theme InputDecorationTheme portu: ağ fon, border, fokus yaşıl. */
@Composable
fun qoshulTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Q.card,
    unfocusedContainerColor = Q.card,
    focusedBorderColor = Q.primaryText,
    unfocusedBorderColor = Q.border,
    focusedTextColor = Q.foreground,
    unfocusedTextColor = Q.foreground,
    focusedPlaceholderColor = Q.mutedFg,
    unfocusedPlaceholderColor = Q.mutedFg,
)

// D-063: "və ya" ayırıcı xətti
private fun Modifier.androidxAuthDivider(): Modifier = this.then(
    Modifier.background(Q.border)
)
