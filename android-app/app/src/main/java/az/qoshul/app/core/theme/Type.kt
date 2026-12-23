package az.qoshul.app.core.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * T tipografiya tokenləri — Flutter `T` sinifinin portu (D-035 mobil şkalası).
 *
 * Loop 72 (2026-12-21, sahib direktivi: „inter yox, daha yaxşı font seç“):
 * VAHİD FONT — **Onest** (Google Fonts, SIL OFL 1.1; RFN yoxdur).
 * Onest = İnterin müasir davamçısı — daha yumşaq, yuvarlaq formalarla,
 * geniş aperturalı (açılan) hərflər: uzun oxunuş seanslarında göz
 * yorulmur; fintech/mobil-bank estetikası. 5 statik çəki (400–800),
 * 100–900 çəki oxu (VF) + 599 qlif. AZ ə ğ ş ı İ ₼ + Kiril + ✓ ← → ↑
 • … − × ÷ TAM; ★ ● ∙ qlifləri DejaVu Sans-dan (OFL) patch-lənib.
 * Subset-lər scripts/subset_fonts.py ilə generasiya olunub (RANGES
 * pariteti). FAYL ADLARI açılışda saxlanılıb (opensans_*.ttf) — R.font
 * istinadları dəyişməz; fayl məzmunu Onest subsetidir.
 * docs/font-licenses.md yenilənəcək.
 *
 * Ölçü tokenləri dəyişməz (QAYDA U1).
 */
// HIG: platform system font (Android: Roboto). SF Pro may not be bundled.
// The name is kept so that existing imports do not change.
val Onest: FontFamily = FontFamily.Default

object T {
    // Loop 75 — APPLE HIG TİPOQRAFİYA ŞKALASI (sahib direktivi 2026-12-22:
    // „UI-nu tam Apple sistem dizaynına uyğun yenidən yarat; open-source
    // kod nümunəsindən təsdiqlə“). Mənbə: compose-cupertino
    // (Apache-2.0, github.com/alexzhirkevich/compose-cupertino) Typography.kt
    // — iOS HIG Text Scale-in birebir portu:
    //   largeTitle 34/41 · title1 28/34 · title2 22/28 · title3 20/25 ·
    //   headline 17/22 · body 17/22 · callout 16/21 · subhead 15/20 ·
    //   footnote 13/18 · caption1 12/16 · caption2 11/13.
    // Köhnə Qoshul ölçüləri (27/24/19/13.5...) Flutter miqyası idi — HIG-də
    // mətn böyükdür, amma sıx kartlar üçün compact törəmələr saxlanılır.
    val hero = TextStyle(fontFamily = Onest, fontSize = 34.sp, fontWeight = FontWeight.W700, lineHeight = 41.sp)
    val h1 = TextStyle(fontFamily = Onest, fontSize = 28.sp, fontWeight = FontWeight.W700, lineHeight = 34.sp)
    val h2 = TextStyle(fontFamily = Onest, fontSize = 22.sp, fontWeight = FontWeight.W700, lineHeight = 28.sp)
    val h3 = TextStyle(fontFamily = Onest, fontSize = 17.sp, fontWeight = FontWeight.W600, lineHeight = 22.sp)
    // HIG callout 16/21 (eventTitle), subhead 15/20 W600 (personName)
    val eventTitle = TextStyle(fontFamily = Onest, fontSize = 16.sp, fontWeight = FontWeight.W700, lineHeight = 21.sp)
    val personName = TextStyle(fontFamily = Onest, fontSize = 15.sp, fontWeight = FontWeight.W600, lineHeight = 20.sp)
    // D-118: rəng daşıyan stillər GETTER-prop-dur — TextStyle bir dəfəlik
    // donmasın; Q.apply (dizayn seçimi) dəyəşəndə hər oxunuş təzə rəng qaytarır.
    val subtitle: TextStyle
        get() = TextStyle(fontFamily = Onest, fontSize = 13.sp, fontWeight = FontWeight.W400, lineHeight = 18.sp, color = Q.mutedFg)
    // HIG: body 17/22, subhead 15/20 (bodySm = subhead rolunda)
    val body = TextStyle(fontFamily = Onest, fontSize = 17.sp, lineHeight = 22.sp)
    val bodySm = TextStyle(fontFamily = Onest, fontSize = 15.sp, lineHeight = 20.sp)
    // HIG: caption1 12/16, caption2 11/13
    val meta: TextStyle
        get() = TextStyle(fontFamily = Onest, fontSize = 12.sp, lineHeight = 16.sp, color = Q.mutedFg)
    val metaSm: TextStyle
        get() = TextStyle(fontFamily = Onest, fontSize = 11.sp, lineHeight = 13.sp, color = Q.mutedFg)
    val category: TextStyle
        get() = TextStyle(fontFamily = Onest, fontSize = 10.5.sp, fontWeight = FontWeight.W700, color = Q.primaryText)
    val chip: TextStyle
        get() = TextStyle(fontFamily = Onest, fontSize = 13.sp, fontWeight = FontWeight.W500, color = Q.mutedFg)
    val chipActive: TextStyle
        get() = TextStyle(fontFamily = Onest, fontSize = 13.sp, fontWeight = FontWeight.W600, color = Q.primaryFg)
    // D-058: 13sp/W600 → 15sp/W700 — reference app düymə etiketi (16px/600) miqyası
    val button = TextStyle(fontFamily = Onest, fontSize = 17.sp, fontWeight = FontWeight.W600)
    val label = TextStyle(fontFamily = Onest, fontSize = 12.sp, fontWeight = FontWeight.W600, fontFeatureSettings = "tnum")
    val input = TextStyle(fontFamily = Onest, fontSize = 17.sp, fontWeight = FontWeight.W400)
    // HIG title1 28 (stat — böyük rəqəmlər), statSm = title3 20
    val stat = TextStyle(fontFamily = Onest, fontSize = 28.sp, fontWeight = FontWeight.W700, fontFeatureSettings = "tnum")

