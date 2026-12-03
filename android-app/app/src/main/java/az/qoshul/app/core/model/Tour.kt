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
 * Loop 30 (direktiv 1.2/3.3): tur — başlanğıc nöqtəsi, qiymət/depozit,
 * tutum, əlaqə kanalları (zəng/WhatsApp) + mərhələlər siyahısı.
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
) {
    val spotsLeft: Int get() = (capacity - participants).coerceAtLeast(0)
    val isFull: Boolean get() = participants >= capacity
}

/**
 * Loop 30 (direktiv 3.3): tur şirkəti müraciəti — partnyor məkan
 * axını İLƏ EYNİ mərhələlər: forma → göndəriş (TƏSDİQ GÖZLƏYİR) →
 * kod → aktivləşmə → ayrı PIN ilə qorunan panel.
 */
data class TourOperator(
    val id: String,
    val companyName: String,
    val phone: String,
    val email: String,
    val category: String,
    val lat: Double,
    val lng: Double,
    val address: String,
    val submittedAt: LocalDateTime,
    var status: AdminApplyStatus = AdminApplyStatus.PENDING,
    var verifyCode: String = "",
)
