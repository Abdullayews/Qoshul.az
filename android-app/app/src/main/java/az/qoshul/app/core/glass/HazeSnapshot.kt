package az.qoshul.app.core.glass

import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.HazeState
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable

/**
 * Loop 73 (2026-12-22, sahib direktivi: „hələ də UI tamamilə
 * yaxşılaşdırılmayıb, heç bir yerdə glassmorphism effekti düzgün işləmir.
 * https://chrisbanes.github.io/haze/latest ... blur yox, GLASS sistemi
 * öyrənməlisən, dairəviləşdirmə 24–28px ilə qalmalıdır, aradakı
 * marginlər həqiqətən hesablanmalıdır“).
 *
 * Kyant0/backdrop → chrisbanes/haze 2.3.0 köçürü. Arxitektura (sənəddən):
 *  - HazeState source-ları effect-lərə bağlayır: məzmun köklərində
 *    `.hazeSource(state)`, üst qatda isə `hazeGlass(input=Backdrop(state))`
 *    öz arxasındakı pikselləri refraksiyalı şüşəyə keçirir.
 *  - Glass = refraksiya (linz) + dərinlik bluru + Fresnel/ambient +
 *    spekulyar nurlar — iOS 27 Liquid Glass dili. Blur = sadə bulanıqlıq;
 *    GLASS fərqli optik sistemdir (sahib direktivinin dəqiqtə fərqi).
 *  - Android 12+: RuntimeShader native; aşağıda QORUNAN fallback
 *    (tint/alpha/forma + Android 12/12L hardware blur) — Robolectric
 *    testlərində fallback çəkilir, real cihazda native yol.
 *
 * App-altı HazeState burada CompositionLocal ilə təmin olunur
 * (sənəddəki „deep hierarchies“ pattern-i — HazeState-i çoxlu
 * composable-dan keçirmək əvəzinə).
 */
val LocalHazeState = staticCompositionLocalOf<HazeState> { HazeState() }

/** App-wide haze state (MainActivity-də bir dəfə remember edilir). */
@Composable
fun rememberQoshulHazeState(): HazeState = remember { HazeState() }
