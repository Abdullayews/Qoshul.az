package az.qoshul.app.features.media

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.core.graphics.createBitmap
import androidx.compose.ui.geometry.Offset

/**
 * Loop 22 (Faza II): KƏSMƏ RİYAZİYYATI — VAHİD MƏNBƏ.
 *
 * ImageEditorScreen (tam ekran redaktor) və ProfilePhotoCropDialog (məcburi
 * mərkəzi pop-up redaktor) eyni WYSIWYG transformu paylaşır: UI-da nə
 * görünürsə, o kəsilir. Əvvəl bu riyaziyyat yalnız ImageEditorScreen-in
 * daxili funksiyası idi — pop-up üçün surət çıxarmaq əvəzinə buraya
 * çıxarıldı (DRY).
 *
 * @param b mənbə bitmap
 * @param frameWdp kəs çərçivəsinin eni (dp) — nisbət üçün vahid
 * @param ratio çərçivənin en/hündürlük nisbəti (hündürlük = en × ratio)
 * @param targetW ixrac eni (px)
 * @param zoom istifadəçi zoom-u (1..6)
 * @param pan istifadəçi sürüşdürməsi (dp vahidində ofset)
 * @param rot fırlanma (dərəcə, 90-un qatları)
 */
internal fun cropTransformed(
    b: Bitmap,
    frameWdp: Float,
    ratio: Float,
    targetW: Int,
    zoom: Float,
    pan: Offset,
    rot: Float,
): Bitmap {
    val fw = frameWdp
    val fh = frameWdp * ratio
    val f = minOf(fw / b.width, fh / b.height).coerceAtLeast(0.001f)
    val s = f * zoom
    val cx = fw / 2f + pan.x
    val cy = fh / 2f + pan.y
    val m = Matrix().apply {
        setRotate(rot, b.width / 2f, b.height / 2f)
        postScale(s, s)
        postTranslate(cx - s * b.width / 2f, cy - s * b.height / 2f)
    }
    val k = targetW / fw
    m.postScale(k, k)
    val outW = targetW
    val outH = (fh * k).toInt().coerceAtLeast(1)
    val out = createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    // şəffaf PNG qalıqları üçün zemin
    canvas.drawColor(android.graphics.Color.WHITE)
    canvas.drawBitmap(b, m, Paint().apply {
        isAntiAlias = true; isFilterBitmap = true
    })
    return out
}
