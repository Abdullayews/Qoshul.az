@file:Suppress("DEPRECATION")

package az.qoshul.app.features.auth

/*
 * ════════════════════════════════════════════════════════════════════
 * E-POÇT TƏSDİQİ — OTP KOD EKRANI (Loop 31 → Loop 60 Figma stili).
 *
 * BU EKRAN yalnız E-POÇT TƏSDİQİ üçündür (şifrə sıfırlama ayrı ekrandır
 * — PasswordResetScreen). Loop 60 dizaynı — Figma „Verify your email“
 * dili, Qoşul rəngləri ilə: mərkəzləşdirilmiş zərf kartı (Q.secondary
 * kvadrat + Mail ikonu), 6 OTP qutusu (radius 10, dolu qutu brend
 * konturlu), radius-12 „Təsdiqlə“ düyməsi, 60 saniyəlik yenidən-göndər
 * sayğacı.
 *
 * Axın: qeydiyyat (autoconfirm OFF) → bu ekran → 6 rəqəmli kod e-poçta
 * göndərilir → verifyOtp(EMAIL) → hesab təsdiqlənir → daxil ol.
 * ════════════════════════════════════════════════════════════════════
 */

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.auth.AuthManager
import az.qoshul.app.core.backend.SupabaseBackend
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
    engine: az.qoshul.app.core.engine.AuthEngine? = null,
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
        if (code.length != 6 || code.toIntOrNull() == null) {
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
                    else -> "Kod təsdiqlənmədi. Yenidən yoxla."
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
                    SupabaseBackend.resendEmailVerification(email)
                }
                cooldown = 60
                msg = "Yeni kod $email ünvanına göndərildi."
            } catch (t: Throwable) {
                error = if (t is kotlinx.coroutines.TimeoutCancellationException) {
                    "Şəbəkə yavaşdır — vaxtaşımı. Yenidən cəhd et."
                } else {
                    "Kod yenidən göndərilə bilmədi. Bir az sonra yoxla."
                }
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
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
    ) {
        Row(Modifier.fillMaxWidth()) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Q.foreground)
            }
        }
        Spacer(Modifier.height(12.dp))
        // — Figma „Verify your email“ dili: zərf kartı mərkəzdə —
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(84.dp)
                    .background(Q.secondary, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Mail, null, tint = Q.primaryText, modifier = Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "E-poçtunu təsdiqlə",
            style = T.h2, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "$email ünvanına 6 rəqəmli təsdiq kodu göndərdik. Kodu aşağıya yaz.",
            style = T.bodySm.copy(color = Q.mutedFg),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        )
        Spacer(Modifier.height(26.dp))
        OtpBoxes(
            code = code,
            onCodeChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
            onDone = { verify() },
        )
        Spacer(Modifier.height(16.dp))
        Text(
            if (cooldown > 0) "Yenidən göndər (gözlə ${cooldown}s)" else "Kod gəlmədi? Yenidən göndər",
            style = T.button.copy(
                color = if (cooldown > 0) Q.mutedFg else Q.primaryText,
                fontSize = 13.sp,
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = !busy && cooldown <= 0) { resend() }
                .padding(vertical = 6.dp),
        )
        if (error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(error, style = T.bodySm.copy(color = Q.destructive), textAlign = TextAlign.Center)
        }
        if (msg.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(msg, style = T.bodySm.copy(color = Q.primaryText), textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(20.dp))
        // — radius-12 düymə (AuthScreen/Reset ailəsi) —
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable(enabled = !busy && code.length == 6) { verify() }
                .background(
                    if (!busy && code.length == 6) Q.primary else Q.muted,
                    RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp, color = Q.primaryFg,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Text(
                    "Təsdiqlə",
                    style = T.button.copy(
                        color = if (code.length == 6) Q.primaryFg else Q.mutedFg,
                    ),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** 6 qutulu kod sahəsi — Figma OTP stili (PasswordReset ilə eyni dil). */
@Composable
private fun OtpBoxes(
    code: String,
    onCodeChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val _wa1 = LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BasicTextField(
        value = code,
        onValueChange = onCodeChange,
        singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle.Default,
        cursorBrush = SolidColor(Q.primary),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .size(2.dp)
            .alpha(0f)
            .focusRequester(focus),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            val _wa2 = .clickable { runCatching { focus.requestFocus() } },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(6) { i ->
            val filled = i < code.length
            val active = i == code.length
            Box(
                Modifier
                    .weight(1f)
                    .height(52.dp)
                    .background(Q.muted, RoundedCornerShape(10.dp))
                    .border(
                        width = if (filled || active) 1.5.dp else 0.dp,
                        color = if (filled) Q.primary else if (active) Q.border else Color.Transparent,
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (filled) {
                    Text(
                        code[i].toString(),
                        style = T.titleLg.copy(fontWeight = FontWeight.W800, color = Q.foreground),
                    )
                }
            }
        }
    }
}
