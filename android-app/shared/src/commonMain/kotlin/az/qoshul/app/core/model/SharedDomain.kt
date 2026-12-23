// Loop 34 (KMP mərhələ 1): vahid DOMEN NÜVƏSİ — Kotlin Multiplatform
// shared/commonMain. Paketlər BİRBİİR EYNİ saxlanılıb (az.qoshul.app.*)
// — Android app və 550+ test İMPORT DƏYİŞİKLİYİ OLMAADAN bu modulu
// istifadə edir; gələcək iOS app eyni nüvəni klib kimi alaçaq.
//
// Burada yalnız SAF Kotlin (platforma asılılığı SIFIR) domen tipləri
// yaşayır. java.time/android asılı model hissələri mərhələ 2-də
// kotlinx-datetime konversiyası ilə köçəcək (LOOP_LOG Loop 34 planı).
package az.qoshul.app.core.model

// ═════════════════════════ Şəhər / kateqoriya ═════════════════════════

/** Şəkil açarları → res (Compose tərəfində həll olunur — core/data/ImageKeys). */
object ImageKey {
    const val COFFEE = "coffee"
    const val FRIENDS = "friends"
    const val PADEL = "padel"
    const val TECH = "tech"
}

data class City(val name: String, val region: String, val lat: Double, val lng: Double)

/**
 * D-126 (v0.44.0, direktiv 2026-11-11: „bütün Azərbaycan şəhərləri mütləq
 * əlavə olunsun — event yaradılmasında və ana menyudakı axtarışda, A-Z
 * sıralı“): Azərbaycan əlifbası müqayisəçisi. String.compareTo hərfləri
 * Unicode kod nöqtəsinə görə sıralayır — əlifbamızın xüsusi hərfləri (ç, ə,
 * ğ, ı, ö, ş, ü) yanlış yerə düşür (məs. „Ə“ latın „z“-dən SONRA, „Ç“ isə
 * „C“-dən AYRI gəlir). Şəhər siyahıları A-Z göstəriləndə (CityPicker,
 * Yarat → Şəhər, ana menyu axtarışı) bu comparator MƏCBURİDİR.
 */
object AzCollation {
    // Azərbaycan əlifbası (32 hərf): a b c ç d e ə f g ğ h x ı i j k q
    // l m n o ö p r s ş t u ü v y z
    private const val ALPHABET = "abcçdeəfgğhxıijkqlmnoöprsştuüvyz"

    /** Loop 17 (kod yoxlaması): hərf → sıra ƏVƏZİNƏ XƏRİTƏSİ — hər hərf üçün
     *  32-li indexOf skanı (şəhər siyahılarının A-Z sıralamasında hər müqayisədə)
     *  bir dəfəlik qurulmuş O(1) lookup-a keçir. */
    private val rankMap: Map<Char, Int> = buildMap {
        for (i in ALPHABET.indices) put(ALPHABET[i], i)
    }

    private fun rank(ch: Char): Int {
        val c = ch.lowercaseChar()
        return rankMap[c] ?: (100 + c.code)
    }

    /** a < b → mənfi; Azərbaycan əlifba sırası ilə müqayisə. */
    fun compare(a: String, b: String): Int {
        val n = minOf(a.length, b.length)
        for (i in 0 until n) {
            val d = rank(a[i]) - rank(b[i])
            if (d != 0) return d
        }
        return a.length - b.length
    }
}

data class CategoryGroupData(val group: String, val items: List<String>)
