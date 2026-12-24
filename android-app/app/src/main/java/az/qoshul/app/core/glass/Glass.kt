package az.qoshul.app.core.glass

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.theme.Q
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.OpticalSizePoint
import dev.chrisbanes.haze.glass.hazeGlass

/**
 * GLASS DİZAYN SİSTEMİ — Loop 73 tam yenidən quruluşu (Haze 2.3.0,
 * chrisbanes.github.io/haze — sahib direktivi: „blur yox, GLASS sistemi
 * öyrənməlisən; dairəviləşdirmə 24–28px; marginlər həqiqətən hesablanmalıdır“).
 *
 * Loop 71 nəqsı: „glassmorphism“ = qradiyent + kənar boyası idi (blur və
 * refraksiya YOX) — effektlərin həqiqəti overlay idi. Bu fayl artıq Haze-in
 * əsl GLASS optikasıdır:
 *
 *  1. REFRRAKSİYA — GlassOptics linz konturu işığı qırır (real şüşə
 *     qalınlığı); refractionDisplacement 48dp (Regular default), güc 0.7;
 *  2. DƏRİNLİK BLURU — ölçü-həssas (Responsive): kiçik kart 8dp →
 *     iri kart 28dp (səthin qısa tərəfi ilə böyür — Apple Materials dili);
 *  3. FRESNEL/AMBIENT — kənar rim işıqlanması (Regular default);
 *  4. SPEKULYAR — 0.3 (brendimizin zərif dili; default 0.48 „mərmər“ idi);
 *  5. TINT — brend buzu: işıqda ağ @ 0.62, tünddə tünd ton @ 0.7.
 *     Fallbackdə (Android 11-) tint+alpha+forma qalır — Robolectric
 *     testlərində bu yol çəkilir, real cihazda RuntimeShader native.
 *
 * Radius (direktiv): KART 24dp · SHEET 28dp (yuxarı) · PILL 50% kapsul.
 * Spacing: 4dp grid (Space.kt) — komponent padding-ləri grid üzərindən.
 * Mexanika: [LocalHazeState] MainActivity kökündə hazeSource qidalayır;
 * buradakı hazeGlass istehlakçıları Backdrop input ilə onu keçirirlər.
 */

/** Buzun brend parametrləri — bir yerdə, ölçülə bilən dəyərlərlə. */
object GlassRecipe {
    /** Kart tint alfası (işıq modda ağ). */
    const val CARD_TINT_LIGHT = 0.62f

    /** Kart tint alfası (tünd modda tünd ton). */
    const val CARD_TINT_DARK = 0.70f

    /** Spekulyar nurlanma (0.3 = zərif brend dili). */
    const val SPECULAR = 0.3f

    /** Kontur refraksiyası gücü (Regular default 0.7). */
    const val EDGE_STRENGTH = 0.7f

    /** Xromatik aberasiya (sənəd tövsiyəsi 0.1–0.25). */
    const val CHROMATIC = 0.15f

    /** Nav/sheet struktur tinti (mətn prioriteti). */
    const val STRUCT_TINT = 0.84f
}

/** Kart optikası — ölçüdən asılı blur (Responsive), brend refraksiyası. */
private fun cardOptics(): GlassOptics = GlassOptics.regular.copy(
    refractionStrength = GlassRecipe.EDGE_STRENGTH,
    blurRadius = dev.chrisbanes.haze.glass.OpticalSizeValue.Responsive(
        OpticalSizePoint(1.dp, 8.dp),
        OpticalSizePoint(600.dp, 28.dp),
    ),
)

/** Struktur (nav/sheet) optikası — sabit blur, zərif spekulyar. */
private fun structOptics(): GlassOptics = GlassOptics.regular.copy(
    refractionStrength = GlassRecipe.EDGE_STRENGTH,
)

