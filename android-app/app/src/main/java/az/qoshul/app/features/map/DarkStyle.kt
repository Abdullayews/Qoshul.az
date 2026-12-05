package az.qoshul.app.features.map

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * ════════════════════════════════════════════════════════════════════
 * Loop 39 — DARK STİL „BOZUMTUL TÜND“ TRANSFORMU
 *
 * Sahib direktivi (2026-12-05): „xəritəni tam mat qara edibsən, bunu
 * nəzərdə tutmamışdım, tünd rəng olmalıd idi, bozumtul bir rəng“.
 *
 * OpenFreeMap „dark“ stili mat-qara tona yaxındır (#0e0e0e torpaq).
 * Bu transform stil JSON-unu (yalnız PAINT rənglərini) qaydaya salır:
 *  • İŞIQLILIQ QALDIRILIR və sıxılır: L' = 0.16 + 0.75·L — mat qara
 *    (L≈0.05) orta-bozumtul tündə (L≈0.20, ~#333) keçir; açıq elementlər
 *    (yollar, L≈0.16-0.30) nisbi sıralarını QORUYARAQ qalxır → yollar
 *    torpaqdan ayrıq görünməyə davam edir (flattening YOX);
 *  • DOYMA azalır: S' = S × 0.55 → rənglər bozumtul dilə yumşalır
 *    („bozumtul bir rəng“ — saf qara da, kəskin rəng də yox);
 *  • alfa dəyərləri dəyişməz qalır (yarı-şəffaf qatlar toxunulmur).
 *
 * Yalnız sətir-formatlı rənglər (#rrggbb[aa] / rgb()/rgba()) çevrilir;
 * ifadələr (massivlər), interpolasiyalar və non-color sahələr skip.
 * İstiqamət funksiyası SAFDIR (String → String) — Loop39 testlərdə
 * sübut olunur; stil JSON strukturu (layers/paint) saxlanılır.
 * ════════════════════════════════════════════════════════════════════
 */
internal object DarkStyle {

    /** HSL işıqlılıq döşəməsi — mat qaranın yerinə orta-bozumtul tünd */
    const val LIFT = 0.16f

    /** İşıqlılıq sıxılması — nisbi sıra (yol > torpaq) qorunur */
    const val SPREAD = 0.75f

    /** Doyma azalması — bozumtul dil */
    const val DESAT = 0.55f

    private val HEX6 = Regex("^#([0-9a-fA-F]{6})$")
    private val HEX8 = Regex("^#([0-9a-fA-F]{6})([0-9a-fA-F]{2})$")
    private val RGBA = Regex("^rgba?\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*(?:,\\s*([0-9.]+)\\s*)?\\)$")

    private data class Rgba(val r: Int, val g: Int, val b: Int, val a: Float)

    /** Rəng sətiridirmi? (transform yalnız bunlara tətbiq olunur) */
    fun looksLikeColor(s: String): Boolean =
        HEX6.matches(s) || HEX8.matches(s) || RGBA.matches(s)

    /**
     * Tək rəngin transformu: qaldır-sıx + doyma azalt (alfa toxunulmaz).
     * Tanınmayan format OLDUĞU KİMİ qayıdır (səssiz keç).
     */
    fun transformColor(color: String): String {
        val c = parse(color) ?: return color
        val (h, s, l) = rgbToHsl(c.r, c.g, c.b)
        val l2 = (LIFT + SPREAD * l).coerceAtMost(0.85f)
        val s2 = s * DESAT
        val rgb = hslToRgb(h, s2, l2)
        return if (c.a >= 0.999f) {
            String.format("#%02x%02x%02x", rgb[0], rgb[1], rgb[2])
        } else {
            String.format(
                "rgba(%d,%d,%d,%.2f)", rgb[0], rgb[1], rgb[2], c.a,
            )
        }
    }

    /**
     * Tam stil JSON-unu bozumtul-tündə çevirir: layers[].paint içindəki
     * bütün rəng-formatlı sahələr (background/fill/line/text/circle…) —
     * ifadə massivləri və non-color dəyərlər toxunulmaz.
     */
    fun grayify(styleJson: String): String = runCatching {
        val root = Json.parseToJsonElement(styleJson) as? JsonObject ?: return styleJson
        val layers = root["layers"] as? JsonArray ?: return styleJson
        val newLayers = layers.map { el ->
            val layer = el as? JsonObject ?: return@map el
            val paint = layer["paint"] as? JsonObject ?: return@map layer
            val newPaint = JsonObject(
                paint.mapValues { (_, v) ->
                    val p = v as? JsonPrimitive ?: return@mapValues v
                    val s = p.contentOrNull ?: return@mapValues v
                    if (looksLikeColor(s)) JsonPrimitive(transformColor(s)) else v
                },
            )
            JsonObject(layer.toMutableMap() + ("paint" to newPaint))
        }
        JsonObject(root.toMutableMap() + ("layers" to JsonArray(newLayers))).toString()
    }.getOrDefault(styleJson)

    // ─────────────── köməkçilər (saf, test olunur) ───────────────

    private fun parse(s: String): Rgba? {
        HEX6.matchEntire(s)?.let { m ->
            val v = m.groupValues[1]
            return Rgba(
                v.substring(0, 2).toInt(16), v.substring(2, 4).toInt(16),
                v.substring(4, 6).toInt(16), 1f,
            )
        }
        HEX8.matchEntire(s)?.let { m ->
            val v = m.groupValues[1]
            return Rgba(
                v.substring(0, 2).toInt(16), v.substring(2, 4).toInt(16),
                v.substring(4, 6).toInt(16),
                m.groupValues[2].toInt(16) / 255f,
            )
        }
        RGBA.matchEntire(s)?.let { m ->
            val a = m.groupValues[4].ifEmpty { "1" }.toFloatOrNull() ?: 1f
            return Rgba(
                m.groupValues[1].toInt(), m.groupValues[2].toInt(),
                m.groupValues[3].toInt(), a.coerceIn(0f, 1f),
            )
        }
        return null
    }

    /** RGB → HSL (h ∈ [0,360), s/l ∈ [0,1]) */
    internal fun rgbToHsl(r: Int, g: Int, b: Int): FloatArray {
        val rf = r / 255f; val gf = g / 255f; val bf = b / 255f
        val mx = max(rf, max(gf, bf)); val mn = min(rf, min(gf, bf))
        val l = (mx + mn) / 2f
        if (mx == mn) return floatArrayOf(0f, 0f, l)
        val d = mx - mn
        val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
        val h = when (mx) {
            rf -> ((gf - bf) / d + (if (gf < bf) 6f else 0f))
            gf -> ((bf - rf) / d + 2f)
            else -> ((rf - gf) / d + 4f)
        } * 60f
        return floatArrayOf(h, s, l)
    }

    /** HSL → RGB (h ∈ [0,360), s/l ∈ [0,1]) */
    internal fun hslToRgb(h: Float, s: Float, l: Float): IntArray {
        if (s <= 0f) {
            val v = (l * 255f).roundToInt().coerceIn(0, 255)
            return intArrayOf(v, v, v)
        }
        val q = if (l < 0.5f) l * (1f + s) else l + s - l * s
        val p = 2f * l - q
        fun hue2rgb(t0: Float): Float {
            var t = t0
            if (t < 0f) t += 1f
            if (t > 1f) t -= 1f
            return when {
                t < 1f / 6f -> p + (q - p) * 6f * t
                t < 1f / 2f -> q
                t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
                else -> p
            }
        }
        val hk = (h % 360f) / 360f
        return intArrayOf(
            (hue2rgb(hk + 1f / 3f) * 255f).roundToInt().coerceIn(0, 255),
            (hue2rgb(hk) * 255f).roundToInt().coerceIn(0, 255),
            (hue2rgb(hk - 1f / 3f) * 255f).roundToInt().coerceIn(0, 255),
        )
    }
}
