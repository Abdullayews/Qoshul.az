package az.qoshul.app.features.map

import kotlinx.serialization.json.Json
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/*
 * ════════════════════════════════════════════════════════════════════
 * 0.96 — QARA MODUN TAM YENİ RƏNG SİSTEMİ: „DƏRİN GÖY“ (Deep Indigo)
 *
 * İstifadəçi direktivi (2026-12-11): „xəritənin qara modu üçün rəng
 * sistemini tamamilə kökdən dəyişdir“ — Loop 39-un bozumtul HSL
 * transformu (lift-spread-desat) TAMAMİLƏ LƏĞV edildi.
 *
 * YENİ SİSTEM — semantik rol palitrası:
 *  • Hər stil qatı (layer) İD-sinə görə SEMANTİK ROL alır (su, yol,
 *    torpaq, bina, sərhəd, mətn…) və rolun ÖZ palitrası tətbiq olunur —
 *    rənglər hesablanmır, DİZAYN OLUNUR (deterministik, test olunur);
 *  • ƏSAS: dərin indiqo-kömür (#12151D) — nə mat qara, nə bozumtul:
 *    gecə göyü tonu; su tünd şifer-yaşıl mavi; yollar MAVİ qatmanlı
 *    (minör → major → magistral açılır); mətn soyuq gümüş-göy;
 *  • Alfa saxlanılır (yarı-şəffaf qatlar toxunulmur — orijinal α yeni
 *    rəngə daşınır);
 *  • İfadələr (massivlər) və non-color dəyərlər skip — struktur toxunmaz.
 *
 * Safdır (String → String) — Loop 43+ testlərdə sübut olunur.
 * ════════════════════════════════════════════════════════════════════
 */
internal object DarkStyle {

    /** Semantik rollar — hər biri öz palitrasına sahib */
    internal enum class Role {
        LAND,        // torpaq/fon/örtü (landuse, landcover, park)
        WATER,       // su səthi, çay-arx
        ROAD_MINOR,  // küçələr, ikinci dərəcəli yollar
        ROAD_MAJOR,  // əsas yollar
        ROAD_HIGHWAY,// magistrallar
        BUILDING,    // binalar
        BOUNDARY,    // inzibati sərhədlər
        TEXT,        // etiketlər (text-color / text-halo-color)
        TRANSIT,    // nəqliyyat (bus, rail, aerodrom)
    }

    /** „Dərin Göy“ palitrası — rol → (gövdə, halo/mətn) */
    internal val PALETTE: Map<Role, String> = mapOf(
        Role.LAND to "#12151D",         // dərin indiqo-kömür əsas
        Role.WATER to "#0F1B26",        // tünd şifer-yaşıl
        Role.ROAD_MINOR to "#283042",   // qatman 1 — tünd indiqo-boz
        Role.ROAD_MAJOR to "#39445E",   // qatman 2 — orta göy-boz
        Role.ROAD_HIGHWAY to "#4E6088", // qatman 3 — parlaq indiqo
        Role.BUILDING to "#1A1F2C",     // binaya xas dərin ton
        Role.BOUNDARY to "#2E3A52",     // sərhəd — torpaqdan açıq
        Role.TEXT to "#C9D4E8",         // soyuq gümüş-göy mətn
        Role.TRANSIT to "#243252",      // nəqliyyat xətləri
    )

    /** Mətn halosu — etiket oxunaqlığı (tünd fon üstünə zəif halq) */
    internal const val TEXT_HALO = "#0B0E15"

