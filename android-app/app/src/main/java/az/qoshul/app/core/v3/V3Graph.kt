package az.qoshul.app.core.v3

import android.content.Context

/**
 * V3 obyekt qrafı (yüngül DI — Hilt bu faza üçün ağır idi; faza 3-də
 * dəyişilə bilər, istifadə nöqtələri yalnız bu singleton-u görür).
 * QoshulApplication.onCreate-də bir dəfə başladılır.
 */
object V3Graph {

    @Volatile private var repoInternal: FeedRepository? = null
    private val lock = Any()

    val repo: FeedRepository
        get() = repoInternal ?: throw IllegalStateException(
            "V3Graph.init(ctx) QoshulApplication-da çağırılmayıb",
        )

    fun init(context: Context) {
        if (repoInternal != null) return
        synchronized(lock) {
            if (repoInternal != null) return
            repoInternal = FeedRepository(
                api = V3Api,
                cache = JsonFileV3Cache(context.applicationContext),
            )
        }
    }
}
