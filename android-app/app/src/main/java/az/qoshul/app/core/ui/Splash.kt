package az.qoshul.app.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.theme.T

/**
 * V2 (Addım 1): Brend rəng cütü — mənbə docs/QOSHUL_V2_MASTER_SPEC.md
 * „STRICT BRAND & DESIGN LOCK“: Zümrüdü-yaşıl #059669, Tünd zümrüd
 * #064E3B, Yumşaq nanə #ECFDF5, İsti narıncı #F59E0B. MÖVCUD tətbiq
 * tokenları (Q.primary #008B2D, kontrast testli) toxunmur — bu sabitlər
 * YALNIZ V2-nin yeni səthlərində istifadə olunur (splash, maskot,
 * Şip-Şak halqası, xəritə pinləri, Məqsəd Nişanı, Qızılı-Zümrüdü
 * partnyor nişanı).
 */
object V2Brand {
    val emerald = Color(0xFF059669)
    val emeraldDeep = Color(0xFF064E3B)
    val mint = Color(0xFFECFDF5)
    val amber = Color(0xFFF59E0B)
    val amberDeep = Color(0xFFB45309)
    /** V2 (Addım 8): xəritədə insan pinləri — dostcanlı göy. */
    val azure = Color(0xFF2563EB)
}

/**
 * V2 (Addım 1): Brend Splash Screen — 2.5 saniyəlik ağ ekranın tam həlli
 * (docs/QOSHUL_V2_MASTER_SPEC.md, Addım 1.1). Zümrüdü-yaşıl → ağ qradient,
 * maskot dueti emblemi (Yaşıl Kəşfiyyatçı & Narıncı Səyyah) və
 * „Bir salamla başla!“ şüarı. İlkin auth/məlumat sorğuları arxa planda
 * asinxron yüklənir (D-188 sessiya axını dəyişməz); splash yalnız qərar
 * gözlənilən anı brendləşdirir (adətən <200 ms). windowBackground
 * (splash_brand.xml) eyni qradienti ilk kadrdan əvvəl çərir — keçid
 * görülmür, ağ flaş YOX.
 */
@Composable
fun QoshulSplash(modifier: Modifier = Modifier) {
    val pop = remember { Animatable(0.6f) }
    val fade = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, tween(420, delayMillis = 60, easing = Motion.ease))
        fade.animateTo(1f, tween(320, easing = Motion.ease))
    }
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(V2Brand.emerald, V2Brand.mint, Color(0xFFFFFFFF)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Yaşıl Kəşfiyyatçı & Narıncı Səyyah — 3D cücə dueti emblemi
            Canvas(
                Modifier
                    .size(150.dp)
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                    },
            ) {
                drawMascotDuo(size)
            }
            Spacer(Modifier.height(28.dp))
            Text(
                "Bir salamla başla!",
                style = T.h2.copy(
                    color = Color(0xFFFFFFFF),
                    fontWeight = FontWeight.W800,
                ),
                modifier = Modifier.graphicsLayer { alpha = fade.value },
            )
        }
    }
}

/**
 * V2 maskot dueti — Canvas primitivləri ilə çəkilmiş stilizə emblem:
 *  • SOLDA Yaşıl Kəşfiyyatçı: zümrüd gövdə, kəşf papağı (compass cap),
 *    qəhvəyi dəftər;
 *  • SAĞDA Narıncı Səyyah: narıncı gövdə, turqqu çantası (backpack),
 *    dünya xəritəsi bayrağı.
 * Sadə formalarla (dairə, üçkünc, dəyirmi düzbucaq) — vektor asset
 * gətirmədən, hər ölçüdə təmiz görünür (splash, çat botu avatarı).
 */
