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

    // ═══════════════════════════════════════════════════════════════════
    // Loop 38: QARA XƏRİTƏ PALİTRASI → Loop 39 REVİZYA (sahib direktivi:
    // „xəritəni tam mat qara edibsən, bunu nəzərdə tutmamışdım — tünd
    // rəng olmalıd idi, BOZUMTUL bir rəng“): dəst MAT QARADAN orta-
    // bozumtul-tündə keçirildi — neutral-boz ailə, yollar torpaqdan bir
    // dərəcə açıq (ayrım görünür), su/yaşıllıq soyuq-boz tonlarda.
    // OpenFreeMap dark stili də EYNİ dillə çevrilir (DarkStyle.grayify —
    // işıqlılıq qalxır+sıxılır, doyma azalır). Kontrast (WCAG 1.4.11
    // ≥ 3:1) qara dəst üçün də PaletteContrastTest-də sübutlu.
    // ═══════════════════════════════════════════════════════════════════

    /** Torpaq / fon — bozumtul tünd (mat qara DEYİL — Loop 39) */
    const val DARK_LAND = 0xFF23262B.toInt()

    /** Yol şəbəkəsi — lokal küçələr (bir dərəcə açıq boz — ayrım görünür) */
    const val DARK_ROAD_LOCAL = 0xFF3A3E45.toInt()

    /** Arterial yollar + kontur */
    const val DARK_ROAD_ARTERIAL = 0xFF454A52.toInt()
    const val DARK_ROAD_ARTERIAL_STROKE = 0xFF7C848E.toInt()

    /** Magistrallar + kontur (imza rəng açıq saxlanılır) */
    const val DARK_ROAD_HIGHWAY = 0xFF565B64.toInt()
    const val DARK_ROAD_HIGHWAY_STROKE = 0xFF9AA3AE.toInt()

    /** Su — tünd boz-göy */
    const val DARK_WATER = 0xFF1F2933.toInt()
    const val DARK_WATER_STROKE = 0xFF4A85A0.toInt()

    /** Yaşıllıq — tünd boz-yaşıl iki tonu + etiket */
    const val DARK_PARK = 0xFF26302B.toInt()
    const val DARK_NATURE = 0xFF232C27.toInt()
    const val DARK_PARK_LABEL = 0xFF9FD4AC.toInt()

    /** Binalar / POI — tünd boz */
    const val DARK_BUILDING = 0xFF2C2F34.toInt()
    const val DARK_POI = 0xFF2E3136.toInt()

    /** Etiketlər — açıq mətn + tünd halo */
    const val DARK_LABEL_FILL = 0xFFD9DEDA.toInt()
    const val DARK_LABEL_HALO = 0xFF101214.toInt()

    /**
     * Bir modun tam rəng dəsti — Google stil JSON-u üçün vahid daşıyıcı
     * (Loop 38: qara/ağ mod eyni qurucu kodla fərqli dəstlə çəkir).
     */
    data class Set(
        val land: Int,
        val roadLocal: Int,
        val roadArterial: Int,
        val roadArterialStroke: Int,
        val roadHighway: Int,
        val roadHighwayStroke: Int,
        val water: Int,
        val waterStroke: Int,
        val park: Int,
        val nature: Int,
        val parkLabel: Int,
        val building: Int,
        val poi: Int,
        val labelFill: Int,
        val labelHalo: Int,
    )

    /** AÇIQ mod dəsti (OSM Carto klassik — Açıq mod dəyişməz qalır). */
    val LIGHT_SET = Set(
        land = LAND, roadLocal = ROAD_LOCAL,
        roadArterial = ROAD_ARTERIAL, roadArterialStroke = ROAD_ARTERIAL_STROKE,
        roadHighway = ROAD_HIGHWAY, roadHighwayStroke = ROAD_HIGHWAY_STROKE,
        water = WATER, waterStroke = WATER_STROKE,
        park = PARK, nature = NATURE, parkLabel = PARK_LABEL,
        building = BUILDING, poi = POI,
        labelFill = LABEL_FILL, labelHalo = LABEL_HALO,
    )

    /** QARA mod dəsti (Loop 38 — dizayn qara modda xəritə də qaradır). */
    val DARK_SET = Set(
        land = DARK_LAND, roadLocal = DARK_ROAD_LOCAL,
        roadArterial = DARK_ROAD_ARTERIAL, roadArterialStroke = DARK_ROAD_ARTERIAL_STROKE,
        roadHighway = DARK_ROAD_HIGHWAY, roadHighwayStroke = DARK_ROAD_HIGHWAY_STROKE,
        water = DARK_WATER, waterStroke = DARK_WATER_STROKE,
        park = DARK_PARK, nature = DARK_NATURE, parkLabel = DARK_PARK_LABEL,
        building = DARK_BUILDING, poi = DARK_POI,
        labelFill = DARK_LABEL_FILL, labelHalo = DARK_LABEL_HALO,
    )

    /** Moda görə dəst — qara modda qara, açıqda OSM klassik. */
    fun forMode(isDark: Boolean): Set = if (isDark) DARK_SET else LIGHT_SET
}
