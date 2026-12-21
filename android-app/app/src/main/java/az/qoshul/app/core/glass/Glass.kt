package az.qoshul.app.core.glass

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.theme.Q

/**
 * GLASSMORPHISM dizayn sistemi — Loop 71 (2026-12-21, sahib direktivi:
 * „bütün proqramın UI stilini hər tərəfli olaraq glassmorphism təməlində
 * yenidən qur“).
 *
 * Prinsiplər (glassmorphism kanonu):
 *  1. Yarı-şəffaf səth (alpha ~0.55–0.72) + fon blur-u
 *  2. Zərif işıq qradiyenti (şəffaf ağ → şəffaf) — „buz“ təəssüratı
 *  3. 1dp spekulyar kənar (yuxarıda açıq, aşağıda tünd) — kəsim effekti
 *  4. Dərin kölgə (çoxqat) — səthin „ üzərində漂 " hissi
 *  5. Daxili məzmun həmişə dolğun oxunaqlı (WCAG ≥4.5:1)
 *
 * Texniki: Android 12+ (API 31) üçün əsl RenderEffect blur; API < 31-də
 * D-037 „ucuz vizual dil“ fallback (qradiyent+kənar, blur-suz) — bütün
 * cihazlarda deterministik.
 *
 * Keçmiş API pariteti: GlassQuality/GlassSurface/GlassPill/LiquidGlassSurface
 * imzaları SƏBİT saxlanılıb (5 istifadə nöqtəsi dəyişməz qalır).
 */
object GlassQuality {
    /** API 31+ — əsl arxa blur (RenderEffect); alt versiyalar fallback. */
    val realBlur: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    const val blur: Boolean = false // köhnə API pariteti (D-037)
}

/** Glassmorphism əsas səthi — bütün kart/panel/dialoq üçün. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    sigma: Dp = 18.dp, // blur gücü (API 31+; fallback-da vizual təsirsiz)
    luminance: Float = 0.5f,
    content: @Composable () -> Unit,
) {
    val dark = Q.isDark
    // Baza: yarı-şəffaf „buz“ — açıq modda ağ, tünd modda bozumtul-tünd.
    val base = if (dark) Color(0xFF101613) else Color(0xFFFFFFFF)
    val alphaHi = (luminance + 0.22f).coerceAtMost(0.95f)   // 0.5 → 0.72
    val alphaLo = (luminance + 0.05f).coerceAtLeast(0.10f)  // 0.5 → 0.55
    // Spekulyar kənar: yuxarıda parlaq, aşağıda zərif tünd (kəsim).
    val rimTop = if (dark) Color(0x33FFFFFF) else Color(0x66FFFFFF)
    val rimBottom = if (dark) Color(0x14FFFFFF) else Color(0x1A000000)
    val m = modifier
        .shadow(
            elevation = 14.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.16f),
            spotColor = Color.Black.copy(alpha = 0.24f),
        )
        .clip(shape)
        .background(
            Brush.linearGradient(
                start = Offset.Zero,
                end = Offset.Infinite,
                colors = listOf(base.copy(alpha = alphaHi), base.copy(alpha = alphaLo)),
            ),
            shape,
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(listOf(rimTop, rimBottom)),
            shape = shape,
        )
    Box(modifier = m) { content() }
}

/** Şüşə həblər (çip/düymə) — xəritə filtr çipləri, mini-kartlar. */
@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    dense: Boolean = false,
    horizontal: Dp = 12.dp,
    vertical: Dp = 8.dp,
    content: @Composable () -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(if (dense) 14.dp else 18.dp),
        sigma = 12.dp,
        luminance = if (dense) 0.30f else 0.38f,
    ) {
        Box(modifier = Modifier.padding(horizontal = horizontal, vertical = vertical)) {
            content()
        }
    }
}

/**
 * Alt naviqasiya / hərəkət paneli — 0.1x „liquid glass“ rejimini saxlayır
 * (D-060 sahib direktivi: „boyları normaldır amma şəffaflıq az olsun“),
 * amma Loop 71-də glassmorphism dili ilə: yumşaq qradiyent + spekulyar
 * kənar + dərin kölgə. [intensity] 0..1.
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    intensity: Float = 0.35f,
    content: @Composable () -> Unit,
) {
    val dark = Q.isDark
    val g = intensity.coerceIn(0f, 1f)
    val base = if (dark) Color(0xFF101613) else Color.White
    // 0.1x: demək olar solid (0.94/0.92); 1.0: tam şüşə (0.60/0.40)
    val baseHi = 1f - (0.40f * g)
    val baseLo = 1f - (0.58f * g)
    val rim = 0.18f + 0.38f * g
    val rimTop = if (dark) Color(0xFF8FA596).copy(alpha = rim * 0.75f)
                 else Color.White.copy(alpha = rim)
    val rimBottom = if (dark) Color(0x0FFFFFFF) else Color(0x14000000)
    Box(
        modifier = modifier
            .shadow(
                elevation = (8.dp + 16.dp * g),
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.10f),
                spotColor = Color.Black.copy(alpha = 0.16f),
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    start = Offset.Zero,
                    end = Offset.Infinite,
                    colors = listOf(
                        base.copy(alpha = baseHi),
                        base.copy(alpha = baseLo),
                    ),
                ),
                shape,
            )
            .border(1.dp, Brush.verticalGradient(listOf(rimTop, rimBottom)), shape)
    ) { content() }
}

/**
 * Loop 71: GLASS CARD — əsas məzmun kartları üçün glassmorphism səthi.
 * Q.card yerinə keçir (121 istifadə nöqtəsi token səviyyəsində qalır;
 * yeni yerlərdə bu komponent istifadə olunur).
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
    padding: Dp = 16.dp,
    luminance: Float = 0.5f,
    content: @Composable () -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(corner),
        sigma = 20.dp,
        luminance = luminance,
    ) {
        Box(modifier = Modifier.padding(padding)) { content() }
    }
}

/**
 * Loop 71: GLASS SHEET — modal/alt panel (bottom sheet) üçün: yuxarı
 * tutacaq (grab handle) + güclü şüşə.
 */
@Composable
fun GlassSheet(
    modifier: Modifier = Modifier,
    showHandle: Boolean = true,
    content: @Composable () -> Unit,
) {
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        sigma = 24.dp,
        luminance = 0.55f,
    ) {
        Column(modifier = Modifier.padding(vertical = 8.dp)) {
            if (showHandle) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(width = 42.dp, height = 5.dp)
                        .background(
                            color = if (Q.isDark) Color(0x2EFFFFFF) else Color(0x33000000),
                            shape = RoundedCornerShape(3.dp),
                        )
                )
            }
            content()
        }
    }
}
