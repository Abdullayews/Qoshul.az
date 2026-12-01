package az.qoshul.app.core.backend

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import az.qoshul.app.core.safety.Safety
import io.github.jan.supabase.realtime.broadcast
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * D-175 (ikinci dalğa): „yazır...“ göstəricisi — YALNIZ Supabase Realtime.
 *
 * Köhnə davranış (SİLİNDİ): öz mesajını göndərəndən sonra 1400ms saxta
 * taymer yandırırdı — qarşı tərəf heç nə yazmasa da „yazır...“ görünürdü.
 *
 * Yeni davranış:
 *  • TYPING BROADCAST: hər chat üçün realtime kanal (`typing:chat:{key}`);
 *    istifadəçi yazanda `typing` hadisəsi yayımlanır (throttle 2s),
 *    qarşı tərəfdən gələn `typing` hadisəsi 6s göstərilir (TTL — stale
 *    göstəriş yoxdur; mesaj gələndə refresh typing-i əvəz edir).
 *  • MESSAGES INSERT: qarşı tərəf mesaj göndərəndə typing-in sönməsi
 *    refresh (SupabaseReader) mesaj siyahısını yeniləyir; TTL zaten
 *    qısa müddətli göstərişi təmizləyir.
 *
 * Konfiqurasiya yoxdursa (PLACEHOLDER/test) heç nə yayımlanmır və
 * göstəriş heç vaxt yanmır (real-time olmadan chat özü də offline-dur).
 */
object TypingIndicator {

    /** Görünən „yazır...“ vəziyyətləri: chatKey → son hadisə vaxtı (mono ms).
     *  Loop 19: Realtime callback thread-i yazır, main hər 500ms oxuyur —
     *  HashMap-in cross-thread görünürlüyü YOXDUR (JMM) → ConcurrentHashMap. */
    private val lastSeen = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Yayımlama throttle pəncərəsi: chatKey → son göndərmə (mono ms). */
    private val lastSent = java.util.concurrent.ConcurrentHashMap<String, Long>()

    /** Loop 19: KANAL SIZINTISI — hər çağırışda `realtime.channel()` YENİ
     *  obyekt YARADIB client-in kanal reyestrində saxlayırdı (heç vaxt
     *  silinmirdi): hər 2 saniyəlik yazma yayını = +1 kanal; 30 dəq söhbət
     *  ≈ 900 yığılmış kanal — hər socket hadisəsində O(n) emal, yavaşlama
     *  + batareya. Artıq chatKey başına TƏK kanal yenidən istifadə olunur
     *  (diskret söhbətlərin sayı ilə sərhədlənir). */
    private val channels = java.util.concurrent.ConcurrentHashMap<String, io.github.jan.supabase.realtime.RealtimeChannel>()

    private fun channelFor(chatKey: String): io.github.jan.supabase.realtime.RealtimeChannel? {
        val c = SupabaseBackend.client ?: return null
        return channels.getOrPut(chatKey) { c.realtime.channel("typing:chat:$chatKey") }
    }

    private const val SHOW_TTL_MS = 6000L
    private const val SEND_THROTTLE_MS = 2000L

    /**
     * „Yazır...“ göstəricisi — chat açıq olan müddətdə:
     *  (a) kanala qoşulub `typing` broadcast hadisələrini dinləyir;
     *  (b) 500ms polling ilə TTL keçib-keçmədiyini yoxlayır.
     */
    @Composable
    fun rememberTyping(chatKey: String): Boolean {
        var typing by remember { mutableStateOf(false) }
        // hadisə dinləyicisi — chatKey dəyişəndə yenidən qur
        LaunchedEffect(chatKey) {
            typing = false
            listenTyping(chatKey)
        }
        // TTL sayğacı — hadisə gələndə yanır, 6s sonra sönməlidir
        LaunchedEffect(chatKey) {
            while (true) {
                val t = lastSeen[chatKey]
                typing = t != null && (System.nanoTime() / 1_000_000 - t) < SHOW_TTL_MS
                delay(500)
            }
        }
        return typing
    }

    /** Öz yazmağımızı yayımla (throttle 2s — hər hərfdə broadcast yox). */
    fun broadcastTyping(chatKey: String, scope: kotlinx.coroutines.CoroutineScope) {
        val now = System.nanoTime() / 1_000_000
        val last = lastSent[chatKey] ?: 0L
        if (now - last < SEND_THROTTLE_MS) return
        lastSent[chatKey] = now
        val ch = channelFor(chatKey) ?: return
        Safety.run("typing:broadcast") {
            scope.launch {
                runCatching {
                    // typed broadcast: JsonPrimitive payload JsonObject-a çevrilir
                    ch.broadcast(
                        event = "typing",
                        message = mapOf("chat" to chatKey),
                    )
                }.onFailure { Safety.onCaught?.invoke("typing:broadcast", it) }
            }
        }
    }

    /** Qarşı tərəfdən typing hadisələrini dinlə (LaunchedEffect daxilində). */
    private suspend fun listenTyping(chatKey: String) {
        val ch = channelFor(chatKey) ?: return
        runCatching { ch.subscribe(blockUntilSubscribed = true) }
            .onFailure {
                Safety.onCaught?.invoke("typing:subscribe", it)
                return // kanal açılmadı — typing göstərilmir (səssiz false)
            }
        // Loop 19: chat bağlananda (LaunchedEffect ləğvi) collect dayanır —
        // kanal KEŞDƏ qalır (yenidən açılışda eyni obyekt yenidən istifadə
        // olunur; abunəlik saxlanılır, yığılma YOXDUR)
        ch.broadcastFlow<Map<String, String>>("typing").collect {
            lastSeen[chatKey] = System.nanoTime() / 1_000_000
        }
    }
}
