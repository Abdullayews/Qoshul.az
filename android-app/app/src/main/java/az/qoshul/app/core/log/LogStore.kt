package az.qoshul.app.core.log

/*
 * ════════════════════════════════════════════════════════════════════
 * Loop 68 — LOG SAXLATICISI (fayl + rotasiya + yaddaş halqası).
 *
 * Dünya: çağıran istənilən thread (main daxil) — heç vaxt bloklamır:
 * sətir yaddaş halqasına düşür və növbəyə verilir; ayrıca daemon thread
 * fayla yazır. Sətirin vaxtı ÇAĞIRIŞ anında götürülür (sıra düzgunu
 * pozulmur).
 *
 * Rotasiya: app.log → app.1.log → app.2.log (cəmi ~3 × 1.5 MB). Fayl
 * dolanda köhnə fayl silinir, yeni boş açılır.
 *
 * Saf Kotlin (java.io) — JVM unit testlərdə sübutlu.
 * ════════════════════════════════════════════════════════════════════
 */

import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.io.RandomAccessFile
import java.io.Writer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class LogStore(
    private val dir: File,
    private val maxFileBytes: Long = 1_500_000L,
    private val maxFiles: Int = 3,
    private val ringSize: Int = 400,
    private val limiter: LogRateLimiter = LogRateLimiter(),
) : Closeable {

    private open class Entry(val ts: Long, val cat: LogCat, val msg: String)

    private object Poison : Entry(0, LogCat.SYS, "")

    private val lock = Any()
    private val ioLock = Any()
    private val ring = ArrayDeque<Entry>(ringSize)
    private val queue = LinkedBlockingQueue<Entry>(QUEUE_CAPACITY)
    private val inflight = java.util.concurrent.atomic.AtomicInteger()
    private var writer: Writer? = null
    private var thread: Thread? = null

    /** Növbə dolu olanda fayla düşməyən sətir sayı (yaddaş halqasında qalır). */
    @Volatile
    var dropped: Long = 0
        private set

    val logFile: File get() = File(dir, CURRENT)
    val isStarted: Boolean get() = thread != null

    /** Yazıcı thread-i başladır (idempotent). Fayl yazıcı thread-də açılır. */
    fun start() {
        synchronized(lock) {
            if (thread != null) return
            val _r1 = runCatching { dir.mkdirs() }
            thread = Thread({ loop() }, "qoshul-log").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY + 1
                start()
            }
        }
    }

    /**
     * Sətri əlavə edir (qeyri-bloklayan). SDK/NET/RT kateqoriyaları
     * təkrar-limitindən keçir. Maskalama yazıcı tərəfdə edilir —
     * çağıran thread-də regex yükü yoxdur.
     */
    fun add(
        cat: LogCat,
        msg: String,
        ts: Long = System.currentTimeMillis(),
        rateKey: String? = null,
    ) {
        val e: Entry
        synchronized(lock) {
            var m = msg
            if (cat == LogCat.SDK || cat == LogCat.NET || cat == LogCat.RT) {
                val d = limiter.admit(rateKey ?: LogRateLimiter.signature(cat, m), ts)
                if (d < 0) return
                if (d > 0) m = "$m [+${d} oxşar]"
            }
            e = Entry(ts, cat, m)
            ring.addLast(e)
            if (ring.size > ringSize) ring.removeFirst()
        }
        if (!queue.offer(e)) dropped++
    }

    /** Limitsiz variant (çökmə, sessiya başlığı). */
    fun addDirect(cat: LogCat, msg: String, ts: Long = System.currentTimeMillis()) {
        val e = Entry(ts, cat, msg)
        synchronized(lock) {
            ring.addLast(e)
            if (ring.size > ringSize) ring.removeFirst()
        }
        if (!queue.offer(e)) dropped++
    }

    /**
     * Növbədəki hər şeyi dərhal fayla yazır (çağıran thread-də). Çökmə
     * handlerində istifadə olunur — proses bağlanmazdan əvvəl son sətirlər
     * faylda olmalıdır.
     *
     * Yazıcı thread-in növbədən götürüb hələ fayla yazmadığı sətir də
     * gözlənilir ([inflight]) — yoxsa „boş növbə“ görüb qayıtmaq son
     * sətri itirərdi. Gözləmə hədlidir (2 s): disk donarsa proses ilişmir.
     */
    fun flushSync() {
        val deadline = System.nanoTime() + FLUSH_WAIT_NS
        while (true) {
            synchronized(ioLock) {
                val rest = ArrayList<Entry>()
                queue.drainTo(rest)
                // close()-dan sonra gələn Poison boş sətir yazmamalı, yazıcı
                // isə onu görməli (yoxsa çıxmır) → geri növbəyə qoyulur
                if (stripPoison(rest)) queue.offer(Poison)
                if (rest.isNotEmpty()) writeLocked(rest)
                val _r2 = runCatching { writer?.flush() }
                if (inflight.get() == 0 && queue.isEmpty()) return
            }
            if (System.nanoTime() > deadline) return
            try {
                Thread.sleep(2)
            } catch (_: InterruptedException) {
                return
            }
        }
    }

    /** Yaddaş halqasının son [n] sətri (formatlı, maskalı) — köhnədən yeniyə. */
    fun recent(n: Int): List<String> {
        val out = ArrayList<String>()
        synchronized(lock) {
            val from = maxOf(0, ring.size - n)
            for (i in from until ring.size) {
                val e = ring[i]
                out.add(LogFormat.line(e.ts, e.cat, LogRedactor.scrub(e.msg)))
            }
        }
        return out
    }

    /**
     * Faylların sonundakı mətn (köhnədən yeniyə), maksimum [maxBytes].
     * Eksport üçün: Download/qoshul_logs.txt buradan yığılır.
     */
    fun snapshotTail(maxBytes: Long): String {
        val files = ArrayList<File>()
        for (i in maxFiles - 1 downTo 1) {
            val f = File(dir, "$BASE.$i.log")
            if (f.isFile && f.length() > 0) files.add(f)
        }
        if (logFile.isFile && logFile.length() > 0) files.add(logFile)
        var remaining = maxBytes
        val parts = ArrayList<String>()
        for (f in files.asReversed()) {
            if (remaining <= 0) break
            val len = f.length()
            if (len <= remaining) {
                parts.add(readUtf8(f, 0, len))
                remaining -= len
            } else {
                val text = readUtf8(f, len - remaining, remaining)
                // İlk yarım sətri at
                val nl = text.indexOf('\n')
                parts.add(if (nl >= 0) text.substring(nl + 1) else text)
                remaining = 0
            }
        }
        return parts.reversed().joinToString("")
    }

    override fun close() {
        val t = thread ?: return
        queue.offer(Poison)
        val _r3 = runCatching { t.join(2_000) }
        synchronized(lock) { thread = null }
    }

    /** Test/ixtisas üçün: bütün log fayllarını silir. */
    fun wipe() {
        close()
        for (i in 1 until maxFiles) File(dir, "$BASE.$i.log").delete()
        logFile.delete()
    }

    // ── yazıcı thread ──

    private fun loop() {
        synchronized(ioLock) { openWriter() }
        while (true) {
            val first = try {
                queue.poll(2, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                break
            }
            if (first === Poison) break
            val batch = ArrayList<Entry>(BATCH)
            if (first != null) {
                inflight.incrementAndGet()
                batch.add(first)
            }
            queue.drainTo(batch, BATCH - 1)
            // Poison növbənin ortasında da gələ bilər (drainTo ilə) — adi sətir
            // kimi yazılmır (boş `[SYS]` sətri) və loop dayanır
            val poisoned = stripPoison(batch)
            try {
                if (batch.isNotEmpty()) write(batch)
            } finally {
                if (first != null) inflight.decrementAndGet()
            }
            if (poisoned) break
        }
        synchronized(ioLock) { closeWriter() }
    }

    /** [Poison]-u siyahıdan çıxarır; tapılıbsa `true`. */
    private fun stripPoison(batch: MutableList<Entry>): Boolean {
        val i = batch.indexOfFirst { it === Poison }
        if (i < 0) return false
        batch.removeAt(i)
        return true
    }

    private fun write(batch: List<Entry>) {
        synchronized(ioLock) { writeLocked(batch) }
    }

    /** [ioLock] saxlanılırken yazır. */
    private fun writeLocked(batch: List<Entry>) {
        val sb = StringBuilder(batch.size * 160)
        for (e in batch) {
            sb.append(LogFormat.line(e.ts, e.cat, LogRedactor.scrub(e.msg))).append('\n')
        }
        val text = sb.toString()
        var w = writer
        if (w == null) {
            openWriter()
            w = writer
        }
        try {
            w?.write(text)
            w?.flush()
        } catch (_: Exception) {
            // Disk dolu / IO xətası: ən köhnə faylı təmizləyib yenidən aç
            recoverFromIoError()
            val _r4 = runCatching { writer?.write(text); writer?.flush() }
        }
        rotateIfNeeded()
    }

    private fun rotateIfNeeded() {
        val f = logFile
        val len = runCatching { f.length() }.getOrDefault(0L)
        if (len < maxFileBytes) return
        closeWriter()
        // ən köhnə fayl (app.{maxFiles-1}.log) silinir — yoxsa maxFiles=2
        // olanda rotasiya app.2.log yaradıb heç vaxt silmirdi
        File(dir, "$BASE.${maxFiles - 1}.log").delete()
        for (i in maxFiles - 2 downTo 1) {
            val from = File(dir, "$BASE.$i.log")
            if (from.exists()) {
                from.renameTo(File(dir, "$BASE.${i + 1}.log"))
            }
        }
        f.renameTo(File(dir, "$BASE.1.log"))
        openWriter()
    }

    private fun recoverFromIoError() {
        closeWriter()
        // ən köhnə rotasiya faylı
        for (i in maxFiles - 1 downTo 1) {
            val f = File(dir, "$BASE.$i.log")
            if (f.exists()) {
                f.delete()
                break
            }
        }
        openWriter()
    }

    private fun openWriter() {
        writer = runCatching {
            OutputStreamWriter(FileOutputStream(logFile, true), Charsets.UTF_8)
                .buffered(16 * 1024)
        }.getOrNull()
    }

    private fun closeWriter() {
        val _r5 = runCatching { writer?.flush(); writer?.close() }
        writer = null
    }

    private fun readUtf8(f: File, start: Long, len: Long): String {
        RandomAccessFile(f, "r").use { raf ->
            raf.seek(start)
            val buf = ByteArray(len.toInt())
            raf.readFully(buf)
            return String(buf, Charsets.UTF_8)
        }
    }

    private companion object {
        const val BASE = "app"
        const val CURRENT = "app.log"
        const val QUEUE_CAPACITY = 5_000
        const val BATCH = 256
        const val FLUSH_WAIT_NS = 2_000_000_000L
    }
}
