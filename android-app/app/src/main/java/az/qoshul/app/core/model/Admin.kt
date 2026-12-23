package az.qoshul.app.core.model

import java.time.LocalDateTime

/** Loop 29: aktiv admin məkanının sabit ID-si (Partner kimi təmsil olunur). */
const val ADMIN_VENUE_ID = "admin-venue"

/**
 * ADMIN PANEL domen modelləri — Loop 29 (sahib direktivi 2026-12-03):
 * „Şirkət Qeydiyyatı və Müraciət Forması“ + „Admin Panel“ sistemi.
 *
 * Axın: (1) Ayarlar → „Şirkət hesabına keç“ → məkan müraciət forması →
 * „Göndər“ → TƏSDİQ GÖZLƏYİR; (2) Qoşul komandası e-poçtla şərtləri
 * razılaşdırır + TƏSDİQ KODU göndərir; (3) kod daxil ediləndə panel
 * AKTİVLƏŞİR; (4) hər girişdə müstəqil admin PIN tələb olunur.
 */

/** Müraciətin statusu — „Göndər“ → kod → aktivləşmə. */
enum class AdminApplyStatus(val label: String) {
    /** Formanı göndərilib, Qoşul komandasının cavabı gözlənilir. */
    PENDING("TƏSDİQ GÖZLƏYİR"),

    /** Şərtlər razılaşdırılıb, təsdiq kodu e-poçtla göndərilib. */
    CODE_SENT("KOD GÖNDƏRİLDİ"),

    /** Kod təsdiqlənib — admin panel aktivdir. */
    ACTIVE("AKTİV"),
}

/** Loop 29 (direktiv 1.2): məkan müraciət formasının məlumatları. */
data class AdminApplication(
    val id: String,
    /** Məkanın adı. */
    val venueName: String,
    /** Əlaqə telefonu. */
    val phone: String,
    /** Rəsmi e-poçt — geri dönüş + kommersiya şərtləri üçün. */
    val email: String,
    /** Kateqoriya (drop-down): restoran, kafe, anti-kafe, lounge, pub… */
    val category: String,
    /** Alt-kateqoriya (drop-down). */
    val subcategory: String,
    /** Xəritədə dəqiq konum (pin) — istifadəçilər xəritədə məkanı görür. */
    val lat: Double,
    val lng: Double,
    /** Ünvan təsdiqi — açıq ünvan mətni. */
    val address: String,
    /** Ümumi tutum (nəfər). */
    val capacity: Int,
    /** Sahəsi/böyüklüyü (m²). */
    val sizeSqm: Int,
    /** İş saatları (məs. „10:00 – 23:00“). */
    val hours: String,
    /** Xüsusiyyətlər: Wi-Fi, açıq hava, parkinq, canlı musiqi, tüstüsüz zona… */
    val features: List<String>,
    /** Əsas şəkillər (seçilmiş şəkil URİ-ləri, maks 6). */
    val photos: List<String>,
    val submittedAt: LocalDateTime,
    var status: AdminApplyStatus = AdminApplyStatus.PENDING,
    /** Qoşul komandasının göndərdiyi təsdiq kodu (6 rəqəm). */
    var verifyCode: String = "",
    /** Loop 37 (direktiv 4.3): məkan panelinin cover şəkli (public URL). */
    var coverUrl: String = "",
)

/** Loop 29 (direktiv 3.1): zona tipi — kabinet/otaq, masa/stol, bar yeri, digər. */
enum class AdminZoneType(val label: String) {
    ROOM("Kabinet/Otaq"),
    TABLE("Masa/Stol"),
    BAR("Bar yeri"),
    OTHER("Digər zona"),
}

/** Loop 29 (direktiv 3.2): resursun canlı statusu — admin tərəfindən idarə olunur. */
enum class AdminZoneStatus(val label: String) {
    OPEN("AÇIQ"),
    BUSY("MƏŞĞUL"),
    CLOSED("BAĞLI"),
}

/** Loop 29 (direktiv 4.1/4.2): zona üzrə məcburi depozit qaydası. */
data class AdminDeposit(
    /** Məbləğ (₼) — məcburi depozit. */
    val amount: Int,
    /** Tətbiq olunacaq saat aralığı (daxil) — məs. 19:00-dan 23:00-ə. */
    val fromHour: Int,
    val toHour: Int,
    /** Yalnız həftəsonu/xüsusi günlərdə tətbiq olunur. */
    val weekendOnly: Boolean,
    /** Qısa qeyd/şərt mətni (məs. „şou proqramı günləri 50 ₼“). */
    val note: String,
)

/** Loop 29 (direktiv 3.1/4.1): bir resurs — zona/masa/kabinet/bar yeri. */
data class AdminZone(
    val id: String,
    val name: String,
    val type: AdminZoneType,
    /** Tutum — neçə nəfərlik. */
    val capacity: Int,
    var status: AdminZoneStatus = AdminZoneStatus.OPEN,
    /** Zona üzrə depozit qaydası; null = depozitsiz (adi masa). */
    var deposit: AdminDeposit? = null,
)

/** Loop 29 (direktiv 3.2b): rezervasiya mənbəyi — platforma daxili/kənar. */
enum class AdminResvSource(val label: String) {
    APP("Tətbiqdən"),
    PHONE("Telefon"),
    WHATSAPP("WhatsApp"),
    WALKIN("Yerində gələn"),
}

/**
 * Loop 29 (direktiv 3.3): admin rezervasiyası — həm tətbiqdən gələn, həm də
 * adminin əl ilə daxil etdiyi kənar rezervasiyalar (telefon/WhatsApp/yerində).
 * Status ResvStatus üzərindən: GÖZLƏYİR / TƏSDİQLƏNDİ / İSTİFADƏ OLUNDU /
 * LƏĞV EDİLDİ / GƏLMƏDİ.
 */
data class AdminReservation(
    val id: String,
    val customerName: String,
    val customerPhone: String,
    val zoneId: String,
    val zoneName: String,
    val date: String,
    val time: String,
    val party: Int,
    val source: AdminResvSource,
    val deposit: Int,
    val createdAt: LocalDateTime,
    var status: ResvStatus = ResvStatus.PENDING,
)

/** Loop 29 (direktiv 5.2): admin təklifi — „Partnyor endirimləri“ blokunda görünür. */
data class AdminOffer(
    val id: String,
    /** Loop 29 (5.2 redaktə üçün var). */
    var label: String,
    /** Faiz endirimi (0 = yalnız Coin təklifi). */
    var percent: Int,
    /** Coin qiyməti (0 = pulsuz/endirimli giriş). */
    var xpPrice: Int,
    var active: Boolean = true,
)
