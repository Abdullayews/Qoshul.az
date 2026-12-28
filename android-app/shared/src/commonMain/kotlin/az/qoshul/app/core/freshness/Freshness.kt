package az.qoshul.app.core.freshness

/**
 * Loop 82 (KMP slice — rəsmi "Share a piece of logic" patterninə uyğun):
 * OFFLINE KEŞ FRESHNESS nüvəsi — platforma asılılığı SIFIR.
 *
 * PROBLEM (D-193 / HomeCache): app açılışında disk keşi dərhal UI-a verilir
 * (0 şəbəkə sorğusu), şəbəkə refresh arxa planda gedir. Amma keşin
 * YAŞINAN hesabı heç yerdə yox idi — nə UI "3 saat əvvəl" etiketi göstərə,
 * nə də məntiq "bu data çox köhnədir, skeleton göstər" qərarı verə bilərdi.
 *
 * DİZAYN (kotlinlang.org/docs/multiplatform-discover-project.html qaydası):
 *  - commonMain-də SAF Kotlin: qayda + model + funksiyalar;
 *  - saat (System.currentTimeMillis / CFAbsoluteTime) PLATFORMA MALİKİYƏTİDİR —
 *    bura YALNIZ [Clock] interfeysi gəlir (expect/actual YOX — inject olunur,
 *    rəsmi sənədin əsas tövsiyəsi: "rely on standard language constructs
 *    wherever possible instead of using expected and actual declarations");
 *  - storage/filesystem/lifecycle daxilində app qalır (HomeCache filesDir).
 *
 * iOS tərəfi eyni nüvəni klib kimi alır (CI: :shared:compileKotlinIosArm64);
 * Android tərəfi SystemClock/Timer ilə [Clock] təmin edir (app modulu).
 */
object Freshness {

    /** Milisanıy (epoch) — platforma tərəfindən təmin olunur (Android:
     *  SystemClock.elapsedRealtime əvəzinə elapsedRealtime oxumaq da olar;
     *  burada vahid sadə saxlanılır: epoch ms). */
    fun interface Clock {
        fun now(): Long
    }

    /** Keşin yaşını TƏYİN EDƏN qaydalar (D-193 akışı üçün sərhədlər). */
    object Policy {
        const val SOFT_TTL_MS: Long = 10L * 60 * 1000        // 10 dəq: soft — stale göstərilir, refresh arxa planda
        const val HARD_TTL_MS: Long = 24L * 60 * 60 * 1000    // 24 saat: hard — data ETİBARSIZ (skeleton məcburi)
    }

    /** Keş yazılış vaxtı (epoch ms) + yoxlama anı → yaş (ms). */
    fun ageMs(savedAt: Long, clock: Clock): Long =
        (clock.now() - savedAt).coerceAtLeast(0)

    /**
     * Keş vəziyyəti — UI qərarı:
     *  [FRESH]    age < SOFT_TTL: birbaşa göstər, arxa plan refresh lazım deyil;
     *  [STALE]    age < HARD_TTL: göstər + "N saat əvvəl" etiketi + refresh BAŞLA;
     *  [EXPIRED]  age ≥ HARD_TTL: data çox köhnədir — yalnız etiket + skeleton
     *             (və ya boş state) üstünlük verilir, keş yalnız offline fallback.
     */
    fun classify(savedAt: Long, clock: Clock): FreshnessState {
        val age = ageMs(savedAt, clock)
        return when {
            age < Policy.SOFT_TTL_MS -> FreshnessState.FRESH
            age < Policy.HARD_TTL_MS -> FreshnessState.STALE
            else -> FreshnessState.EXPIRED
        }
    }

    /** "12 dəq əvvəl" / "5 saat əvvəl" / "2 gün əvvəl" — UI etiketi. */
    fun relativeLabel(savedAt: Long, clock: Clock): String {
        val ageMin = ageMs(savedAt, clock) / 60_000
        return when {
            ageMin < 1 -> "indi"
            ageMin < 60 -> "${ageMin} dəq əvvəl"
            ageMin < 24 * 60 -> "${ageMin / 60} saat əvvəl"
            else -> "${ageMin / (24 * 60)} gün əvvəl"
        }
    }
}

/** Keş vəziyyəti — UI-da 3 filial (qərar ağacı yoxdur, sadə enum). */
enum class FreshnessState { FRESH, STALE, EXPIRED }

/**
 * Keş yazılış məlumatının özü (D-193 HomeCache wrapper-ə əlavə):
 * {"user": uid, "savedAt": epoch-ms, "payload": {...}}.
 * [fromSavedAt] — keşin yanlış/mənfi vaxtı (masa saati geri alınıb)
 * EXPIRED sayır: təhlükəsiz default — köhnə data göstərilməz.
 */
data class CacheStamp(val user: String, val savedAt: Long) {
    companion object {
        fun fromSavedAt(user: String?, savedAtRaw: Long?): CacheStamp? {
            if (user.isNullOrBlank() || savedAtRaw == null || savedAtRaw <= 0) return null
            return CacheStamp(user, savedAtRaw)
        }
    }
}
