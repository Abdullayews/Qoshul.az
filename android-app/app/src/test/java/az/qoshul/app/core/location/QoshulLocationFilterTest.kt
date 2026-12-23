package az.qoshul.app.core.location

import android.location.Location
import android.os.SystemClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI

/**
 * P0.1 (D-182) MƏNTİQ testləri: [QoshulLocation.isUsableFix] vahid filtri —
 * mock RƏDD + dəqiqlik (<= 20 m) + köhnəlik (<= 10 s) qapıları.
 *
 * Əvvəl bu məntiq yalnız mənbə-audit (DirectivesAuditTest — string
 * assertion) ilə yoxlanırdı; burada REAL davranış Robolectric (SDK 36 —
 * `location.isMock` API 31+ yolu) üzərində sınaqdan keçirilir:
 *   • mock fix (spoof / emulyatorun „set location“-i) — RƏDD (P0:
 *     istifadəçinin lokasiyası mock data ola bilməz);
 *   • dəqiqlik 20 m-dən kobud və ya NaN — RƏDD (master prompt P0: <= 20 m);
 *   • elapsedRealtimeNanos fərqi 10 s-dən çox — RƏDD („köhnə fix-lər
 *     rədd edilir“);
 *   • sərhədlər: accuracy == 20 m QƏBUL, age == 10 s QƏBUL (qapılar
 *     „>“ müqayisəsidir — birebir sərhəddə keçər).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QoshulLocationFilterTest {

    /** Namizəd fix qurucu: dəqiqlik, mock bayrağı və yaş (ns) parametrləri. */
    private fun fix(accuracy: Float = 10f, mock: Boolean = false, ageNs: Long = 0L): Location {
        val loc = Location("gps")
        loc.accuracy = accuracy
        loc.setMock(mock)
        loc.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - ageNs
        return loc
    }

    @Test
    fun `təzə dəqiq real fix QƏBUL olunur`() {
        assertTrue(QoshulLocation.isUsableFix(fix(accuracy = 12f)))
    }

    @Test
    fun `dəqiqlik 20 m birebir sərhəddə QƏBUL — qapı həddə birebir keçir`() {
        assertTrue(QoshulLocation.isUsableFix(fix(accuracy = QoshulLocation.MAX_ACCURACY_M)))
    }

    @Test
    fun `dəqiqlik 20 m-dən kobud RƏDD — P0 həddi 20 m`() {
        assertFalse(QoshulLocation.isUsableFix(fix(accuracy = 20.1f)))
        assertFalse(QoshulLocation.isUsableFix(fix(accuracy = 250f)))
    }

    @Test
    fun `NaN dəqiqlik RƏDD (bəzi emulyatorlarda gəlir)`() {
        assertFalse(QoshulLocation.isUsableFix(fix(accuracy = Float.NaN)))
    }

    @Test
    fun `mock fix RƏDD — istifadəçi lokasiyası mock ola bilməz`() {
        assertFalse(QoshulLocation.isUsableFix(fix(mock = true)))
    }

    @Test
    fun `10 s-dən köhnə fix RƏDD (köhnə fix-lər qəbul olunmur)`() {
        assertFalse(QoshulLocation.isUsableFix(fix(ageNs = 11_000_000_000L)))
    }

    @Test
    fun `köhnəlik birebir 10 s sərhəddində QƏBUL`() {
        assertTrue(QoshulLocation.isUsableFix(fix(ageNs = QoshulLocation.MAX_FIX_AGE_NS)))
    }

    @Test
    fun `P0 sabitləri — MAX_ACCURACY_M 20f və MAX_FIX_AGE_NS 10 s`() {
        assertEquals(20f, QoshulLocation.MAX_ACCURACY_M)
        assertEquals(10_000_000_000L, QoshulLocation.MAX_FIX_AGE_NS)
    }

    /** Haversine səhiyyə yoxlaması: 1° enlik = 2πr/360 ≈ 111 195 m
     *  (r = 6 371 km — [QoshulLocation.distanceM]-in sabiti); eyni
     *  nöqtə → 0 m. */
    @Test
    fun `distanceM Haversine — 1° enlik 111195 m, eyni nöqtə 0`() {
        assertEquals(2 * PI * 6_371_000.0 / 360.0, QoshulLocation.distanceM(0.0, 0.0, 1.0, 0.0), 2.0)
        assertEquals(0.0, QoshulLocation.distanceM(40.4093, 49.8671, 40.4093, 49.8671), 1e-9)
    }
}
