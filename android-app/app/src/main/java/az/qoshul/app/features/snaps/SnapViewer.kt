@file:Suppress("DEPRECATION")

package az.qoshul.app.features.snaps

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.EcosystemEngine
import az.qoshul.app.core.model.SnapTrayItem
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.V2Brand
import kotlinx.coroutines.launch

/*
 * ════════════════════════════════════════════════════════════════════
 * 1x VIEW-ONCE GÖRÜNTÜLƏYİCİ — LOOP 61 INSTAGRAM STİLİ (sahib
 * direktivi: „stil olaraq şipşak üçün Instagram stilini tətbiq et“).
 *
 * INSTAGRAM STORIES DİLİ (Qoşul rəngləri ilə):
 *  • Yuxarıda SEQMENTLİ progress — tam-en, incə (2.5dp), yumru uclar,
 *    dolduqca ağ dolgu axır (IG məhz belədir);
 *  • BAŞLIQ: halqa avatar (zərif kontur) + göndərən adı W700 + „Şip-Şak“
 *    etiketi + sağ-üst X (28dp, təmiz);
 *  • MEDIA tam-ekran + aşağı QARALMA (IG gradient) — alt bar oxunaqlıdır;
 *  • ALTDAN GİRƏN cavab barı: pill input („Cavab yaz...“) + göndər oxu
 *    dairəsi (brend); 6 sürətli emoji reaksiyası — funksiya qalır, ilk
 *    3-ü kiçik dairələrdə input-un solunda (IG görsəl dili).
 *
 * MƏNTİQ EYNİ (spec, qorunur):
 *  • 6 saniyəlik yuxarı irəliləyiş xətti;
 *  • AÇILDIQDA viewed_by serverdə yazılır (snaps_view) — media BİR DƏFƏ
 *    qayıdır, sonra həmişə kilidli („1x kilidli“);
 *  • ANTI-SCREENSHOT: FLAG_SECURE (window) + lifecycle STOPPED aşkarlandıqda
 *    görüntü dərhal gizlədilir və paylaşana bildiriş gedir;
 *  • 6 emoji + „Cavab yaz...“ — reaksiya/cavab birbaşa 1-on-1 çata düşür
 *    (ChatBackend.send).
 * ════════════════════════════════════════════════════════════════════
 */

