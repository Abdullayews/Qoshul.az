package az.qoshul.app.features.feed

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.model.CommunityPost
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.V2Brand
import az.qoshul.app.core.ui.VenueImage
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.LocationOn

/*
 * ════════════════════════════════════════════════════════════════════
 * V2 (Addım 7): İCMA PAYLAŞIMLARI LENTİ — „Paylaşımlar“ tabı.
 *
 * Post kartı: müəllif avatarı + ad + MBTI həbi + vaxt; mətn; 1-4 foto
 * grid; bağlı Tədbir/Məkan həbi; Like / Şərh / Repost / Əlfəcin
 * (hamısı engine optimistic + server RPC). Yazma dialoqu: mətn + ≤4 foto.
 *
 * engine funksiyaları (Addım 2-dən): createPost / likePost / replyPost /
 * repostPost / bookmarkPost; data — st.communityPosts.
 * ════════════════════════════════════════════════════════════════════
 */

@Composable
fun CommunityFeedView(engine: AppEngine, header: (@Composable () -> Unit)? = null) {
    val st by engine.state.collectAsStateWithLifecycle()
    var composeOpen by remember { mutableStateOf(false) }
    var replyFor by remember { mutableStateOf<CommunityPost?>(null) }
    var replyText by remember { mutableStateOf("") }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        ) {
            // 0.96: ana menyu tab zolağı (Sənin üçünə geri keçid)
            header?.let { h -> item(key = "feedTabs") { h() } }
            item(key = "pf-head") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Paylaşımlar", style = T.h2)
                        Text(
                            if (st.communityPosts.isEmpty()) "İlk paylaşımı sən et"
                            else "${st.communityPosts.size} paylaşım · icma lenti",
                            style = T.metaSm,
                        )
                    }
                    Button(
                        onClick = { composeOpen = true },
                        shape = RoundedCornerShape(Q.rPill),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = V2Brand.emerald,
                            contentColor = Q.photoFg),
                    ) {
                        Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                        Text("Yaz", style = T.button)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
            items(st.communityPosts, key = { "post-${it.id}" }) { post ->
                CommunityPostCard(
                    post = post,
                    onLike = { engine.likePost(post.id) },
                    onRepost = { engine.repostPost(post.id) },
                    onBookmark = { engine.bookmarkPost(post.id) },
                    onReply = { replyFor = post },
                )
                Spacer(Modifier.height(14.dp))
            }
            if (st.communityPosts.isEmpty()) {
                item(key = "pf-empty") {
                    Text(
                        "Tədbir xatirələrini, səyahət təəssüratlarını və anlıq çağırışlarını burada paylaş — şəhərinin icması canlıdır.",
                        style = T.subtitle,
                    )
                }
            }
        }
    }

    // — V2 (Addım 7): YAZMA DİALOQU — mətn + maks. 4 foto (posts bucket) +
    // bağlı Tədbir/Məkan seçicisi (posts_create linked_event/venue_id) —
    if (composeOpen) {
        PostComposeDialog(
            engine = engine,
            onDismiss = { composeOpen = false },
        )
    }

    // — cavab (şərh) dialoqu —
    replyFor?.let { post ->
        AlertDialog(
            onDismissRequest = { replyFor = null },
            containerColor = Q.card,
            title = { Text("Cavab — ${post.authorName}", style = T.h3) },
            text = {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { if (it.length <= 1000) replyText = it },
                    placeholder = { Text("Cavab yaz...", style = T.input.copy(color = Q.mutedFg)) },
                    textStyle = T.input.copy(color = Q.foreground),
                    shape = RoundedCornerShape(Q.rMd.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        engine.replyPost(post.id, replyText)
                        replyText = ""
                        replyFor = null
                    },
                    enabled = replyText.isNotBlank(),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Q.primary, contentColor = Q.primaryFg),
                ) { Text("Göndər", style = T.button) }
            },
            dismissButton = {
                TextButton(onClick = { replyFor = null }) { Text("Ləğv et", style = T.button) }
            },
        )
    }
}

