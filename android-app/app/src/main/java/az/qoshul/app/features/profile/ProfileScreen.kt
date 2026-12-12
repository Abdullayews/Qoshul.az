package az.qoshul.app.features.profile

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.data.Taxonomy
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.model.badgeDefs
import az.qoshul.app.core.model.taskDefs
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.countUpAsState
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.BadgeChip
import az.qoshul.app.core.ui.CommunityBanner
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.RankBadge
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.Segmented
import az.qoshul.app.core.ui.XpBar
import az.qoshul.app.features.auth.QoshulTextField
import az.qoshul.app.features.events.EventCard
import az.qoshul.app.features.events.EventDetailSheet

/*
 * PROFİL — Loop 27 yenidənqurması (sahib direktivi 2026-12-03, 7 bənd):
 *
 *  1) BAŞLIQ + BANER: cover funksional (upload → ImageEditor COVER → set_cover,
 *     0014-də +15 cover-set award); DINAMIK STATUS — adın altındakı vəziyyət
 *     nailiyyətlərlə dəyişir (səviyyə, test tipi, nişan sayı, giriş seriyası);
 *     QAZANILMIŞ NİŞANLAR başlıqda ad+status yanında ÜFQİ yan-yana düzülür.
 *  2) SUGO TEQLƏRİ: maraqlar kiçik yığcam bloklar; klik → geniş idarəetmə
 *     paneli (axtarış + 89 kateqoriya; əlavə et / artır / azalt).
 *  4) INFORMATION BLOKU: boy, çəki, peşə, təhsil (0014 height_cm/weight_kg)
 *     alt-alta, təmiz estetik sətirlərlə.
 *  5) ALT PANEL: rezervlər, kuponlar, peşəkarlıq səviyyəsi, Qoşul Coin və
 *     endirimlər — VAHİD balanslı paneldə (2×2 şəbəkə + progress altlığı).
 *  6) DOSTLAR: köhnə „Nailiyyətlər“ tabı LƏĞV — yerinə funksional Dostlar
 *     siyahısı (gələn sorğular / qəbul edilmişlər / sil / tədbirə dəvət).
 *
 * Qorunan audit invariantları: D-204 (cover ARXADA 150dp Q.rLg, avatar
 * 126dp BottomCenter), D-185 (• ${st.loginStreak}), D-193 (PullToRefreshBox
 * + engine.refreshFromServer()), D-054 (FlowRow), D-055 (kart detala açılır).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    engine: AppEngine,
    nav: NavState,
    onFinishActivity: (QoshulEvent) -> Unit = {},
    onOpenChat: (QoshulEvent) -> Unit = {},
) {
    var tab by remember { mutableIntStateOf(0) }
    var detailEvent by remember { mutableStateOf<QoshulEvent?>(null) }
    val st by engine.state.collectAsStateWithLifecycle()
    val prog = remember(st.xp) { XpRules.xpProgress(st.xp) }

    // ═══ V2 (Addım 7): PROFİL TABLARI — Görüşlər (sub-filtr) / Paylaşımlar /
    // Cavablar / Dostlar (spec: „Tədbirlərim/Yadda saxlanılanlar/Dostlar →
    // Görüşlər (İştirak etdiyi/Təşkil etdiyi/Keçmiş)/Paylaşımlar/Cavablar“) ═══
    var meetFilter by remember { mutableIntStateOf(0) }
    val mine = st.events.filter { it.id in st.joined || it.id in st.pending }
    val saved = st.events.filter { it.id in st.saved }
    val hosted = st.events.filter { it.host == st.profileName && !it.past }
    val pastOnes = st.events.filter {
        it.past && (it.id in st.joined || it.host == st.profileName)
    }
    val tabList = when (meetFilter) {
        1 -> hosted
        2 -> saved
        3 -> pastOnes
        else -> mine
    }
    // Paylaşımlar/Cavablar tabları üçün server datası (posts_by_author /
    // replies_by_author — 0035 RPC; EcosystemBackend hostile-parse qatı)
    var myPosts by remember {
        mutableStateOf<List<az.qoshul.app.core.model.CommunityPost>>(emptyList())
    }
    var myReplies by remember {
        mutableStateOf<List<az.qoshul.app.core.model.PostReply>>(emptyList())
    }
    LaunchedEffect(st.myUserId, tab) {
        if (st.myUserId.isBlank()) return@LaunchedEffect
        when (tab) {
            1 -> myPosts = az.qoshul.app.core.backend.EcosystemBackend
                .postsByAuthor(st.myUserId)
            2 -> myReplies = az.qoshul.app.core.backend.EcosystemBackend
                .repliesByAuthor(st.myUserId)
        }
    }

    // T2: maraq idarəetmə paneli (geniş siyahı — Sugo pariteti)
    var interestsOpen by remember { mutableStateOf(false) }

    // D-193 (sahib direktivi: „profil … üçün reload sistemi əlavə et“)
    val refreshing by engine.refreshing.collectAsStateWithLifecycle()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { engine.refreshFromServer() },
    ) {
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            // Loop 33 (direktiv 3.2): cover KENARDAN-KƏNARA, profilin ən
            // yuxarısından başlayır — üfüqi padding item səviyyəsinə keçirildi
            // (yalnız cover item full-bleed qalır); D-063: alt 132dp qalır.
            top = 0.dp, bottom = 132.dp
        ),
    ) {
        // ── Loop 33 (direktiv 3.2): FULL-BLEED COVER — profilin ən
        // yuxarısından, KENARDAN-KƏNARA (status barın altından); aşağı
        // kənarda YUMŞAQ BLUR + GRADIENT keçid — profil şəkli və ad-soyad
        // üzərində oxunaqlı və estetik görünür. ──
        item(key = "profileCover") {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(232.dp)
            ) {
                if (st.coverImageKey.isNotBlank()) {
                    az.qoshul.app.core.ui.CoverImage(
                        coverKey = st.coverImageKey,
                        contentDescription = "Profil cover şəkli",
                        modifier = Modifier.matchParentSize(),
                    )
                } else {
                    // V0.98 („yaradıcılıq lazımdır, sadə stil sıxıcıdır“):
                    // boş cover artıq CANLI AURORADIR — zümrüd/narıncı/göy
                    // ləkələr süzülür + parıltılar qalxır (splash dili).
                    az.qoshul.app.features.profile.ProfileAuroraCover(
                        Modifier.matchParentSize(),
                    )
                }
                // §7.2 (Green Campus spec): yarıda kəsilən blur zolağı SİL —
                // aşağı kənar DAVAMLI, temasına uyğun gradient-lə solur
                // (sərt düzbucaqlı blur sərhədi YOX).
                // gradient keçidi — oxunaqlıq qatı (blur üstündə)
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0.40f to androidx.compose.ui.graphics.Color.Transparent,
                                0.72f to Q.background.copy(alpha = 0.42f),
                                1f to Q.background.copy(alpha = 0.97f),
                            ),
                        ),
                )
                // üst sağ: redaktə / ayarlar — cover ÜSTÜNDƏ (cover profildə
                // BİRİNCİ elementdir — direktiv 3.1: loqo+zəng yalnız Ana
                // menyuda; redaktə/ayarlar öz yerini qoruyur).
                // Loop 37 (direktiv 2.1): kənar „+“/şəkil cover düyməsi LƏĞV —
                // cover yükləmə „Profili redaktə et“ daxilindədir (öz yeri).
                // Loop 39 (sahib direktivi: „ayarlar və edit düyməsinin
                // ətrafında ilə şəvə çəkməməlisən, ikonun özünün xəttlərini
                // ağ xəttlə çək ki görünsün, yetərlidir“): dairə fon LƏĞV —
                // yalnız AĞ ikon xətləri (cover şəkli üzərində, iOS dil).
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 10.dp, end = 12.dp),
                ) {
                    IconButton(
                        onClick = { nav.push(Route.ProfileEdit) },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            Icons.Filled.Edit, "Profili redaktə et",
                            tint = Q.iconOnPhoto,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(
                        onClick = { nav.push(Route.Settings) },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            Icons.Filled.Settings, "Ayarlar",
                            tint = Q.iconOnPhoto,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                // 0.96: avatar cover-dən HERO kartına köçürüldü (aşağıda) —
                // üst hissə yeni „şüşə hero“ dili ilə restayllandı
            }
        }
        // ── 0.96 (istifadəçi direktivi): HERO ŞÜŞƏ KARTI — üst hissənin
        // (bioya qədər) YENİ STİLİ: avatar + ad + status + nişan + şəhər
        // BİR vahid kimi; kart cover-in altına 44dp ÜSTÜ-üstə düşür
        // (yeni dizayn dili: „şüşə hero“), mətn SOLA yaslanır ──
        item(key = "profileName") {
            Box(
                Modifier
                    .padding(horizontal = 16.dp)
                    .offset(y = (-44).dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Q.card.copy(alpha = 0.92f),
                            RoundedCornerShape(26.dp),
                        )
                        .border(1.dp, Q.border, RoundedCornerShape(26.dp))
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                ) {
                    // V0.98: XP HALQASI — avatar ətrafında animasiyalı
                    // səviyyə irəliləyişi (pct açılışda 0→dəyərə sayılır;
                    // qradiyent süpürmə + ucu işıqlı nöqtə)
                    XpAvatarRing(progress = prog.pct / 100f) {
                        AvatarImage(
                            avatarKey = st.avatar,
                            contentDescription = st.profileName,
                            modifier = Modifier.size(96.dp).androidxAvatarClip(),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        // D-175: boş adda „Salam!“ (boş başlıq yox)
                        Text(
                            st.profileName.ifBlank { "Salam!" },
                            style = T.h1,
                            maxLines = 2,
                        )
                        Spacer(Modifier.height(6.dp))
                        // ── DINAMIK STATUS (Loop 27, direktiv 1) ──
                        DynamicStatusRow(st)
                        // ── V2 (Addım 1): MƏQSƏD NİŞANI (niyyət həbi) ──
                        if (st.intentBadge.isNotBlank()) {
                            Spacer(Modifier.height(7.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .background(
                                        az.qoshul.app.core.ui.V2Brand.mint,
                                        RoundedCornerShape(Q.rPill),
                                    )
                                    .border(
                                        1.dp, az.qoshul.app.core.ui.V2Brand.emerald,
                                        RoundedCornerShape(Q.rPill),
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Flag, null,
                                    tint = az.qoshul.app.core.ui.V2Brand.emerald,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    st.intentBadge,
                                    style = T.chipXs.copy(
                                        color = az.qoshul.app.core.ui.V2Brand.emeraldDeep,
                                        fontWeight = FontWeight.W700,
                                    ),
                                )
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        // şəhər · status · təhsil/iş (D-207)
                        Text(
                            st.city + " · " + engine.statusLabel(st.status) +
                                (if (st.university.isNotEmpty()) " · ${st.university}"
                                 else if (st.workField.isNotEmpty()) " · ${st.workField}" else ""),
                            style = T.subtitle, maxLines = 2,
                        )
                    }
                }
            }
            // hero kartının üstdə qalan hissəsi üçün nəfəs (offset
            // kompensasiyası — kartın AŞAĞI ucundan bio-ya qədər)
            Spacer(Modifier.height(10.dp))
        }
        // ── Loop 37 (direktiv 1.2 — „Bio bölməsi“): özü haqqında mətn —
        // ayrıca kartda, oxunaqlı iyerarxiya ilə („Profili redaktə et“dən
        // yazılır, serverdə profiles.bio-da saxlanılır) ──
        if (st.bio.isNotBlank()) {
            item(key = "profileBio") {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
                            .padding(16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(32.dp).background(Q.secondary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.AutoAwesome, null,
                                    tint = Q.primaryText, modifier = Modifier.size(15.dp),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text("Bio", style = T.label)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(st.bio, style = T.bodySm.copy(color = Q.foreground))
                    }
                }
            }
        }
        // ── V2 (Addım 1): SOSIAL ŞƏBƏKƏ LİNKLƏRİ — Boy/Çəki vitrin əvəzi;
        // kliklənə bilən çiplər (brauzer/uyğun tətbiq açılır) ──
        if (!st.socialLinks.isEmpty) {
            item(key = "profileSocialLinks") {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        fun openLink(handle: String, url: String) {
                            runCatching {
                                ctx.startActivity(
                                    android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(url),
                                    ),
                                )
                            }
                        }
                        if (st.socialLinks.instagram.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .background(Q.card, RoundedCornerShape(Q.rPill))
                                    .border(1.dp, Q.border, RoundedCornerShape(Q.rPill))
                                    .pressable(onClick = {
                                        openLink(
                                            st.socialLinks.instagram,
                                            "https://instagram.com/" +
                                                st.socialLinks.instagram.removePrefix("@").removePrefix("https://instagram.com/"),
                                        )
                                    })
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.PhotoCamera, "Instagram",
                                    tint = az.qoshul.app.core.ui.V2Brand.amberDeep,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    st.socialLinks.instagram.take(20),
                                    style = T.chipXs.copy(fontWeight = FontWeight.W600),
                                )
                            }
                        }
                        if (st.socialLinks.tiktok.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .background(Q.card, RoundedCornerShape(Q.rPill))
                                    .border(1.dp, Q.border, RoundedCornerShape(Q.rPill))
                                    .pressable(onClick = {
                                        openLink(
                                            st.socialLinks.tiktok,
                                            "https://tiktok.com/@" +
                                                st.socialLinks.tiktok.removePrefix("@"),
                                        )
                                    })
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.MusicNote, "TikTok",
                                    tint = Q.foreground, modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    st.socialLinks.tiktok.take(20),
                                    style = T.chipXs.copy(fontWeight = FontWeight.W600),
                                )
                            }
                        }
                        if (st.socialLinks.telegram.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .background(Q.card, RoundedCornerShape(Q.rPill))
                                    .border(1.dp, Q.border, RoundedCornerShape(Q.rPill))
                                    .pressable(onClick = {
                                        openLink(
                                            st.socialLinks.telegram,
                                            "https://t.me/" +
                                                st.socialLinks.telegram.removePrefix("@"),
                                        )
                                    })
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Send, "Telegram",
                                    tint = az.qoshul.app.core.ui.V2Brand.emerald,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    st.socialLinks.telegram.take(20),
                                    style = T.chipXs.copy(fontWeight = FontWeight.W600),
                                )
                            }
                        }
                    }
                }
            }
        }
        // ── direktiv 1: QAZANILMIŞ NİŞANLAR başlıqda ad+status yanında
        // üfüqi yan-yana (yeni istifadəçidə boş — kataloq yox, SADƏCƏ
        // qazanılmışlar; tam kataloq „Nişanlar“ bölməsi kimi DEYİL) ──
        if (st.earnedBadges.isNotEmpty()) {
            item {
                Spacer(Modifier.height(10.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val earned = badgeDefs.filter { it.id in st.earnedBadges }
                        items(earned, key = { it.id }) { b ->
                            PopIn(key = b.id) { BadgeChip(badge = b, earned = true) }
                        }
                    }
                }
            }
        }
        // ═══ V2 (Addım 1): İYERARXİYA YENİDƏN QURULDU — 16Personalities
        // kartı, Qoshul Coin balansı və „Tədbirlərim“ tabları YUXARI
        // qalxdı (specs: „immediately visible without excessive
        // scrolling“); maraq teqləri (maks 6), Məlumatlar və quick
        // kartlar aşağıda qalırlar. ═══
        // şəxsiyyət testi — D-056: nəticə YOXDURSA CTA, VARSA 16P nəticəsi
        // §7.7 (Green Campus spec): PROFİL MƏLUMATI birincidir — maraqlar
        // (quş baxışı, üzgüçülük, dağ gəzintisi...) məlumat bölməsinin
        // ƏVVƏLİNDƏ; şəhər/təhsil/dillər ardıcıllığı aşağıdadır.
        // ── 2) SUGO TEQLƏRİ: yığcam maraq blokları + idarəetmə ──
        item {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                InterestTags(
                    interests = st.interests,
                    onManage = { interestsOpen = true },
                )
            }
        }
        // ── 4) INFORMATION BLOKU: Loop 33 (direktiv 3.3) — müasir kart
        // dizaynında məlumat paneli (boy, çəki, peşə, təhsil) ──
        item {
            Spacer(Modifier.height(20.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                SectionHeading(title = "Məlumatlar", icon = Icons.Filled.Info)
                // V2 (Addım 1): Boy/Çəki ƏSAS VİTRİNDƏN ÇIXARILDI —
                // yerinə Bio + Məqsəd Nişanı + sosial linklər gəldi
                // (dəyərlər redaktorda qalır, burada göstərilmir).
                InfoPanel(
                    heightCm = null,
                    weightKg = null,
                    workField = st.workField,
                    university = st.university,
                    city = st.city,
                    languages = st.languages,
                )
            }
        }
        if (st.personality == null) {
            item {
                Spacer(Modifier.height(20.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    CommunityBanner(
                        icon = Icons.Filled.Psychology,
                        title = "Şəxsiyyət testi",
                        subtitle = "60 sual · 16 şəxsiyyət tipindən biri. Nəticə profilində görünür; şəkil, bio və maraqlar mövcud olanda +${XpRules.PERSONALITY_QUIZ_XP} Qoşul Coin.",
                        onClick = { nav.push(Route.Quiz) },
                        trailing = { },
                    )
                }
            }
        } else {
            // Loop 37 (direktiv 1.1 — „test nəticələri göstərilərkən yaranan
            // qarışıqlıq tam aradan qaldırılsın“): nəticə VAHİD KARTDA —
            // başlıq sətri, tip, xülasə, ayırıcı və 4 oxun bar-ları aydın
            // vizual iyerarxiya ilə (əvvəl banner + xam TraitBars bir-birinə
            // girirdi). Kart 16dp yuxarı ritmində, öz konturu ilə ayrılır.
            item(key = "personalityResult") {
                Spacer(Modifier.height(20.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    val pr = st.personality
                    if (pr != null) {
                        PersonalityResultCard(
                            pr = pr,
                            labels = engine.dataSource.traitLabels,
                            onRetake = { nav.push(Route.Quiz) },
                        )
                    }
                }
            }
        }
        // ── V2: Qoshul Coin balans kartı — YUXARIDA (wallet) ──
        item {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                WalletPanel(
                    coinXp = st.xp,
                    discountXp = st.discountXpTotal,
                    eventCount = st.joined.size,
                    loginStreak = st.loginStreak,
                    rank = st.rank,
                    progress = prog,
                )
            }
        }
        // ── V2 (Addım 7): „Görüşlər / Paylaşımlar / Cavablar / Dostlar“ ──
        // §7.7 (Green Campus spec): PROFİL MƏLUMATI birincidir — maraqlar
        // (quş baxışı, üzgüçülük, dağ gəzintisi...) məlumat bölməsinin
        // ƏVVƏLİNDƏ; şəhər/təhsil/dillər ardıcıllığı aşağıdadır.
        // ── 2) SUGO TEQLƏRİ: yığcam maraq blokları + idarəetmə ──
        item {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                InterestTags(
                    interests = st.interests,
                    onManage = { interestsOpen = true },
                )
            }
        }
        // ── 4) INFORMATION BLOKU: Loop 33 (direktiv 3.3) — müasir kart
        // dizaynında məlumat paneli (boy, çəki, peşə, təhsil) ──
        item {
            Spacer(Modifier.height(20.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                SectionHeading(title = "Məlumatlar", icon = Icons.Filled.Info)
                // V2 (Addım 1): Boy/Çəki ƏSAS VİTRİNDƏN ÇIXARILDI —
                // yerinə Bio + Məqsəd Nişanı + sosial linklər gəldi
                // (dəyərlər redaktorda qalır, burada göstərilmir).
                InfoPanel(
                    heightCm = null,
                    weightKg = null,
                    workField = st.workField,
                    university = st.university,
                    city = st.city,
                    languages = st.languages,
                )
            }
        }
        if (st.personality == null) {
            item {
                Spacer(Modifier.height(20.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    CommunityBanner(
                        icon = Icons.Filled.Psychology,
                        title = "Şəxsiyyət testi",
                        subtitle = "60 sual · 16 şəxsiyyət tipindən biri. Nəticə profilində görünür, şəkil+bio+maraqlar varsa +${XpRules.PERSONALITY_QUIZ_XP} Qoşul Coin.",
                        onClick = { nav.push(Route.Quiz) },
                        trailing = { },
                    )
                }
            }
        } else {
            // Loop 37 (direktiv 1.1 — „test nəticələri göstərilərkən yaranan
            // qarışıqlıq tam aradan qaldırılsın“): nəticə VAHİD KARTDA —
            // başlıq sətri, tip, xülasə, ayırıcı və 4 oxun bar-ları aydın
            // vizual iyerarxiya ilə (əvvəl banner + xam TraitBars bir-birinə
            // girirdi). Kart 16dp yuxarı ritmində, öz konturu ilə ayrılır.
            item(key = "personalityResult") {
                Spacer(Modifier.height(20.dp))
                Box(Modifier.padding(horizontal = 20.dp)) {
                    val pr = st.personality
                    if (pr != null) {
                        PersonalityResultCard(
                            pr = pr,
                            labels = engine.dataSource.traitLabels,
                            onRetake = { nav.push(Route.Quiz) },
                        )
                    }
                }
            }
        }
        // ── V2: Qoshul Coin balans kartı — YUXARIDA (wallet) ──
        item {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                WalletPanel(
                    coinXp = st.xp,
                    discountXp = st.discountXpTotal,
                    eventCount = st.joined.size,
                    loginStreak = st.loginStreak,
                    rank = st.rank,
                    progress = prog,
                )
            }
        }
        // ── V2 (Addım 7): „Görüşlər / Paylaşımlar / Cavablar / Dostlar“ ──
        item {
            Spacer(Modifier.height(16.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                Segmented(
                    labels = listOf("Görüşlər", "Paylaşımlar", "Cavablar", "Dostlar"),
                    active = tab, onChanged = { tab = it },
                )
            }
        }
        when (tab) {
            // ═══ 0. GÖRÜŞLƏR — sub-filtr: İştirak etdiyi / Təşkil etdiyi /
            // Yadda saxlanılanlar / Keçmiş (spec dili) ═══
            0 -> {
                item {
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "İştirak etdiyi", "Təşkil etdiyi",
                                "Yadda saxlanılanlar", "Keçmiş",
                            ).forEachIndexed { i, label ->
                                val sel = meetFilter == i
                                Text(
                                    label,
                                    style = T.chipXs.copy(
                                        color = if (sel) Q.primaryText else Q.mutedFg,
                                        fontWeight = FontWeight.W700,
                                    ),
                                    modifier = Modifier
                                        .background(
                                            if (sel) Q.secondary else Q.card,
                                            RoundedCornerShape(Q.rPill),
                                        )
                                        .androidxMeetFilterBorder(sel)
                                        .pressable(onClick = { meetFilter = i })
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                if (tabList.isEmpty()) {
                    item {
                        Box(Modifier.padding(horizontal = 20.dp)) {
                            EmptyState(icon = Icons.Filled.Event,
                                text = "Burada hələ görüş yoxdur.\nYeni bir plana qoşulmağa nə deyirsən?")
                        }
                    }
                } else {
                    items(tabList, key = { it.id }) { e ->
                        Spacer(Modifier.height(16.dp))
                        Box(Modifier.padding(horizontal = 20.dp)) {
                            EventCard(
                                event = e, joined = e.id in st.joined, pending = e.id in st.pending,
                                saved = e.id in st.saved, showLevel = false,
                                onToggleSave = { engine.toggleSave(e.id) },
                                // D-055: ölü klik YOX — kart detal sheetini açır
                                onOpen = { detailEvent = e },
                                onJoin = { engine.join(e.id) },
                            )
                        }
                    }
                }
            }
            // ═══ 1. PAYLAŞIMLAR — posts_by_author (icma lenti) ═══
            1 -> if (myPosts.isEmpty()) {
                item {
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        EmptyState(icon = Icons.AutoMirrored.Filled.Chat,
                            text = "Hələ paylaşımın yoxdur.\n„Paylaşımlar“ tabında ilk yazını et!")
                    }
                }
            } else {
                items(myPosts, key = { "my-post-${it.id}" }) { post ->
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                                .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
                                .padding(14.dp),
                        ) {
                            if (post.contentText.isNotBlank()) {
                                Text(post.contentText, style = T.bodySm)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row {
                                Text("${post.likesCount} bəyənmə", style = T.metaSm.copy(color = Q.mutedFg))
                                Spacer(Modifier.width(10.dp))
                                Text("${post.repliesCount} cavab", style = T.metaSm.copy(color = Q.mutedFg))
                                Spacer(Modifier.width(10.dp))
                                Text("${post.repostsCount} repost", style = T.metaSm.copy(color = Q.mutedFg))
                            }
                        }
                    }
                }
            }
            // ═══ 2. CAVABLAR — replies_by_author ═══
            2 -> if (myReplies.isEmpty()) {
                item {
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        EmptyState(icon = Icons.AutoMirrored.Filled.Chat,
                            text = "Hələ cavab yazmamısan.\nPaylaşımlara şərh yazaraq iştirak et!")
                    }
                }
            } else {
                items(myReplies, key = { "my-reply-${it.id}" }) { reply ->
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                                .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
                                .padding(14.dp),
                        ) {
                            Text(reply.body, style = T.bodySm)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Paylaşım #${reply.postId.takeLast(6)}-ə cavab",
                                style = T.metaSm.copy(color = Q.mutedFg),
                            )
                        }
                    }
                }
            }
            // ═══ 3. DOSTLAR ═══
            else -> item {
                Box(Modifier.padding(horizontal = 20.dp)) { FriendsTab(engine) }
            }
        }
        // ── 5) ALT PANEL: rezervlər / kuponlar / Qoşul Coin (Loop 33,
        // direktiv 3.4: vizual iyerarxiya + daşan mətn düzəlişi) ──
        item {
            Spacer(Modifier.height(20.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                Row {
                    QuickCard(icon = Icons.Filled.TableRestaurant, title = "Rezervlərim",
                        value = "${st.reservations.size}", modifier = Modifier.weight(1f),
                        onClick = { nav.push(Route.Reservations) })
                    Spacer(Modifier.width(10.dp))
                    QuickCard(icon = Icons.Filled.ConfirmationNumber, title = "Kuponlarım",
                        value = "${st.coupons.count { it.isActive(engine.now()) }}", modifier = Modifier.weight(1f), // A2: vahid clock
                        onClick = { nav.push(Route.Coupons) })
                    Spacer(Modifier.width(10.dp))
                    QuickCard(icon = Icons.Filled.QrCode, title = "XP kartım",
                        value = "${st.discountXpTotal} Coin", modifier = Modifier.weight(1f),
                        onClick = { nav.push(Route.XpCard) })
                }
            }
        }
        // Tapşırıqlar Mərkəzi + Kuponlarım — Loop 27 (qazanım sayı ilə)
        // + Loop 28 (direktiv 3.1): „Kuponlarım“ düyməsi Tapşırıqlar
        // Mərkəzinin BİRBAŞA yanında — Coin-ləri və kuponları idarə et
        item {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.padding(horizontal = 20.dp)) {
                val taskDone = taskDefs.count { t ->
                    st.awardedKeys.any { k: String -> k.startsWith(t.awardKey) }
                }
                val activeCoupons = st.coupons.count { it.isActive(engine.now()) }
                Row(Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { nav.push(Route.TaskCenter) },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Q.card, contentColor = Q.foreground),
                ) {
                    Icon(Icons.Filled.TaskAlt, null, modifier = Modifier.height(18.dp), tint = Q.primaryText)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Tapşırıqlar · $taskDone/${taskDefs.size}",
                        style = T.button, maxLines = 1,
                    )
                }
                Spacer(Modifier.width(10.dp))
                OutlinedButton(
                    onClick = { nav.push(Route.MyCoupons) },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Q.card, contentColor = Q.foreground),
                ) {
                    Icon(Icons.Filled.ConfirmationNumber, null, modifier = Modifier.height(18.dp), tint = Q.primaryText)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Kuponlarım · $activeCoupons",
                        style = T.button, maxLines = 1,
                    )
                }
            }
            }
        }
        // §7.7 (Green Campus spec): Görüşlər/Paylaşımlar/Cavablar/Dostlar
        // (böyük statistika kartı) PROFİLİN SONUNA köçürüldü — məlumat
        // bölməsinin ÜSTÜNƏ YOX (əvvəl orada idi).
    }

    // — D-055: tədbir detal sheeti (profil kartlarından) —
    detailEvent?.let { ev ->
        EventDetailSheet(
            engine = engine, nav = nav, event = ev,
            onDismiss = { detailEvent = null },
            onFinishActivity = onFinishActivity,
            onOpenChat = onOpenChat,
        )
    }
    // — T2: maraqların geniş idarəetmə paneli —
    if (interestsOpen) {
        InterestManageSheet(
            current = st.interests,
            onToggle = { newList -> engine.setInterests(newList) },
            onDismiss = { interestsOpen = false },
        )
    }
    }
}

/* ═════════════════ 1) Dinamik status (nailiyyət ↔ vəziyyət) ═════════════════ */

