package az.qoshul.app.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.theme.T

/**
 * D-209 (Loop 16, sahib direktivi): HÜQUQİ MƏTNLƏR — VAHİD MƏNBƏ.
 *
 * „Qeydiyyatda məxfilik siyasəti qutusu: şərtlərin qısa xülasəsi və
 * 'Daha ətraflı oxumaq üçün' linki olmalıdır“ — Ayarlar (Şərtlər və
 * məxfilik) və Onboarding (PermissionsStep consent) HƏR İKİSİ bu
 * komponentdən istifadə edir (mətn bir yerdə saxlanılır — DRY).
 *
 * Məzmun: master-spec 4.3 (P0) — İstifadə Şərtləri, GDPR + AR qanunvericiliyi,
 * məkan məlumatlarının emalı, davranış qaydaları.
 */
@Composable
fun TermsContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        Text("İstifadə Şərtləri", style = T.bodyBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Qoshul.az sosial əlaqə platformasıdır. Hesab yaradaraq " +
                "18+ olduğunuzu, profil məlumatlarının dəqiq olduğunu və " +
                "tətbiqin icazə verdiyi fəaliyyətlər üçün məsuliyyəti " +
                "öz üzərinizə götürürsünüz. Platforma yalnız tanışlıq və " +
                "birgə fəaliyyət məqsədilə istifadə oluna bilər; ticarət, " +
                "reklam və saxta profil fəaliyyəti qadağandır. " +
                "İhlal halında hesab məhdudlaşdırıla bilər.",
            style = T.bodyXs.copy(lineHeight = 16.sp),
        )
        Spacer(Modifier.height(12.dp))
        Text("Məxfilik (GDPR və AR qanunvericiliyi)", style = T.bodyBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Şəxsi məlumatlarınız (ad, e-poçt, şəhər, maraqlar) yalnız " +
                "platformanın əsas funksiyaları üçün işlənir və üçüncü " +
                "tərəflərlə bölüşülmür. Azərbaycan Respublikasının " +
                "\u201CŞəxsi məlumatlar haqqında\u201D Qanunu və GDPR Article 5 " +
                "(qanunilik, minimallaşdırma, dəqiqlik, saxlama məhdudiyyəti) " +
                "prinsiplərinə uyğun işlənir. Hesabınızı sildikdə məlumatlarınız " +
                "30 gün ərzində tam silinir. Məlumat surəti üçün: support@qoshul.com.",
            style = T.bodyXs.copy(lineHeight = 16.sp),
        )
        Spacer(Modifier.height(12.dp))
        Text("Məkan məlumatlarının emalı", style = T.bodyBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Xəritə funksiyası üçün təxmini mövqeniz işlənir. Mövqe " +
                "məlumatı yalnız tədbir yaxınlıq filtri və iştirak " +
                "doğrulaması üçün istifadə olunur; dəqiq ünvan heç vaxt " +
                "başqa istifadəçiyə göstərilmir. İstənilən vaxt " +
                "\u201CXəritədə görünmə\u201D tənzimindən bağlaya bilərsiniz.",
            style = T.bodyXs.copy(lineHeight = 16.sp),
        )
        Spacer(Modifier.height(12.dp))
        Text("İctimai tədbirlərdə davranış qaydaları", style = T.bodyBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Tədbirlərdə hörmətli davranış, razılaşdırılmamış fiziki " +
                "təmas və zorakılıq yasaqdır. Təşkilatçı tədbiri ləğv " +
                "və ya iştirakçını çıxara bilər. Təhlükəsizlik " +
                "məsləhətləri üçün \u201Cİlk görüş məsləhətləri\u201D bölməsinə baxın. " +
                "Narahatçılıq yaradan davranışı report edin — moderasiya " +
                "komandası 24 saat ərzində baxır.",
            style = T.bodyXs.copy(lineHeight = 16.sp),
        )
        Spacer(Modifier.height(12.dp))
        // Loop 22 (Faza I, sahib direktivi): MƏSULİYYƏT İMTİNASI BƏNDİ —
        // sözbəsöz tələb olunan mətn, şərtlər pop-up-ında mütləq var.
        Text("Məsuliyyət imtinası", style = T.bodyBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Platforma daxilində təşkil olunan tədbirlərdə iştirakçılar " +
                "arasında baş verə biləcək hər hansı insidentə, fiziki və " +
                "ya mənəvi zərərə, o cümlədən münaqişələrə görə Qoşul.az " +
                "platforması heç bir hüquqi və ya maddi məsuliyyət daşımır. " +
                "Tədbirlər iştirakçıların öz təşəbbüsü ilə qurulur; " +
                "görüşlərdə təhlükəsizlik qaydalarına əməl edin, şübhəli " +
                "halda təşkilatçı və moderasiya komandasına müraciət edin.",
            style = T.bodyXs.copy(lineHeight = 16.sp),
        )
    }
}

/**
 * D-209: qeydiyyat/Ayarlar üçün QISA XÜLASƏ — consent checkbox yaxınlığında
 * göstərilən 3-4 sətirlik icmal (tam mətn „Daha ətraflı oxu“ dialoqunda).
 */
fun termsSummaryLines(): List<String> = listOf(
    "18+ yaş tələbi — hesab yaradaraq təsdiqləyirsiniz.",
    "Şəxsi məlumatlar yalnız platformanın işləməsi üçün emal olunur, üçüncü tərəflərə verilmir (GDPR + AR qanunu).",
    "Təxmini mövqe yalnız yaxınlıq funksiyaları üçün işlənir; dəqiq ünvan heç vaxt başqalarına göstərilmir.",
    "Hesabı sildikdə məlumatlar 30 gün ərzində tam silinir.",
)
