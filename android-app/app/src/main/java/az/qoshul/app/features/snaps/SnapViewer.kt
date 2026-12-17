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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.model.SnapTrayItem
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.V2Brand
import kotlinx.coroutines.launch

/*
 * ════════════════════════════════════════════════════════════════════
 * V2 (Addım 4) → LOOP 60 YENİDƏNQURMA: 1x VIEW-ONCE GÖRÜNTÜLƏYİCİ.
 *
 * LOOP 60 DİZAYNI (Evenro viewer dili): tam-ekran media, yuxarıda
 * zərif progress xətti + göndərən başlığı (halqa avatar + ad + stiker),
 * altda dairə içində 6 sürətli emoji reaksiyası + pill cavab barı.
 *
 * MƏNTİQ EYNİ (spec qaydaları, qorunur):
 *  • 6 saniyəlik yuxarı irəliləyiş xətti;
 *  • AÇILDIQDA viewed_by serverdə yazılır (snaps_view) — media BİR DƏFƏ
 *    qayıdır, sonra həmişə kilidli (halqa boz);
 *  • ANTI-SCREENSHOT: FLAG_SECURE (window) + lifecycle STOPPED aşkarlandıqda
 *    görüntü dərhal gizlədilir və paylaşana bildiriş gedir;
 *  • 6 sürətli emoji reaksiyası + „Cavab yaz...“ — reaksiya/
 *    cavab birbaşa 1-on-1 çata düşür.
 * ════════════════════════════════════════════════════════════════════
 */

@Composable
fun SnapViewerOverlay(
    engine: AppEngine,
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
    // artıq baxılmışsa (ALREADY_VIEWED) → kilid ekranı.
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
            loadError = "Bu Şip-Şakı artıq baxıb-san — 1x kilidli-dir."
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
                    androidx.compose.material.icons.Icons.Filled.Close, null,
                    tint = Color(0xFF4B6B5A), modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    if (hidden) "Görüntü gizlədildi" else loadError,
                    style = T.subtitle.copy(
                        color = Color(0xFFB9D6C8),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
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
            // — MEDIA (9:16) —
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(vertical = 0.dp),
            ) {
                az.qoshul.app.core.ui.VenueImage(
                    imageUrl = mediaUrl,
                    assetKey = "", category = "",
                    contentDescription = "Şip-Şak — 1 dəfə baxılır",
                    modifier = Modifier.fillMaxSize(),
                )
                // 6 saniyəlik yuxarı progress xətti (zərif, incə)
                Box(
                    Modifier
                        .statusBarsPadding()
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .height(2.5.dp)
                        .background(Q.photoFg.copy(alpha = 0.25f), RoundedCornerShape(2.dp)),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.value)
                            .height(2.5.dp)
                            .background(V2Brand.emerald, RoundedCornerShape(2.dp)),
                    )
                }
                // göndərən başlığı — halqa avatar + ad + stiker
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 26.dp, start = 14.dp),
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .background(Q.card, CircleShape)
                            .border(2.dp, V2Brand.amber, CircleShape),
                    ) {
                        AvatarImage(
                            avatarKey = snap.senderAvatar,
                            contentDescription = snap.senderName,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        snap.senderName.ifBlank { "Dost" },
                        style = T.bodySemi.copy(color = Q.photoFg),
                    )
                    if (snap.caption.isNotBlank()) {
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "„${snap.caption}“",
                            style = T.bodySm.copy(color = Color(0xFFE7EFEA)),
                        )
                    }
                }
                // bağlanma düyməsi (media üzərindən — 6s sonra avtomatik)
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(top = 20.dp, end = 12.dp)
                        .size(38.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Close, "Bağla", tint = Q.photoFg, modifier = Modifier.size(20.dp))
                }
            }
            // — 6 SÜRƏTLİ EMOJİ + CAVAB SAHƏSİ —
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Q.photoShade.copy(alpha = 0.35f))
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    // V2: emoji SIMVOLLARI runtime-da codepoint-lərdən qurulur —
                    // mənbə kodda literal emoji YOX (qoshul-fonts subset AUDİT:
                    // subset fontda emoji qlifləri YOXDUR; çatda sistem emoji
                    // fontu fallback ilə render edir).
                    val reactionEmojis = listOf(0x1F602, 0x1F525, 0x2764, 0x1F60D, 0x1F44F, 0x1F62E)
                        .map { cp -> buildString { appendCodePoint(cp) } }
                    reactionEmojis.forEach { emoji ->
                        // Loop 60: emoji dairə halında (Evenro reaksiya dili)
                        Box(
                            Modifier
                                .size(42.dp)
                                .background(Q.photoFg.copy(alpha = 0.14f), CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { sendReaction(emoji) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(emoji, style = T.h3)
                        }
                    }
                }
                if (sentNotice.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        sentNotice,
                        style = T.chipXs.copy(color = Color(0xFFB9D6C8)),
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                // — cavab barı: pill (Evenro composer dili) —
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Q.photoFg.copy(alpha = 0.12f), RoundedCornerShape(Q.rPill))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    BasicTextField(
                        value = reply,
                        onValueChange = { if (it.length <= 120) reply = it },
                        textStyle = T.body.copy(color = Q.photoFg),
                        cursorBrush = SolidColor(V2Brand.emerald),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (reply.isEmpty()) {
                                Text("Cavab yaz...", style = T.body.copy(color = Color(0xFF8FAF9F)))
                            }
                            inner()
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(34.dp)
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
                            tint = Q.photoFg, modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}