/**
 * Adın altındakı DİNAMİK vəziyyət (direktiv 1: „status statik olmamalı,
 * nailiyyətlər və keçidiyi mərhələlərlə dəyişməlidir“):
 *  • səviyyə pilləsi (RankBadge — XP artdıqca adı dəyişir);
 *  • təsdiqlənmiş telefon (verify edəndə yaranır);
 *  • 16P test tipi (testi keçəndə yaranır, adı tipə görə);
 *  • nişan sayı (hər nişanda artır);
 *  • giriş seriyası (hər gündə artır).
 * Hər biri real state-dən törəyir — heç biri sabit mətn deyil.
 */
@Composable
private fun DynamicStatusRow(st: az.qoshul.app.core.engine.AppUiState) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        RankBadge(label = st.rank)
        if (st.phoneVerified) {
            StatusPill(icon = Icons.Filled.CheckCircle, text = "Təsdiqlənmiş")
        }
        st.personality?.let { pr ->
            StatusPill(icon = Icons.Filled.AutoAwesome, text = pr.type.substringBefore(" ("))
        }
        if (st.earnedBadges.isNotEmpty()) {
            StatusPill(icon = Icons.Filled.MilitaryTech, text = "${st.earnedBadges.size} nişan")
        }
        if (st.loginStreak > 1) {
            StatusPill(icon = Icons.Filled.Event, text = "${st.loginStreak} gün seriya")
        }
    }
}

