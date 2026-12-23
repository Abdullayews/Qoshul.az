package az.qoshul.app.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * §9.5 (Green Campus spec): UI dili — Azərbaycan / Русский / English.
 * Seçim Ayarlar → Dil-dən edilir; hesabda (save_prefs.p_ui_lang) saxlanılır.
 * Bu buraxılışda ilk təbəqə (Ayarlar bölmə başlıqları + ümumi sətirlər)
 * çevrilir; AZ tam dəstəklənir. Qalan ekranlar AZ qalır — təbəqəli yayılma
 * növbəti buraxılışlarda tamamlanır (bütün sətirlər mənbədə AZ-sabitdir;
 * tam RU/EN örtüyü üçün ayrıca i18n çıxarış mərhələsi lazımdır).
 * Heç bir ekranda dil QARIŞMIR: çevrilməmiş sətir AZ qalır, AZ dili tamdır.
 */
object L10n {
    var lang: String by mutableStateOf("az")

    fun t(az: String, ru: String, en: String): String = when (lang) {
        "ru" -> ru
        "en" -> en
        else -> az
    }
}
