// Loop 34 (KMP yoxlama pass-2): shared modulun ÖZ invariant testləri —
// commonTest. AGP KMP pluginində Android host testi `withHostTest {}`
// ilə açılır və task adı `testAndroid`-dur (CI: Vahid testlər addımı).
// App tərəfindəki mövcud testlər (AzCitiesTest və s.) funksionallığı əhatə
// edir; BURADA məqsəd MİQRASİYA invariantlarıdır: köçürülmə zamanı heç bir
// dəyər itməyib, sıralamalar pozulmayıb, qaydalar dəyişməyib.
package az.qoshul.app.core

import az.qoshul.app.core.data.Taxonomy
import az.qoshul.app.core.model.AzCollation
import az.qoshul.app.core.model.ImageKey
import az.qoshul.app.core.safety.Safety
import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KmpSharedTest {

    // ── Şəhərlər (D-126: 79 rəsmi şəhər, A-Z) ─────────────────────────────

    // QEYD: backtick adlarda mötərizə JVM-da olur, Kotlin/NATIVE-da qadağandır —
    // adlar iki platformada da tərtib olunsun deyə mötərizəsizdir.
    @Test
    fun `şəhər sayı 79-dur D-126`() {
        assertEquals(79, Taxonomy.cities.size)
    }

    @Test
    fun `şəhər adları unikaldır`() {
        val names = Taxonomy.cities.map { it.name }
        assertEquals(79, names.toSet().size, "təkrar şəhər adı var")
    }

    @Test
    fun `şəhərlər AzCollation A-Z sıralıdır`() {
        val cities = Taxonomy.cities
        for (i in 0 until cities.size - 1) {
            assertTrue(
                AzCollation.compare(cities[i].name, cities[i + 1].name) <= 0,
                "sıra pozulub: ${cities[i].name} > ${cities[i + 1].name}"
            )
        }
    }

    @Test
    fun `koordinatlar Azərbaycan sərhədlərindədir`() {
        // Zarf: lat 38.4-41.9 (Astara → Balakən), lng 44.7-50.0 (Şərur → Bakı)
        for (c in Taxonomy.cities) {
            assertTrue(c.lat in 38.4..41.9, "${c.name}: lat=${c.lat} sərhəddən kənar")
            assertTrue(c.lng in 44.7..50.0, "${c.name}: lng=${c.lng} sərhəddən kənar")
        }
    }

    @Test
    fun `findCity Bakını tapır`() {
        val baku = Taxonomy.findCity("Bakı")
        assertNotNull(baku)
        assertEquals("Bakı", baku.name)
        assertEquals("Bakı", baku.region)
    }

    @Test
    fun `findCity naməluma null`() {
        assertNull(Taxonomy.findCity("BeləŞəhərYoxdur"))
    }

    // ── Kateqoriyalar / slüqlər (D-152: seed ilə BİREBİR) ───────────────

    @Test
    fun `12 qrup 89 kateqoriya`() {
        assertEquals(12, Taxonomy.categoryGroups.size)
        assertEquals(89, Taxonomy.allCategories.size)
    }

    @Test
    fun `hər kateqoriyanın slüqu var`() {
        // Seed FK qaydası: categories.slug — hər kateqoriya əhatə olunmalıdır
        for (c in Taxonomy.allCategories) {
            assertNotNull(Taxonomy.categorySlugs[c], "slüqsüz kateqoriya: $c")
        }
        assertEquals(89, Taxonomy.categorySlugs.size)
    }

    @Test
    fun `slüqlər unikal və formadadır`() {
        val slugs = Taxonomy.categorySlugs.values
        assertEquals(slugs.size, slugs.toSet().size, "təkrar slüq")
        for (s in slugs) {
            assertFalse(' ' in s, "slüqdə boşluq: $s")
            assertEquals(s, s.lowercase(), "slüq lowercase deyil: $s")
        }
    }

    @Test
    fun `categoryBySlug geri dönüşü düzgündür`() {
        for ((cat, slug) in Taxonomy.categorySlugs) {
            assertEquals(cat, Taxonomy.categoryBySlug[slug], "roundtrip pozuldu: $slug")
        }
    }

    @Test
    fun `slugOf İ decompose bugını ELEMİR`() {
        // D-181: JVM lowercase() İ→i+U+0307; DB slüqları tək „i“ istifadə edir
        assertEquals("müsahibəyə-hazırlıq", Taxonomy.slugOf("Müsahibəyə hazırlıq"))
    }

    @Test
    fun `slugOf naməlum fallback`() {
        assertEquals("naməlum-kateqoriya", Taxonomy.slugOf("Naməlum Kateqoriya"))
        // İ hərfi tək „i“-yə çevrilməlidir (combining-dot YOX)
        assertEquals("imtahan-ixtisas", Taxonomy.slugOf("İmtahan İxtisas"))
    }

    @Test
    fun `slugsForSelection qrup adı alt slüqları açır`() {
        // D-181: onboarding qrupu → FK-safe alt kateqoriya slüqları
        val idman = Taxonomy.slugsForSelection("İdman və Aktivlik")
        assertEquals(15, idman.size, "İdman qrupunda 15 alt kateqoriya olmalıdır")
        assertTrue("futbol" in idman && "stolustu-tennis" in idman)
    }

    @Test
    fun `slugsForSelection alt kateqoriya tək slüq`() {
        assertEquals(listOf("futbol"), Taxonomy.slugsForSelection("Futbol"))
    }

    @Test
    fun `groupOf bilinən və fallback`() {
        assertEquals("İdman", Taxonomy.groupOf("Futbol"))
        assertEquals("Yemək və içki", Taxonomy.groupOf("Qəhvə"))
        assertEquals("Səyahət və digər", Taxonomy.groupOf("Naməlum"))
    }

    @Test
    fun `imageKeyForCategory qrup qapıları`() {
        assertEquals(ImageKey.PADEL, Taxonomy.imageKeyForCategory("Futbol"))
        assertEquals(ImageKey.PADEL, Taxonomy.imageKeyForCategory("Yürüş")) // Təbiət
        assertEquals(ImageKey.COFFEE, Taxonomy.imageKeyForCategory("Qəhvə"))
        assertEquals(ImageKey.TECH, Taxonomy.imageKeyForCategory("Hakaton")) // Texnologiya
        assertEquals(ImageKey.TECH, Taxonomy.imageKeyForCategory("Seminar")) // Təhsil
        assertEquals(ImageKey.FRIENDS, Taxonomy.imageKeyForCategory("Muzey")) // Mədəniyyət
        assertEquals(ImageKey.FRIENDS, Taxonomy.imageKeyForCategory("Naməlum"))
    }

    // ── AzCollation (D-126: 32 hərflik əlifba) ──────────────────────────

    @Test
    fun `əlifba xüsusi hərflərinin yerləri`() {
        assertTrue(AzCollation.compare("ç", "c") > 0, "ç c-dən sonra")
        assertTrue(AzCollation.compare("ç", "d") < 0, "ç d-dən əvvəl")
        assertTrue(AzCollation.compare("ə", "e") > 0, "ə e-dən sonra")
        assertTrue(AzCollation.compare("ə", "z") < 0, "ə z-dən əvvəl — Unicode-da Ə z-dən SONRA idi!")
        assertTrue(AzCollation.compare("x", "h") > 0, "x h-dən sonra")
        assertTrue(AzCollation.compare("x", "ı") < 0, "x ı-dan əvvəl")
        assertTrue(AzCollation.compare("k", "q") < 0, "k q-dan əvvəl — latın sırasında q arxada idi")
        assertTrue(AzCollation.compare("ö", "o") > 0 && AzCollation.compare("ö", "p") < 0)
        assertTrue(AzCollation.compare("ş", "s") > 0 && AzCollation.compare("ş", "t") < 0)
        assertTrue(AzCollation.compare("ü", "u") > 0 && AzCollation.compare("ü", "v") < 0)
    }

    @Test
    fun `böyük kiçik hərf fərqi yoxdur`() {
        assertEquals(0, AzCollation.compare("a", "A"))
        assertEquals(0, AzCollation.compare("Ə", "ə"))
    }

    @Test
    fun `prefiks özündən uzun sözdən əvvəl`() {
        assertTrue(AzCollation.compare("Ağda", "Ağdaş") < 0)
        assertEquals(0, AzCollation.compare("Ağdaş", "Ağdaş"))
    }

    // ── Safety (D-061: „nə olar əgər…“ qoruma qatı) ─────────────────────

    @Test
    fun `of xətada fallback qaytarır`() {
        assertEquals("FB", Safety.of("test", "FB") { error("partladı") })
    }

    @Test
    fun `of uğurlarda dəyəri ötürür`() {
        assertEquals(42, Safety.of("test", 0) { 21 * 2 })
    }

    @Test
    fun `CancellationException ötürülür YOX udulmur`() {
        var rethrown = false
        try {
            Safety.of<Unit>("test", Unit) { throw CancellationException("ləğv") }
        } catch (e: CancellationException) {
            rethrown = true
        }
        assertTrue(rethrown, "cancellation fallback ilə udulmamalıdır")
    }

    @Test
    fun `run xətada crash etmir`() {
        Safety.run("test") { error("səssiz qalmalı") }
    }

    @Test
    fun `onCaught sink xətanı yakalayır`() {
        var caughtTag: String? = null
        var caughtMsg: String? = null
        Safety.onCaught = { tag, t -> caughtTag = tag; caughtMsg = t.message }
        try {
            Safety.of("sink-test", "-") { error("yakalandı") }
            assertEquals("sink-test", caughtTag)
            assertEquals("yakalandı", caughtMsg)
        } finally {
            Safety.onCaught = null // test çirklənməsin
        }
    }

    // ── Onboarding strukturu (D-115/D-155) ──────────────────────────────

    @Test
    fun `statuses statusLabels ilə tam uyğun`() {
        assertEquals(Taxonomy.statuses.size, Taxonomy.statusLabels.size)
        for (s in Taxonomy.statuses) {
            assertTrue(s in Taxonomy.statusLabels, "etiketsiz status: $s")
        }
        assertEquals("", Taxonomy.statusLabel(null))
        assertEquals("", Taxonomy.statusLabel("naməlum"))
        assertEquals("Tələbə", Taxonomy.statusLabel("student"))
    }

    @Test
    fun `universitetlər unikal Qarabağ daxil`() {
        val u = Taxonomy.universities
        assertEquals(u.size, u.toSet().size, "təkrar universitet")
        assertTrue("Qarabağ Universiteti" in u, "Faza V xüsusi əlavəsi itib")
        assertTrue(u.size >= 48, "universitet bazası nazilləşib: ${u.size}")
    }

    @Test
    fun `müsaitlik matrisi 7 günə 4 saat 28 seçim`() {
        assertEquals(28, Taxonomy.availabilityOptions.size)
        assertEquals(7, Taxonomy.availabilityDays.size)
        assertEquals(4, Taxonomy.availabilitySlots.size)
    }

    @Test
    fun `şəxsiyyət sualları 5 ölçüyə 12-dən`() {
        val q = Taxonomy.personalityQuestions
        assertEquals(60, q.size)
        val perTrait = q.groupingBy { it.second.first }.eachCount()
        assertEquals(5, perTrait.size)
        for ((trait, count) in perTrait) {
            assertEquals(12, count, "$trait üçün sual sayı")
            assertTrue(trait in Taxonomy.traitLabels, "bilinməyən ölçü: $trait")
        }
    }

    @Test
    fun `imageKey sabitləri dəyişməyib`() {
        // UI res həlli (core/data/ImageKeys) bu açarlara bağlıdır
        assertEquals("coffee", ImageKey.COFFEE)
        assertEquals("friends", ImageKey.FRIENDS)
        assertEquals("padel", ImageKey.PADEL)
        assertEquals("tech", ImageKey.TECH)
    }
}
