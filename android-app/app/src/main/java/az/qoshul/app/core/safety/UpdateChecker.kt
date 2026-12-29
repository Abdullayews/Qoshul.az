package az.qoshul.app.core.safety

/*
 * Loop 65 (2026-12-19) — İSTİHSALAT SELF-UPDATE YOXLANMASI.
 *
 * Qlobal APK modeli: GitHub Releases API-si. Müqayisə versionName
 * semver üçlüyü üzərindən (local 0.117.0 vs remote tag v0.118.0 →
 * minor 118 > 117 → yeniləmə var).
 *  - Açılışda fon zəncirində yoxla (səssiz — uğursuzluqda heç nə).
 *  - Yeni versiya VARSA: UpdateChecker.pendingUpdate dolur; Settings
 *    „Yeniləmələr“ bölgəsi onu göstərir, istifadəçi razı olanda APK
 *    brauzerlə endirilir (Android install-unknown-apps standart axını).
 *  - Heç bir avtomatik endirmə YOX (istifadəçi razılığı = qlobal norm).
 *
 * Loop 86 (2026-12-29) — KÖK DÜZƏLİŞ: „/releases/latest“ → siyahı API.
 * GitHub semantikası: /releases/latest YALNIZ son QEYRİ-pre-release
 * buraxılışı qaytarır. Layihənin dəyişməz qaydası isə — BÜTÜN
 * buraxılışlar --prerelease. Nəticə (canlı sübut 29.12: latest =
 * v0.127.0, əsl son = v0.130.0): v0.128+ quraşdırmış istifadəçi
 * yeniləməni heç vaxt GÖRMÜRDÜ — self-update kanalı sönmüşdü.
 * Yeni axın: /releases?per_page=10 (prerelease-lər daxil), draft
 * filtri, APK asset tələbi, aralarından semver-ən yenisi seçilir.
 *
 * Yalnız https://github.com/Abdullayews/Qoshul.az (rəsmi repo, hardcode).
 */

import android.content.Intent
import android.net.Uri
import az.qoshul.app.BuildConfig
import az.qoshul.app.core.log.appNetLog
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class UpdateInfo(
    val versionName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val releaseUrl: String,
)

object UpdateChecker {

    // Loop 86: siyahı API — prerelease-lər DAXİL (/releases/latest yalnız
    // qeyri-prerelease qaytarır; layihə qaydası = hamısı prerelease).
    private const val REPO_RELEASES =
        "https://api.github.com/repos/Abdullayews/Qoshul.az/releases?per_page=10"

    /** Son yoxlama nəticəsi (UI oxuyur; null = yeniləmə yox/uyğun). */
    @Volatile var pendingUpdate: UpdateInfo? = null
        private set

    /** "0.117.0" → (0, 117, 0) */
    private fun parseSemVer(v: String): IntArray {
        val parts = v.removePrefix("v").split('.')
        return IntArray(3) { i ->
            parts.getOrNull(i)?.filter { c -> c.isDigit() }?.take(4)?.toIntOrNull() ?: 0
        }
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val r = parseSemVer(remote)
        val l = parseSemVer(local)
        for (i in 0 until 3) {
            if (r[i] != l[i]) return r[i] > l[i]
        }
        return false
    }

    /**
     * Loop 86: buraxılış siyahısı JSON-unu təhlil edir — APK-assetli,
     * draft olmayan, LOKAL-dan yeni ən yüksək semver buraxılışını
     * qaytarır. Saf funksiyadır — JVM testi örtür
     * ([az.qoshul.app.UpdateCheckerReleaseTest]).
     *
     * @param text        /releases?... cavabı (JSON massivi; prerelease-lər daxil)
     * @param localVersion cari APK versionName (məs. „0.130.0“)
     * @return Yeniləmə VARSA UpdateInfo, yoxsa null (banner gizli qalır)
     */
    fun parseBestRelease(text: String, localVersion: String): UpdateInfo? {
        val releases = Json.parseToJsonElement(text).jsonArray
        var bestTag: String? = null
        var bestInfo: UpdateInfo? = null
        for (r in releases) {
            val obj = r.jsonObject
            // draft buraxılışlar istehsala çatmır — keç
            if (obj["draft"]?.jsonPrimitive?.booleanOrNull == true) continue
            val tagName = obj["tag_name"]?.jsonPrimitive?.content ?: continue
            val assets = obj["assets"]?.jsonArray ?: continue
            var apkUrl = ""
            var apkSize = 0L
            for (a in assets) {
                val aobj = a.jsonObject
                val name = aobj["name"]?.jsonPrimitive?.content ?: continue
                if (name.endsWith(".apk")) {
                    apkUrl = aobj["browser_download_url"]?.jsonPrimitive?.content ?: ""
                    apkSize = aobj["size"]?.jsonPrimitive?.int?.toLong() ?: 0L
                    break
                }
            }
            if (apkUrl.isEmpty()) continue // APK-suz buraxılış update mənbəyi deyil
            if (bestTag == null || isNewer(tagName, bestTag)) {
                bestTag = tagName
                bestInfo = UpdateInfo(
                    versionName = tagName.removePrefix("v"),
                    apkUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    releaseUrl = obj["html_url"]?.jsonPrimitive?.content
                        ?: "https://github.com/Abdullayews/Qoshul.az/releases",
                )
            }
        }
        // Yalnız LOKAL-DAN YENİ buraxılış bildirilir (bərabər/köhnə olanda
        // banner YOX — saxta „yeniləmə“ heç vaxt göstərilmir).
        return bestInfo?.takeIf { isNewer(bestTag ?: "", localVersion) }
    }

    /** Açılışda çağır (MainActivity). Səssiz — UI donmur. */
    fun checkAsync() {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val http = HttpClient {
                    // Loop 68: GitHub sorğuları diaqnostika loqunda
                    appNetLog("update")
                }
                try {
                    // Loop 86: SIYAHI cavabı — prerelease-lər daxil
                    val text = http.get(REPO_RELEASES) {
                        header("Accept", "application/vnd.github+json")
                    }.bodyAsText()
                    val info = parseBestRelease(text, BuildConfig.VERSION_NAME)
                    // Loop 68: hansı versiyanın harda olduğunu diaqnostika bilir
                    az.qoshul.app.core.log.AppLog.sys(
                        "yeniləmə yoxlaması: siyahı alındı · lokal " +
                            BuildConfig.VERSION_NAME + " · " +
                            (if (info != null) "yeni versiya VAR (v${info.versionName})"
                            else "yeniləmə yoxdur"),
                    )
                    pendingUpdate = info
                } finally {
                    http.close()
                }
            }.onFailure {
                az.qoshul.app.core.log.AppLog.err("yeniləmə yoxlaması uğursuz", it)
            }
        }
    }

    /** „Yenilə“ düyməsi — APK-nı brauzerlə endir (Android standart axını). */
    fun openDownload(context: android.content.Context, url: String) {
        val _r1 = runCatching {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(i)
        }
    }
}
