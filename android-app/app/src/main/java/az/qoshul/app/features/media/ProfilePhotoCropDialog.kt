package az.qoshul.app.features.media

@file:Suppress("DEPRECATION")

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.engine.ProfileEngine
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * MƏCBURİ POP-UP ŞƏKİL REDAKTORU (Loop 22, Faza II — sahib direktivi):
 *
 * „İstifadəçi şəkli seçib təsdiq etdiyi an, ekranın mərkəzində məcburi
 * pop-up redaktə menyusu açılmalıdır. İstifadəçi bu pəncərədə şəklin
 * miqyasını böyüdüb-kiçiltməli (zoom), doğru kadrı seçmək üçün
 * sürüşdürməli (crop) və yerləşdirməlidir. Şəkil bu pop-up vasitəsilə
 * tənzimlənib yadda saxlanılmadan növbəti mərhələyə keçid düyməsi tamamilə
 * passiv qalmalıdır.“
 *
 * Funksionallıq: pinch-zoom (1×…6×) + pan + 90° fırlanma + iki dəfə
 * toxunma ilə böyütmə — ImageEditorScreen ilə EYNİ jestlər, EYNİ
 * WYSIWYG kəsmə riyaziyyatı (CropMath.kt). „Yadda saxla“ → kəs →
 * storage-a yüklə → set_avatar → DB. Çağıran tərəf onSaved(url) alan
 * kimi davam düyməsini AÇIR (qapalılıq məcburiyyəti orada qorunur).
 */
@Composable
fun ProfilePhotoCropDialog(
    uri: String,
    engine: ProfileEngine,
    onSaved: (url: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var decodeErr by remember { mutableStateOf("") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var rot by remember { mutableFloatStateOf(0f) }
    var saving by remember { mutableStateOf(false) }
    var saveErr by remember { mutableStateOf("") }

    // Şəkli oxu (IO-da; corrupted fayl → xəta mətni, crash YOX)
    LaunchedEffect(uri) {
        decodeErr = ""
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(uri.toUri())
                    ?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        if (bmp == null) decodeErr = "Şəkil oxuna bilmədi. Başqa şəkil seçin."
    }

    /** Pop-up „məcburi“dir: kənarına toxunma ilə BAĞLANMIR — yalnız
     *  Ləğv/Yadda saxla düymələri ilə çıxılır. */
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(
            shape = RoundedCornerShape(Q.rLg.dp),
            color = Q.background,
            border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
            modifier = Modifier.padding(horizontal = 22.dp).fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text("Profil şəkli", style = T.h3)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Kadru tənzimlə: böyüt, sürüşdür, fırlat — sonra yadda saxla.",
                    style = T.chipXs.copy(color = Q.mutedFg),
                )
                Spacer(Modifier.height(12.dp))

                when {
                    decodeErr.isNotBlank() -> {
                        Spacer(Modifier.height(12.dp))
                        Text(decodeErr, style = T.bodySm, color = Q.destructive)
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Başqa şəkil seç") }
                    }
                    bmp == null -> {
                        Spacer(Modifier.height(34.dp))
                        CircularProgressIndicator(strokeWidth = 3.dp)
                        Spacer(Modifier.height(10.dp))
                        Text("Şəkil yüklənir…", style = T.meta)
                        Spacer(Modifier.height(34.dp))
                    }
                    else -> {
                        val b = bmp ?: return@Column
                        val frameW = 280.dp
                        val frameH = frameW // 1:1 profil şəkli
                        val f = minOf(
                            frameW.value / b.width, frameH.value / b.height,
                        ).coerceAtLeast(0.001f)
                        val fitW = (b.width * f).dp
                        val fitH = (b.height * f).dp
                        val tf = rememberTransformableState { z, p, _ ->
                            zoom = (zoom * z).coerceIn(1f, 6f)
                            pan += p
                        }
                        Box(
                            Modifier
                                .size(frameW, frameH)
                                .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                                .border(2.dp, Q.primaryText, RoundedCornerShape(Q.rLg.dp))
                                .clipToBounds()
                                .transformable(tf)
                                .pointerInput(Unit) {
                                    detectTapGestures(onDoubleTap = {
                                        zoom = if (zoom > 1.5f) 1f else 2.5f
                                    })
                                },
                        ) {
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .size(fitW, fitH)
                                    .graphicsLayer {
                                        translationX = pan.x
                                        translationY = pan.y
                                        scaleX = zoom
                                        scaleY = zoom
                                        rotationZ = rot
                                    },
                            ) {
                                Image(
                                    bitmap = b.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "İki barmaqla böyüt/sürüşdür · iki dəfə toxun → böyüt",
                            style = T.chipXs.copy(color = Q.mutedFg),
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = { rot = (rot + 90f) % 360f },
                                modifier = Modifier
                                    .background(Q.card, RoundedCornerShape(Q.rPill))
                                    .padding(4.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Refresh, "Fırlat",
                                    tint = Q.primaryText,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    zoom = 1f; pan = Offset.Zero; rot = 0f
                                },
                                enabled = !saving,
                                modifier = Modifier.weight(1f),
                            ) { Text("Sıfırla") }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = {
                                saving = true; saveErr = ""
                                scope.launch {
                                    val url = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val cropped = cropTransformed(
                                                b = b,
                                                frameWdp = frameW.value,
                                                ratio = 1f,
                                                targetW = PROFILE_PHOTO_TARGET_W,
                                                zoom = zoom,
                                                pan = pan,
                                                rot = rot,
                                            )
                                            val out = ByteArrayOutputStream()
                                            cropped.compress(
                                                Bitmap.CompressFormat.JPEG,
                                                JPEG_QUALITY,
                                                out,
                                            )
                                            SupabaseBackend.uploadPhoto(
                                                "avatars/" +
                                                    "${SupabaseBackend.currentUserId()}" +
                                                    "/avatar-${System.currentTimeMillis()}.jpg",
                                                out.toByteArray(),
                                            ).getOrThrow()
                                        }
                                    }
                                    url.fold(
                                        onSuccess = { u ->
                                            engine.setAvatar(u)
                                            saving = false
                                            onSaved(u)
                                        },
                                        onFailure = { t ->
                                            saveErr = t.message ?: "Yadda saxlanılmadı"
                                            saving = false
                                        },
                                    )
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(Q.rPill),
                        ) {
                            if (saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Q.primaryFg,
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                if (saving) "Yadda saxlanılır…" else "Yadda saxla",
                                style = T.button,
                            )
                        }
                        if (saveErr.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(saveErr, style = T.chipXs, color = Q.destructive)
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !saving,
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Ləğv et") }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

/** Profil şəkli ixracı: 1:1 kadr, 900 px en (ImageEditorKind.AVATAR ilə eyni). */
private const val PROFILE_PHOTO_TARGET_W = 900

/** JPEG sıxlama keyfiyyəti (ImageEditorScreen.kaydEt ilə eyni). */
private const val JPEG_QUALITY = 85
