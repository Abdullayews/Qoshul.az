package az.qoshul.app.core.theme

/**
 * F.2 (D-170): XƏRİTƏ PALİTRASI — hər iki backend-in (MapLibre stil +
 * Google stil JSON) ortaq rəng sabitləri.
 *
 * D-187 (sahib direktivi: „openstreetmap üçün rəng temasından istifadə et,
 * əvvəl sənə deyilən promptlarda var idi, yoxdursa araşdır və rəngləri
 * dəyişdir“): OSM KLASsik (standard) rəng teması — openstreetmap.org
 * saytının standart Carto görünüşü. Mənbə rənglər (OSM Carto / openstreetmap-carto
 * GitHub style.mss, 2026 standart render):
 *   • torpaq (land) — #F2EFE9 (isti açıq bej)
 *   • su — #AAD3DF (pale mavi, sayt standartı)
 *   • yaşıllıq (park/landuse) — #C8FACC / #ADD19E (açıq yaşıl)
 *   • binalar — #E0DFDF (boz-bej)
 *   • magistral (motorway) — #E892A2 (çəhrayı-qırmızı — OSM imza rəngi)
 *   • trunk/primary — #FCD6A4 (balqabaq sarısı)
 *   • ikincil yollar — #FDBF6F / ağ
 *   • etiketlər — #333 tünd boz, ağ halo
 *
 * WCAG 1.4.11 (non-text ≥ 3:1) — PaletteContrastTest-də sübutlu. OSM
 * klassik rəngləri yumşaq kontrastlidır; ayrılma qaydası (≥3:1) KONTUR
 * və tünd etiket tonları ilə təmin olunur (aşağıdakı *_STROKE və
 * PARK_LABEL / WATER_STROKE dəyərləri test üçün ayrı saxlanılıb).
 */
object MapPalette {
    /** Torpaq / fon (landuse-base) — OSM #F2EFE9 isti bej */
    const val LAND = 0xFFF2EFE9.toInt()

    /** Yol şəbəkəsi — lokal küçələr (OSM: ağ #FFFFFF, konturla ayrılır) */
    const val ROAD_LOCAL = 0xFFFFFFFF.toInt()

    /** Arterial yollar (trunk/primary) — OSM balqabaq #FCD6A4 + tünd kontur */
    const val ROAD_ARTERIAL = 0xFFFCD6A4.toInt()
    const val ROAD_ARTERIAL_STROKE = 0xFF9A7435.toInt()

    /** Magistrallar (motorway) — OSM imza çəhrayı-qırmızı #E892A2 + kontur */
    const val ROAD_HIGHWAY = 0xFFE892A2.toInt()
    const val ROAD_HIGHWAY_STROKE = 0xFFB2596B.toInt()

    /** Su — OSM pale mavi #AAD3DF; STROKE — ayrılma üçün tünd ton (test) */
    const val WATER = 0xFFAAD3DF.toInt()
    const val WATER_STROKE = 0xFF4A85A0.toInt()

    /** Yaşıllıq — OSM açıq yaşıl (park #C8FACC landuse / #ADD19E təbii) */
    const val PARK = 0xFFC8FACC.toInt()
    const val NATURE = 0xFFADD19E.toInt()
    const val PARK_LABEL = 0xFF1E5E24.toInt()

    /** Binalar / insan qurğuları — OSM #E0DFDF */
    const val BUILDING = 0xFFE0DFDF.toInt()
    const val POI = 0xFFF7F7F5.toInt()

    /** Etiket mətni və halqa rəngi (OSM Carto: #333 + ağ halo) */
    const val LABEL_FILL = 0xFF333333.toInt()
    const val LABEL_HALO = 0xFFFFFFFF.toInt()
}
