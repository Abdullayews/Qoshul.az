package az.qoshul.app.features.snaps

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.model.SnapTrayItem
import az.qoshul.app.core.model.UserNote
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.V2Brand

/*
 * ════════════════════════════════════════════════════════════════════
 * V2 (Addım 4): ŞİP-ŞAK & QEYDLƏR ZOLAĞI — Söhbətlər ekranının ən
 * yuxarısı (axtarışın altında, tabların üstündə).
 *
 *  • Birinci dairə: ÖZ KARTIN — 24 saatlıq qeyd bulonu (maks. 60 simvol)
 *    + zümrüd Kamera nişanı (canlı kamera açılır);
 *  • Dost kartları: baxılmamış snap → canlı zümrüd-narıncı gradient
 *    halqa + „1x“ nişanı; baxılmış → boz halqa.
 *
 * Mənbə: docs/QOSHUL_V2_MASTER_SPEC.md (Addım 4.1, UI 1-3).
 * ════════════════════════════════════════════════════════════════════
 */

@Composable
fun SnapsTray(
    engine: AppEngine,
    myNote: UserNote?,
    tray: List<SnapTrayItem>,
    onOpenCamera: () -> Unit,
    onOpenViewer: (SnapTrayItem) -> Unit,
) {
    var noteOpen by remember { mutableStateOf(false) }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
    ) {
        // ── ÖZ KARTIN: qeyd + kamera ──
        item(key = "self") {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    // 24 saatlıq qeyd balonu (bulud forması — pill)
                    myNote?.let { n ->
                        Box(
                            Modifier
                                .align(Alignment.TopCenter)
                                .padding(bottom = 2.dp)
                                .background(V2Brand.mint, RoundedCornerShape(12.dp))
                                .border(1.dp, V2Brand.emerald, RoundedCornerShape(12.dp))
                                .clickable { noteOpen = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                n.text.take(38),
                                style = T.chipXs.copy(color = V2Brand.emeraldDeep),
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                    }
                    // avatar + redaktə (qeyd yoxdursa „+ qeyd yaz“ halqası)
                    Box(
                        Modifier
                            .size(62.dp)
                            .pressable(onClick = { noteOpen = true })
                            .clip(CircleShape)
                            .background(Q.card)
                            .border(
                                2.dp,
                                if (myNote == null) Q.border else V2Brand.emerald,
                                CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        AvatarImage(
                            avatarKey = "",
                            contentDescription = "Sənin qeydin",
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    }
                    // zümrüd KAMERA nişanı — sağ-aşağı künc
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .size(24.dp)
                            .pressable(onClick = onOpenCamera)
                            .background(V2Brand.emerald, CircleShape)
                            .border(2.5.dp, Q.card, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.CameraAlt, "Şip-Şak çək",
                            tint = Color.White, modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    if (myNote == null) "Qeyd yaz" else "Qeydin",
                    style = T.chipXs.copy(color = Q.mutedFg),
                )
            }
        }
        // ── DOST KARTLARI: 1x snaplər + qeydlər ──
        items(tray, key = { it.id }) { snap ->
            TrayFriendCard(snap = snap, onOpen = { onOpenViewer(snap) })
        }
        if (tray.isEmpty()) {
            item(key = "tray-hint") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(180.dp).padding(top = 18.dp),
                ) {
                    Text(
                        "Şip-Şak çək — dostların yalnız 1 dəfə baxa biləcək anlık fotolarını göndər.",
                        style = T.metaSm.copy(color = Q.mutedFg, textAlign = TextAlign.Center),
                    )
                }
            }
        }
    }

    if (noteOpen) {
        NoteEditDialog(
            initial = myNote?.text ?: "",
            audience = myNote?.audience ?: "friends",
            onSave = { text, aud -> engine.setNote(text, aud); noteOpen = false },
            onDismiss = { noteOpen = false },
        )
    }
}

/** Dost kartı: unviewed → canlı gradient halqa + „1x“; viewed → boz. */
@Composable
private fun TrayFriendCard(snap: SnapTrayItem, onOpen: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(
                Modifier
                    .size(62.dp)
                    .pressable(onClick = onOpen)
                    .background(
                        brush = if (snap.unviewed) {
                            // V2: canlı zümrüd-narıncı gradient halqa
                            Brush.sweepGradient(
                                listOf(
                                    V2Brand.emerald, V2Brand.amber,
                                    V2Brand.emerald, V2Brand.amber, V2Brand.emerald,
                                ),
                            )
                        } else {
                            Brush.sweepGradient(
                                listOf(Q.border, Q.muted, Q.border, Q.muted, Q.border),
                            )
                        },
                        shape = CircleShape,
                    )
                    .padding(3.dp),
            ) {
                // bulanıq (Gaussian blur) önizləmə + avatar
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(Q.card)
                        .blur(if (snap.unviewed) 6.dp else 0.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AvatarImage(
                        avatarKey = snap.senderAvatar,
                        contentDescription = snap.senderName,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                }
                if (snap.unviewed) {
                    // „1x“ nişanı
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 2.dp)
                            .background(V2Brand.emeraldDeep, RoundedCornerShape(8.dp))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            "1x",
                            style = T.chipXs.copy(
                                color = Color.White, fontWeight = FontWeight.W800,
                            ),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            snap.senderName.substringBefore(" ").ifBlank { "Dost" },
            style = T.chipXs.copy(color = Q.mutedFg), maxLines = 1,
        )
    }
}

/**
 * 24 saatlıq qeyd redaktoru (maks. 60 simvol) + auditoriya seçimi.
 */
@Composable
fun NoteEditDialog(
    initial: String,
    audience: String,
    onSave: (text: String, audience: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    var aud by remember { mutableStateOf(if (audience == "close_friends") "close_friends" else "friends") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Q.card,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Schedule, null, tint = Q.primaryText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("24 saatlıq qeydin", style = T.h3)
            }
        },
        text = {
            Column {
                androidx.compose.material3.OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 60) text = it },
                    placeholder = {
                        Text("Bu axşam Bulvarda çay içən var?", style = T.input.copy(color = Q.mutedFg))
                    },
                    textStyle = T.input.copy(color = Q.foreground),
                    shape = RoundedCornerShape(Q.rMd.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text("${text.length}/60 — 24 saat sonra avtomatik silinir.",
                    style = T.metaSm.copy(color = Q.mutedFg))
                Spacer(Modifier.height(10.dp))
                Text("Kimlər görsün?", style = T.label)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NoteAudChip("Dostlarım", aud == "friends") { aud = "friends" }
                    NoteAudChip("Yaxın dostlar", aud == "close_friends") { aud = "close_friends" }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(text.trim(), aud) },
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg),
            ) { Text("Yadda saxla", style = T.button) }
        },
        dismissButton = {
            if (initial.isNotBlank()) {
                TextButton(onClick = { onSave("", aud) }) {
                    Text("Qeydi sil", style = T.button.copy(color = Q.destructive))
                }
            } else {
                TextButton(onClick = onDismiss) { Text("Ləğv et", style = T.button) }
            }
        },
    )
}

@Composable
private fun NoteAudChip(label: String, active: Boolean, onPick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(if (active) Q.secondary else Q.card, RoundedCornerShape(Q.rPill))
            .border(
                1.dp,
                if (active) Q.primaryText else Q.border,
                RoundedCornerShape(Q.rPill),
            )
            .clickable(onClick = onPick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            style = T.chipXs.copy(
                color = if (active) Q.primaryText else Q.mutedFg,
                fontWeight = if (active) FontWeight.W700 else FontWeight.W500,
            ),
        )
    }
}
