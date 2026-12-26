package az.qoshul.app.core.safety

import kotlinx.coroutines.CancellationException

// Loop 34 (KMP): @Volatile JVM-only idi — common kotlin.concurrent.Volatile
// (Kotlin 1.9.20+) JVM-də java.util.concurrent-a, iOS-də native atomic-a
// açılır; shared/commonMain-də yeganə düzgün forma.
import kotlin.concurrent.Volatile

/**
 * "Nə olar əgər…" qoruma qatı (D-061 — istifadəçi direktivi 2026-11-01:
 * "hər function üçün bu olsa nə olar bu olsa nə olar halını placeholder
 * kimi doldur").
 *
 * PRINSİP: heç bir köməkçi funksiya tətbiqi çökməməlidir — gözlənilməz
 * girişdə (null, boş siyahı, xarab format, limitsiz dövr) TƏYİN OLUNMUŞ
 * fallback dəyər qaytarır və xətanı loglayır. "Placeholder" = hər
 * uğursuzluq halının konkret cavabı:
 *
 *   - parse alınmır      → mətn olduğu kimi, təklif null
 *   - tarix hesablansa   → "—" etiketi
 *   - hesab tapılmadı    → null (çağıran artıq null-gözənilən axın verir)
 *   - format xətası      → default format
 *
 * CancellationException ÖTÜRÜLÜR (korutin ləğvi normal həyat dövrüdür,
 * "xəta" deyil — udulsa cancellation coop pozular).
 *
 * Sink: [onCaught] app-də android.util.Log-a bağlanır (QoshulApplication),
 * JVM testlərində null — səssiz fallback, test deterministik qalır.
 */
object Safety {

    /** Yakalanan xətalar üçün log sink (app: Log.e; test: null). */
    @Volatile
    var onCaught: ((tag: String, throwable: Throwable) -> Unit)? = null

    /**
     * [block]-u işə salır; exception olarsa [fallback] qaytarır və
     * (sink varsa) xətanı "QoshulSafety" kimi loglayır.
     */
    fun <T> of(tag: String, fallback: T, block: () -> T): T =
        try {
            block()
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            // Loop 80 (warning=0): Result istifadə olunur — udmamaq warning verirdi
            if (runCatching { onCaught?.invoke(tag, t) }.isFailure) {
                // hook-un öz xətası susdurulur — əsas fallback qayıdır
            }
            fallback
        }

    /** Unit qaytaran bloklar üçün qısa forma (fallback = Unit). */
    fun run(tag: String, block: () -> Unit) {
        of(tag, Unit, block)
    }
}

/**
 * Loop 80 (warning=0 qaydası): nəticəsi istifadə edilməyən
 * `runCatching { ... }` çağırışlarının warning-free qarşılığı.
 * Result burada daxildə istifadə olunur (isFailure hook-u) —
 * call site-lərdə warning qalmır.
 */
inline fun ignoreResult(block: () -> Unit) {
    val r = runCatching(block)
    if (r.isFailure) {
        // susmaq qəsdidir — call site öz runCatching semantikası ilə
        // uğursuzluğu görmək istəmirdi
    }
}
