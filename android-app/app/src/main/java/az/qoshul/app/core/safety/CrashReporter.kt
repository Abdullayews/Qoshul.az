package az.qoshul.app.core.safety

/*
 * Loop 65 (2026-12-19) — İSTEHSLATAT CRASH REPORTING.
 *
 * Qlobal standart modeli (Firebase Crashlytics/Sentry modeli, lakin
 * self-host: m4 POST /m4/crash → crash_reports cədvəli):
 *  1. UncaughtExceptionHandler: çökmə anında stack trace fayla yazılır
 *     (filesDir/crash/crash-<ts>.json) — handler öz işində heç bir
 *     şey atmayır (hamısı runCatching) — ikinci dərəcəli çökmə YOX.
 *  2. Növbəti açılışda pending fayllar m4-ə göndərilir (Bearer = login
 *     JWT; anonim halda cihaz session ID ilə).
 *  3. Göndərilən fayl silinir; uğursuzluqda saxlanılır (növbəti
 *     açılışda yenidən). Maksimum 10 fayl (köhnələr avtomatik silinir).
 *
 * Privacy: stack trace + app versiyası + Android API + cihaz modeli +
 * session ID — şəxsi məzmun YOX (chat mətni, ad və s. göndərilmir).
 */

import android.content.Context
import android.os.Build
import az.qoshul.app.core.analytics.Analytics
import az.qoshul.app.core.backend.BackendConfig
import az.qoshul.app.core.log.appNetLog
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object CrashReporter {

    private const val MAX_FILES = 10

    /** Login JWT (varsa) — MainActivity set edir. */
    @Volatile var jwtProvider: (() -> String?)? = null

    fun install(context: Context) {
        val appCtx = context.applicationContext
        val dir = File(appCtx.filesDir, "crash").apply { mkdirs() }
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            val _r1 = runCatching { writeReport(dir, t, e) }
            prev?.uncaughtException(t, e)
        }
        uploadPending(appCtx)
    }

    private fun writeReport(dir: File, t: Thread, e: Throwable) {
        val stack = android.util.Log.getStackTraceString(e)
        val body = buildJsonObject {
            put("report_type", "uncaught")
            put("thread", t.name ?: "main")
            put("exception_class", e.javaClass.name)
            put("message", e.message ?: "")
            put("stack_trace", stack.take(12000))
            put("app_version", az.qoshul.app.BuildConfig.VERSION_NAME)
            put("app_version_code", az.qoshul.app.BuildConfig.VERSION_CODE.toString())
            put("android_api", Build.VERSION.SDK_INT.toString())
            put("device_model", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("session_id", Analytics.sessionId)
            put("occurred_at", System.currentTimeMillis().toString())
        }
        val f = File(dir, "crash-${System.currentTimeMillis()}.json")
        f.writeText(body.toString())
        az.qoshul.app.core.log.AppLog.sys("crash report faylı yazıldı: ${f.name} · ${e.javaClass.simpleName}")
        // köhnələri kəs (maksimum MAX_FILES saxla)
        dir.listFiles()?.sortedByDescending { it.name }?.drop(MAX_FILES)
            val _wa1 = ?.forEach { runCatching { it.delete() } }
    }

    /** İstifadəçi əl ilə bildirirsə („Problemi bildir“) */
    fun reportManual(context: Context, tag: String, throwable: Throwable?) {
        // Loop 68: istifadəçinin „Problemi bildir“ anı loqda işarələnir —
        // diaqnostika bu sətrdən əvvəlki hadisələrə baxır.
        az.qoshul.app.core.log.AppLog.user("Problemi bildir", tag)
        val _r2 = runCatching {
            val dir = File(context.filesDir, "crash").apply { mkdirs() }
            writeReport(dir, Thread.currentThread(), throwable ?: IllegalStateException(tag))
        }
    }

    private fun uploadPending(appCtx: Context) {
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            val _r3 = runCatching {
                val dir = File(appCtx.filesDir, "crash")
                val files = dir.listFiles()?.sortedBy { it.name } ?: return@launch
                if (files.isEmpty()) return@launch
                val http = HttpClient {
                    // Loop 68: yükləmə sorğusu diaqnostika loqunda görünür
                    appNetLog("crash-report")
                }
                try {
                    for (f in files) {
                        val jwt = jwtProvider?.invoke()
                        val resp: HttpResponse = http.post(BackendConfig.m4Url + "/crash") {
                            contentType(ContentType.Application.Json)
                            jwt?.let { header("Authorization", "Bearer $it") }
                            setBody(f.readText())
                        }
                        az.qoshul.app.core.log.AppLog.sys(
                            "crash report göndərildi ${f.name} → HTTP ${resp.status.value}"
                        )
                        if (resp.status == HttpStatusCode.OK ||
                            resp.status == HttpStatusCode.Created
                        ) {
                            f.delete()
                        }
                    }
                } finally {
                    http.close()
                }
            }
        }
    }
}
