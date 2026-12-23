package az.qoshul.app.core.model

import java.time.LocalDateTime

/**
 * TUR SİSTEMİ modelləri — Loop 30 (sahib direktivi 2026-12-03):
 * „Partnyor Məkanlar, Tur Şirkətləri / Turlar və İstifadəçi Eventləri
 * üzrə vahid arxitektura və ortaq sistem məntiqi“.
 *
 * Vahid prinsip: tur mərhələləri (toplanış, marşrut, fasilə, düşərgə,
 * aktivlik) hər biri EYNİ QoshulEvent modeli üzərində qeyd olunur
 * (source = TUR, tourId bağı ilə) — istifadəçi həm bütöv tura, həm də
 * ayrılıqda event cədvəlinə baxır.
 */

/** Loop 30 (direktiv 1.1a): eventin mənbəyi — vahid Event mühərriki. */
enum class EventSource(val label: String) {
    /** İstifadəçinin yaratdığı sosial/maraq eventi. */
    USER("İstifadəçi eventi"),

    /** Partnyor məkanın xüsusi tədbiri/kampaniyası. */
    PARTNER("Partnyor tədbiri"),

    /** Tur şirkətinin tur mərhələsi (bağlı tur ID-si ilə). */
    TUR("Tur aktivliyi"),
}

/**
 * Loop 30 (direktiv 4.2): aydın status etiketləri — təsdiqlənib,
 * gözləmədə (moderasiya baxışında), ləğv edilib; „doludur“ isFull-dən
 * törəyir (iştirakçı limiti dolduqda avtomatik).
 */
enum class EventModStatus(val label: String) {
    APPROVED("TƏSDİQLƏNİB"),
    PENDING_MOD("GÖZLƏMƏDƏ"),
    CANCELLED("LƏĞV EDİLİB"),
}

/** Loop 30 (direktiv 1.2): tur mərhələsinin növü. */
enum class TourStageKind(val label: String) {
    MEETUP("Toplanış"),
    ROUTE("Marşrut nöqtəsi"),
    BREAK("Fasilə"),
    CAMP("Düşərgə"),
    ACTIVITY("Aktivlik"),
}

/**
 * Loop 30 (direktiv 1.2): tur mərhələsi — hər mərhələ eyni zamanda
 * QoshulEvent kimi qeyd olunur (linkedEventId bağı ilə).
 */
data class TourStage(
    val id: String,
    val title: String,
    val kind: TourStageKind,
    val date: String,
    val epochDay: Int,
    val time: String,
    val location: String,
    val lat: Double,
    val lng: Double,
    val durationMin: Int = 60,
    /** Mərhələ üzrə ayrıca yer sayı; 0 = turun ümumi tutumu. */
    val capacity: Int = 0,
    val linkedEventId: String? = null,
)

/**
 * Loop 37 (direktiv 6.2 — „Tur üçün Xüsusi Axın“): marşrut dayanacağı —
 * avtobus turlarının toplanış/istirahət nöqtələri (vaxt + yer + qeyd).
 * İştirakçı tərəfində VERTİKAL MARŞRUT TİMELAYNI kimi göstərilir.
 */
data class TourStop(
    val id: String,
    /** Dayanacaq vaxtı (məs. „07:30“). */
    val time: String,
    /** Dayanacağın adı (məs. „Gəncə avtovağzalı“). */
    val name: String,
    val note: String = "",
)

/**
 * Loop 30 (direktiv 1.2/3.3): tur — başlanğıc nöqtəsi, qiymət/depozit,
 * tutum, əlaqə kanalları (zəng/WhatsApp) + mərhələlər siyahısı.
 * Loop 37 (direktiv 6.2): nəqliyyat parametrləri — avtobus növü,
 * oturacaq sayı və marşrut dayanacaqları (adi tədbirdən fərqli axın).
 */
data class Tour(
    val id: String,
    val title: String,
    val category: String,
    val company: String,
    val description: String,
    /** 0 = ödənişsiz. */
    val priceAzn: Int,
    val depositAzn: Int = 0,
    val capacity: Int,
    var participants: Int = 0,
    val startDate: String,
    val epochDay: Int,
    /** Başlama saatı (məs. „09:00“). */
    val time: String = "09:00",
    val startPoint: String,
    val lat: Double,
    val lng: Double,
    /** Əlaqə: zəng üçün telefon. */
    val phone: String,
    /** Əlaqə: WhatsApp nömrəsi (rəqəmlər). */
    val whatsapp: String,
    val stages: MutableList<TourStage> = mutableListOf(),
    /** 4.2: şikayət edilibsə moderasiya baxışında. */
    var reported: Boolean = false,
    var cancelled: Boolean = false,
    // ── Loop 37 (direktiv 6.2): tur xüsusi parametrləri ──
    /** Nəqliyyat növü („Avtobus (45+)“, „Minibus (10-15)“…; boş = qeyd olunmayıb). */
    val busType: String = "",
    /** Oturacaq sayı (0 = göstərilmir). */
    val seatCount: Int = 0,
    /** Marşrut dayanacaqları (vizual timeline üçün). */
    val routeStops: MutableList<TourStop> = mutableListOf(),
) {
    val spotsLeft: Int get() = (capacity - participants).coerceAtLeast(0)
    val isFull: Boolean get() = participants >= capacity

    /** Loop 37: vizual doluluq — oturacaq dolma faizi (0..100). */
    val seatFillPct: Int
        get() = if (seatCount > 0) (participants * 100 / seatCount).coerceIn(0, 100) else 0
}

/**
 * Loop 37 (direktiv 4.3 — „status paylaşımları“): biznes status postu —
 * təsdiqlənmiş məkan/tur şirkəti sahibinin öz auditoriyası üçün qısa
 * yayını („Bu həftə sonu canlı musiqi!“, „Marşruta 2 yer əlavə olundu“).
 */
data class BusinessStatusPost(
    val id: String,
    /** VENUE = məkan paneli · TOUR = tur şirkəti paneli. */
    val scope: String,
    val author: String,
    val text: String,
    val createdAt: LocalDateTime,
)

/**
 * Loop 30 (direktiv 3.3): tur şirkəti müraciəti — partnyor məkan
 * axını İLƏ EYNİ mərhələlər: forma → göndəriş (TƏSDİQ GÖZLƏYİR) →
 * kod → aktivləşmə → ayrı PIN ilə qorunan panel.
 */
data class TourOperator(
    val id: String,
    val companyName: String,
    /** Loop 37 (4.3): panel üzərindən redaktə olunur — var. */
    var phone: String,
    var email: String,
    var category: String,
    val lat: Double,
    val lng: Double,
    var address: String,
    val submittedAt: LocalDateTime,
    var status: AdminApplyStatus = AdminApplyStatus.PENDING,
    var verifyCode: String = "",
    // ── Loop 37 (direktiv 4.3/4.2): panel üzərindən profil redaktəsi ──
    /** Alt-kateqoriya (4.2: genişləndirilmiş seçim). */
    var subcategory: String = "",
    /** Parkın həcmi / nəqliyyat sayı (məs. „3 minibus“). */
    var fleetSize: String = "",
    /** Panel şirkət cover şəkli (storage public URL). */
    var coverUrl: String = "",
)