    // U3.2 (UI-07): audit-in ən çox təkrarlanan inline kombinasiyaları üçün
    // tokenlər (141 inline TextStyle → T.*; ölçülər YALNIZ tokenlərdən — QAYDA U1).
    // Harmoniya qeydləri: 17→18 (titleLg), 14/14.5→15 (personName), 11→10.5/11.5.
    // HIG harmonizə: footnote 13/18 seriyası — bodyXs 12→13 (footnote),
    // chipXs 11.5→11 (caption2), bodyBold/Semi 13/22 (footnote-bold)
    val bodyXs = TextStyle(fontFamily = Onest, fontSize = 13.sp, lineHeight = 18.sp)            // W400
    val metaBold = TextStyle(fontFamily = Onest, fontSize = 12.sp, fontWeight = FontWeight.W700, lineHeight = 16.sp)
    val chipXs = TextStyle(fontFamily = Onest, fontSize = 11.sp, lineHeight = 13.sp)          // W400
    val bodySmBold = TextStyle(fontFamily = Onest, fontSize = 15.sp, fontWeight = FontWeight.W700, lineHeight = 20.sp)
    val bodySmSemi = TextStyle(fontFamily = Onest, fontSize = 15.sp, fontWeight = FontWeight.W600, lineHeight = 20.sp)
    val bodySmW = TextStyle(fontFamily = Onest, fontSize = 15.sp, fontWeight = FontWeight.W800, lineHeight = 20.sp)
    val bodyBold = TextStyle(fontFamily = Onest, fontSize = 13.sp, fontWeight = FontWeight.W700, lineHeight = 18.sp)
    val bodySemi = TextStyle(fontFamily = Onest, fontSize = 13.sp, fontWeight = FontWeight.W600, lineHeight = 18.sp)
    // HIG title3 20/25 (titleLg)
    val titleLg = TextStyle(fontFamily = Onest, fontSize = 20.sp, fontWeight = FontWeight.W700, lineHeight = 25.sp)
    val statSm = TextStyle(fontFamily = Onest, fontSize = 20.sp, fontWeight = FontWeight.W700, lineHeight = 25.sp, fontFeatureSettings = "tnum")
    /** Badge (UI-25): minimum oxunulmaz hədd 10.5sp — 8.5/9sp buraya harmonizə olunur. */
    val badge = TextStyle(fontFamily = Onest, fontSize = 10.5.sp, fontWeight = FontWeight.W800, lineHeight = 15.sp)

    /** Şüşə üzərində mətn (glass.dart glassText portu). */
    fun glassText(
        size: Int = 11,
        w: FontWeight = FontWeight.W700,
        color: androidx.compose.ui.graphics.Color = Q.foreground,
    ) = TextStyle(fontFamily = Onest, fontSize = size.sp, fontWeight = w, lineHeight = (size * 1.4).sp, color = color)

    /** U3.2 (UI-07): brand elementləri (Logo) — parametrləşdirilmiş ölçü.
     *  Yalnız brand/wordmark üçün; mətn ölçüləri sabit tokenlərdən gəlməlidir. */
    fun brand(size: Double, color: androidx.compose.ui.graphics.Color = Q.foreground) =
        TextStyle(fontFamily = Onest, fontSize = size.sp, fontWeight = FontWeight.W800, color = color)
}

/** Material3 Typography — Material komponent default-ları T ilə əvəz olunur. */
fun qoshulTypography(): Typography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = Onest),
        displayMedium = base.displayMedium.copy(fontFamily = Onest),
        displaySmall = base.displaySmall.copy(fontFamily = Onest),
        headlineLarge = T.h1,
        headlineMedium = T.h2,
        headlineSmall = T.h2,
        titleLarge = T.h2,
        titleMedium = T.h3,
        titleSmall = T.button,
        bodyLarge = T.body,
        bodyMedium = T.bodySm,
        bodySmall = T.meta,
        labelLarge = T.button,
        labelMedium = T.label,
        labelSmall = T.metaSm,
    )
}
