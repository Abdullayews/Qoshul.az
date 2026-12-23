package az.qoshul.app.features.referrals

/*
 * ════════════════════════════════════════════════════════════════════
 * DƏVƏT LİNKLƏRİ — COİN SİSTEMİ (Loop 31, sahib direktivi 2026-12-04:
 * „coin sistemini dəyişdir, linklər verilsin ki bunları kimdə istifadə
 * edib proqrama girdikdə təsdiqlənsin və yalnız onda 100 coin verilsin,
 * bunları tarixcə olaraq saxla ki eyni insana atılan ikinci link
 * faydasız olsun“).
 *
 * Axın: link yarat → paylaş (link + kod) → dəvətli linklə girib qeydiyyat
 * → onboarding bitəndə serverdə inviter-ə +100 Qoşul Coin (idempotent).
 * Eyni şəxs ikinci linkdən mükafat VERMİR (referral_claims.invitee_id
 * UNIQUE — server tərəfində qorunur; bu ekranda da göstərilir).
 * ════════════════════════════════════════════════════════════════════
 */

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.engine.ReferralEngine
import az.qoshul.app.core.model.ReferralLink
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.motion.StaggerIn
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import kotlinx.coroutines.launch

/** Dəvət linklərinin baza URL-i (deep link: qoshul.az/r/{kod}). */
internal const val REFERRAL_URL_PREFIX = "https://qoshul.az/r/"

/** Dəvət ekranı — link yarat, paylaş, iddiaların tarixçəsi. */
@Composable
fun ReferralScreen(engine: ReferralEngine, nav: NavState) {
    val st by engine.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(Unit) { engine.refreshReferralLinks() }

    fun shareLink(code: String) {
        val url = REFERRAL_URL_PREFIX + code
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(
                Intent.EXTRA_TEXT,
                "Qoşul.az-a qoşul — yaxınlığındakı insanlarla tanış ol, " +
                    "tədbirlər qur və görüş. Linklən: $url (kod: $code)",
            )
        }
        context.startActivity(Intent.createChooser(send, "Dəvəti paylaş"))
    }

    Box(Modifier.fillMaxSize()) {
        PushScreenScaffold(
            title = "Dəvət linkləri",
            onBack = { nav.pop() },
            actions = {
                TextButton(onClick = {
                    engine.createReferralLink { ok, code ->
                        if (ok && code.isNotBlank()) shareLink(code)
                        else scope.launch {
                            snackbar.showSnackbar("Link yaradıla bilmədi — yenidən cəhd et")
                        }
                    }
                }) { Text("Yarat") }
            },
        ) { m ->
            LazyColumn(
                modifier = m,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            ) {
                item(key = "head") {
                    Column(Modifier.padding(top = 12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Q.primary),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Celebration, null,
                                    tint = Q.primaryFg, modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Dostunu dəvət et — +${XpRules.INVITE_XP} Coin",
                                    style = T.titleLg.copy(fontWeight = FontWeight.W700),
                                )
                                Text(
                                    "Dostun linklə girib qeydiyyatdan keçəndə və " +
                                        "profilini tamamlayanda Coin hesabına düşür.",
                                    style = T.metaSm,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Hər şəxs yalnız BİR dəvət linkindən sayılır — eyni insana " +
                                "atılan ikinci link mükafat vermir (tarixçə saxlanılır).",
                            style = T.bodyXs.copy(color = Q.mutedFg),
                        )
                    }
                }
                if (st.referralLinks.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                Icons.Filled.Link, null,
                                tint = Q.mutedFg, modifier = Modifier.size(44.dp),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("Hələ dəvət linkin yoxdur.", style = T.subtitle)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "„Yarat“ düyməsi ilə ilk linkini hazırla və paylaş.",
                                style = T.metaSm,
                            )
                        }
                    }
                } else {
                    itemsIndexed(st.referralLinks, key = { _, l -> l.id.ifBlank { l.code } }) { i, l ->
                        StaggerIn(i.coerceIn(0, 8)) { ReferralLinkCard(l, onShare = { shareLink(l.code) }) }
                    }
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

/** Bir link kartı — kod, URL, paylaş/kopyala, iddiaların tarixçəsi. */
@Composable
private fun ReferralLinkCard(l: ReferralLink, onShare: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Link, null, tint = Q.primaryText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    REFERRAL_URL_PREFIX + l.code,
                    style = T.bodySm.copy(fontWeight = FontWeight.W700),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Kod: ${l.code} · ${l.confirmedCount} təsdiq / ${l.pendingCount} gözləmə",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
            IconButton(onClick = onShare) {
                Icon(
                    Icons.AutoMirrored.Filled.Send, "Paylaş",
                    tint = Q.primaryText, modifier = Modifier.size(19.dp),
                )
            }
        }
        // — iddiaların tarixçəsi (kim, nə vaxt, status) —
        if (l.claims.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            l.claims.take(5).forEach { c ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Icon(
                        if (c.status == "CONFIRMED") Icons.Filled.CheckCircle
                        else Icons.Filled.Schedule,
                        null,
                        tint = if (c.status == "CONFIRMED") Q.primaryText else Q.mutedFg,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        c.inviteeName,
                        style = T.bodySm.copy(fontWeight = FontWeight.W600),
                        modifier = Modifier.weight(1f),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        when (c.status) {
                            "CONFIRMED" -> "+${XpRules.INVITE_XP} Coin"
                            "PENDING" -> "gözləmədə"
                            else -> "rədd"
                        },
                        style = T.metaSm.copy(
                            color = if (c.status == "CONFIRMED") Q.primaryText else Q.mutedFg,
                        ),
                    )
                }
            }
        }
    }
}
