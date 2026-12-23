// Loop 34 (KMP mərhələ 1): VAHİD DOMEN NÜVƏSİ — Kotlin Multiplatform.
// commonMain-də yalnız SAF Kotlin domen kodu yaşayır (platforma asılılığı
// SIFIR): Taxonomy (79 şəhər/89 kateqoriya), City, AzCollation,
// CategoryGroupData, Safety. Paketlər az.qoshul.app.core.* EYNİ
// saxlanılıb — Android app və 550+ test İMPORT DƏYİŞİKLİYİ OLMAADAN
// bu modulu istifadə edir; gələcək iOS app eyni kodu klib kimi alır.
//
// Mərhələ 2 planı (LOOP_LOG Loop 34): java.time-a bağlı model qatı
// kotlinx-datetime konversiyası ilə köçürüləcək (format/toLocalDate
// çağırış nöqtələri ~80 — UI təbəqəsində sərhəd adapterləri lazımdır).
plugins {
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    // Android — app modulunun parametrləri ilə eyni (D-036)
    androidLibrary {
        namespace = "az.qoshul.app.shared"
        compileSdk = 37
        minSdk = 24
        // Loop 34 (yoxlama pass-2): commonTest-in Android host unit
        // testi kimi işə düşməsi (AGP KMP plugini standartda bağlıdır —
        // bu blok açır; testDebugUnitTest task-ı yaranır)
        withHostTest { }
    }

    // iOS: real cihaz (arm64) + simulyator (arm64/x64). commonMain-in
    // platforma API-lərinə (java.*/android.*) sızmasını hər push-da
    // :shared:compileKotlinIosArm64 yoxlayır (Linux-da klib tərtibi —
    // CI addımı). Framework LİNKİ macOS tələb edir — iOS app layihəsi
    // açılanadək lazım deyil.
    iosX64()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            // Safety.kt — CancellationException (commonMain-da
            // kotlin.coroutines.cancellation typealias-dır, JVM-də
            // java.util.concurrent-a açılır — iOS-də pure Kotlin)
            implementation(libs.kotlinx.coroutines.core)
        }
        // Loop 34 (yoxlama pass-2): shared invariant testləri
        // (KmpSharedTest — miqrasiya invariantları; Android target-də
        // testDebugUnitTest kimi işləyir, CI avtomatik çağırır)
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
