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
     *  (diskret söhbətlərin sayı ilə sərhədlənir).
     *
     *  Loop 20: abunəlik artıq canlı dinləyici ilə sərhədlənir — son
     *  dinləyici çıxanda (söhbət bağlanır) kanal removeChannel ilə
     *  qapatılır və keşdən silinir; uzun sessiyada açılmış N söhbət
     *  N həmişə-abunə kanal buraxmır (batareya/trafik). */
    private class TypingChannel(
        val client: io.github.jan.supabase.SupabaseClient,
        val channel: io.github.jan.supabase.realtime.RealtimeChannel,
    )

    private val channels = java.util.concurrent.ConcurrentHashMap<String, TypingChannel>()

    /** Refcount: eyni chatKey üçün canlı dinləyici sayı. */
    private val listeners = java.util.concurrent.ConcurrentHashMap<String, Int>()

    private fun channelFor(chatKey: String): io.github.jan.supabase.realtime.RealtimeChannel? {
        val c = SupabaseBackend.client ?: return null
        // AND-001: plugin quraşdırılmayıbsa və ya kanal açılmırsa ekran çökməsin.
        return runCatching {
            channels.getOrPut(chatKey) {
                TypingChannel(c, c.realtime.channel("typing:chat:$chatKey"))
            }.channel
        }.getOrNull()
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

    /** Qarşı tərəfdən typing hadisələrini dinlə (LaunchedEffect daxilində).
     *  Loop 20: refcount — son dinləyici çıxanda kanal QAPATILIR
     *  (removeChannel + keş təmizliyi; NonCancellable: ləğv zamanı da).
     *
     *  Loop 25 (Telegram MessagesController pariteti — benchmark review A/F):
     *  əvvəl `channels[chatKey] ?: return` idi — kanal YALNIZ yazan tərəfdə
     *  (broadcastTyping) yaradılırdı → alıcı çatı açanda kanal yox idi,
     *  dinləyici abunə OLmurdu və typing HƏR VAXT işləmirdi. İndi:
     *  dinləyici özü channelFor ilə kanalı yaradır. */
    private suspend fun listenTyping(chatKey: String) {
        // əvvəlcə refcount — hər exit yolunda (xəta daxil) azalır
        listeners.merge(chatKey, 1, Int::plus)
        try {
            val ch = channelFor(chatKey) ?: return
            runCatching { ch.subscribe(blockUntilSubscribed = true) }
                .onFailure {
                    Safety.onCaught?.invoke("typing:subscribe", it)
                    // Loop 68: Realtime abunə uğursuzluğu diaqnostikada görünür
                    az.qoshul.app.core.log.AppLog.rt("typing kanalı abunə olunmadı: $chatKey")
                    // abunə alınmadı — kanal keşdə qalmasın (növbəti açılış
                    // yenidən cəhd etsin; sızıntı yox)
                    channels.remove(chatKey)
                    return // typing göstərilmir (səssiz false)
                }
            az.qoshul.app.core.log.AppLog.rt("typing kanalı abunə olundu: $chatKey")
            try {
                ch.broadcastFlow<Map<String, String>>("typing").collect { payload ->
                    // Loop 25: kanal adı toqquşa bilər (aynı başlıqlı çatlar) —
                    // gələn payload-dakı açar BİZİM chatKey-dirsə qəbul et
                    if (payload["chat"] == chatKey) {
                        lastSeen[chatKey] = System.nanoTime() / 1_000_000
                    }
                }
            } catch (c: kotlinx.coroutines.CancellationException) {
                throw c // ləğv normal həyat dövrüdür — udulmur
            } catch (t: Throwable) {
                // pozulmuş payload/deserializasiya xətası tətbiqi çökdürməsin
                Safety.onCaught?.invoke("typing:listen", t)
            }
        } finally {
            val left = listeners.merge(chatKey, -1, Int::minus) ?: 0
            if (left <= 0) {
                listeners.remove(chatKey, 0)
                val rec = channels.remove(chatKey)
                lastSeen.remove(chatKey)
                lastSent.remove(chatKey)
                if (rec != null) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                        runCatching { rec.client.realtime.removeChannel(rec.channel) }
                            .onFailure {
                                Safety.onCaught?.invoke("typing:removeChannel", it)
                            }
                    }
                }
            }
        }
    }
}