/** Kiçik vəziyyət pill-i — iOS çip dili (Q tokenləri). */
@Composable
private fun StatusPill(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(Q.secondary, RoundedCornerShape(Q.rPill))
            .padding(horizontal = 9.dp, vertical = 6.dp),
    ) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(4.dp))
        Text(text, style = T.chipXs.copy(fontWeight = FontWeight.W700, color = Q.primaryText))
    }
}

/* ═════════════════ 2) Sugo teqləri + idarəetmə paneli ═════════════════ */

/**
 * Maraq teqləri — Sugo pariteti: kiçik, səliqəli, yığcam bloklar; nöqtə +
 * ad; klik → geniş siyahı. Teq bloku ÜSTÜNƏ klikləmək idarəetməni açır.
 */
@Composable
private fun InterestTags(interests: List<String>, onManage: () -> Unit) {
    // V2 (Addım 1): 25+ açıq teq aşağı itələyirdi — maksimum 6 göstərilir,
    // qalanları „+N daha“ açılan həbi ilə (cüt sıra yığılmış görünüş).
    var expanded by remember { mutableStateOf(false) }
    val shown = if (expanded) interests else interests.take(6)
    val hidden = interests.size - shown.size
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.pressable(onClick = onManage),
    ) {
        shown.forEach { interest ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Q.secondary, RoundedCornerShape(10.dp))
                    .border(1.dp, Q.primaryText.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Box(
                    Modifier
                        .size(5.dp)
                        .background(Q.primaryText, CircleShape),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    interest,
                    style = T.chipXs.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
                )
            }
        }
        if (hidden > 0) {
            // V2 (Addım 1): „+N daha“ — açılıb-yığılan həb
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Q.card, RoundedCornerShape(10.dp))
                    .border(1.dp, Q.primary, RoundedCornerShape(10.dp))
                    .pressable(onClick = { expanded = !expanded })
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Icon(
                    if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                    if (expanded) "Teqləri yığ" else "Daha çox teq göstər",
                    tint = Q.primaryText, modifier = Modifier.size(12.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    if (expanded) "Yığ" else "+$hidden daha",
                    style = T.chipXs.copy(color = Q.primaryText, fontWeight = FontWeight.W700),
                )
            }
        }
        // „+“ idarəetmə çipi — geniş siyahını açır
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .background(Q.card, RoundedCornerShape(10.dp))
                .border(1.dp, Q.border, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Icon(Icons.Filled.Info, "Maraqları idarə et", tint = Q.primaryText, modifier = Modifier.size(12.dp))
            Text(
                if (interests.isEmpty()) "Maraqlar əlavə et" else "İdarə et",
                style = T.chipXs.copy(color = Q.primaryText, fontWeight = FontWeight.W700),
            )
        }
    }
}

