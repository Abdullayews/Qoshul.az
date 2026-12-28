package az.qoshul.app.core.freshness

import az.qoshul.app.core.freshness.Freshness.Clock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Loop 82 — KMP slice invariant testləri (commonTest: Android testDebugUnitTest
 * + iOS klib testləri eyni kodu işə salır; KmpSharedTest patterninə uyğun).
 * Saat FAKE-dir (rəsmi KMP sənədindəki "simple fakes" tövsiyəsi) —
 * platforma saatından asılılıq YOX, qaydalar deterministik yoxlanılır.
 *
 * QEYD: backtick adlar JVM-də olur, Kotlin/Native-də qadağandır —
 * adlar mötərizəsizdir (KmpSharedTest dərsi).
 */
class FreshnessTest {

    /** Sinxron idarə olunan saat — test üçün fake. */
    private class FakeClock(var nowMs: Long = 1_000_000L) : Clock {
        override fun now(): Long = nowMs
    }

    private val clock = FakeClock()

    // ── classify: üç filialın sərhədləri ─────────────────────────────

    @Test
    fun fresh_daqiq_serhedde() {
        // 9:59 → FRESH; 10:00 (SOFT_TTL) → STALE (sərhəd daxildir)
        assertEquals(FreshnessState.FRESH, Freshness.classify(clock.now() - Freshness.Policy.SOFT_TTL_MS + 1, clock))
        assertEquals(FreshnessState.STALE, Freshness.classify(clock.now() - Freshness.Policy.SOFT_TTL_MS, clock))
    }

    @Test
    fun stale_24saat_serhedde() {
        assertEquals(FreshnessState.STALE, Freshness.classify(clock.now() - Freshness.Policy.HARD_TTL_MS + 1, clock))
        assertEquals(FreshnessState.EXPIRED, Freshness.classify(clock.now() - Freshness.Policy.HARD_TTL_MS, clock))
    }

    @Test
    fun gelecek_vaxt_freshdir() {
        // Keş yazılışı "gələcəkdədirsə" (diver saat) — age=0 clamp → FRESH
        assertEquals(FreshnessState.FRESH, Freshness.classify(clock.now() + 50_000, clock))
    }

    // ── ageMs: clamp + negativ müdafiə ───────────────────────────────

    @Test
    fun age_menfi_clamp_sifirdir() {
        assertEquals(0L, Freshness.ageMs(clock.now() + 100, clock))
    }

    // ── relativeLabel: Azərbaycan etiketləri ─────────────────────────

    @Test
    fun etiket_dəqiqə() {
        assertEquals("indi", Freshness.relativeLabel(clock.now(), clock))
        assertEquals("1 dəq əvvəl", Freshness.relativeLabel(clock.now() - 60_000, clock))
        assertEquals("45 dəq əvvəl", Freshness.relativeLabel(clock.now() - 45 * 60_000, clock))
    }

    @Test
    fun etiket_saat() {
        assertEquals("5 saat əvvəl", Freshness.relativeLabel(clock.now() - 5 * 60 * 60_000, clock))
        assertEquals("23 saat əvvəl", Freshness.relativeLabel(clock.now() - 23 * 60 * 60_000, clock))
    }

    @Test
    fun etiket_gun() {
        assertEquals("2 gün əvvəl", Freshness.relativeLabel(clock.now() - 48 * 60 * 60_000, clock))
        assertEquals("14 gün əvvəl", Freshness.relativeLabel(clock.now() - 14 * 24 * 60 * 60_000, clock))
    }

    // ── CacheStamp: qayda — keçərsiz vaxt null (təhlükəsiz default) ──

    @Test
    fun cache_stamp_kecersiz_null() {
        assertNull(CacheStamp.fromSavedAt(null, 100L))
        assertNull(CacheStamp.fromSavedAt("", 100L))
        assertNull(CacheStamp.fromSavedAt("uid", null))
        assertNull(CacheStamp.fromSavedAt("uid", 0L))
        assertNull(CacheStamp.fromSavedAt("uid", -5L))
    }

    @Test
    fun cache_stamp_dogrudur() {
        val s = CacheStamp.fromSavedAt("user-7", 999_999L)
        assertEquals("user-7", s?.user)
        assertEquals(999_999L, s?.savedAt)
    }

    // ── D-193 senarisi: tam axın (save → açılış → yoxlama) ────────────

    @Test
    fun home_cache_senarisi_3saat_kecib() {
        // İstifadəçi appdan çıxıb 3 saat sonra qayıdıb:
        val savedAt = clock.now() - 3 * 60 * 60_000
        // 1) keş göstərilir (STALE — 24 saatdan az)
        assertEquals(FreshnessState.STALE, Freshness.classify(savedAt, clock))
        // 2) etiket: "3 saat əvvəl"
        assertEquals("3 saat əvvəl", Freshness.relativeLabel(savedAt, clock))
        // 3) arxa planda refresh lazımdır (STALE ≠ FRESH)
        assertTrue(Freshness.classify(savedAt, clock) != FreshnessState.FRESH)
    }

    @Test
    fun home_cache_senarisi_3gun_kecib() {
        // 3 gün sonra qayıdıb — keş ETİBARSIZ, skeleton məcburi:
        val savedAt = clock.now() - 3 * 24 * 60 * 60_000
        assertEquals(FreshnessState.EXPIRED, Freshness.classify(savedAt, clock))
    }
}