/** V2 icma post kartı — spec Addım 7 „Post Card Design“. */
@Composable
fun CommunityPostCard(
    post: CommunityPost,
    onLike: () -> Unit,
    onRepost: () -> Unit,
    onBookmark: () -> Unit,
    onReply: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            .padding(14.dp),
    ) {
        // — başlıq: avatar + ad + MBTI + vaxt —
        Row(verticalAlignment = Alignment.CenterVertically) {
            AvatarImage(
                post.authorAvatar.ifBlank { post.authorName.take(1) },
                post.authorName, Modifier.size(40.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(post.authorName, style = T.bodySemi, maxLines = 1)
                if (post.authorMbti.isNotBlank()) {
                    Text(
                        post.authorMbti.substringBefore(" ("),
                        style = T.chipXs.copy(color = V2Brand.emeraldDeep),
                    )
                }
            }
            Text(relativeShort(post.createdAtIso), style = T.metaSm.copy(color = Q.mutedFg))
        }
        Spacer(Modifier.height(10.dp))
        if (post.contentText.isNotBlank()) {
            Text(post.contentText, style = T.bodySm)
        }
        // — 1-4 foto grid (2 sütunlu sadə grid; 1 foto = tam en) —
        if (post.mediaUrls.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                post.mediaUrls.take(2).forEach { url ->
                    VenueImage(
                        imageUrl = url, assetKey = "", category = "",
                        contentDescription = "Paylaşım şəkli",
                        modifier = Modifier
                            .weight(1f)
                            .height(if (post.mediaUrls.size == 1) 200.dp else 120.dp),
                    )
                }
            }
        }
        // — bağlı Tədbir / Məkan həbi —
        if (post.linkedEventId != null || post.linkedVenueId != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Q.secondary, RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            ) {
                Icon(
                    if (post.linkedEventId != null) Icons.Filled.Event else Icons.Filled.LocationOn,
                    null, tint = Q.primaryText, modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    if (post.linkedEventId != null) "Əlaqəli tədbir" else "Əlaqəli partnyor məkan",
                    style = T.chipXs.copy(color = Q.primaryText),
                )
            }
        }
        // — Like / Şərh / Repost / Əlfəcin —
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PostAction(
                icon = if (post.likedByMe) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                label = "${post.likesCount}", active = post.likedByMe, onClick = onLike,
            )
            Spacer(Modifier.width(14.dp))
            PostAction(
                icon = androidx.compose.material.icons.Icons.Filled.ChatBubbleOutline,
                label = "${post.repliesCount}", active = false, onClick = onReply,
            )
            Spacer(Modifier.width(14.dp))
            PostAction(
                icon = Icons.Filled.Repeat, label = "${post.repostsCount}",
                active = false, onClick = onRepost,
            )
            Spacer(Modifier.weight(1f))
            Icon(
                if (post.bookmarkedByMe) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                "Əlfəcin",
                tint = if (post.bookmarkedByMe) Q.primaryText else Q.mutedFg,
                modifier = Modifier.size(20.dp).clickable(onClick = onBookmark),
            )
        }
    }
}

@Composable
private fun PostAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Icon(icon, null, tint = if (active) Q.primaryText else Q.mutedFg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = T.metaSm.copy(color = if (active) Q.primaryText else Q.mutedFg))
    }
}

/** ISO → qısa vaxt („2s öncə“ təxmini; server vaxtı UTC). */
private fun relativeShort(iso: String): String = runCatching {
    val t = java.time.Instant.parse(if (iso.endsWith("Z")) iso else iso + "Z")
    val mins = java.time.Duration.between(t, java.time.Instant.now()).toMinutes()
    when {
        mins < 1 -> "indi"
        mins < 60 -> "${mins}d öncə"
        mins < 1440 -> "${mins / 60}s öncə"
        else -> "${mins / 1440} gün öncə"
    }
}.getOrDefault("")



/**
 * V2 (Addım 7): paylaşım yazma dialoqu — mətn (maks 2000) + ≤4 foto
 * (PickVisualMedia → MediaUpload „posts“ bucket) + bağlı Tədbir/Məkan
 * həbi (posts_create linked_event_id / linked_venue_id).
 */
