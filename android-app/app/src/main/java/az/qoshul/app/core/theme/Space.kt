package az.qoshul.app.core.theme

import androidx.compose.ui.unit.dp

/**
 * Loop 73 — 4dp GRID SPACING SİSTEMİ (sahib direktivi: „aradakı marginlər
 * həqiqətən hesablanmalıdır; textlər və bloklar arası marginlər düzgün deyil“).
 *
 * Bütün layout-lar 4dp multiple-ları üzərindən qurulur (Material metrikası
 * ilə uyğun: 4/8/12/16/20/24/32/48). Köhnə kod 3/5/6/7/9/10/11/13/15/17/18/
 * 21/22/25/26 dp kimi grid-dən kənar qiymətlər daşıyırdı — vizual ritm
 * pozulurdu. Bu tokenlər tədrici miqrasiya üçün girişdir: şərtlənmə
 * qrafikası (4dp-ə yuvarlaqlaşdır) funksiyası [of] ilə təmin olunur.
 */
object Space {
    /** Element içi mikro boşluq (ikon-mətn arası). */
    val sp1 = 4.dp
    /** Sıx element qrupu daxili (çip padding). */
    val sp2 = 8.dp
    /** Elementlər arası kiçik fasilə (kart içi bloklar). */
    val sp3 = 12.dp
    /** Kart padding-i (standart məzmun kartı). */
    val sp4 = 16.dp
    /** Bölmələr arası fasilə / kart padding-i (geniş məzmun). */
    val sp5 = 20.dp
    /** Kartlar arası fasilə (siyahılarda). */
    val sp6 = 24.dp
    /** Ekran kənar padding-i (horizontal). */
    val screenH = 20.dp
    /** Siyahı başı/sonu boşluğu. */
    val listEdge = 24.dp

    /** İstənilən dp dəyərini 4dp grid-ə yuvarlaqlaşdırır. */
    fun of(dp: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp =
        (kotlin.math.round(dp.value / 4f) * 4f).dp
}
