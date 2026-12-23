package az.qoshul.app.features.media

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/*
 * ════════════════════════════════════════════════════════════════════
 * V2 (Addım 5): INLINE QISA VIDEO PLAYER — tədbir detalının media
 * karuselində foto səhifələrinin yanında avtomatik-oynayan video
 * səhifəsi (spec: „inline short video player“). media3 ExoPlayer +
 * PlayerView (Compose interop — AndroidView).
 *
 * Sadələşdirmə qərarı: LOOP ON + MUTE ilə başlayır (karusel daxilində
 * səs batması olmasın); ilk toxunuş səsi açır (PlayerView default
 * controller). Composable COMPOSE-dan çıxanda player BURAXILIR
 * (DisposableEffect) — resurs xətası yoxdur.
 * ════════════════════════════════════════════════════════════════════
 */

@Composable
fun InlineVideoPlayer(url: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            repeatMode = ExoPlayer.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(url) {
        onDispose { player.release() }
    }
    AndroidView(
        factory = { context ->
            PlayerView(context).apply {
                this.player = player
                useController = true
            }
        },
        modifier = modifier.fillMaxSize(),
    )
}
