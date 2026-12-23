package az.qoshul.app.core.log

/**
 * Təkrar sellənməsinə qarşı sürüşən-pəncərə limiti (D-061 MapLogGate
 * modelinin ümumiləşdirilməsi).
 *
 * Məqsəd: bir xəta dəqiqədə yüzlərlə dəfə təkrarlansa (offline xəritə
 * tile-ları, realtime heartbeat) loqun hamısı eyni sətir olmasın. Hər
 * imza üçün pəncərədə [maxPerWindow] qədər keçir; sonrakılar udulur və
 * sayılır. Pəncərə bitib eyni imza yenidən gələndə udulanların sayı
 * sətrin sonunda bildirilir (`[+37 oxşar]`) — yəni itki yoxdur, yalnız
 * sıxlığı azalır.
 *
 * Single-threaded hesablanır — çağıran kilit saxlayır (LogStore.lock).
 */
class LogRateLimiter(
    private val windowMs: Long = 15_000,
    private val maxPerWindow: Int = 40,
    private val maxKeys: Int = 64,
) {

    private class Slot(var windowStart: Long, var count: Int = 0, var suppressed: Long = 0)

    private val slots = HashMap<String, Slot>()

    /**
     * @param key imza (mesajın rəqəmlərsiz prefiksi)
     * @return `-1` — uduldu; `0` — keçdi, udulan yoxdur; `N > 0` — keçdi,
     *   əvvəlki pəncərədə N oxşar udulmuşdu (sətrə əlavə olunmalıdır).
     */
    fun admit(key: String, now: Long): Long {
        var s = slots[key]
        if (s == null) {
            if (slots.size >= maxKeys) slots.clear()
            s = Slot(now)
            slots[key] = s
        }
        if (now - s.windowStart >= windowMs) {
            val sup = s.suppressed
            s.windowStart = now
            s.count = 1
            s.suppressed = 0
            return sup
        }
        s.count++
        if (s.count > maxPerWindow) {
            s.suppressed++
            return -1
        }
        return 0
    }

    /** Mesaj imzası: kateqoriya + rəqəmləri `#` ilə əvəz edilmiş prefiks. */
    companion object {
        fun signature(cat: LogCat, msg: String, prefixLen: Int = 48): String {
            val p = if (msg.length > prefixLen) msg.substring(0, prefixLen) else msg
            val sb = StringBuilder(cat.tag.length + 1 + p.length)
            sb.append(cat.tag).append('|')
            for (ch in p) {
                sb.append(if (ch.isDigit()) '#' else ch)
            }
            return sb.toString()
        }
    }
}
