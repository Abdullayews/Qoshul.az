package az.qoshul.app.core.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * v0.110 „SİSTEM DİLİ“ YENİDƏNQURMASI (sahib direktivi 2026-12-12: „bütün
 * proqramın dizayn hissəsini sıfırdan yaz, tam iOS stilində ama tamamilə
 * indikindən fərqli, yalnız məntiq qalır“): rəng sistemi APPLE iOS HIG
 * sistem-rəng dilinə keçir — köhnə „pastel glass + aurora“ dili LƏĞV.
 *
 * YENİ VİZUAL DİL (Apple rəng dəyərləri — HIG „System colors“):
 *  • FON: systemGroupedBackground (#F2F2F7 ağ / #000000 qara) — inset
 *    grouped list dili: AĞ kartlar fonda, ayırıcılar hairline;
 *  • BREND: Apple GREEN ailəsi — dolgu #248A3D (Apple-ın „darkened green“
 *    düymə variantı — ağ mətn üzərində 4.9:1, AA), tint/mətn #1F7A35
 *    (işıq) və #30D158 (Apple dark green — tünd səthlərdə 8:1+);
 *  • NEYTRALLAR: label #000, secondaryLabel #636366, separator #D1D1D6,
 *    systemFill #E9E9EB, orange #FF9500, red #D70015, blue #007AFF
 *    („mənim yerim“) — Apple-in rəsmi dəyərləri;
 *  • QARA MOD: iOS dark — #000 fon, kart #1C1C1E (elevated), separator
 *    #38383A; AMOLED: kart #0F0F11 + haşiyə (OLED piksel söndürmə).
 *
 * Arxitektura DƏYİŞMİR: Q dinamik snapshot tokenləri (~700 oxunuş nöqtəsi),
 * DesignColor (istifadəçinin öz rəng seçimi qorunur — GREEN/GOLD), modlar
 * (Ağ/Qara/Amoled), palette() cədvəli, WCAG kontrast sınağı (CI) — hamısı
 * qalır; YALNIZ dəyərlər iOS sistem dəyinə dəyişir.
 */
enum class DesignColor(val label: String) {
    GREEN("Yaşıl"), GOLD("Qızılı");

    /** Seçim dialoqundakı nümayiş rəngi (swatch) — brend doldurması. */
    val swatch: Color get() = if (this == GREEN) Color(0xFF248A3D) else Color(0xFFF0C75E)
}

/** Dizayn modu — Ağ (default) / Qara / Amoled. */
enum class DesignMode(val label: String) { LIGHT("Ağ"), DARK("Qara"), AMOLED("Amoled") }

/**
 * Q dizayn tokenləri — token ADLARI dəyişmir (ekranlar eyni adlarla oxuyur);
 * dəyərlər iOS HIG sistem-rəng dilindədir.
 */
object Q {
    // — :root tokenləri (snapshot-backed; başlanğıc = AĞ + YAŞIL) —
    var background by mutableStateOf(Color(0xFFF2F2F7))
        private set
    var foreground by mutableStateOf(Color(0xFF000000))
        private set
    var card by mutableStateOf(Color(0xFFFFFFFF))
        private set
    var primary by mutableStateOf(Color(0xFF248A3D))
        private set
    var primaryFg by mutableStateOf(Color(0xFFFFFFFF))
        private set
    var primaryText by mutableStateOf(Color(0xFF1B7030))
        private set
    var secondary by mutableStateOf(Color(0xFFE4F8E9))
        private set
    var muted by mutableStateOf(Color(0xFFE9E9EB))
        private set
    var mutedFg by mutableStateOf(Color(0xFF636366))
        private set
    var accent by mutableStateOf(Color(0xFFFF9500))
        private set
    var accentFg by mutableStateOf(Color(0xFF5C2F00))
        private set
    var destructive by mutableStateOf(Color(0xFFD70015))
        private set
    var border by mutableStateOf(Color(0xFFD1D1D6))
        private set

    // — törəmə rənglər —
    var rankBadgeBg by mutableStateOf(Color(0xFFFDF2D4))
        private set
    var overlayDark by mutableStateOf(Color(0xFF000000))
        private set
    var photoShade by mutableStateOf(Color(0xFF0A0A0A))
        private set
    var glass by mutableStateOf(Color(0xC8EBEBF0)) // iOS material (ağ ~78%)
        private set
    var glassBorder by mutableStateOf(Color(0xFFEBEBF0))
        private set

