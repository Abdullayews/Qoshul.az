package az.qoshul.app.features.media

/*
 * ════════════════════════════════════════════════════════════════════
 * Şəkil Editoru (D-203, Loop 15)
 *
 * SAHİB DİREKTİVİ: „şəkil seçmə olan yerlərdə şəkil editoru hissəsi aç,
 * şəkil seçildikdən sonra editor, sonra təsdiqləmə, sonra proqramda göstər,
 * kay etməyə basdıqdan sonra isə databaseyə o şəkili göndərib kayd et“.
 *
 * Axın: SEÇ (Photo Picker) → EDİTOR (kəs çərçivəsi: pinch-zoom + pan +
 * 90° fırlanma) → TƏSDİQ (kəsilmiş önizləmə) → KAYD ET → upload (storage)
 * + DB yazışı (set_avatar / set_cover / add_profile_photo / set_event_image)
 * → profildə/tədbirdə DƏRHAL göstərilir.
 *
 * WYSIWYG ixrac: UI transformu (zoom/pan/rotate — şəkil mərkəzi pivot) və
 * ixrac matrisi EYNİ riyaziyyatla qurulur → çərçivədə nə görünürsə, o kəsilir.
 * ════════════════════════════════════════════════════════════════════
 */

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.backend.SupabaseBackend
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Editor rejimləri — hər birinin öz çərçivə nisbəti + DB yazış RPC-si var. */
enum class ImageEditorKind(val ratio: Float, val targetW: Int) {
    AVATAR(1f, 900),          // set_avatar         — 1:1
    COVER(16f / 9f, 1280),    // set_cover          — 16:9
    PROFILE_PHOTO(1f, 900),    // add_profile_photo  — 1:1
    EVENT(16f / 9f, 1280);    // set_event_image    — 16:9
}

