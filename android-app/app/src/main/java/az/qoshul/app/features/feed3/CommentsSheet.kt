@file:Suppress("DEPRECATION")

package az.qoshul.app.features.feed3

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.v3.FeedPost
import az.qoshul.app.core.v3.PostReply
import az.qoshul.app.core.v3.V3Graph

/**
 * V3 ŞƏRH SƏTHİ (IG dili — V0.101; V0.99-də şərh düyməsi köhnə Kəşfə
 * yönlənirdi — tamamlanmamış funksiya). Modal bottom sheet:
 *  • açılışda replies_list (ASC — köhnədən yeni, IG pariteti);
 *  • OPTİMİSTİK göndərmə: şərə sətri ANINDA siyahıda görünür, server
 *    təsdiqi gələndə server siyahısı ilə birləşir (dedup — dublikat YOX);
 *  • xətada mətn inputa qayıdır (retry — ITİLMƏZ axın YOX);
 *  • uğurda post kartında şərh sayı artır (optimistik bump).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsSheet(
    post: FeedPost,
    ctrl: FeedController,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var input by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var optimistic by remember { mutableStateOf<List<PostReply>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }

    // server şərhləri — açılışda və hər göndərmədən sonra (tick)
    val serverReplies by produceState(initialValue = listOf<PostReply>(), post.id, tick) {
        value = runCatching { V3Graph.repo.replies(post.id) }.getOrDefault(emptyList())
    }

    // dedup: server siyahısında artıq olan optimistik sətirlər atılır
    // (göndərilən şərh serverdən qayıdandan sonra ikilik YOX)
    val serverKeys = serverReplies.map { it.authorName to it.body }.toHashSet()
    val replies = serverReplies + optimistic.filterNot { (it.authorName to it.body) in serverKeys }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Q.card,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Text(
                "Şərhlər",
                style = T.h2,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            )
            LazyColumn(
                state = rememberLazyListState(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
                    .padding(horizontal = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (replies.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            "Hələ şərh yoxdur — ilk şərhi sən yaz",
                            style = T.subtitle,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 40.dp),
                        )
                    }
                }
                items(replies, key = { r -> r.id.ifBlank { "o-" + r.body.hashCode() } }) { r ->
                    ReplyRow(r)
                }
            }
            // göndərmə sətri
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("Şərh yaz…", style = T.body) },
                    textStyle = T.body,
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val body = input.trim()
                        if (body.isEmpty() || body.length > 400 || sending) return@IconButton
                        sending = true
                        input = ""
                        // OPTİMİSTİK: sətir ANINDA görünür
                        optimistic = optimistic + PostReply(
                            id = "", authorName = "Sən", body = body, createdAt = "indi",
                        )
                        ctrl.sendComment(post.id, body) { ok ->
                            sending = false
                            if (ok) {
                                tick++ // server siyahısını yenilə (dedup birləşdirir)
                            } else {
                                // xəta: mətn geri qayıdır (retry imkanı)
                                optimistic = optimistic.filterNot { it.body == body }
                                input = body
                            }
                        }
                    },
                    enabled = !sending,
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send, "Göndər",
                        tint = Q.primaryText,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplyRow(r: PostReply) {
    Row {
        AvatarImage(
            avatarKey = r.authorAvatar ?: "",
            contentDescription = r.authorName,
            modifier = Modifier.size(34.dp).clip(CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    r.authorName.ifBlank { "Qoşulçu" },
                    style = T.subtitle.copy(fontWeight = FontWeight.W700),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    relTime(r.createdAt),
                    style = T.label.copy(color = Q.mutedFg),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(r.body, style = T.body)
        }
    }
}