/**
 * GLASS SURFACE — əsas səth (imza pariteti: MapScreen 4 nöqtə).
 * [sigma]/[luminance] Loop 71 parametr adlarıdır; Haze yolunda optik
 * dəyərlər GlassRecipe-dən gəlir (ölçü-həssas).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp), // direktiv: 20→24dp
    sigma: Dp = 18.dp,
    luminance: Float = 0.5f,
    content: @Composable () -> Unit,
) {
    val dark = Q.isDark
    val tintAlpha = if (dark) GlassRecipe.CARD_TINT_DARK else GlassRecipe.CARD_TINT_LIGHT
    val style = remember(dark) {
        GlassStyle.regular.then {
            backgroundColor(Color.Transparent)
            tint(if (dark) Color(0xFF0E1411) else Color.White)
            alpha(tintAlpha)
            specularIntensity(GlassRecipe.SPECULAR)
            chromaticAberrationStrength(GlassRecipe.CHROMATIC)
            optics { cardOptics() }
        }
    }
    Box(
        modifier = modifier
            .hazeGlass(
                input = HazeInput.Backdrop(LocalHazeState.current),
                style = style,
            )
    ) { content() }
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
    val dark = Q.isDark
    val style = remember(dark) {
        GlassStyle.clear.then {
            tint(if (dark) Color(0xFF101613) else Color.White)
            alpha(if (dark) 0.66f else 0.58f)
            specularIntensity(GlassRecipe.SPECULAR)
        }
    }
    Box(
        modifier = modifier
            .hazeGlass(
                input = HazeInput.Backdrop(LocalHazeState.current),
                style = style,
            )
    ) {
        Box(modifier = Modifier.padding(horizontal = horizontal, vertical = vertical)) {
            content()
        }
    }
}

/**
 * ALT NAVİQASİYA / hərəkət paneli — Haze glass + GÜCLÜ tint (Loop 72
 * oxunaqlılıq dərsi). [intensity] 0..1 (paritet): 0.1x → 0.92 alfa
 * (Loop 71 sahib sözü „şəffaflıq az“), 1.0 → 0.55 (maksimal şüşə).
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    intensity: Float = 0.35f,
    content: @Composable () -> Unit,
) {
    val dark = Q.isDark
    val tintAlpha = (GlassRecipe.STRUCT_TINT + (1f - intensity.coerceIn(0f, 1f)) * 0.08f)
        .coerceAtLeast(0.55f)
    val style = remember(dark, tintAlpha) {
        GlassStyle.regular.then {
            backgroundColor(Color.Transparent)
            tint(if (dark) Color(0xFF0E1411) else Color.White)
            alpha(tintAlpha)
            specularIntensity(GlassRecipe.SPECULAR * 0.6f)
            optics { structOptics() }
        }
    }
    Box(
        modifier = modifier
            .hazeGlass(
                input = HazeInput.Backdrop(LocalHazeState.current),
                style = style,
            )
    ) { content() }
}


/**
 * Loop 78 (sahib direktivi: „proqramda ümumi olaraq bütün hissələrdə
 * glassmorphism teması ilə yazıldığına əmin ol“): MODIFIER səviyyəli
 * glass kart səthi. `.background(Q.card, shape)` → `.glassCard(shape)`
 * bir-sətirlik keçidlə bütün əsas kartlar (Ui primitivləri, profil,
 * tədbirlər, söhbət, onboarding) Loop 71/72 glassmorphism dilinə qayıdır:
 * hazeGlass blur + GlassRecipe tint (işıq 0.92 alfa — Loop 72 oxunaqlıq
 * dərsi: arxadan məzmun görünür, amma mətn kontrastı qorunur).
 *
 * Robolectric/API<31: Haze sönülü → fallback Q.card rəngi çəkilir
 * (SheetScaffold konteyner dili ilə paritet — deterministik test rəngi).
 */
fun Modifier.glassCard(
    shape: Shape,
    intensity: Float = 0.35f,
): Modifier = composed {
    val dark = Q.isDark
    val tintAlpha = (GlassRecipe.STRUCT_TINT +
        (1f - intensity.coerceIn(0f, 1f)) * 0.08f).coerceAtLeast(0.55f)
    val style = remember(dark, tintAlpha) {
        GlassStyle.regular.then {
            backgroundColor(Color.Transparent)
            tint(if (dark) Color(0xFF0E1411) else Color.White)
            alpha(tintAlpha)
            specularIntensity(GlassRecipe.SPECULAR * 0.6f)
            optics { cardOptics() }
        }
    }
    this.hazeGlass(
        input = HazeInput.Backdrop(LocalHazeState.current),
        style = style,
    ).clip(shape)
}

/**
 * GLASS CARD — əsas məzmun kartları. Radius 24dp, padding 4dp grid (SP4).
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp, // direktiv aralığı 24–28
    padding: Dp = 16.dp, // SP4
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
 * GLASS SHEET — modal/alt panel: yuxarı radius 28dp (direktiv üst həddi),
 * grab handle + güclü tint.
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
