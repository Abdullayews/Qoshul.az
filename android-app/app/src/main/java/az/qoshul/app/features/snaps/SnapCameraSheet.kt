package az.qoshul.app.features.snaps

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview as CameraPreview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import az.qoshul.app.core.backend.MediaUpload
import az.qoshul.app.core.engine.EcosystemEngine
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.V2Brand
import az.qoshul.app.core.ui.VenueImage
import kotlinx.coroutines.launch
import java.io.File

/*
 * ════════════════════════════════════════════════════════════════════
 * V2 (Addım 4) → LOOP 60 YENİDƏNQURMA: ŞİP-ŞAK CANLI KAMERASI (9:16) —
 * ön/arxa kamera, flaş, çəkiliş → caption + auditoriya → „Şip-Şak
 * Paylaş“ (storage „snaps“ bucket → snaps_send RPC; +15 Coin günün ilki).
 *
 * LOOP 60 DİZAYNI: Evenro kamera dili — tam-ekran preview, yuxarıda
 * şəffaf dairəvi idarəetmə (bağla / flaş), altda mərkəzdə böyük çəkiliş
 * halqası (kontur + dolu nüvə) + sağda çevirici; paylaşma səhifəsi —
 * radius-20 şəkil kartı, Figma underline caption, pill auditoriya
 * çipləri, radius-12 tam-en brend düyməsi.
 *
 * SIRTI QAYDA (spec): yalnız CANLI çəkiliş — qalereya yoxdur (saxta
 * „spontan“ anların qarşısı). Kamera icazəsi verilməyibsə izah kartı.
 * ════════════════════════════════════════════════════════════════════
 */