    // AiBox fonu (brend ~8% + kart tonu)
    var aiBoxBg by mutableStateOf(Color(0xFFEAF9EE))
        private set

    // rezerv status çipi (rejected/noShow — iOS red 12%)
    var resvRejectedBg by mutableStateOf(Color(0xFFFFE3E0))
        private set

    // U3.3 (UI-24): adlı rəng tokenləri — Color.* hardcode QADAĞASI (QAYDA U1).
    // Semantik cütlüklər (primary/primaryFg modelində) — bütün modlarda sabit:
    val photoFg = Color(0xFFFFFFFF)       // mətn/ikon ŞƏKİL üzərində (photoShade fonu)
    val mapPin = Color(0xFFFFFFFF)        // xəritə markerləri (stroke/fill/text)
    val qrLight = Color(0xFFFFFFFF)       // QR işıq modulları (skan oxunuşu üçün ağ)
    val destructiveFg = Color(0xFFFFFFFF) // destructive konteynerin məzmunu

    // D-161: rəsmi Google giriş düyməsi (ağ fon + qara mətn) — brand
    // tələbi: bütün modlarda SABİT rənglər (Google logo öz rəngini daşıyır).
    val googleBtnBg = Color(0xFFFFFFFF)   // Google düymə fonu
    val googleBtnFg = Color(0xFF1F1F1F)   // Google düymə mətni

    // „mənim yerim“ göstəricisi (xəritə) — Apple blue
    var myLocation by mutableStateOf(Color(0xFF007AFF))
        private set

    // tile fallback fonu (offline/test)
    var tileFallback by mutableStateOf(Color(0xFFEFEFF4))
        private set

    // avatar stack dairələri (event_card) — Apple green ailəsi
    var avatarColors by mutableStateOf(
        listOf(Color(0xFFB7F0C4), Color(0xFF8BE3A0), Color(0xFFD6F8DE))
    )
        private set

    // dolğu düymələrinin tünd ucu (gradient istifadə edən köhnə çağırışlar üçün)
    var primaryDeep by mutableStateOf(Color(0xFF1B6E30))
        private set

    // shimmer rəngləri
    var shimmerBase by mutableStateOf(Color(0xFFEDEDF0))
        private set
    var shimmerHighlight by mutableStateOf(Color(0xFFF8F8FA))
        private set

    /** Qara modduru? (Qara/Amoled — Theme.kt sistem bar görünüşü + şüşə tonu) */
    var isDark by mutableStateOf(false)
        private set

    /** Cover şəkli üzərində ikon xətləri — hər modda AĞ (iOS foto dili). */
    val iconOnPhoto = Color(0xFFFFFFFF)

    /**
     * Dizayn seçimini bütün tokenlərə tətbiq et. Ayarlardakı „Dizayn“
     * bölməsi çağırır; yazılar snapshot olduğundan bütün kompozisiyalar
     * dərhal yenilənir.
     */
    fun apply(color: DesignColor, mode: DesignMode) {
        val p = palette(color, mode)
        background = p.background; foreground = p.foreground; card = p.card
        primary = p.primary; primaryFg = p.primaryFg; primaryDeep = p.primaryDeep
        primaryText = p.primaryText
        secondary = p.secondary; muted = p.muted; mutedFg = p.mutedFg
        accent = p.accent; accentFg = p.accentFg; destructive = p.destructive
        border = p.border; rankBadgeBg = p.rankBadgeBg
        overlayDark = p.overlayDark; photoShade = p.photoShade
        glass = p.glass; glassBorder = p.glassBorder; aiBoxBg = p.aiBoxBg
        resvRejectedBg = p.resvRejectedBg; myLocation = p.myLocation
        tileFallback = p.tileFallback; avatarColors = p.avatarColors
        shimmerBase = p.shimmerBase; shimmerHighlight = p.shimmerHighlight
        isDark = mode != DesignMode.LIGHT
    }

    // radiuslar (dp) — v0.110 iOS HIG: Apple „continuous corner“ dili —
    // kartlar 12dp, orta elementlər 8dp, kiçik 6dp, kapsullar 50%.
    // (Köhnə yumşaq-20 dili ləğv — iOS səthləri daha kəskin küncdür.)
    const val rSm = 6.0
    const val rMd = 8.0
    const val rLg = 12.0
    const val rXl = 14.0
    const val rMap = 12.0
    const val rAiBox = 12.0