@Composable
fun ImageEditorScreen(
    kind: ImageEditorKind,
    nav: NavState,
    engine: AppEngine,
    uri: String,
    eventId: String? = null,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var bmp by remember { mutableStateOf<Bitmap?>(null) }
    var decodeErr by remember { mutableStateOf("") }
    var zoom by remember { mutableStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var rot by remember { mutableStateOf(0f) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }   // təsdiqlənmiş kəsim
    var saving by remember { mutableStateOf(false) }
    var saveErr by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }

    // Şəkli oxu (IO-da; corrupted fayl → xəta kartı, crash YOX)
    LaunchedEffect(uri) {
        decodeErr = ""
        bmp = withContext(Dispatchers.IO) {
            runCatching {
                ctx.contentResolver.openInputStream(android.net.Uri.parse(uri))
                    ?.use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
        if (bmp == null) decodeErr = "Şəkil oxuna bilmədi. Başqa şəkil seçin."
    }

    val frameW = 320.dp
    val frameH = frameW * kind.ratio

    // ── Kəsilmə ixracı: UI transformu ilə EYNİ riyaziyyat (WYSIWYG) ──
    fun cropBitmap(b: Bitmap): Bitmap {
        val fw = frameW.value            // dp == frame vahidi (nisbət önəmlidir)
        val fh = frameH.value
        val f = minOf(fw / b.width, fh / b.height).coerceAtLeast(0.001f)
        val s = f * zoom
        val cx = fw / 2f + pan.x
        val cy = fh / 2f + pan.y
        val m = Matrix().apply {
            setRotate(rot, b.width / 2f, b.height / 2f)
            postScale(s, s)
            postTranslate(cx - s * b.width / 2f, cy - s * b.height / 2f)
        }
        val k = kind.targetW / fw
        m.postScale(k, k)
        val outW = kind.targetW
        val outH = (fh * k).toInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out)
        canvas.drawColor(android.graphics.Color.WHITE) // şəffaf PNG qalıqları üçün zemin
        canvas.drawBitmap(b, m, android.graphics.Paint().apply {
            isAntiAlias = true; isFilterBitmap = true
        })
        return out
    }

    fun resetEdit() {
        zoom = 1f; pan = Offset.Zero; rot = 0f; preview = null
    }

    fun kaydEt(b: Bitmap) {
        saving = true; saveErr = ""
        scope.launch {
            val url = withContext(Dispatchers.IO) {
                runCatching {
                    val out = ByteArrayOutputStream()
                    b.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    val dir = if (kind == ImageEditorKind.COVER) "covers" else "avatars"
                    val name = when (kind) {
                        ImageEditorKind.COVER -> "cover"
                        ImageEditorKind.EVENT -> "event"
                        else -> "photo"
                    }
                    SupabaseBackend.uploadPhoto(
                        "$dir/${SupabaseBackend.currentUserId()}" +
                            "/$name-${System.currentTimeMillis()}.jpg",
                        out.toByteArray(),
                    ).getOrThrow()
                }
            }
            url.fold(
                onSuccess = { u ->
                    // DB yazışı (kayd et) — rejimə uyğun RPC
                    when (kind) {
                        ImageEditorKind.AVATAR -> engine.setAvatar(u)
                        ImageEditorKind.COVER -> engine.setCover(u)
                        ImageEditorKind.PROFILE_PHOTO -> engine.addProfilePhoto(u)
                        ImageEditorKind.EVENT -> engine.setEventImage(eventId ?: "", u)
                    }
                    saved = true; saving = false
                },
                onFailure = { t -> saveErr = t.message ?: "kayd alınmadı"; saving = false },
            )
        }
    }

    PushScreenScaffold(
        title = when (kind) {
            ImageEditorKind.AVATAR -> "Profil şəkli"
            ImageEditorKind.COVER -> "Cover şəkli"
            ImageEditorKind.PROFILE_PHOTO -> "Profil şəkli əlavə et"
            ImageEditorKind.EVENT -> "Tədbir şəkli"
        },
        onBack = { nav.pop() },
    ) { mod ->
        Column(
            mod.fillMaxSize().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(18.dp))

            if (saved) {
                // ── KAYD OLUNDU: DB-dədir, profildə göstərilir ──
                Spacer(Modifier.height(40.dp))
                Text("Kayd olundu", style = T.titleSm.copy(color = Q.primaryText))
                Spacer(Modifier.height(10.dp))
                Text("Kayd edildi və profildə göstərilir", style = T.titleSm)
                Spacer(Modifier.height(22.dp))
                Button(onClick = { nav.pop() }, modifier = Modifier.fillMaxWidth()) {
                    Text("Hazırdır")
                }
                return@Column
            }

            when {
                decodeErr.isNotBlank() -> {
                    Spacer(Modifier.height(30.dp))
                    Text(decodeErr, style = T.body, color = Q.mutedFg)
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(onClick = { nav.pop() }) { Text("Geri") }
                }
                bmp == null -> {
                    Spacer(Modifier.height(60.dp))
                    CircularProgressIndicator(strokeWidth = 3.dp)
                    Spacer(Modifier.height(12.dp))
                    Text("Şəkil yüklənir…", style = T.meta)
                }
                preview != null -> {
                    // ── 2. TƏSDİQ → proqramda göstər; KAYD ET → DB-yə yaz ──
                    Image(
                        bitmap = preview!!.asImageBitmap(),
                        contentDescription = "Kəsilmiş şəkil",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(kind.ratio)
                            .clip(RoundedCornerShape(Q.rLg.dp))
                            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp)),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("Bu şəkli istifadə edirsən?", style = T.meta)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { resetEdit() },
                            enabled = !saving,
                            modifier = Modifier.weight(1f),
                        ) { Text("Yenidən kəs") }
                        Button(
                            onClick = { preview?.let { kaydEt(it) } },
                            enabled = !saving,
                            modifier = Modifier.weight(1f),
                        ) {
                            if (saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp), strokeWidth = 2.dp,
                                    color = Q.primaryFg,
                                )
                                Spacer(Modifier.width(7.dp))
                                Text("Kayd edilir…")
                            } else Text("Kayd et")
                        }
                    }
                    if (saveErr.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(saveErr, style = T.chipXs, color = Q.mutedFg)
                    }
                }
                else -> {
                    // ── 1. EDİTOR: kəs çərçivəsi + zoom/pan + fırlanma ──
                    val b = bmp!!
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
                        style = T.chipXs, color = Q.mutedFg,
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
                            onClick = { resetEdit() },
                            modifier = Modifier.weight(1f),
                        ) { Text("Sıfırla") }
                        Button(
                            onClick = { preview = cropBitmap(b) },
                            modifier = Modifier.weight(1f),
                        ) { Text("Təsdiqlə") }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