@Composable
private fun PostComposeDialog(
    engine: AppEngine,
    onDismiss: () -> Unit,
) {
    val st by engine.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    val photoUris = remember { androidx.compose.runtime.mutableStateListOf<String>() }
    var uploading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var linkedEventId by remember { mutableStateOf<String?>(null) }
    var linkedVenueId by remember { mutableStateOf<String?>(null) }
    var linkPickOpen by remember { mutableStateOf(false) }

    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null && !uploading) {
            uploading = true
            error = ""
            scope.launch {
                az.qoshul.app.core.backend.MediaUpload.uploadImage(
                    uri = uri, resolver = ctx.contentResolver,
                    bucket = "posts", prefix = "post", maxSide = 1440,
                ).fold(
                    onSuccess = { url -> if (photoUris.size < 4) photoUris.add(url) },
                    onFailure = { error = "Şəkil yüklənmədi: " + (it.message?.take(60) ?: "") },
                )
                uploading = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Q.card,
        title = { Text("Yeni paylaşım", style = T.h3) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 2000) text = it },
                    placeholder = { Text("Nə paylaşırsan?", style = T.input.copy(color = Q.mutedFg)) },
                    textStyle = T.input.copy(color = Q.foreground),
                    shape = RoundedCornerShape(Q.rMd.dp),
                    minLines = 3, maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text("${text.length}/2000", style = T.metaSm.copy(color = Q.mutedFg))
                // — foto zolağı: əlavə et + mini önizləmələr —
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (photoUris.isNotEmpty()) {
                        Row {
                            photoUris.forEach { url ->
                                VenueImage(
                                    imageUrl = url, assetKey = "", category = "",
                                    contentDescription = "Paylaşım şəkli",
                                    modifier = Modifier
                                        .padding(end = 6.dp)
                                        .size(44.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (uploading) "Yüklənir..." else "+ Foto (${photoUris.size}/4)",
                        style = T.button.copy(
                            color = if (photoUris.size >= 4) Q.mutedFg else Q.primaryText,
                        ),
                        modifier = Modifier
                            .clickable(
                                enabled = !uploading && photoUris.size < 4,
                            ) {
                                picker.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts
                                            .PickVisualMedia.ImageOnly,
                                    ),
                                )
                            }
                            .padding(8.dp),
                    )
                }
                // — bağlı Tədbir / Məkan seçicisi —
                if (linkPickOpen) {
                    Spacer(Modifier.height(8.dp))
                    Text("Nəyə bağla?", style = T.label)
                    Spacer(Modifier.height(4.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .androidxPostScroll(),
                    ) {
                        st.events.take(20).forEach { e ->
                            Text(
                                "Tədbir · " + e.title.take(40),
                                style = T.bodySm,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        linkedEventId = e.id; linkedVenueId = null; linkPickOpen = false
                                    }
                                    .padding(vertical = 7.dp),
                            )
                        }
                        engine.partners.take(15).forEach { v ->
                            Text(
                                "Məkan · " + v.name.take(40),
                                style = T.bodySm,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        linkedVenueId = v.id; linkedEventId = null; linkPickOpen = false
                                    }
                                    .padding(vertical = 7.dp),
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        when {
                            linkedEventId != null ->
                                "Bağlı: " + (st.events.firstOrNull { it.id == linkedEventId }?.title?.take(30) ?: "tədbir")
                            linkedVenueId != null ->
                                "Bağlı: " + (engine.partners.firstOrNull { it.id == linkedVenueId }?.name?.take(30) ?: "məkan")
                            else -> "+ Tədbirə/Məkana bağla"
                        },
                        style = T.button.copy(
                            color = if (linkedEventId != null || linkedVenueId != null) {
                                V2Brand.emeraldDeep
                            } else {
                                Q.mutedFg
                            },
                        ),
                        modifier = Modifier
                            .clickable { linkPickOpen = true }
                            .padding(vertical = 6.dp),
                    )
                }
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(error, style = T.bodySm.copy(color = Q.destructive))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    engine.createPost(text, photoUris.toList(), linkedEventId, linkedVenueId)
                    onDismiss()
                },
                enabled = text.isNotBlank() || photoUris.isNotEmpty(),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg),
            ) { Text("Paylaş", style = T.button) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Ləğv et", style = T.button) }
        },
    )
}

/** Dialoq daxili sürüşdürmə siyahısı (rememberScrollState → @Composable). */
@androidx.compose.runtime.Composable
private fun Modifier.androidxPostScroll(): Modifier = this.then(
    Modifier.verticalScroll(rememberScrollState()),
)
