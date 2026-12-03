package az.qoshul.app.features.auth

/*
 * ════════════════════════════════════════════════════════════════════
 * ŞİFRƏ SIFIRLAMA — OTP KOD EKRANI (Loop 31, sahib direktivi 2026-12-04:
 * „email və şifrə sıfırlama yerlərində otp kod sisteminə keçirt və hər
 * ikisinə ayrıca uyğun ui yarat, birlikdə yox“).
 *
 * BU EKRAN yalnız ŞİFRƏ SIFIRLAMA üçündür (e-poçt təsdiqi ayrı ekrandır
 * — EmailVerifyScreen). Öz dizayn dili: 3 mərhələli (e-poçt → kod → yeni
 * şifrə), mərhələ nöqtələri, qıfıl başlığı.
 *
 * Axın: e-poçt → resetPasswordForEmail (GoTrue RECOVERY kodu) → 6 rəqəm
 * → verifyOtpForRecovery (EMAIL_RECOVERY sessiyası) → yeni şifrə →
 * updatePassword → daxil ol.
 * QEYD: kodun E-POÇTA KOD kimi gəlməsi GoTrue recovery şablonunda
 * {{ .Token }} olmasını tələb edir (selfhost konfiqi; Brevo SMTP
 * qoşulandan sonra tam canlı).
 * ════════════════════════════════════════════════════════════════════
 */

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Şifrə sıfırlama mərhələləri. */
private enum class ResetStep { EMAIL, CODE, NEW_PASS }

/**
 * @param onBack geri — giriş ekranına
 * @param onDone şifrə dəyişdi — davam (adətən giriş ekranına qayıdış)
 */