    /** Layer id → semantik rol (ilk uyğunlaşan qalib; tanınmayan → null) */
    internal fun roleFor(layerId: String): Role? {
        val id = layerId.lowercase()
        return when {
            "label" in id || "text" in id || "place" in id ||
                "poi" in id || "symbol" in id -> Role.TEXT
            "waterway" in id || "water" in id -> Role.WATER
            "highway" in id || "motorway" in id || "trunk" in id -> Role.ROAD_HIGHWAY
            "major" in id || "primary" in id || "secondary" in id ||
                "road" in id || "street" in id ||
                "bridge" in id || "tunnel" in id -> Role.ROAD_MAJOR
            "path" in id || "pedestrian" in id || "footway" in id -> Role.ROAD_MINOR
            "building" in id -> Role.BUILDING
            "boundary" in id || "admin" in id -> Role.BOUNDARY
            "rail" in id || "transit" in id || "aeroway" in id ||
                "airport" in id -> Role.TRANSIT
            "landcover" in id || "landuse" in id || "park" in id ||
                "wood" in id || "grass" in id || "land" in id ||
                "background" in id || "cover" in id -> Role.LAND
            else -> null
        }
    }

    /**
     * Rolun bu paint açarı üçün rəngi. Açar semantic-fərqlidir:
     * mətn halosu (text-halo-*) öz tünd dəyərini alır, qalanı gövdə.
     */
    internal fun paletteFor(role: Role, paintKey: String): String =
        if (role == Role.TEXT && "halo" in paintKey) TEXT_HALO
        else PALETTE.getValue(role)

    private val HEX6 = Regex("^#([0-9a-fA-F]{6})$")
    private val HEX8 = Regex("^#([0-9a-fA-F]{6})([0-9a-fA-F]{2})$")
    private val RGBA = Regex(
        "^rgba?\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*(?:,\\s*([0-9.]+)\\s*)?\\)$",
    )

    /** Rəng sətiridirmi? (yalnız bunlara tətbiq olunur) */
    fun looksLikeColor(s: String): Boolean =
        HEX6.matches(s) || HEX8.matches(s) || RGBA.matches(s)

    /** Orijinal α-nı yeni palitra rənginə daşı (α=1 → qısa #rrggbb) */
    internal fun withAlpha(hex: String, alpha: Float?): String {
        val r = hex.substring(1, 3).toInt(16)
        val g = hex.substring(3, 5).toInt(16)
        val b = hex.substring(5, 7).toInt(16)
        return if (alpha == null || alpha >= 0.999f) {
            String.format(Locale.US, "#%02X%02X%02X", r, g, b)
        } else {
            String.format(Locale.US, "rgba(%d,%d,%d,%.2f)", r, g, b, alpha)
        }
    }

    /**
     * Tam stilin yenidən rənglənməsi: layers[].paint içindəki rəng-formatlı
     * sahələr rol palitrası ilə əvəz olunur (alfa qorunur); ifadə massivləri
     * və non-color dəyərlər toxunulmaz. Rolu tanınmayan qat dəyişməz qalır
     * (mənbə stil öz strukturu ilə).
     */
    fun grayify(styleJson: String): String = runCatching {
        val root = Json.parseToJsonElement(styleJson) as? JsonObject ?: return styleJson
        val layers = root["layers"] as? JsonArray ?: return styleJson
        val newLayers = layers.map { el ->
            val layer = el as? JsonObject ?: return@map el
            val paint = layer["paint"] as? JsonObject ?: return@map layer
            val role = roleFor(layer["id"]?.let { (it as? JsonPrimitive)?.content } ?: "")
                ?: return@map layer
            val newPaint = JsonObject(
                paint.mapValues { (k, v) ->
                    val p = v as? JsonPrimitive ?: return@mapValues v
                    val s = p.contentOrNull ?: return@mapValues v
                    if (!looksLikeColor(s)) return@mapValues v
                    JsonPrimitive(withAlpha(paletteFor(role, k), alphaOf(s)))
                },
            )
            JsonObject(layer.toMutableMap() + ("paint" to newPaint))
        }
        JsonObject(root.toMutableMap() + ("layers" to JsonArray(newLayers))).toString()
    }.getOrDefault(styleJson)

    /** Rəng sətrindən α (yoxdursa null = 1) */
    private fun alphaOf(s: String): Float? {
        HEX8.matchEntire(s)?.let { return it.groupValues[2].toInt(16) / 255f }
        RGBA.matchEntire(s)?.let {
            return it.groupValues[4].ifEmpty { "1" }.toFloatOrNull()?.coerceIn(0f, 1f)
        }
        return null
    }
}