internal fun DrawScope.drawMascotDuo(size: Size) {
    val s = size.width.coerceAtMost(size.height)
    fun f(v: Float) = v * s

    val greenBody = Offset(f(0.33f), f(0.62f))
    val amberBody = Offset(f(0.67f), f(0.64f))
    val bodyR = f(0.185f)

    // ── Narıncı Səyyah: turqqu çantası (gövdənin arxasında) ──
    drawRoundRect(
        color = Color(0xFF92400E),
        topLeft = Offset(f(0.66f), f(0.44f)),
        size = Size(f(0.22f), f(0.16f)),
        cornerRadius = CornerRadius(f(0.045f), f(0.045f)),
    )
    // çanta kəməri
    drawLine(
        color = Color(0xFF78350F),
        start = Offset(f(0.70f), f(0.47f)),
        end = Offset(f(0.72f), f(0.57f)),
        strokeWidth = f(0.014f),
    )

    // ── gövdələr ──
    drawCircle(V2Brand.emerald, radius = bodyR, center = greenBody)
    drawCircle(V2Brand.amber, radius = bodyR, center = amberBody)

    // yumşaq alt kölgə (hər ikisi üçün)
    drawArc(
        color = Color(0xFF064E3B).copy(alpha = 0.10f),
        startAngle = 0f, sweepAngle = 180f, useCenter = true,
        topLeft = Offset(greenBody.x - bodyR, greenBody.y + bodyR * 0.55f),
        size = Size(bodyR * 2, bodyR * 0.9f),
    )
    drawArc(
        color = Color(0xFF064E3B).copy(alpha = 0.10f),
        startAngle = 0f, sweepAngle = 180f, useCenter = true,
        topLeft = Offset(amberBody.x - bodyR, amberBody.y + bodyR * 0.55f),
        size = Size(bodyR * 2, bodyR * 0.9f),
    )

    // ── gözlər (ağ + tünd bəbək) ──
    fun eye(c: Offset, look: Float) {
        drawCircle(Color(0xFFFFFFFF), radius = f(0.035f), center = c)
        drawCircle(Color(0xFF1F2937), radius = f(0.018f), center = Offset(c.x + look, c.y))
    }
    eye(Offset(greenBody.x - f(0.05f), greenBody.y - f(0.05f)), f(0.006f))
    eye(Offset(greenBody.x + f(0.06f), greenBody.y - f(0.05f)), f(0.006f))
    eye(Offset(amberBody.x - f(0.06f), amberBody.y - f(0.05f)), f(0.008f))
    eye(Offset(amberBody.x + f(0.05f), amberBody.y - f(0.05f)), f(0.008f))

    // ── dimdiklər (narıncı üçkünc) ──
    fun beak(c: Offset, big: Boolean) {
        val w = if (big) f(0.050f) else f(0.040f)
        val h = if (big) f(0.038f) else f(0.030f)
        val path = Path().apply {
            moveTo(c.x - w, c.y)
            lineTo(c.x + w, c.y)
            lineTo(c.x, c.y + h)
            close()
        }
        drawPath(path, Color(0xFFF97316))
    }
    beak(Offset(greenBody.x, greenBody.y + f(0.032f)), big = false)
    beak(Offset(amberBody.x, amberBody.y + f(0.034f)), big = true)

    // ── Yaşıl Kəşfiyyatçı: kəşf papağı (compass cap) ──
    drawArc(
        color = Color(0xFF065F46),
        startAngle = 180f, sweepAngle = 180f, useCenter = true,
        topLeft = Offset(greenBody.x - f(0.155f), greenBody.y - f(0.235f)),
        size = Size(f(0.31f), f(0.31f)),
    )
    // papaq kənarı
    drawRoundRect(
        color = Color(0xFF064E3B),
        topLeft = Offset(greenBody.x - f(0.185f), greenBody.y - f(0.225f)),
        size = Size(f(0.37f), f(0.045f)),
        cornerRadius = CornerRadius(f(0.02f), f(0.02f)),
    )
    // qəhvəyi dəftər (sol cinahda)
    drawRoundRect(
        color = Color(0xFF92400E),
        topLeft = Offset(greenBody.x - bodyR - f(0.10f), greenBody.y + f(0.02f)),
        size = Size(f(0.075f), f(0.095f)),
        cornerRadius = CornerRadius(f(0.012f), f(0.012f)),
    )
    drawLine(
        color = Color(0xFFFCD9B6),
        start = Offset(greenBody.x - bodyR - f(0.09f), greenBody.y + f(0.05f)),
        end = Offset(greenBody.x - bodyR - f(0.04f), greenBody.y + f(0.05f)),
        strokeWidth = f(0.007f),
    )

    // ── Narıncı Səyyah: dünya xəritəsi bayrağı ──
    drawLine(
        color = Color(0xFF78350F),
        start = Offset(amberBody.x + f(0.10f), amberBody.y - f(0.16f)),
        end = Offset(amberBody.x + f(0.10f), amberBody.y + f(0.02f)),
        strokeWidth = f(0.010f),
    )
    drawRoundRect(
        color = V2Brand.mint,
        topLeft = Offset(amberBody.x + f(0.115f), amberBody.y - f(0.165f)),
        size = Size(f(0.115f), f(0.085f)),
        cornerRadius = CornerRadius(f(0.012f), f(0.012f)),
    )
    // bayraq üzərində „xəritə“ konturu + ləkə
    drawLine(
        color = V2Brand.emeraldDeep,
        start = Offset(amberBody.x + f(0.13f), amberBody.y - f(0.12f)),
        end = Offset(amberBody.x + f(0.20f), amberBody.y - f(0.12f)),
        strokeWidth = f(0.006f),
    )
    drawCircle(
        color = V2Brand.emeraldDeep.copy(alpha = 0.55f),
        radius = f(0.014f),
        center = Offset(amberBody.x + f(0.165f), amberBody.y - f(0.14f)),
    )

    // ── dostluq körpüsü: iki cücük arasında zümrüd-narıncı qövs ──
    drawArc(
        color = V2Brand.amber.copy(alpha = 0.85f),
        startAngle = 200f, sweepAngle = 140f, useCenter = false,
        topLeft = Offset(f(0.30f), f(0.30f)),
        size = Size(f(0.40f), f(0.40f)),
        style = Stroke(width = f(0.016f)),
    )
}