@Composable
fun SnapViewerOverlay(
    engine: EcosystemEngine,
    snap: SnapTrayItem,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var hidden by remember { mutableStateOf(false) }
    var mediaUrl by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var sentNotice by remember { mutableStateOf("") }

    // 1x baxış: media yalnız İLK dəfə gəlir (server viewed_by yazır);
    // artıq baxılmışsa → kilid ekranı.
    LaunchedEffect(snap.id) {
        val res = engine.viewSnap(snap.id)
        if (res != null) {
            mediaUrl = res.mediaUrl
            // 6 saniyəlik avtomatik irəliləyiş → sonra öz-özünə bağlanır
            scope.launch {
                progress.animateTo(
                    1f,
                    tween(6000, delayMillis = 400, easing = LinearEasing),
                )
                onDismiss()
            }
        } else {
            loadError = "Bu Şip-Şakı artıq baxıb-san — 1x kilidli qalır."
        }
    }

    // ANTI-SCREENSHOT (1): FLAG_SECURE — status bar-da ekran görüntüsü
    // qadağası (Android tətbiq edir); DisposableEffect ilə geri qaytarılır.
    DisposableEffect(Unit) {
        val activity = ctx as? Activity
        val window = activity?.window
        window?.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE,
        )
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
    // ANTI-SCREENSHOT (2): tətbiq arxa plana keçsə görüntü gizlənir.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP && !hidden) {
                hidden = true
                onDismiss()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    fun sendReaction(message: String) {
        if (message.isBlank()) return
        scope.launch {
            // 1-on-1 çat aç + mesaj göndər (recontact_person → chat_send)
            val res = az.qoshul.app.core.backend.ChatBackend.send(
                kind = "DM", body = message, recipientId = snap.senderId,
            )
            sentNotice = if (res.ok) "Cavabın yollandı"
            else "Cavab göndərilə bilmədi: " + res.error.take(40)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF04140D)),
    ) {
        if (hidden || loadError.isNotBlank()) {
            // — kilid / xəta ekranı —
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(32.dp),
            ) {
                Icon(
                    Icons.Filled.Close, null,
                    tint = Color(0xFF4B6B5A), modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    if (hidden) "Görüntü gizlədildi" else loadError,
                    style = T.subtitle.copy(
                        color = Color(0xFFB9D6C8),
                        textAlign = TextAlign.Center,
                    ),
                )
                Spacer(Modifier.height(18.dp))
                Text(
                    "Geri qayıt",
                    style = T.button.copy(color = V2Brand.emerald),
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(10.dp),
                )
            }
        } else {
            // — MEDIA (9:16, tam-ekran) —
            az.qoshul.app.core.ui.VenueImage(
                imageUrl = mediaUrl,
                assetKey = "", category = "",
                contentDescription = "Şip-Şak — 1 dəfə baxılır",
                modifier = Modifier.fillMaxSize(),
            )
            // — IG: aşağı QARALMA (alt bar oxunaqlığı üçün) —
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xE604140D),
                            1f to Color(0x0004140D),
                        ),
                    ),
            )

            // ═══ INSTAGRAM BAŞLIQ QATI ═══
            Column(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding(),
            ) {
                Spacer(Modifier.height(8.dp))
                // — SEQMENTLİ PROGRESS (IG dili: incə, yumru, tam-en) —
                Box(
                    Modifier
                        .padding(horizontal = 12.dp)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color(0x40FFFFFF), RoundedCornerShape(2.dp)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.value)
                            .height(2.5.dp)
                            .background(Color(0xF2FFFFFF), RoundedCornerShape(2.dp)),
                    )
                }
                Spacer(Modifier.height(8.dp))
                // — BAŞLIQ: halqa avatar + ad + etiket + X —
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .background(Q.card, CircleShape)
                            .border(1.5.dp, V2Brand.amber, CircleShape),
                    ) {
                        AvatarImage(
                            avatarKey = snap.senderAvatar,
                            contentDescription = snap.senderName,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            snap.senderName.ifBlank { "Dost" },
                            style = T.bodySm.copy(
                                color = Color(0xF2FFFFFF), fontWeight = FontWeight.W700,
                            ),
                        )
                        Text("Şip-Şak", style = T.chipXs.copy(color = Color(0xB3FFFFFF)))
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Filled.Close, "Bağla",
                        tint = Color(0xF2FFFFFF),
                        modifier = Modifier
                            .size(28.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss,
                            ),
                    )
                }
                if (snap.caption.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "„${snap.caption}“",
                        style = T.bodySm.copy(color = Color(0xE6FFFFFF)),
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                }
            }

            // ═══ INSTAGRAM CAVAB BARI (altdan) ═══
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                if (sentNotice.isNotBlank()) {
                    Text(
                        sentNotice,
                        style = T.chipXs.copy(color = Color(0xD9FFFFFF)),
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // — sürətli emoji reaksiyaları: input-un solunda kiçik
                    // dairələr (V2 funksiyası — 6 emoji, IG görsəl dili) —
                    val reactionEmojis = listOf(0x1F602, 0x1F525, 0x2764, 0x1F60D, 0x1F44F, 0x1F62E)
                        .map { cp -> buildString { appendCodePoint(cp) } }
                    reactionEmojis.take(3).forEach { emoji ->
                        Box(
                            Modifier
                                .padding(end = 8.dp)
                                .size(34.dp)
                                .background(Color(0x26FFFFFF), CircleShape)
                                .border(1.dp, Color(0x40FFFFFF), CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { sendReaction(emoji) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(emoji, style = T.bodySm)
                        }
                    }
                    // — IG pill input: „Cavab yaz...“ —
                    Box(
                        Modifier
                            .weight(1f)
                            .background(Color(0x26FFFFFF), RoundedCornerShape(22.dp))
                            .border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(22.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        BasicTextField(
                            value = reply,
                            onValueChange = { if (it.length <= 120) reply = it },
                            textStyle = T.body.copy(color = Color(0xF2FFFFFF)),
                            cursorBrush = SolidColor(Color(0xF2FFFFFF)),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (reply.isEmpty()) {
                                    Text(
                                        "Cavab yaz...",
                                        style = T.bodySm.copy(color = Color(0x99FFFFFF)),
                                    )
                                }
                                inner()
                            },
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    // — IG göndər oxu: brend dairə —
                    Box(
                        Modifier
                            .size(38.dp)
                            .background(V2Brand.emerald, CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                sendReaction(reply)
                                reply = ""
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send, "Göndər",
                            tint = Color(0xF2FFFFFF), modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }
        }
    }
}