/**
 * Maraqların geniş idarəetmə paneli (direktiv 2: „üzərinə klikləyərək geniş
 * siyahını aça, yeni teqlər əlavə edə, mövcudlarını artıra və ya azalda“):
 * axtarış + bütün kateqoriyalar (89) yığcam çiplərlə; seçilib-seçilməmə
 * bir toxunuşla dəyişilir və dərhal serverə yazılır (setInterests —
 * atomik əvəzetmə, D-152).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InterestManageSheet(
    current: List<String>,
    onToggle: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val all = remember { Taxonomy.allCategories }
    val shown = if (query.isBlank()) all
    else all.filter { it.contains(query.trim(), ignoreCase = true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Q.background,
        shape = RoundedCornerShape(topStart = Q.rLg.dp, topEnd = Q.rLg.dp),
        dragHandle = null,
        scrimColor = Q.foreground.copy(alpha = 0.45f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Text("Maraqlar", style = T.h3)
            Spacer(Modifier.height(4.dp))
            Text(
                "${current.size} maraq seçilib — bir toxunuşla əlavə et və ya çıxart.",
                style = T.meta,
            )
            Spacer(Modifier.height(12.dp))
            QoshulTextField(
                value = query,
                onValueChange = { if (it.length <= 30) query = it },
                hint = "Maraq axtar…",
            )
            Spacer(Modifier.height(12.dp))
            // — geniş siyahı: BÜTÜN kateqoriyalar yığcam çiplərlə —
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                shown.forEach { interest ->
                    val selected = interest in current
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(
                                if (selected) Q.secondary else Q.card,
                                RoundedCornerShape(10.dp),
                            )
                            .border(
                                1.dp,
                                if (selected) Q.primaryText else Q.border,
                                RoundedCornerShape(10.dp),
                            )
                            .pressable(onClick = {
                                onToggle(
                                    if (selected) current - interest
                                    else current + interest,
                                )
                            })
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Filled.CheckCircle, null,
                                tint = Q.primaryText, modifier = Modifier.size(12.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            interest,
                            style = T.chipXs.copy(
                                color = if (selected) Q.primaryText else Q.foreground,
                                fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
                            ),
                        )
                    }
                }
            }
            if (shown.isEmpty()) {
                Text(
                    "Heç nə tapılmadı",
                    style = T.bodySm.copy(color = Q.mutedFg),
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            if (current.size < az.qoshul.app.core.model.XpRules.MIN_INTERESTS) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Ən azı ${az.qoshul.app.core.model.XpRules.MIN_INTERESTS} maraq seç — daha uyğun insanlar tapılıq.",
                    style = T.meta.copy(color = Q.mutedFg),
                )
            }
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) { Text("Bağla", style = T.button) }
        }
    }
}

/* ═════════════════ 4) Information bloku ═════════════════ */