    /** Kapsul radiusu (PERCENT, dp deyil!) — `RoundedCornerShape(Q.rPill)`
     * hər hündürlükdə tam-yuvarlaq (kapsul) forma verir: düymələr, çiplər. */
    const val rPill = 50
}

/**
 * Bir dizayn kombinasiyasının tam token dəsti. `palette()` (rəng × mod)
 * ilə qurulur — brend tonları rəngdən, neytrallar moddan asılıdır.
 */
private class PaletteTokens(
    val background: Color, val foreground: Color, val card: Color,
    val primary: Color, val primaryFg: Color, val primaryDeep: Color,
    val primaryText: Color,
    val secondary: Color, val muted: Color, val mutedFg: Color,
    val accent: Color, val accentFg: Color, val destructive: Color, val border: Color,
    val rankBadgeBg: Color, val overlayDark: Color, val photoShade: Color,
    val glass: Color, val glassBorder: Color, val aiBoxBg: Color,
    val resvRejectedBg: Color, val myLocation: Color, val tileFallback: Color,
    val avatarColors: List<Color>, val shimmerBase: Color, val shimmerHighlight: Color,
)

/**
 * Brend ton dəsti — dolgu (primary) hər modda SABİT brend rəngidir (Apple
 * modeli: dolgu üçün „darkened“ variant, tint üçün canlı sistem rəngi);
 * mətn tonu (primaryText) moda görə tünd/işıq variant alır. Kontrastlar
 * scripts/contrast_audit.py + PaletteContrastTest (CI) ilə bağlanılıb:
 * primaryText ən çətin səthdə (secondary) belə ≥4.5:1.
 */
private class BrandSet(
    val primary: Color, val primaryFg: Color, val primaryDeep: Color,
    val primaryTextLight: Color, val primaryTextDark: Color,
    val secondaryLight: Color, val secondaryDark: Color,
    val aiBoxLight: Color, val aiBoxDark: Color,
    val tileLight: Color, val tileDark: Color, val tileAmoled: Color,
    val avatarLight: List<Color>, val avatarDark: List<Color>,
)

private fun brandSet(color: DesignColor) = when (color) {
    // YAŞIL — Apple GREEN ailəsi: dolgu #248A3D (darkened green — ağ mətn
    // 4.9:1 AA), tint #1F7A35 (işıq) / #30D158 (Apple dark green).
    DesignColor.GREEN -> BrandSet(
        primary = Color(0xFF248A3D),
        primaryFg = Color(0xFFFFFFFF),
        primaryDeep = Color(0xFF1B6E30),
        primaryTextLight = Color(0xFF1B7030),
        primaryTextDark = Color(0xFF30D158),
        secondaryLight = Color(0xFFE4F8E9), secondaryDark = Color(0xFF123521),
        aiBoxLight = Color(0xFFEAF9EE), aiBoxDark = Color(0xFF0E2617),
        tileLight = Color(0xFFEFEFF4), tileDark = Color(0xFF1B1B1E), tileAmoled = Color(0xFF131316),
        avatarLight = listOf(Color(0xFFB7F0C4), Color(0xFF8BE3A0), Color(0xFFD6F8DE)),
        avatarDark = listOf(Color(0xFF2E7D43), Color(0xFF255F35), Color(0xFF3A9455)),
    )
    // QIZILI — istifadəçinin seçimi qorunur (Apple yellow dili ilə):
    // dolgu #F0C75E + tünd mətn #3A2B07 (8.2:1), tint #7E5812 / #EAC66C.
    DesignColor.GOLD -> BrandSet(
        primary = Color(0xFFF0C75E),
        primaryFg = Color(0xFF3A2B07),
        primaryDeep = Color(0xFFD9AE55),
        primaryTextLight = Color(0xFF7E5812),
        primaryTextDark = Color(0xFFEAC66C),
        secondaryLight = Color(0xFFF9EFD6), secondaryDark = Color(0xFF3A3013),
        aiBoxLight = Color(0xFFFAF3E1), aiBoxDark = Color(0xFF2B2410),
        tileLight = Color(0xFFF5F0E2), tileDark = Color(0xFF171308), tileAmoled = Color(0xFF131006),
        avatarLight = listOf(Color(0xFFEBD9A8), Color(0xFFE3C77E), Color(0xFFF4E7C4)),
        avatarDark = listOf(Color(0xFF8A6F35), Color(0xFFA5853E), Color(0xFF6F5726)),
    )
}