@Composable
fun PasswordResetScreen(
    initialEmail: String = "",
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    var step by remember { mutableStateOf(ResetStep.EMAIL) }
    var email by remember { mutableStateOf(initialEmail) }
    var code by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var cooldown by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(cooldown) {
        while (cooldown > 0) {
            delay(1000)
            cooldown--
        }
    }

    fun sendCode() {
        if (busy) return
        if (email.isBlank() || !email.contains("@")) {
            error = "Düzgün e-poçt ünvanı yaz."
            return
        }
        scope.launch {
            busy = true
            error = ""
            try {
                kotlinx.coroutines.withTimeout(15_000) {
                    SupabaseBackend.resetPassword(email.trim())
                }
                step = ResetStep.CODE
                cooldown = 60
                msg = "Şifrəni sıfırlama kodu $email ünvanına göndərildi."
            } catch (t: Throwable) {
                error = when {
                    t is kotlinx.coroutines.TimeoutCancellationException ->
                        "Şəbəkə yavaşdır — vaxtaşımı. Yenidən cəhd et."
                    (t.message ?: "").contains("rate limit", true) ->
                        "Çoxlu sorğu — bir az gözlə və yenidən yoxla."
                    else -> "Kod göndərilə bilmədi. E-poçtu yoxla və yenidən cəhd et."
                }
            } finally {
                busy = false
            }
        }
    }

    fun verifyCode() {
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
                    SupabaseBackend.verifyOtpForRecovery(email.trim(), code)
                }
                step = ResetStep.NEW_PASS
                msg = ""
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

    fun savePassword() {
        if (busy) return
        if (pass.length < 8) {
            error = "Şifrə ən azı 8 simvol olmalıdır."
            return
        }
        if (pass != repeat) {
            error = "Şifrələr eyni deyil."
            return
        }
        scope.launch {
            busy = true
            error = ""
            try {
                kotlinx.coroutines.withTimeout(15_000) {
                    SupabaseBackend.updatePassword(pass)
                }
                msg = ""
                onDone()
            } catch (t: Throwable) {
                error = "Şifrə yenilənə bilmədi. Yenidən cəhd et."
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
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth()) {
            IconButton(onClick = {
                when (step) {
                    ResetStep.EMAIL -> onBack()
                    ResetStep.CODE -> { step = ResetStep.EMAIL; msg = ""; error = "" }
                    ResetStep.NEW_PASS -> { step = ResetStep.CODE; msg = ""; error = "" }
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Q.primaryText)
            }
        }
        Spacer(Modifier.height(8.dp))
        // — öz dizayn: qıfıl-təzələ başlığı —
        Box(
            Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(Q.secondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (step == ResetStep.NEW_PASS) Icons.Filled.Lock else Icons.Filled.LockReset,
                null, tint = Q.primaryText, modifier = Modifier.size(34.dp),
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            when (step) {
                ResetStep.EMAIL -> "Şifrəni sıfırla"
                ResetStep.CODE -> "Kodu yaz"
                ResetStep.NEW_PASS -> "Yeni şifrə"
            },
            style = T.h1, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            when (step) {
                ResetStep.EMAIL -> "E-poçtunu yaz — şifrəni sıfırlama kodu oraya göndəriləcək."
                ResetStep.CODE -> "$email ünvanına göndərilən 6 rəqəmli kodu yaz."
                ResetStep.NEW_PASS -> "Yeni şifrəni iki dəfə yaz — artıq kod təsdiqləndi."
            },
            style = T.subtitle, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        StepDots(step)
        Spacer(Modifier.height(22.dp))

        when (step) {
            ResetStep.EMAIL -> {
                ResetField(
                    value = email,
                    onValueChange = { email = it; error = "" },
                    hint = "e-poçt ünvanın",
                    keyboard = KeyboardType.Email,
                    ime = ImeAction.Done,
                    onDone = { sendCode() },
                    leading = { Icon(Icons.Filled.Mail, null, tint = Q.mutedFg) },
                )
                Spacer(Modifier.height(18.dp))
                ResetButton(
                    text = if (busy) "Göndərilir..." else "Kodu göndər",
                    enabled = !busy && email.contains("@"),
                ) { sendCode() }
            }
            ResetStep.CODE -> {
                OtpBoxesReset(
                    code = code,
                    onCodeChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
                    onDone = { verifyCode() },
                )
                Spacer(Modifier.height(12.dp))
                TextButton(
                    onClick = { sendCode() },
                    enabled = !busy && cooldown <= 0,
                ) {
                    Text(
                        if (cooldown > 0) "Yenidən göndər (gözlə ${cooldown}s)"
                        else "Kod gəlmədi? Yenidən göndər",
                        style = T.label,
                    )
                }
                Spacer(Modifier.height(6.dp))
                ResetButton(
                    text = if (busy) "Yoxlanılır..." else "Təsdiqlə",
                    enabled = !busy && code.length == 6,
                ) { verifyCode() }
            }
            ResetStep.NEW_PASS -> {
                ResetField(
                    value = pass,
                    onValueChange = { pass = it; error = "" },
                    hint = "yeni şifrə (ən azı 8 simvol)",
                    keyboard = KeyboardType.Password,
                    ime = ImeAction.Next,
                    visual = PasswordVisualTransformation(),
                    leading = { Icon(Icons.Filled.Lock, null, tint = Q.mutedFg) },
                )
                Spacer(Modifier.height(12.dp))
                ResetField(
                    value = repeat,
                    onValueChange = { repeat = it; error = "" },
                    hint = "şifrəni təkrar yaz",
                    keyboard = KeyboardType.Password,
                    ime = ImeAction.Done,
                    visual = PasswordVisualTransformation(),
                    leading = { Icon(Icons.Filled.Lock, null, tint = Q.mutedFg) },
                    onDone = { savePassword() },
                )
                Spacer(Modifier.height(18.dp))
                ResetButton(
                    text = if (busy) "Yadda saxlanılır..." else "Şifrəni yenilə",
                    enabled = !busy && pass.length >= 8 && pass == repeat,
                ) { savePassword() }
            }
        }

        Spacer(Modifier.height(14.dp))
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
        Spacer(Modifier.height(24.dp))
    }
}

/** Mərhələ nöqtələri — 3 addım göstəricisi (bu ekrana xas dizayn). */
@Composable
private fun StepDots(step: ResetStep) {
    val steps = ResetStep.entries
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        steps.forEach { s ->
            val active = s == step
            val done = s.ordinal < step.ordinal
            Box(
                Modifier
                    .size(if (active) 10.dp else 8.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            active -> Q.primary
                            done -> Q.primaryText
                            else -> Q.border
                        },
                    ),
            )
        }
    }
}

/** Bu ekrana xas giriş sahəsi. */
@Composable
private fun ResetField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    keyboard: KeyboardType,
    ime: ImeAction,
    visual: androidx.compose.ui.text.input.VisualTransformation? = null,
    leading: @Composable () -> Unit = {},
    onDone: () -> Unit = {},
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = { Text(hint, style = T.bodySm) },
        leadingIcon = leading,
        visualTransformation = visual ?: androidx.compose.ui.text.input.VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        shape = RoundedCornerShape(Q.rMd.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Bu ekrana xas əsas düymə — düzbucaqlı, brend dolğu. */
@Composable
private fun ResetButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(Q.rMd.dp))
            .background(if (enabled) Q.primary else Q.muted)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = T.titleLg.copy(
                color = if (enabled) Q.primaryFg else Q.mutedFg,
                fontWeight = FontWeight.W700,
            ),
        )
    }
}

/** 6 qutulu kod sahəsi (bu ekranın öz implementasiyası — EmailVerify-dən ayrı). */
@Composable
private fun OtpBoxesReset(
    code: String,
    onCodeChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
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
            Box(
                Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (filled) Q.muted else Q.card),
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
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Q.border),
                    )
                }
            }
        }
    }
}