/**
 * Şəxsi məlumatlar — Loop 33 (direktiv 3.3): MÜASİR KART DİZAYNI — 2
 * sütunlu mini-kart şəbəkəsi (ikon dairəsi + açar söz + dəyər; hər kartın
 * öz konturu/fonu var). Boy/Çəki, Peşə/Təhsil, Şəhər/Dillər cütləri; boş
 * sahənin kartı yox sayılır, tək qalan kart tam en tutur. Hamısı boşdursa
 * redaktə yönləndirmə kartı görünür.
 */
@Composable
private fun InfoPanel(
    heightCm: Int?,
    weightKg: Int?,
    workField: String,
    university: String,
    city: String,
    languages: List<String>,
) {
    val anyShown = heightCm != null || weightKg != null || workField.isNotBlank() ||
        university.isNotBlank() || city.isNotBlank() || languages.isNotEmpty()
    if (!anyShown) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(Q.card, RoundedCornerShape(Q.rMd.dp))
                .border(1.dp, Q.border, RoundedCornerShape(Q.rMd.dp))
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Box(
                Modifier.size(32.dp).background(Q.secondary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Info, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                "Məlumatları doldur — „Profili redaktə et“dən",
                style = T.bodySm.copy(color = Q.mutedFg),
            )
        }
        return
    }
    val rows = listOf(
        listOfNotNull(
            heightCm?.let { InfoCell(Icons.Filled.Height, "Boy", "$it sm") },
            weightKg?.let { InfoCell(Icons.Filled.FitnessCenter, "Çəki", "$it kq") },
        ),
        listOfNotNull(
            workField.takeIf { it.isNotBlank() }?.let { InfoCell(Icons.Filled.Work, "Peşə", it) },
            university.takeIf { it.isNotBlank() }?.let { InfoCell(Icons.Filled.School, "Təhsil", it) },
        ),
        listOfNotNull(
            city.takeIf { it.isNotBlank() }?.let { InfoCell(Icons.Filled.LocationCity, "Şəhər", it) },
            languages.takeIf { it.isNotEmpty() }
                ?.let { InfoCell(Icons.Filled.Translate, "Dillər", it.joinToString(", ")) },
        ),
    )
    Column(Modifier.fillMaxWidth()) {
        rows.forEachIndexed { i, cells ->
            if (i > 0) Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                cells.forEach { c -> InfoCardCell(c, modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/** Loop 33 (direktiv 3.3): mini-kart hüceyrəsi — ikon dairəsi + açar söz + dəyər. */
private data class InfoCell(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
    val value: String,
)

@Composable
private fun InfoCardCell(cell: InfoCell, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .background(Q.card, RoundedCornerShape(Q.rMd.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rMd.dp))
            .padding(12.dp),
    ) {
        Box(
            Modifier.size(32.dp).background(Q.secondary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(cell.icon, null, tint = Q.primaryText, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(cell.label, style = T.metaSm.copy(color = Q.mutedFg), maxLines = 1)
            Text(
                cell.value,
                style = T.bodySm.copy(fontWeight = FontWeight.W700),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* ═════════════════ 5) Alt panel — vahid balanslı kart ═════════════════ */

/**
 * Vahid ödəniş/statistika paneli (direktiv 5: „rezervlər, kuponlar,
 * peşəkarlıq səviyyəsi, Qoşul Coin və endirimlər — vizual balanslı“):
 * 2×2 şəbəkə (Qoşul Coin / Endirim Coin / Tədbir / Giriş seriyası) +
 * altda peşəkarlıq səviyyəsi progress zolağı (növbəti səviyyəyə qalan).
 */
@Composable
private fun WalletPanel(
    coinXp: Int,
    discountXp: Int,
    eventCount: Int,
    loginStreak: Int,
    rank: String,
    progress: XpRules.XpProgress,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            .padding(vertical = 14.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCount(coinXp, "Qoşul Coin")
            StatCount(discountXp, "Endirim Coin")
        }
        Spacer(Modifier.height(12.dp))
        Row(
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier.fillMaxWidth(),
        ) {
            StatCount(eventCount, "Tədbir")
            // D-185 (P3.2): giriş seriyası — • U+2022 OpenSans-da EXTRADIR
            Stat("• $loginStreak", "Giriş seriyası (gün)")
        }
        Spacer(Modifier.height(12.dp))
        // peşəkarlıq səviyyəsi — növbəti səviyyəyə progress
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Peşəkarlıq: $rank", style = T.chipXs.copy(fontWeight = FontWeight.W700))
                Text(
                    progress.nextName?.let { "${progress.toNext} Coin qalıb" } ?: "Maksimum",
                    style = T.meta,
                )
            }
            Spacer(Modifier.height(6.dp))
            XpBar(progress = progress.pct / 100f, height = 4.dp)
        }
    }
}

/* ═════════════════ 6) Dostlar tabı ═════════════════ */

/**
 * Dostlar siyahısı (direktiv 6: „dostlarını görməli, onları idarə etməli
 * və təşkil etdiyi tədbirlərə birbaşa dəvət edə bilməlidir“):
 *  • GƏLƏN SORĞULAR — qəbul et / rədd et (respond_friend);
 *  • DOSTLAR — dəvət et (öz tədbirinə DM) / sil (remove_friend, 0014);
 *  • GÖNDƏRİLMİŞ — gözləyən sorğular.
 */
@Composable
private fun FriendsTab(engine: AppEngine) {
    val st by engine.state.collectAsStateWithLifecycle()
    val incoming = st.friendships.filterValues { it == "incoming" }.keys
        .mapNotNull { engine.personById(it) }
    val sent = st.friendships.filterValues { it == "sent" }.keys
        .mapNotNull { engine.personById(it) }
    val friends = engine.acceptedFriends
    val myEvents = st.events.filter { it.host == st.profileName && !it.past }

    var inviteFor by remember { mutableStateOf<az.qoshul.app.core.model.Person?>(null) }
    var removeFor by remember { mutableStateOf<az.qoshul.app.core.model.Person?>(null) }
    var inviteSentName by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxWidth()) {
        if (inviteSentName != null) {
            CommunityBanner(
                icon = Icons.Filled.CheckCircle,
                title = "Dəvət göndərildi",
                subtitle = "$inviteSentName artıq mesajını görəcək — „Mesajlar“dan söhbəti davam etdirə bilərsən.",
            )
            Spacer(Modifier.height(12.dp))
        }
        if (friends.isEmpty() && incoming.isEmpty() && sent.isEmpty()) {
            Spacer(Modifier.height(8.dp))
            EmptyState(
                icon = Icons.Filled.Group,
                text = "Hələ dostun yoxdur.\n„Sənə uyğun insanlar“dan tanış ol!",
            )
            return@Column
        }
        if (incoming.isNotEmpty()) {
            SectionHeading(title = "Dostluq sorğuları (${incoming.size})", icon = Icons.Filled.Group)
            Spacer(Modifier.height(8.dp))
            incoming.forEach { p ->
                PersonRow(
                    person = p,
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { engine.acceptFriend(p.id, true) },
                                shape = RoundedCornerShape(Q.rPill),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Q.primary, contentColor = Q.primaryFg),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp),
                            ) { Text("Qəbul et", style = T.chipXs.copy(fontWeight = FontWeight.W700)) }
                            OutlinedButton(
                                onClick = { engine.acceptFriend(p.id, false) },
                                shape = RoundedCornerShape(Q.rPill),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = Q.card, contentColor = Q.mutedFg),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp),
                            ) { Text("Rədd et", style = T.chipXs) }
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        if (friends.isNotEmpty()) {
            SectionHeading(title = "Dostlarım (${friends.size})", icon = Icons.Filled.Group)
            Spacer(Modifier.height(8.dp))
            friends.forEach { p ->
                PersonRow(
                    person = p,
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { inviteFor = p },
                                shape = RoundedCornerShape(Q.rPill),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Q.primary, contentColor = Q.primaryFg),
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                    horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp),
                            ) { Text("Dəvət et", style = T.chipXs.copy(fontWeight = FontWeight.W700)) }
                            IconButton(
                                onClick = { removeFor = p },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Filled.PersonRemove, "Dostu sil",
                                    tint = Q.mutedFg, modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        if (sent.isNotEmpty()) {
            SectionHeading(title = "Göndərilən sorğular (${sent.size})", icon = Icons.Filled.Group)
            Spacer(Modifier.height(8.dp))
            sent.forEach { p ->
                PersonRow(
                    person = p,
                    trailing = {
                        Text("Gözləyir…", style = T.chipXs.copy(color = Q.mutedFg))
                    },
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    // — tədbirə dəvət paneli: MƏNİM təşkil etdiyim tədbirlər —
    inviteFor?.let { friend ->
        InviteSheet(
            friendName = friend.fullName,
            myEvents = myEvents,
            onInvite = { ev ->
                engine.sendFriendMessage(
                    friend.id,
                    "Səni „${ev.title}“ tədbirinə dəvət edirəm! ${ev.date}, ${ev.time} — ${ev.location}",
                )
                inviteSentName = friend.fullName
                inviteFor = null
            },
            onDismiss = { inviteFor = null },
        )
    }

    // — dostu sil təsdiqi —
    removeFor?.let { friend ->
        AlertDialog(
            onDismissRequest = { removeFor = null },
            title = { Text("Dostu sil") },
            text = { Text("${friend.fullName} dostluqdan çıxarılsın? Bu əməliyyət geri alınmır.") },
            confirmButton = {
                TextButton(onClick = {
                    engine.removeFriend(friend.id)
                    removeFor = null
                }) { Text("Sil", color = Q.destructive) }
            },
            dismissButton = {
                TextButton(onClick = { removeFor = null }) { Text("Ləğv et") }
            },
        )
    }
}

/** Dost sətri — avatar + ad + şəhər/vəziyyət + fəaliyyətlər. */
@Composable
private fun PersonRow(
    person: az.qoshul.app.core.model.Person,
    trailing: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        AvatarImage(
            avatarKey = person.image,
            contentDescription = person.fullName,
            modifier = Modifier.size(44.dp).androidxAvatarClip(),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(person.fullName, style = T.body.copy(fontWeight = FontWeight.W700))
            val sub = listOfNotNull(
                person.city.ifBlank { null },
                person.interest.ifBlank { null },
            ).joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(sub, style = T.meta, maxLines = 1)
            }
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

/**
 * Dəvət paneli — istifadəçinin ÖZ təşkil etdiyi gələcək tədbirlər; seçim
 * birbaşa DM kimi gedir (sendFriendMessage — PERSONAL mesaj serverdə).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InviteSheet(
    friendName: String,
    myEvents: List<QoshulEvent>,
    onInvite: (QoshulEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Q.background,
        shape = RoundedCornerShape(topStart = Q.rLg.dp, topEnd = Q.rLg.dp),
        dragHandle = null,
        scrimColor = Q.foreground.copy(alpha = 0.45f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            Text("Dəvət et — $friendName", style = T.h3)
            Spacer(Modifier.height(4.dp))
            Text(
                "Təşkil etdiyin tədbirlərdən birini seç — dəvət birbaşa mesajla gedəcək.",
                style = T.meta,
            )
            Spacer(Modifier.height(12.dp))
            if (myEvents.isEmpty()) {
                Text(
                    "Hələ təşkil etdiyin yaxın tədbir yoxdur — yeni tədbir yarat, sonra dostlarını dəvət et.",
                    style = T.bodySm.copy(color = Q.mutedFg),
                )
            } else {
                myEvents.forEach { ev ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
                            .pressable(onClick = { onInvite(ev) })
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Filled.Event, null, tint = Q.primaryText, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ev.title, style = T.bodySm.copy(fontWeight = FontWeight.W700), maxLines = 1)
                            Text("${ev.date} · ${ev.time}", style = T.meta, maxLines = 1)
                        }
                        Icon(
                            Icons.Filled.NorthEast,
                            null, tint = Q.mutedFg, modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) { Text("Bağla", style = T.button) }
        }
    }
}

/* ═════════════════ köməkçilər ═════════════════ */

@Composable
private fun StatCount(value: Int, label: String) {
    val shown = countUpAsState(value)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$shown", style = T.stat, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        // Loop 33 (direktiv 3.4): daşan mətn düzəlişi — etiket sığmayan
        // hallarda ellipsis (sıxışma yox)
        Text(label, style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = T.stat, maxLines = 1)
        Spacer(Modifier.height(3.dp))
        Text(label, style = T.meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String, value: String, modifier: Modifier, onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .androidxQuickBg()
            .pressable(onClick = onClick)
            .padding(13.dp),
    ) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            // Loop 33 (direktiv 3.4): 3 sütunlu sırada daşan mətn —
            // başlıq və dəyər tək sətir + ellipsis (sıxışma yox)
            Text(title, style = T.metaBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(value, style = T.titleLg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Loop 37 (direktiv 1.1): ŞƏXSİYYƏT TESTİ NƏTİCƏSİ KARTI — vahid kart
 * daxilində aydın vizual iyerarxiya:
 *  1) başlıq sətri: ikon dairəsi + „Şəxsiyyət testi — nəticə“;
 *  2) 16P tip adı (böyük başlıq);
 *  3) xülasə mətni (tam oxunaqlı, sətir hündürlüyü ilə);
 *  4) nazik ayırıcı;
 *  5) 4 oxun bar-ları (dəyər + faiz zolağı) — kart DAHİLİNDƏ;
 *  6) „Testi yenidən keç“ keçidi (sağda, kiçik).
 * Mətn/cədvəl/protokol bir-birinə girmir — hər qat öz yerindədir.
 */
@Composable
private fun PersonalityResultCard(
    pr: az.qoshul.app.core.model.PersonalityResult,
    labels: Map<String, String>,
    onRetake: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            .padding(16.dp),
    ) {
        // 1) başlıq sətri
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).background(Q.secondary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Psychology, null,
                    tint = Q.primaryText, modifier = Modifier.size(17.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "Şəxsiyyət testi — nəticə",
                style = T.metaSm.copy(color = Q.mutedFg, fontWeight = FontWeight.W700),
            )
        }
        Spacer(Modifier.height(10.dp))
        // 2) 16P tip adı
        Text(pr.type, style = T.h3)
        Spacer(Modifier.height(6.dp))
        // 3) xülasə
        Text(
            pr.summary,
            style = T.bodySm.copy(color = Q.foreground),
        )
        // 4) ayırıcı
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Q.border))
        // 5) 4 oxun bar-ları
        Spacer(Modifier.height(12.dp))
        TraitBars(pr.traits, labels)
        // 6) yenidən keçmə keçidi
        androidx.compose.material3.TextButton(
            onClick = onRetake,
            modifier = Modifier.align(Alignment.End),
        ) { Text("Testi yenidən keç", style = T.button) }
    }
}

@Composable
private fun TraitBars(traits: Map<String, Int>, labels: Map<String, String>) {
    Column {
        labels.forEach { (key, label) ->
            traits[key]?.let { v ->
                Column(Modifier.padding(bottom = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, style = T.chipXs.copy(color = Q.mutedFg))
                        Text("$v", style = T.chipXs.copy(fontWeight = FontWeight.W600))
                    }
                    Spacer(Modifier.height(6.dp))
                    XpBar(progress = v / 100f, height = 4.dp)
                }
            }
        }
    }
}

