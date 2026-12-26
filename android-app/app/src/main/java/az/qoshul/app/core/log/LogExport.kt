package az.qoshul.app.core.log

/*
 * ════════════════════════════════════════════════════════════════════
 * Loop 68 — Download/qoshul_logs.txt EKSPORTU.
 *
 * Sahib direktivi: „downloads folderində qoshul_logs.txt adlı loglar
 * faylı olmalıdır“. İki yol:
 *   1) AVTOMATIK güzgü — tətbiq fona keçəndə və çökmə anında fayl
 *      yenilənir (istifadəçi heç nə basmadan fayl həmişə demək olar ki
 *      aktualdır);
 *   2) „Diaqnostika logları“ düyməsi (Ayarlar) — dərhal yazır + paylaş
 *      seçimini açır.
 *
 * API 29+: MediaStore.Downloads (icazə tələb etmir). Əvvəlki fayl
 * silinib yenisi yazılır ki, ad dəqiq `qoshul_logs.txt` qalsın
 * (MediaStore eyni adlı faylı `qoshul_logs (1).txt` edər).
 * API ≤ 28: birbaşa Download/ faylı — WRITE_EXTERNAL_STORAGE icazəsi
 * lazımdır (manifest-də maxSdkVersion=28).
 * ════════════════════════════════════════════════════════════════════
 */

import android.Manifest
import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import androidx.annotation.RequiresApi

object LogExport {

    const val FILE_NAME = "qoshul_logs.txt"
    const val DISPLAY_PATH = "Download/$FILE_NAME"

    /** Faylın maksimum həcmi (~2.4 MB — mesenger/e-poçtla rahat göndərilir). */
    private const val MAX_BYTES = 2_400_000L
    private const val MIRROR_MIN_INTERVAL_MS = 30_000L

    @Volatile
    private var lastMirrorAt = 0L

    private val io = Executors.newSingleThreadExecutor { r ->
        Thread(r, "qoshul-log-export").apply { isDaemon = true }
    }

    sealed class Result {
        data class Saved(val uri: Uri, val displayPath: String, val bytes: Long) : Result()
        object NeedsPermission : Result()
        data class Failed(val reason: String) : Result()
    }

    /** Fon güzgüsü (tətbiq fona keçəndə): ≥30 s keçibsə faylı yeniləyir. */
    fun mirrorAsync(app: Application) {
        val now = System.currentTimeMillis()
        if (now - lastMirrorAt < MIRROR_MIN_INTERVAL_MS) return
        lastMirrorAt = now
        val _r1 = runCatching { io.execute { val _ib = runCatching { exportBlocking(app) } } }
    }

    /** Sinxron yazma (çökmə handleri / düymə). Heç vaxt exception atmır. */
    fun exportBlocking(app: Application): Result {
        lastMirrorAt = System.currentTimeMillis()
        return try {
            val bytes = AppLog.exportText().toByteArray(Charsets.UTF_8)
            write(app, bytes)
        } catch (t: Throwable) {
            Result.Failed("${t.javaClass.simpleName}: ${t.message?.take(160)}")
        }
    }

    private fun write(app: Application, bytes: ByteArray): Result {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeViaMediaStore(app, bytes)
        } else {
            writeLegacy(app, bytes)
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun writeViaMediaStore(app: Application, bytes: ByteArray): Result {
        val resolver = app.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        // əvvəlki surətləri sil (ad dəqiq qalsın)
        resolver.query(
            collection,
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
            arrayOf("${Environment.DIRECTORY_DOWNLOADS}/", "qoshul_logs%.txt"),
            null,
        )?.use { c ->
            val ids = ArrayList<Long>()
            while (c.moveToNext()) ids.add(c.getLong(0))
            for (id in ids) {
                val _r2 = runCatching { resolver.delete(ContentUris.withAppendedId(collection, id), null, null) }
            }
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: return Result.Failed("MediaStore insert null")
        resolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: return Result.Failed("MediaStore openOutputStream null")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        val _r3 = runCatching { resolver.update(uri, values, null, null) }
        return Result.Saved(uri, DISPLAY_PATH, bytes.size.toLong())
    }

    @Suppress("DEPRECATION")
    private fun writeLegacy(app: Application, bytes: ByteArray): Result {
        if (app.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return Result.NeedsPermission
        }
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!dir.exists() && !dir.mkdirs()) return Result.Failed("Download qovluğu açılmır")
        val f = File(dir, FILE_NAME)
        FileOutputStream(f, false).use { it.write(bytes) }
        // paylaşma üçün content:// URI (file:// API 24+-də paylaşıla bilməz)
        val uri = runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DATA, f.absolutePath)
                put(MediaStore.MediaColumns.DISPLAY_NAME, FILE_NAME)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
            }
            app.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
        }.getOrNull()
        return if (uri != null) {
            Result.Saved(uri, DISPLAY_PATH, bytes.size.toLong())
        } else {
            Result.Failed("Fayl yazıldı ($DISPLAY_PATH), amma paylaşma URI-si alına bilmədi")
        }
    }

    /** Paylaşma niyyəti (mesenger/e-poçt). */
    fun shareIntent(uri: Uri): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Qoshul diaqnostika logları")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Logları göndər")
    }

    /** System permission needed (yalnız API ≤ 28). */
    fun permissionNeeded(app: Application): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            app.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
}
