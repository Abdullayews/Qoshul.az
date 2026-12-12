package az.qoshul.app.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T

/**
 * v0.110 „SİSTEM DİLİ“ (sahib direktivi 2026-12-12: tam iOS, indikindən
 * tamamilə fərqli): dekorativ brend tokenləri Apple sistem aksentlərinə
 * keçir — canlı UI green/orange/blue (light) ailəsi. İstifadə nöqtələri
 * (onboarding, Axın halqası, xəritə pinləri, snaps) avtomatik yenidən
 * boyanır.
 */
object V2Brand {
    /** Apple system green (canlı tint — ikonlar/dekorasiya). */
    val emerald = Color(0xFF34C759)
    /** Apple green „darkened“ (dolgular/kölgələr üçün). */
    val emeraldDeep = Color(0xFF248A3D)
    /** Green 10% fill (chip/soft səthlər). */
    val mint = Color(0xFFE4F8E9)
    /** Apple system orange. */
    val amber = Color(0xFFFF9500)
    val amberDeep = Color(0xFFC25E00)
    /** Apple system blue — xəritədə insan pinləri. */
    val azure = Color(0xFF007AFF)
}


/**
 * v0.110 „SİSTEM DİLİ“ — iOS LAUNCH: köhnə canlı-səhnə (aurora fonu,
 * parıltı hissəcikləri, maskot dueti) TAMAMİLƏ ləğv; Apple launch dili:
 *
 *  1) təmiz systemGroupedBackground səth (Q.background — mod-adaptiv);
 *  2) brend nişanı yumşaq pop (scale 0.94→1 + fade, 420ms);
 *  3) wordmark + şüar iOS mətn iyerarxiyası ilə (Title1/footnote);
 *  4) kiçik tint „activity“ göstəricisi (dövrən fırlanan arc —
 *     UIActivityIndicator dili; sonsuz, oxunaqlı, sakit).
 *
 * windowBackground (splash_brand.xml) eyni #F2F2F7 rəngi ilk kadrdan
 * əvvəl çəkir — keçid görülmür.
 */
@Composable
fun QoshulSplash(modifier: Modifier = Modifier) {
    // — bir dəfəlik giriş: pop + mətn stagger (iOS launch ritmi) —
    val pop = remember { Animatable(0.94f) }
    val wordmark = remember { Animatable(0f) }
    val slogan = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, tween(420, delayMillis = 60, easing = Motion.enter))
        wordmark.animateTo(1f, tween(360, delayMillis = 200, easing = Motion.ease))
        slogan.animateTo(1f, tween(360, delayMillis = 420, easing = Motion.ease))
    }

    // — iOS activity göstəricisi: fırlanan qövs —
    val ambient = rememberInfiniteTransition(label = "splashSpin")
    val spin by ambient.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(
            tween(900, easing = LinearEasing), RepeatMode.Restart,
        ),
        label = "spin",
    )

    Box(
        modifier
            .fillMaxSize()
            .background(Q.background),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center),
        ) {
            // brend nişanı — yumşaq pop
            Box(
                Modifier.graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                },
            ) {
                LogoMark(size = 92.dp)
            }
            Spacer(Modifier.height(28.dp))
            // wordmark — Title1 dili
            Text(
                "Qoshul.az",
                style = T.h1.copy(
                    color = Q.foreground,
                    fontWeight = FontWeight.W800,
                ),
                modifier = Modifier
                    .graphicsLayer {
                        alpha = wordmark.value
                        translationY = 10.dp.toPx() * (1f - wordmark.value)
                    },
            )
            Spacer(Modifier.height(8.dp))
            // şüar — footnote dili
            Text(
                "Bir salamla başla!",
                style = T.subtitle.copy(
                    color = Q.mutedFg,
                    fontWeight = FontWeight.W500,
                ),
                modifier = Modifier
                    .graphicsLayer {
                        alpha = slogan.value
                        translationY = 8.dp.toPx() * (1f - slogan.value)
                    },
            )
        }
        // activity göstəricisi — altda mərkəzdə
        Canvas(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 96.dp)
                .size(22.dp),
        ) {
            drawArc(
                color = Q.muted,
                startAngle = 0f, sweepAngle = 360f, useCenter = false,
                style = Stroke(width = 2.dp.toPx()),
            )
            drawArc(
                color = Q.primaryText,
                startAngle = spin, sweepAngle = 90f, useCenter = false,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset.Zero,
            )
        }
    }
}