/** Qara/AMOLED mod neytralları — iOS dark dili (#000 + elevated kart). */
private class DarkNeutrals(
    val bg: Color, val card: Color, val muted: Color, val mutedFg: Color,
    val border: Color, val shimmerBase: Color, val shimmerHighlight: Color,
)

private fun darkNeutrals(amoled: Boolean) = if (amoled) DarkNeutrals(
    bg = Color(0xFF000000), card = Color(0xFF0F0F11), muted = Color(0xFF1A1A1C),
    mutedFg = Color(0xFF9C9CA1), border = Color(0xFF232326),
    shimmerBase = Color(0xFF1A1A1C), shimmerHighlight = Color(0xFF242426),
) else DarkNeutrals(
    bg = Color(0xFF000000), card = Color(0xFF1C1C1E), muted = Color(0xFF2C2C2E),
    mutedFg = Color(0xFF9C9CA1), border = Color(0xFF38383A),
    shimmerBase = Color(0xFF1C1C1E), shimmerHighlight = Color(0xFF26262A),
)

/**
 * Dizayn kombinasiyası → token dəsti (iOS HIG sistem-rəng cədvəli).
 * Sınaq: PaletteContrastTest (WCAG riyaziyyatı) + DesignSettingsTest
 * (apply matrisi).
 */
private fun palette(color: DesignColor, mode: DesignMode): PaletteTokens {
    val b = brandSet(color)
    val dark = mode != DesignMode.LIGHT
    val amoled = mode == DesignMode.AMOLED
    return if (!dark) {
        // iOS LIGHT: grouped fon + ağ kartlar + hairline separator
        PaletteTokens(
            background = Color(0xFFF2F2F7), foreground = Color(0xFF000000), card = Color(0xFFFFFFFF),
            primary = b.primary, primaryFg = b.primaryFg, primaryDeep = b.primaryDeep,
            primaryText = b.primaryTextLight,
            secondary = b.secondaryLight, muted = Color(0xFFE9E9EB), mutedFg = Color(0xFF636366),
            accent = Color(0xFFFF9500), accentFg = Color(0xFF5C2F00),
            destructive = Color(0xFFD70015), border = Color(0xFFD1D1D6),
            rankBadgeBg = Color(0xFFFDF2D4), overlayDark = Color(0xFF000000), photoShade = Color(0xFF0A0A0A),
            glass = Color(0xC8EBEBF0), glassBorder = Color(0xFFEBEBF0), aiBoxBg = b.aiBoxLight,
            resvRejectedBg = Color(0xFFFFE3E0), myLocation = Color(0xFF007AFF),
            tileFallback = b.tileLight,
            avatarColors = b.avatarLight,
            shimmerBase = Color(0xFFEDEDF0), shimmerHighlight = Color(0xFFF8F8FA),
        )
    } else {
        val n = darkNeutrals(amoled)
        PaletteTokens(
            background = n.bg, foreground = Color(0xFFF2F2F7), card = n.card,
            primary = b.primary, primaryFg = b.primaryFg, primaryDeep = b.primaryDeep,
            primaryText = b.primaryTextDark,
            secondary = b.secondaryDark, muted = n.muted, mutedFg = n.mutedFg,
            accent = Color(0xFFFF9F0A), accentFg = Color(0xFF5C2F00),
            // iOS dark red — tünd səthlərdə parlaq variant
            destructive = Color(0xFFFF453A), border = n.border,
            rankBadgeBg = Color(0xFF33290F), overlayDark = Color(0xFF000000),
            photoShade = Color(0xFF000105),
            glass = Color(0xB31C1C1E), glassBorder = Color(0xFF2C2C2E), aiBoxBg = b.aiBoxDark,
            resvRejectedBg = Color(0xFF3B1D20), myLocation = Color(0xFF0A84FF),
            tileFallback = if (amoled) b.tileAmoled else b.tileDark,
            avatarColors = b.avatarDark,
            shimmerBase = n.shimmerBase, shimmerHighlight = n.shimmerHighlight,
        )
    }
}
