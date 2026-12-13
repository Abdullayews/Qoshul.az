package az.qoshul.app.core.backend

import android.content.ContentResolver
import android.net.Uri

/**
 * V2 (Addım 1): ümumi media yükləmə köməkçisi — „Birlikdə yeni plan quraq“
 * media karuseli (foto + qısa video), eləcə də V2-nin sonrakı səthləri
 * (Şip-Şak snaps, posts) eyni yolu izləyir. Yükləmə Storage REST PUT
 * (SupabaseBackend.uploadFile) üzərindən — yeni asılılıq YOX.
 *
 * Foto: 1280 px-ə qədər sıxılır (JPEG ~85) — uploadUserPhoto patterni.
 * Video: baytlar olduğu kimi ötürülür (mp4), ölçü həddi yoxlanılır.
 */
object MediaUpload {

    /** Hər bir media ölçü həddi (bayt) — event-media bucket limiti 50 MB. */
    const val MAX_VIDEO_BYTES: Long = 40L * 1024 * 1024

    /**
     * Şəkli sıxıb yüklə — [bucket] daxilində `{uid}/{prefix}-{ts}-{i}.jpg`.
     * @return public URL (uğursuzsa Result.failure — çağıran istifadəçiyə
     *         görstərir, səssiz udma YOX).
     */
    suspend fun uploadImage(
        uri: Uri,
        resolver: ContentResolver,
        bucket: String,
        prefix: String,
        index: Int = 0,
        maxSide: Int = 1280,
    ): Result<String> {
        val uid = SupabaseBackend.currentUserId()
            ?: return Result.failure(IllegalStateException("sessiya yoxdur"))
        return runCatching {
            val bmp = android.graphics.BitmapFactory.decodeStream(resolver.openInputStream(uri))
                ?: error("şəkil oxuna bilmədi")
            val scale = if (maxOf(bmp.width, bmp.height) > maxSide)
                maxSide.toFloat() / maxOf(bmp.width, bmp.height) else 1f
            val scaled = if (scale < 1f)
                android.graphics.Bitmap.createScaledBitmap(
                    bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
            else bmp
            try {
                val out = java.io.ByteArrayOutputStream()
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
                SupabaseBackend.uploadFile(
                    path = "$bucket/${SupabaseBackend.currentMediaFolder() ?: uid}/$prefix-${System.currentTimeMillis()}-$index.jpg",
                    bytes = out.toByteArray(),
                    contentType = "image/jpeg",
                ).getOrThrow()
            } finally {
                if (scaled !== bmp) bmp.recycle()
            }
        }
    }

    /**
     * Qısa videonu yüklə — `{bucket}/{uid}/{prefix}-{ts}.mp4`.
     * [MAX_VIDEO_BYTES] həddindən böyük fayl rədd olunur.
     */
    suspend fun uploadVideo(
        uri: Uri,
        resolver: ContentResolver,
        bucket: String,
        prefix: String,
    ): Result<String> {
        val uid = SupabaseBackend.currentUserId()
            ?: return Result.failure(IllegalStateException("sessiya yoxdur"))
        return runCatching {
            val size = resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
                ?: error("video oxuna bilmədi")
            check(size in 1..MAX_VIDEO_BYTES) {
                "Video çox böyükdür (maks. 40 MB) — qısa çəkiliş seç"
            }
            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("video oxuna bilmədi")
            SupabaseBackend.uploadFile(
                path = "$bucket/${SupabaseBackend.currentMediaFolder() ?: uid}/$prefix-${System.currentTimeMillis()}.mp4",
                bytes = bytes,
                contentType = "video/mp4",
            ).getOrThrow()
        }
    }
}
