package az.qoshul.app.features.feed3

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.RemoteImages
import az.qoshul.app.core.ui.V2Brand
import az.qoshul.app.core.v3.SnapItem
import az.qoshul.app.core.v3.SnapStory

/**
 * V3 STORY VİEWER (IG stories dili) — tam-ekran:
 *  • 4 saniyəlik avtomatik irəliləmə (progess zolaqları ilə);
 *  • SOL tık → əvvəlki, SAĞ tık → növbəti story;
 *  • hər story baxılanda snaps_view (optimistik halqa sönməsi
 *    repository-də, serverə fire);
 *  • bütün göndərən bitəndə dialoq bağlanır.
 */
@Composable
fun StoryViewer(
    stories: List<SnapStory>,
    startIndex: Int,
    onDone: () -> Unit,
    onViewed: (String) -> Unit,
) {
    if (stories.isEmpty()) return
    var storyIdx by remember { mutableIntStateOf(startIndex.coerceIn(0, stories.size - 1)) }
    var itemIdx by remember { mutableIntStateOf(0) }
    val story = stories[storyIdx]
    val snap: SnapItem? = story.items.getOrNull(itemIdx)

    // progress 0→1 — 4 saniyədə; bitəndə növbəti story/item
    val progress = remember { Animatable(0f) }
    LaunchedEffect(storyIdx, itemIdx) {
        progress.snapTo(0f)
        val done = progress.animateTo(
            1f, tween(4_000, easing = LinearEasing),
        ).endState.value >= 1f
        if (done) advance(
            stories, storyIdx, itemIdx,
            nextStory = { storyIdx = it; itemIdx = 0 },
            nextItem = { itemIdx = it },
            finish = onDone,
        )
    }
    // baxıldı → server + halqa
    LaunchedEffect(snap?.id) {
        snap?.let { onViewed(it.id) }
    }

    Dialog(
        onDismissRequest = onDone,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF060B09)),
        ) {
            // şəkil
            snap?.let { s ->
                StoryMedia(s)
                if (s.caption.isNotBlank()) {
                    Text(
                        s.caption,
                        style = T.h2.copy(color = Color(0xFFFFFFFF)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 96.dp, start = 24.dp, end = 24.dp),
                    )
                }
            }
            // progress zolaqları
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            ) {
                story.items.forEachIndexed { i, _ ->
                    val frac = when {
                        i < itemIdx -> 1f
                        i > itemIdx -> 0f
                        else -> progress.value
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(3.dp)
                            .padding(horizontal = 2.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0xFFFFFFFF).copy(alpha = 0.25f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(frac)
                                .background(Color(0xFFFFFFFF)),
                        )
                    }
                }
            }
            // göndərən başlığı
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = 22.dp, start = 12.dp, end = 8.dp),
            ) {
                Spacer(Modifier.width(6.dp))
                AvatarImage(
                    avatarKey = story.senderAvatar ?: "",
                    contentDescription = story.senderName,
                    modifier = Modifier.size(34.dp).clip(CircleShape),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (story.isMe) "Sənin hekayən" else story.senderName,
                    style = T.subtitle.copy(color = Color(0xFFFFFFFF), fontWeight = FontWeight.W700),
                )
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDone) {
                    Icon(Icons.Filled.Close, "Bağla", tint = Color(0xFFFFFFFF))
                }
            }
            // toxunma zonaları: sol 30% → geri, qalanı → irəli
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .weight(0.3f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (itemIdx > 0) itemIdx--
                            else if (storyIdx > 0) {
                                storyIdx--
                                itemIdx = 0
                            }
                        },
                )
                Box(
                    Modifier
                        .weight(0.7f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            advance(
                                stories, storyIdx, itemIdx,
                                nextStory = { storyIdx = it; itemIdx = 0 },
                                nextItem = { itemIdx = it },
                                finish = onDone,
                            )
                        },
                )
            }
        }
    }
}

/** Növbəti story/item qərarı. */
private fun advance(
    stories: List<SnapStory>,
    storyIdx: Int,
    itemIdx: Int,
    nextStory: (Int) -> Unit,
    nextItem: (Int) -> Unit,
    finish: () -> Unit,
) {
    val cur = stories[storyIdx]
    if (itemIdx + 1 < cur.items.size) {
        nextItem(itemIdx + 1)
    } else if (storyIdx + 1 < stories.size) {
        nextStory(storyIdx + 1)
    } else {
        finish()
    }
}

/** Story şəkli — keşli RemoteImages + crossfade dili (açıq tonda). */
@Composable
private fun StoryMedia(snap: SnapItem) {
    val bmp by produceState<ImageBitmap?>(initialValue = null, snap.mediaUrl) {
        value = RemoteImages.load(snap.mediaUrl)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (bmp != null) {
            Image(
                bitmap = bmp!!,
                contentDescription = "Story şəkli",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().padding(8.dp),
            )
        } else {
            // yüklənir — brend pulse
            Canvas(Modifier.size(46.dp)) {
                drawCircle(
                    color = V2Brand.emerald.copy(alpha = 0.55f),
                    radius = size.minDimension / 2 * 0.8f,
                )
            }
        }
    }
}
