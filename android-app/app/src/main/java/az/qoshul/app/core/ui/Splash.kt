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
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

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
 * V0.98 (istifadəçi direktivi: „proqramın giriş animasiyasını
 * yaxşılaşdır … yaradıcılıq lazımdır, adi və sadə stil sıxıcıdır“):
 * CANLI SƏHNƏ splash-i — statik qradient əvəzinə:
 *
 *  1) AURORA fonu — üç böyük brend ləkəsi (zümrüd/narıncı/göy) üstdə
 *     bir-birinin ətrafında süzlənir (8-13s dövr, sinus fazaları);
 *  2) PARILTI hissəcikləri — 14 toxumlu nöqtə yuxarı süzülür, əks
 *     fazada hallanır („həyat“ toxunuşu);
 *  3) NEFƏS ALAN MASKOTLAR — duo yüngül yuxarı-aşağa yellənir və
 *     dostluq qövsü işıq pulsasiyası edir;
 *  4) SIRALI MƏTN — „Qoshul.az“ wordmark + „Bir salamla başla!“
 *     şüarı stagger ilə yuxarıdan süzülür.
 *
 * windowBackground (splash_brand.xml) eyni qradienti ilk kadrdan əvvəl
 * çərir — keçid görülmür, ağ flaş YOX (V2 Addım 1.1 dil qorunur).
 */
@Composable
fun QoshulSplash(modifier: Modifier = Modifier) {
    // ── bir dəfəlik giriş: pop + mətn stagger ──
    // Loop 74 (direktiv 2026-12-22: „girişdə olan qoşul animasiyası çox
    // uzundur, onu ləğv et, onun əvəzinə animasiya veriləcək“): uzun
    // stagger (60+420 + 220+360 + 520+360 ≈ 1220ms) LƏĞV — əvəzində
    // QISA və təbii giriş: maskot pop 240ms + wordmark/slogan üst-üstə
    // (paralel) 300ms → TAM GİRİŞ 540ms-də bitir. Sahnə (aurora, maskot
    // dueti, şüar) olduğu kimi qalır — yalnız giriş sürətlənir.
    val pop = remember { Animatable(0.6f) }
    val wordmark = remember { Animatable(0f) }
    val slogan = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, tween(240, easing = Motion.enter))
        wordmark.animateTo(1f, tween(300, delayMillis = 120, easing = Motion.ease))
        slogan.animateTo(1f, tween(300, delayMillis = 240, easing = Motion.ease))
    }

    // ── sonsuz ambians: aurora + neşər + parıltı fazası ──
    val ambient = rememberInfiniteTransition(label = "splashAmbient")
    val drift by ambient.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(11_000, easing = LinearEasing), RepeatMode.Restart
        ),
        label = "drift",
    )
    val bob by ambient.animateFloat(
        initialValue = -1f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(1_900, easing = Motion.ease), RepeatMode.Reverse
        ),
        label = "bob",
    )
    val arcPulse by ambient.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(1_500, easing = Motion.ease), RepeatMode.Reverse
        ),
        label = "arcPulse",
    )
    val sparkles by ambient.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(4_200, easing = LinearEasing), RepeatMode.Restart
        ),
        label = "sparkles",
    )

    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(V2Brand.emeraldDeep, V2Brand.emerald, Color(0xFF029155)),
                ),
            ),
    ) {
        // 1) aurora fonu — sürüklenen brend ləkələri
        Canvas(Modifier.fillMaxSize()) {
            drawAurora(drift)
        }
        // 2) parıltılar
        Canvas(Modifier.fillMaxSize()) {
            drawSparkles(sparkles)
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.align(Alignment.Center),
        ) {
            // 3) nefəs alan maskot dueti + dostluq qövsü
            Canvas(
                Modifier
                    .size(168.dp)
                    .graphicsLayer {
                        scaleX = pop.value
                        scaleY = pop.value
                        translationY = 5.dp.toPx() * bob
                    },
            ) {
                drawMascotDuo(size)
                drawFriendshipGlow(arcPulse)
            }
            Spacer(Modifier.height(30.dp))
            // 4) wordmark — yuxarıdan sürüşmə + fade
            Text(
                "Qoshul.az",
                style = T.h1.copy(
                    color = Color(0xFFFFFFFF),
                    fontWeight = FontWeight.W800,
                ),
                modifier = Modifier
                    .graphicsLayer {
                        alpha = wordmark.value
                        translationY = 12.dp.toPx() * (1f - wordmark.value)
                    },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Bir salamla başla!",
                style = T.subtitle.copy(
                    color = V2Brand.mint.copy(alpha = 0.92f),
                    fontWeight = FontWeight.W600,
                ),
                modifier = Modifier
                    .graphicsLayer {
                        alpha = slogan.value
                        translationY = 10.dp.toPx() * (1f - slogan.value)
                    },
            )
        }
    }
}

