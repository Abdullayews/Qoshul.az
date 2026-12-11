package az.qoshul.app.features.auth

/*
 * ════════════════════════════════════════════════════════════════════
 * E-POÇT TƏSDİQİ — OTP KOD EKRANI (Loop 31, sahib direktivi 2026-12-04:
 * „email və şifrə sıfırlama yerlərində otp kod sisteminə keçirt və hər
 * ikisinə ayrıca uyğun ui yarat, birlikdə yox“).
 *
 * BU EKRAN yalnız E-POÇT TƏSDİQİ üçündür (şifrə sıfırlama ayrı ekrandır
 * — PasswordResetScreen). Öz dizayn dili: yaşıl qalxan başlığı, 6 qutulu
 * kod sahəsi, 60 saniyəlik yenidən-göndər sayğacı.
 *
 * Axın: qeydiyyat (autoconfirm OFF) → bu ekran → 6 rəqəmli kod e-poçta
 * göndərilir → verifyOtp(EMAIL) → hesab təsdiqlənir → daxil ol.
 * ════════════════════════════════════════════════════════════════════
 */

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.auth.AuthManager
import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * @param email təsdiqlənəcək e-poçt (qeydiyyatdan gəlir)
 * @param onBack geri — giriş ekranına
 * @param onVerified uğur — daxil olunmuş hesabla davam
 */
@Composable
fun EmailVerifyScreen(
    email: String,
    engine: AppEngine?,
    onBack: () -> Unit,
    onVerified: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var cooldown by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    // 60 saniyəlik yenidən-göndər sayğacı
    LaunchedEffect(cooldown) {
        while (cooldown > 0) {
            delay(1000)
            cooldown--
        }
    }

    fun verify() {
        if (busy) return
        if (code.length != 6) {
            error = "Kod 6 rəqəmdən ibarət olmalıdır."
            return
        }
        scope.launch {
            busy = true
            error = ""
            try {
                kotlinx.coroutines.withTimeout(15_000) {
                    SupabaseBackend.verifyOtp(email, code)
                }
                msg = ""
                AuthManager.onEmailSignedIn()
                engine?.signIn()
                onVerified()
            } catch (t: Throwable) {
                error = when {
                    t is kotlinx.coroutines.TimeoutCancellationException ->
                        "Şəbəkə yavaşdır — vaxtaşımı. Yenidən cəhd et."
                    (t.message ?: "").contains("invalid", true) ||
                        (t.message ?: "").contains("expired", true) ->
                        "Kod yanlışdır və ya vaxtı bitib. Yenidən göndər."
                    (t.message ?: "").contains("rate limit", true) ||
                        (t.message ?: "").contains("Too many", true) ->
                        "Çoxlu cəhd — bir az gözlə və yenidən yoxla."
                    else -> "Təsdiq alınmadı. Kodu yoxlayıb yenidən cəhd et."
                }
            } finally {
                busy = false
            }
        }
    }

    fun resend() {
        if (busy || cooldown > 0) return
        scope.launch {
            busy = true
            error = ""
            try {
                kotlinx.coroutines.withTimeout(15_000) {
                    SupabaseBackend.sendEmailOtp(email)
                }
                cooldown = 60
                msg = "Yeni kod $email ünvanına göndərildi."
            } catch (t: Throwable) {
                error = "Kod göndərilə bilmədi — bir azdan yenidən cəhd et."
            } finally {
                busy = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Q.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // — geri düyməsi (sol) —
        Row(Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Q.primaryText)
            }
        }
        Spacer(Modifier.height(8.dp))
        // — brend başlıq: qalxan nişanı —
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Q.primary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Verified, null, tint = Q.primaryFg, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text("E-poçtunu təsdiqlə", style = T.h1, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            "$email ünvanına 6 rəqəmli təsdiq kodu göndərdik. Kodu aşağıya yaz.",
            style = T.subtitle, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(26.dp))

        // — 6 qutulu kod sahəsi (bu ekrana xas dizayn) —
        OtpBoxes(
            code = code,
            onCodeChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
            onDone = { verify() },
        )
        Spacer(Modifier.height(12.dp))
        if (error.isNotBlank()) {
            Text(
                error, style = T.bodySm.copy(color = Q.destructive),
                textAlign = TextAlign.Center,
            )
        }
        if (msg.isNotBlank()) {
            Text(
                msg, style = T.bodySm.copy(color = Q.primaryText),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(22.dp))

        // — təsdiqlə düyməsi —
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(Q.rPill))
                .background(if (busy || code.length < 6) Q.muted else Q.primary),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Mail, null,
                    tint = if (busy || code.length < 6) Q.mutedFg else Q.primaryFg,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (busy) "Yoxlanılır..." else "Təsdiqlə",
                    style = T.titleLg.copy(
                        color = if (busy || code.length < 6) Q.mutedFg else Q.primaryFg,
                        fontWeight = FontWeight.W700,
                    ),
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        // — yenidən göndər (sayğaclı) —
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Refresh, null,
                tint = if (cooldown > 0) Q.mutedFg else Q.primaryText,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(6.dp))
            androidx.compose.material3.TextButton(
                onClick = { resend() },
                enabled = !busy && cooldown <= 0,
            ) {
                Text(
                    if (cooldown > 0) "Yenidən göndər (gözlə ${cooldown}s)"
                    else "Kod gəlmədi? Yenidən göndər",
                    style = T.label,
                )
            }
        }
    }
}

/**
 * Bu ekrana xas 6-qutulu OTP sahəsi: böyük rəqəmlər, aktiv qutu brend
 * konturu, dolduqca irəliləyən fokus. Gizli input sahəsi klaviaturanı
 * idarə edir (FocusRequester), qutulara klik klaviaturanı açır.
 */
@Composable
private fun OtpBoxes(
    code: String,
    onCodeChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // gizli sahə — görünmür, amma klaviatura/fokus oradadır
    OutlinedTextField(
        value = code,
        onValueChange = onCodeChange,
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .size(2.dp)
            .alpha(0f)
            .focusRequester(focus),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
            focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
        ),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.clickable { runCatching { focus.requestFocus() } },
    ) {
        repeat(6) { i ->
            val filled = i < code.length
            val active = i == code.length
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(Q.rMd.dp))
                    .background(
                        when {
                            active -> Q.secondary
                            filled -> Q.muted
                            else -> Q.card
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (filled) {
                    Text(
                        code[i].toString(),
                        style = T.titleLg.copy(fontWeight = FontWeight.W800),
                    )
                } else {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Q.border),
                    )
                }
            }
        }
    }
}