private fun Modifier.androidxAvatarRing(): Modifier = this.then(
    Modifier
        .background(Q.card, CircleShape)
        .border(4.dp, Q.card, CircleShape)
        .androidxGreenRing()
)

/** Loop 33 (direktiv 3.2): yumşaq blur — cover-in aşağı kənarındaki
 *  bulanıq keçid zolağı (API 31+ RenderEffect; köhnə cihazlarda
 *  no-op — gradient keçid oxunaqlılığı özü təmin edir). */
private fun Modifier.androidxSoftBlur(radius: androidx.compose.ui.unit.Dp = 16.dp): Modifier =
    this.then(Modifier.blur(radius))

/**
 * V0.98 (direktiv: „profil hissəsinin dizaynını yaxşılaşdır … yaradıcılıq
 * lazımdır, adi və sadə stil sıxıcıdır“): CANLI AURORA COVER — cover şəkli
 * olmayan profillər üçün statik qradiyent əvəzinə brend ləkələri
 * (zümrüd/narıncı/göy) Lissajous trayektoriyaları ilə süzülür, üstündə
 * toxumlu parıltılar qalxır. Splash səhnəsi ilə eyni dil — vahid brend
 * hərəkəti (MOTION birliyi). Qara/AMOLED modda da dərin tünd fon üzərində
 * işıqlı ləkələr qalır (aurora öz-özünə mod-adaptivdir).
 */
