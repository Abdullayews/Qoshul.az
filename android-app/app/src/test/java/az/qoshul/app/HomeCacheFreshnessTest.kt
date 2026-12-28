package az.qoshul.app

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import az.qoshul.app.core.backend.HomeCache
import az.qoshul.app.core.freshness.Freshness
import az.qoshul.app.core.freshness.FreshnessState

/**
 * Loop 82 (KMP slice — host-side sertifikat): HomeCache keşə yazılış
 * vaxtını (savedAt) yazır və [Freshness] nüvəsi (shared/commonMain —
 * Android+iOS eyni kod) açılışda onu oxuyub FRESH/STALE/EXPIRED verir.
 *
 * Bu test KMP sənədindəki "Exercise both host applications" qaydasının
 * Android tərəfidir: common test (FreshnessTest) qaydaları yoxlayır, BU
 * test disk + fayl formatı + host inteqrasiyasını (shared → app modulu).
 * iOS tərəfi eyni Freshness nüvəsini klib-dən alır (CI: compileKotlinIosArm64).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeCacheFreshnessTest {

    private lateinit var ctx: Context
    private val user = "test-user-82"

    @Before
    fun setup() {
        ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.filesDir.resolve("home_cache.json").delete()
    }

    @Test
    fun save_yazir_savedAt_load_stamp_oxuyur() {
        HomeCache.save("{\"home\": 1}", user)
        val stamp = HomeCache.loadStamp(user)
        assertNotNull("savedAt keşə yazılmalı və oxunmalıdır", stamp)
        assertEquals(user, stamp!!.user)
        assertTrue("savedAt epoch ms olmalıdır (>0)", stamp.savedAt > 0)
        // Yeni yazılmış keş — FRESH olmalıdır
        assertEquals(FreshnessState.FRESH, HomeCache.loadState(user))
    }

    @Test
    fun load_diger_user_ucun_null() {
        HomeCache.save("{\"home\": 1}", user)
        assertNull("başqa istifadəçinin keşi görünməz", HomeCache.loadStamp("other-user"))
        assertNull(HomeCache.loadState("other-user"))
    }

    @Test
    fun label_formati_saatdir() {
        HomeCache.save("{}", user)
        // Yeni yazılmış — "indi" və ya "N dəq əvvəl" (test sürətindən asılı)
        val l = HomeCache.label(user)
        assertNotNull(l)
        val v = l ?: ""
        assertTrue(
            "etiket 'indi' və ya 'dəq əvvəl' olmalı: $l",
            v == "indi" || v.endsWith("dəq əvvəl") || v.endsWith("saat əvvəl")
        )
    }
}