/**
 * Aurora — üç radial brend ləkəsi fərqli sürətlərlə süzülür (Lissajous
 * trayektoriyaları). Toxumlu fazalar: hər açılışda EYNİ axın (deterministik).
 */
private fun DrawScope.drawAurora(phase: Float) {
    val w = size.width
    val h = size.height
    fun blob(cx: Float, cy: Float, r: Float, color: Color, alpha: Float) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = alpha), Color.Transparent),
                center = Offset(cx, cy),
                radius = r,
            ),
            radius = r,
            center = Offset(cx, cy),
        )
    }
    val t = phase * 2f * Math.PI.toFloat()
    // zümrüd — mərkəz ətrafında böyük dairə
    blob(
        cx = w * (0.50f + 0.16f * cos(t)),
        cy = h * (0.34f + 0.05f * sin(t)),
        r = w * 0.62f, color = Color(0xFF10B981), alpha = 0.30f,
    )
    // narıncı — əks fazada aşağıda
    blob(
        cx = w * (0.18f + 0.10f * sin(t * 0.7f + 1.2f)),
        cy = h * (0.72f + 0.06f * cos(t * 0.7f)),
        r = w * 0.42f, color = V2Brand.amber, alpha = 0.16f,
    )
    // göy — yavaş, sağ yuxarı
    blob(
        cx = w * (0.85f + 0.07f * cos(t * 0.45f + 2.6f)),
        cy = h * (0.20f + 0.05f * sin(t * 0.45f + 0.8f)),
        r = w * 0.36f, color = V2Brand.azure, alpha = 0.16f,
    )
}

/** Parıltılar — 14 toxumlu hissəcik: yuxarı süzülür + hallanır. */
private fun DrawScope.drawSparkles(phase: Float) {
    val rnd = Random(42) // deterministik: hər kadrda eyni ulduz xəritəsi
    val w = size.width
    val h = size.height
    repeat(14) { i ->
        val x0 = rnd.nextFloat() * w
        val speed = 0.35f + rnd.nextFloat() * 0.65f
        val sizePx = (1.6f + rnd.nextFloat() * 2.6f) * density
        val p = (phase * speed + rnd.nextFloat()) % 1f
        val y = h * (1.08f - p * 1.16f) // aşağıdan yuxarı
        val wobble = 6.dp.toPx() * sin(p * 4f * Math.PI.toFloat() + i)
        val alpha = (sin(p * Math.PI.toFloat()) * 0.75f).coerceIn(0f, 1f)
        drawCircle(
            color = if (i % 3 == 0) V2Brand.amber else V2Brand.mint,
            radius = sizePx,
            alpha = alpha,
            center = Offset(x0 + wobble, y),
        )
    }
}

/**
 * Dostluq qövsü — maskot duetini birləşdirən zümrüd-narıncı qövsün
 * işıq pulsasiyası (0→1→0): genişliyi və alfası nəfəs kimi dəyişir.
 */
private fun DrawScope.drawFriendshipGlow(pulse: Float) {
    val s = size.width.coerceAtMost(size.height)
    val glow = 0.55f + 0.45f * pulse
    drawArc(
        color = V2Brand.amber.copy(alpha = 0.55f * glow),
        startAngle = 200f, sweepAngle = 140f, useCenter = false,
        topLeft = Offset(s * 0.30f, s * 0.30f),
        size = Size(s * 0.40f, s * 0.40f),
        style = Stroke(width = s * (0.014f + 0.006f * pulse)),
    )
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
}