@Composable
internal fun ProfileAuroraCover(modifier: Modifier = Modifier) {
    val ambient = androidx.compose.animation.core.rememberInfiniteTransition(
        label = "profileAurora",
    )
    val drift by ambient.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(13_000, easing = LinearEasing),
            RepeatMode.Restart,
        ),
        label = "drift",
    )
    val sparkle by ambient.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(5_000, easing = LinearEasing),
            RepeatMode.Restart,
        ),
        label = "sparkle",
    )
    androidx.compose.foundation.layout.Box(modifier.background(Q.overlayDark)) {
        Canvas(Modifier.matchParentSize()) {
            val t = drift * 2f * Math.PI.toFloat()
            fun blob(cx: Float, cy: Float, r: Float, color: androidx.compose.ui.graphics.Color, a: Float) {
                drawCircle(
                    brush = androidx.compose.ui.graphics.Brush.radialGradient(
                        colors = listOf(color.copy(alpha = a), androidx.compose.ui.graphics.Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(cx, cy),
                        radius = r,
                    ),
                    radius = r,
                    center = androidx.compose.ui.geometry.Offset(cx, cy),
                )
            }
            val w = size.width
            val h = size.height
            blob(
                w * (0.28f + 0.10f * kotlin.math.cos(t)),
                h * (0.30f + 0.08f * kotlin.math.sin(t)),
                w * 0.55f, az.qoshul.app.core.ui.V2Brand.emerald, 0.34f,
            )
            blob(
                w * (0.75f + 0.08f * kotlin.math.sin(t * 0.7f + 1.4f)),
                h * (0.24f + 0.06f * kotlin.math.cos(t * 0.7f)),
                w * 0.40f, az.qoshul.app.core.ui.V2Brand.amber, 0.22f,
            )
            blob(
                w * (0.55f + 0.12f * kotlin.math.cos(t * 0.5f + 2.4f)),
                h * (0.85f + 0.05f * kotlin.math.sin(t * 0.5f + 0.6f)),
                w * 0.45f, az.qoshul.app.core.ui.V2Brand.azure, 0.18f,
            )
        }
        // toxumlu parıltılar (deterministik ulduz xəritəsi)
        Canvas(Modifier.matchParentSize()) {
            val rnd = kotlin.random.Random(7)
            repeat(10) { i ->
                val x0 = rnd.nextFloat() * size.width
                val speed = 0.4f + rnd.nextFloat() * 0.6f
                val p = (sparkle * speed + rnd.nextFloat()) % 1f
                val y = size.height * (1.05f - p * 1.1f)
                val wob = 5.dp.toPx() * kotlin.math.sin(p * 4f * Math.PI.toFloat() + i)
                val a = (kotlin.math.sin(p * Math.PI.toFloat()) * 0.6f).coerceIn(0f, 1f)
                drawCircle(
                    color = az.qoshul.app.core.ui.V2Brand.mint,
                    radius = (1.4f + rnd.nextFloat() * 2.0f) * density,
                    alpha = a,
                    center = androidx.compose.ui.geometry.Offset(x0 + wob, y),
                )
            }
        }
    }
}

