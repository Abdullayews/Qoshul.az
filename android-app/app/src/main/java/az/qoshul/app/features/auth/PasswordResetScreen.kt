@file:Suppress("DEPRECATION")

package az.qoshul.app.features.auth

/*
 * ════════════════════════════════════════════════════════════════════
 * ŞİFRƏ SIFIRLAMA — LOOP 60 YENİ DİZAYN (Figma „Reset password“ axını:
 * 1358076679903181574 community faylından — sahib direktivi: „reset
 * password məntiqini də əlavə et … sən figma faylından tap mütləq“).
 *
 * Figma dili, Qoşul rəng tokenləri ilə:
 *  • E-POÇT: başlıq solda + boz alt-mətn („We will send you a link…“
 *    qarşılığı), underline e-poçt sahəsi, radius-12 „Göndər“ düyməsi
 *    (disabled → enabled keçidi sahə dolğunluğundan);
 *  • GÖNDƏRİLDİ (Figma-nın envelope-instructions ekranı): mərkəzdə
 *    yumşaq yaşıl kvadrat (Q.secondary, radius 24) + Mail ikonu,
 *    mərkəzləşdirilmiş izah mətni, „Return to login“ qarşılığı düymə
 *    + yenidən-göndər sayğacı;
 *  • KOD: 6 OTP qutusu (radius 10, açıq dolğu; dolu qutu brend konturu);
 *  • YENİ ŞİFRƏ: underline sahələr + canlı checklist (8/rəqəm/xüsusi).
 *
 * MƏNTİQ EYNİ (Loop 31 → Loop 60): resetPasswordForEmail (GoTrue
 * RECOVERY) → verifyOtpForRecovery (EMAIL_RECOVERY sessiyası) →
 * updatePassword. Kodun e-poçta KOD kimi gəlməsi GoTrue recovery
 * şablonunda {{ .Token }} tələb edir (selfhost konfiqi).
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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Şifrə sıfırlama mərhələləri (Loop 60: +SENT — Figma envelope ekranı). */
private enum class ResetStep { EMAIL, SENT, CODE, NEW_PASS }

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
                step = ResetStep.SENT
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

    // — yeni şifrə checklisti (AuthScreen ilə eyni dil) —
    val passLongEnough = pass.length >= 8
    val passHasDigit = pass.any { it.isDigit() }
    val passHasSpecial = pass.any { !it.isLetterOrDigit() }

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
        // — gerı (Figma: sol-üst chevron) —
        Row(Modifier.fillMaxWidth()) {
            IconButton(onClick = {
                when (step) {
                    ResetStep.EMAIL -> onBack()
                    ResetStep.SENT, ResetStep.CODE -> { step = ResetStep.EMAIL; msg = ""; error = "" }
                    ResetStep.NEW_PASS -> { step = ResetStep.CODE; msg = ""; error = "" }
                }
            }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri", tint = Q.foreground)
            }
        }

        when (step) {
            // ═════ 1. E-POÇT (Figma „Reset password“) ═════
            ResetStep.EMAIL -> {
                Spacer(Modifier.height(8.dp))
                Text("Şifrəni sıfırla", style = T.h1)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Şifrəni sıfırlama linkini e-poçtuna göndərəcəyik.",
                    style = T.bodySm.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(26.dp))
                ResetUnderlineField(
                    label = "E-poçt", value = email,
                    onValueChange = { email = it; error = "" },
                    hint = "ayla@mail.com",
                    keyboard = KeyboardType.Email, ime = ImeAction.Done,
                    onDone = { sendCode() },
                )
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(error, style = T.bodySm.copy(color = Q.destructive))
                }
                Spacer(Modifier.height(22.dp))
                ResetActionButton(
                    text = if (busy) "Göndərilir..." else "Göndər",
                    enabled = !busy && email.contains("@"),
                    busy = busy, onClick = { sendCode() },
                )
            }

            // ═════ 2. GÖNDƏRİLDİ (Figma envelope kartı) ═════
            ResetStep.SENT -> {
                Spacer(Modifier.height(28.dp))
                // — zərf nişanı: yumşaq yaşıl kvadrat + Mail ikonu —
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
                    "E-poçtunu yoxla",
                    style = T.h2, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "$email ünvanına şifrəni sıfırlama kodu göndərdik. " +
                        "Gəlmədisə spam qovluğunu yoxla və ya kodu yenidən göndər.",
                    style = T.bodySm.copy(color = Q.mutedFg),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
                Spacer(Modifier.height(26.dp))
                ResetActionButton(
                    text = "Kodu daxil et", enabled = true, busy = false,
                    onClick = { step = ResetStep.CODE; error = "" },
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    if (cooldown > 0) "Yenidən göndər (gözlə ${cooldown}s)" else "Kod gəlmədi? Yenidən göndər",
                    style = T.button.copy(
                        color = if (cooldown > 0) Q.mutedFg else Q.primaryText, fontSize = 13.sp,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = cooldown <= 0) { sendCode() }
                        .padding(vertical = 8.dp),
                )
            }

            // ═════ 3. KOD (6 OTP qutusu — Figma stili) ═════
            ResetStep.CODE -> {
                Spacer(Modifier.height(8.dp))
                Text("Kodu yaz", style = T.h1)
                Spacer(Modifier.height(6.dp))
                Text(
                    "$email ünvanına göndərilən 6 rəqəmli kodu yaz.",
                    style = T.bodySm.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(24.dp))
                OtpBoxesReset(
                    code = code,
                    onCodeChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) code = it },
                    onDone = { verifyCode() },
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    if (cooldown > 0) "Yenidən göndər (gözlə ${cooldown}s)" else "Kod gəlmədi? Yenidən göndər",
                    style = T.button.copy(
                        color = if (cooldown > 0) Q.mutedFg else Q.primaryText, fontSize = 13.sp,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !busy && cooldown <= 0) { sendCode() }
                        .padding(vertical = 6.dp),
                )
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, style = T.bodySm.copy(color = Q.destructive), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(18.dp))
                ResetActionButton(
                    text = if (busy) "Yoxlanılır..." else "Təsdiqlə",
                    enabled = !busy && code.length == 6,
                    busy = busy, onClick = { verifyCode() },
                )
            }

            // ═════ 4. YENİ ŞİFRƏ (underline + checklist) ═════
            ResetStep.NEW_PASS -> {
                Spacer(Modifier.height(8.dp))
                Text("Yeni şifrə", style = T.h1)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Yeni şifrəni iki dəfə yaz — kod təsdiqləndi.",
                    style = T.bodySm.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(26.dp))
                ResetUnderlineField(
                    label = "Yeni şifrə", value = pass,
                    onValueChange = { pass = it; error = "" },
                    hint = "ən azı 8 simvol",
                    keyboard = KeyboardType.Password, ime = ImeAction.Next,
                    visual = PasswordVisualTransformation(),
                )
                Spacer(Modifier.height(12.dp))
                ResetChecklistRow("Ən azı 8 simvol", done = passLongEnough)
                ResetChecklistRow("1 rəqəm", done = passHasDigit)
                ResetChecklistRow("1 xüsusi simvol", done = passHasSpecial)
                Spacer(Modifier.height(16.dp))
                ResetUnderlineField(
                    label = "Şifrəni təkrarla", value = repeat,
                    onValueChange = { repeat = it; error = "" },
                    hint = "şifrəni yenidən yaz",
                    keyboard = KeyboardType.Password, ime = ImeAction.Done,
                    visual = PasswordVisualTransformation(),
                    onDone = { savePassword() },
                )
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(error, style = T.bodySm.copy(color = Q.destructive))
                }
                Spacer(Modifier.height(22.dp))
                ResetActionButton(
                    text = if (busy) "Yadda saxlanılır..." else "Şifrəni yenilə",
                    enabled = !busy && passLongEnough && passHasDigit && passHasSpecial && pass == repeat,
                    busy = busy, onClick = { savePassword() },
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ═══════════════════ LOOP 60 KOMPONENTLƏRİ (Figma dili) ═══════════════════

/** Underline sahə — AuthScreen QoshulAuthField ilə eyni dil (lokal nüsxə). */
@Composable
private fun ResetUnderlineField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    keyboard: KeyboardType,
    ime: ImeAction,
    visual: VisualTransformation? = null,
    onDone: () -> Unit = {},
) {
    var focused by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = T.label.copy(color = Q.foreground))
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = T.input.copy(color = Q.foreground),
            cursorBrush = SolidColor(Q.primary),
            visualTransformation = visual ?: VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard, imeAction = ime),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier = Modifier
                .fillMaxWidth()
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
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.5.dp)
                .background(if (focused) Q.primary else Q.border)
        )
    }
}

/** Checklist sətri — AuthScreen ilə eyni dil. */
@Composable
private fun ResetChecklistRow(text: String, done: Boolean) {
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

/** Radius-12 düymə — disabled/enabled/loading keçidləri. */
@Composable
private fun ResetActionButton(text: String, enabled: Boolean, busy: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .background(if (enabled) Q.primary else Q.muted, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (busy) {
            CircularProgressIndicator(
                strokeWidth = 2.dp, color = Q.primaryFg,
                modifier = Modifier.size(18.dp),
            )
        } else {
            Text(
                text,
                style = T.button.copy(color = if (enabled) Q.primaryFg else Q.mutedFg),
            )
        }
    }
}

/** 6 qutulu kod sahəsi — Figma OTP stili (radius 10, dolu qutu brend konturlu). */
@Composable
private fun OtpBoxesReset(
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
                        color = if (filled) Q.primary else if (active) Q.border else androidx.compose.ui.graphics.Color.Transparent,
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
