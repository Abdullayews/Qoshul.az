package az.qoshul.app

import android.app.Application
import android.util.Log
import az.qoshul.app.core.safety.Safety
import az.qoshul.app.core.ui.MapLogGate

/**
 * Qoshul.az native — Application.
 *
 * DI (D-036 qərarı): tətbiq miqyasında sadə AppContainer (manual DI).
 * Hilt bu mərhələdə RƏDD edilib: tək Activity + tək mərkəzi state holder
 * üçün annotation emalı (kapt/ksp) yalnız build vaxtını artırardı;
 * arxitektura backend fazasında (çoxlu ViewModel + repository) yenidən
 * qiymətləndiriləcək. Qərar docs/decisions.md D-036-də.
 */
class QoshulApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Loop 68 (sahib direktivi 2026-12-21: „proqram istifadə olunarkən
        // olan hərşeyin loglarını saxla“): diaqnostika log sistemi — İLK
        // sətir, beləliklə aşağıdakı bütün init addımları loqda görünür.
        // Daxili: filesDir/logs (3 × 1.5 MB rotasiya); güzgü: Download/qoshul_logs.txt
        az.qoshul.app.core.log.AppLog.init(this)
        az.qoshul.app.core.log.AppLog.installCrashHandler()
        // V3: axın repository + offline keş obyekt qrafı (IG/TikTok modeli)
        az.qoshul.app.core.v3.V3Graph.init(this)
        az.qoshul.app.core.log.AppLog.sys("V3Graph hazır")
        // V0.100 (V3 Faza 2): çat siyahısı offline keşi — restartda Çat dolu açılır
        az.qoshul.app.core.v3.ChatOfflineCache.init(this)
        az.qoshul.app.core.log.AppLog.sys("ChatOfflineCache hazır")
        // Loop 25 (Android ANR sənədi — StrictMode tövsiyəsi): dev
        // build-lərdə main-thread disk/şəbəkə pozuntuları dərhal görünür
        if (BuildConfig.DEBUG) {
            android.os.StrictMode.setThreadPolicy(
                android.os.StrictMode.ThreadPolicy.Builder()
                    .detectDiskReads().detectDiskWrites().detectNetwork()
                    .penaltyLog().build()
            )
        }
        instance = this
        // D-061: xəritə log qapısı — MapLibre tile/stil retry sellənməsini
        // (ofiayn şəbəkədə "dayanmayan" error axını) rate-limit ilə kəsir.
        // İlk error görünür, təkrarları udulur. Heç vaxt çökmür (runCatching).
        MapLogGate.install()
        // D-061: Safety fallback-ləri loglayır (JVM testlərdə sink null-dur,
        // səssiz — deterministik testlər).
        // Loop 68: həm logcat, həm diaqnostika loqu (stack ilə).
        Safety.onCaught = { tag, t ->
            Log.e("QoshulSafety", "$tag: ${t.message}", t)
            az.qoshul.app.core.log.AppLog.err("Safety · $tag", t)
        }
        // D-197: xəritə stilini ƏVVƏLCƏDƏN çək (symbol/label layerları
        // silinmiş no-label versiya) — xəritə tabı ilk açılanda stil
        // hazırdır, yükləmə gözləməsi/label flaşı olmur.
        runCatching {
            az.qoshul.app.features.map.warmNoLabelStyle()
        }.onFailure { az.qoshul.app.core.log.AppLog.err("xəritə stili qızışdırılması", it) }
        // Loop 65 (istehsalat standartları): crash reporting + self-update.
        // CrashReporter: çökmə stacktrace fayla + növbəti açılışda m4-ə;
        // UpdateChecker: GitHub latest release versiya yoxlaması (səssiz).
        az.qoshul.app.core.safety.CrashReporter.install(this)
        az.qoshul.app.core.safety.UpdateChecker.checkAsync()
        az.qoshul.app.core.log.AppLog.sys("Application.onCreate bitdi")
    }

    companion object {
        lateinit var instance: QoshulApplication
            private set
    }
}