/**
 * V0.98: XP AVATAR HALQASI — 108dp səhnə: fon trayektori (Q.muted),
 * üzərində səviyyə irəliləyişi qövsü (zümrüd→tünd zümrüd sweep qradiyenti)
 * + irəliləyiş ucunda işıqlı nöqtə. Avatar 96dp mərkəzdə. Açılışda pct
 * 0-dan sayılır (countUp dili ilə eyni Motion.D4 əyrisi).
 */
@Composable
internal fun XpAvatarRing(
    progress: Float,
    content: @Composable () -> Unit,
) {
    val sweep = androidx.compose.runtime.remember {
        androidx.compose.animation.core.Animatable(0f)
    }
    val animOn = az.qoshul.app.core.motion.rememberAnimationsOn()
    androidx.compose.runtime.LaunchedEffect(progress, animOn) {
        if (animOn) {
            sweep.animateTo(
                progress.coerceIn(0f, 1f),
                androidx.compose.animation.core.tween(
                    az.qoshul.app.core.motion.Motion.D4,
                    easing = az.qoshul.app.core.motion.Motion.ease,
                ),
            )
        } else {
            sweep.snapTo(progress.coerceIn(0f, 1f))
        }
    }
    androidx.compose.foundation.layout.Box(
        Modifier.size(108.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(108.dp)) {
            val stroke = 5.dp.toPx()
            val inset = stroke / 2 + 1.dp.toPx()
            val arcSize = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2)
            val tl = androidx.compose.ui.geometry.Offset(inset, inset)
            // fon trayektori
            drawArc(
                color = Q.muted,
                startAngle = -90f, sweepAngle = 360f, useCenter = false,
                topLeft = tl, size = arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
            )
            val p = (sweep?.value ?: progress).coerceIn(0.003f, 1f)
            if (p > 0.004f) {
                // səviyyə qövsü — brend sweep qradiyenti
                drawArc(
                    brush = androidx.compose.ui.graphics.Brush.sweepGradient(
                        0f to Q.primaryDeep,
                        0.5f to Q.primary,
                        1f to Q.primaryDeep,
                    ),
                    startAngle = -90f, sweepAngle = 360f * p, useCenter = false,
                    topLeft = tl, size = arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
                )
                // uc nöqtəsi — işıq haləsi ilə
                val angle = Math.toRadians((-90 + 360.0 * p).toDouble())
                val cx = size.width / 2 + (arcSize.width / 2) * kotlin.math.cos(angle).toFloat()
                val cy = size.height / 2 + (arcSize.height / 2) * kotlin.math.sin(angle).toFloat()
                drawCircle(Q.primary.copy(alpha = 0.28f), radius = 7.dp.toPx(), center = androidx.compose.ui.geometry.Offset(cx, cy))
                drawCircle(Q.primary, radius = 3.5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(cx, cy))
            }
        }
        content()
    }
}

private fun Modifier.androidxGreenRing(): Modifier = this.then(
    Modifier.border(2.dp, Q.primaryText, CircleShape)
)

private fun Modifier.androidxAvatarClip(): Modifier =
    this.then(Modifier.androidxClipCircle())

private fun Modifier.androidxClipCircle(): Modifier =
    this.then(Modifier.clip(CircleShape))

private fun Modifier.androidxQuickBg(): Modifier = this.then(
    Modifier
        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
        .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
)


/** V2 (Addım 7): Görüşlər sub-filtr çipinin konturu. */
private fun Modifier.androidxMeetFilterBorder(sel: Boolean): Modifier = this.border(
    1.dp,
    if (sel) Q.primaryText else Q.border,
    RoundedCornerShape(Q.rPill),
)