@Composable
fun SnapCameraSheet(
    engine: EcosystemEngine,
    friendIds: List<Pair<String, String>>, // id → ad (auditoriya seçimi)
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { hasPermission = it }

    var backFacing by remember { mutableStateOf(true) }
    var flashOn by remember { mutableStateOf(false) }
    var captured by remember { mutableStateOf<String?>(null) } // fayl yolu
    var caption by remember { mutableStateOf("") }
    var allFriends by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var sending by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf("") }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    // çəkiliş — müvəqqəti fayla (təmizlik: DisposableEffect-da silinir)
    fun takePhoto() {
        val file = File(ctx.cacheDir, "snap_${System.currentTimeMillis()}.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        imageCapture.takePicture(
            options,
            ContextCompat.getMainExecutor(ctx),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    captured = file.absolutePath
                }

                override fun onError(exception: ImageCaptureException) {
                    sendError = "Çəkiliş alınmadı: ${exception.message?.take(60)}"
                }
            },
        )
    }

    fun share() {
        val path = captured ?: return
        val audience = if (allFriends) friendIds.map { it.first }
        else selected.toList()
        if (audience.isEmpty()) {
            sendError = "Ən azı bir dost seç"
            return
        }
        sending = true
        sendError = ""
        scope.launch {
            // 1) yüklə (snaps bucket — öz qovluğun)
            val up = MediaUpload.uploadImage(
                uri = android.net.Uri.fromFile(File(path)),
                resolver = ctx.contentResolver,
                bucket = "snaps",
                prefix = "snap",
                maxSide = 1440,
            )
            // 2) serverə yaz (viewed_by → 1x kilidi + +15 Coin günün ilki)
            up.fold(
                onSuccess = { url ->
                    engine.sendSnap(
                        mediaUrl = url, caption = caption,
                        linkedEventId = null, linkedVenueId = null,
                        allowedViewerIds = audience,
                    )
                    onDismiss()
                },
                onFailure = { t ->
                    sending = false
                    sendError = "Paylaşma alınmadı: ${t.message?.take(80)}"
                },
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            // çəkilmiş müvəqqəti faylları təmizlə
            ctx.cacheDir.listFiles { f -> f.name.startsWith("snap_") }
                ?.forEach { it.delete() }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF04140D)),
    ) {
        if (!hasPermission) {
            // — icazə yoxdur: izah kartı (kamera MƏCBURİ deyil) —
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxSize().padding(32.dp),
            ) {
                Icon(
                    Icons.Filled.PhotoCamera, null,
                    tint = V2Brand.emerald, modifier = Modifier.size(44.dp),
                )
                Spacer(Modifier.height(14.dp))
                Text("Şip-Şak üçün kamera icazəsi", style = T.h3.copy(color = Q.photoFg))
                Spacer(Modifier.height(6.dp))
                Text(
                    "Anlık fotolar yalnız canlı kameradan çəkilir — qalereya yoxdur. İcazə vermək istəmirsənsə, bu bölməni ötür.",
                    style = T.subtitle.copy(color = Color(0xFFB9D6C8), textAlign = TextAlign.Center),
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = V2Brand.emerald, contentColor = Q.photoFg),
                ) { Text("Kameraya icazə ver", style = T.button) }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Geri qayıt",
                    style = T.button.copy(color = Color(0xFFB9D6C8)),
                    modifier = Modifier
                        .clickable(onClick = onDismiss)
                        .padding(8.dp),
                )
            }
        } else if (captured == null) {
            // — CANLI KAMERA (9:16) —
            AndroidView(
                factory = { context ->
                    PreviewView(context).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    val providerFuture = ProcessCameraProvider.getInstance(view.context)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = CameraPreview.Builder().build().also {
                            it.setSurfaceProvider(view.surfaceProvider)
                        }
                        try {
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                if (backFacing) CameraSelector.DEFAULT_BACK_CAMERA
                                else CameraSelector.DEFAULT_FRONT_CAMERA,
                                preview, imageCapture,
                            )
                        } catch (_: Exception) {
                            // kamera bağlanmadı — önizləmə boş qalır, UI davam edir
                        }
                    }, ContextCompat.getMainExecutor(view.context))
                },
            )
            // — üst idarəetmə: bağla (sol) / flaş (sağ) —
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .pressable(onClick = onDismiss)
                        .background(Q.photoShade.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Close, "Bağla", tint = Q.photoFg, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(40.dp)
                        .pressable(onClick = { flashOn = !flashOn })
                        .background(Q.photoShade.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (flashOn) Icons.Filled.FlashOn else Icons.Filled.FlashOff,
                        "Flaş",
                        tint = if (flashOn) V2Brand.amber else Q.photoFg,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            // — alt idarəetmə: çevirici (sol) + çəkiliş (mərkəz) —
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 30.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.weight(1f))
                // ÇƏKİLİŞ düyməsi (böyük zümrüd dairə halqası)
                Box(
                    Modifier
                        .size(78.dp)
                        .pressable(onClick = { takePhoto() })
                        .background(Color.Transparent, CircleShape)
                        .border(4.dp, V2Brand.emerald, CircleShape)
                        .padding(6.dp),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(V2Brand.emerald, CircleShape),
                    )
                }
                Spacer(Modifier.weight(1f))
                // ön/arxa çevirici
                Box(
                    Modifier
                        .size(46.dp)
                        .pressable(onClick = { backFacing = !backFacing })
                        .background(Q.photoShade.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Refresh, "Kameranı çevir",
                        tint = Q.photoFg, modifier = Modifier.size(22.dp),
                    )
                }
                // Çəkiliş düyməsinin sol simmetriyası (mərkəzləmə)
                Spacer(Modifier.width(46.dp))
            }
            if (sendError.isNotBlank()) {
                Text(
                    sendError,
                    style = T.bodySm.copy(color = V2Brand.amber),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 122.dp)
                        .background(Q.photoShade.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        } else {
            // — ÇƏKİLİŞDƏN SONRA: caption + auditoriya + paylaş —
            Column(
                Modifier
                    .fillMaxSize()
                    .background(Q.background)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Şip-Şak Paylaş", style = T.h3)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "Yeni çək",
                        style = T.button.copy(color = Q.primaryText),
                        modifier = Modifier
                            .clickable {
                                captured?.let { File(it).delete() }
                                captured = null
                                caption = ""
                            }
                            .padding(8.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                // — Loop 60: radius-20 şəkil kartı, yumşaq kölgə ilə —
                VenueImage(
                    imageUrl = android.net.Uri.fromFile(File(captured!!)).toString(),
                    assetKey = "", category = "",
                    contentDescription = "Çəkilmiş Şip-Şak",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                        .shadow(8.dp, RoundedCornerShape(20.dp),
                            ambientColor = Q.overlayDark.copy(alpha = 0.10f),
                            spotColor = Q.overlayDark.copy(alpha = 0.14f))
                        .clip(RoundedCornerShape(20.dp)),
                )
                Spacer(Modifier.height(16.dp))
                Text("Qısa yazı (stiker)", style = T.label)
                Spacer(Modifier.height(6.dp))
                androidx.compose.material3.OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 80) caption = it },
                    placeholder = {
                        Text("Bu anı bir kəlmə ilə təsvir et…", style = T.input.copy(color = Q.mutedFg))
                    },
                    textStyle = T.input.copy(color = Q.foreground),
                    shape = RoundedCornerShape(Q.rMd.dp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(16.dp))
                Text("Kimlər baxsın?", style = T.label)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnapAudChip("Bütün Dostlarım", allFriends) { allFriends = true; selected = setOf() }
                    SnapAudChip(
                        "Seçilmiş (${selected.size})",
                        !allFriends,
                        enabled = friendIds.isNotEmpty(),
                    ) { allFriends = false }
                }
                if (!allFriends) {
                    Spacer(Modifier.height(10.dp))
                    if (friendIds.isEmpty()) {
                        Text(
                            "Qarşılıqlı dostun yoxdur — əvvəlcə dostluq qur.",
                            style = T.bodySm.copy(color = Q.mutedFg),
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            friendIds.take(6).forEach { (id, name) ->
                                val on = id in selected
                                Text(
                                    name.substringBefore(" "),
                                    style = T.chipXs.copy(
                                        color = if (on) Q.primaryText else Q.mutedFg,
                                        fontWeight = FontWeight.W700,
                                    ),
                                    modifier = Modifier
                                        .background(
                                            if (on) Q.secondary else Q.card,
                                            RoundedCornerShape(Q.rPill),
                                        )
                                        .border(
                                            1.dp,
                                            if (on) Q.primaryText else Q.border,
                                            RoundedCornerShape(Q.rPill),
                                        )
                                        .clickable {
                                            selected = if (on) selected - id else selected + id
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                if (sendError.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(sendError, style = T.bodySm.copy(color = Q.destructive))
                }
                Spacer(Modifier.height(18.dp))
                // — Loop 60: radius-12 tam-en brend düyməsi —
                Button(
                    onClick = { share() },
                    enabled = !sending,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = V2Brand.emerald, contentColor = Q.photoFg,
                        disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg),
                ) {
                    if (sending) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp), color = Q.photoFg)
                    } else {
                        Icon(Icons.Filled.CameraAlt, null, modifier = Modifier.size(17.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (sending) "Paylaşılır..." else "Şip-Şak Paylaş", style = T.button)
                }
                Text(
                    "Paylaşdıqdan sonra foto 24 saatlıqdır və hər dost YALNIZ 1 dəfə baxa bilər.",
                    style = T.metaSm.copy(color = Q.mutedFg),
                    modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
                )
            }
        }
    }
}

@Composable
private fun SnapAudChip(label: String, active: Boolean, enabled: Boolean = true, onPick: () -> Unit) {
    Text(
        label,
        style = T.chipXs.copy(
            color = if (active) Q.primaryText else Q.mutedFg,
            fontWeight = FontWeight.W700,
        ),
        modifier = Modifier
            .background(
                if (active) Q.secondary else Q.card,
                RoundedCornerShape(Q.rPill),
            )
            .border(
                1.dp,
                if (active) Q.primaryText else Q.border,
                RoundedCornerShape(Q.rPill),
            )
            .clickable(enabled = enabled, onClick = onPick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
