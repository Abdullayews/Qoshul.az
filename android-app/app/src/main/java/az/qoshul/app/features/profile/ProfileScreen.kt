package az.qoshul.app.features.profile

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoCamera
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.data.Taxonomy
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.model.badgeDefs
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.AvatarImage
import az.qoshul.app.core.ui.BadgeChip
import az.qoshul.app.core.ui.CommunityBanner
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.XpBar
import az.qoshul.app.features.auth.QoshulTextField
import az.qoshul.app.features.events.EventCard
import az.qoshul.app.features.events.EventDetailSheet

/*
 * PROFİL — SAHİB DİREKTİVİ 2026-12-12 („profil hissəsinin dizaynı tam
 * olaraq belə olmalıdır, boşluq, uzunluq, stil və hərşey“): skrinşot
 * spesifikasiyasına TAM uyğun yenidənqurma — açıq pastel „glassmorphism“.
 *
 * EKRAN QURULUŞU (skrinşot ardıcıllığı ilə, yuxarıdan aşağı):
 *  A) COVER — yuxarıda full-bleed şəkil (yoxdursa Aurora), aşağıda pastel
 *     fonuna yumşaq gradient; sağ üstdə 2 ŞÜŞƏ dairəvi düymə (redaktə/ayarlar).
 *  B) HERO ŞÜŞƏ KARTI — avatar (XP halqa + yaşıl online nöqtəsi) + ad +
 *     „Yeni“ pill + @username + niyyət pilli (bayraq) + məkan sətri + bio
 *     (italic) — hamısı BİR kartda, soldan sağa iyerarxiya.
 *  C) İNFO STRİPİ — 3 bərabər bölmə (təhsil/şəhər/dil), incə ayırıcılarla.
 *  D) STATİSTİKA — 4 sütun (Coin/Endirim/Tədbir/Seriya) şaquli
 *     ayırıcılarla + yaşıl gradient progress + „Peşəkarlıq: … • N Coin qalıb“.
 *  E) MARAQLAR — başlıq + „İdarə et ›“ + pill-lər (nöqtə + ad).
 *  F) ŞƏXSİYYƏT TESTİ — üfüqi sıra-kart (ikon qutusu + başlıq + Coin + ›).
 *  G) QUICK PİLLƏR — Rezerv/Kupon/XP kartım/Tapşırıqlar (4 kapsul).
 *  H) TABLAR — Görüşlər|Paylaşım|Cavablar|Dostlar (şüşə kapsul, ağ aktiv)
 *     + sub-filtr: İştirak etdiyi (yaşıl kontur) | Təşkil etdiyi |
 *     Saxlanılanlar | Keçmiş.
 *
 * DÜZƏLİŞ: köhnə ekranda interests/info/personality/wallet blokları
 * təsadüfi redaktələ nəticədə İKİ DƏFƏ təkrarlanırdı (vizual dublikat) —
 * yeni vahid quruluşda hər bölmə YALNIZ BİR dəfədir.
 *
 * Qorunan audit invariantları: D-193 (PullToRefreshBox +
 * engine.refreshFromServer()), D-054 (FlowRow pill-lər), D-055 (kart detala
 * açılır), D-185 varisidir (seriya „Ng“ — bullet simvolu yoxdur).
 */

/**
 * PD — Profil Dizayn tokenləri (skrinşot spesifikasiyasından; profilin
 * ÖZ vizual dili — app temasından müstəqil, dəyişməz açıq „glass“ dili).
 * Qayda U1-ə uyğun olaraq rənglər BURADA, bir yerdə adlandırılıb.
 */
private object PD {
    /** Ekran fonu — mavi-göy pasteldən açıq yaşıla şaquli gradient. */
    val bgTop = Color(0xFFE8EEF4)
    val bgBottom = Color(0xFFE6F0EA)

    /** Mətn iyerarxiyasi: əsas / ikinci / köməkçi. */
    val ink = Color(0xFF111827)
    val ink2 = Color(0xFF374151)
    val ink3 = Color(0xFF6B7280)

    /** Yaşıl vurğu ailəsi: halqa+online / mətn / bar gradienti. */
    val green = Color(0xFF22C55E)
    val greenDeep = Color(0xFF16A34A)
    val greenA = Color(0xFF34D399)
    val greenB = Color(0xFF10B981)

    /** Neytrallar: ayırıcılar / bar trayektori / „Yeni“ badge fonu. */
    val divider = Color(0xFFD1D5DB)
    val chipBg = Color(0xFFE5E7EB)

    /** Şüşə kart üzlüyü: ağ ~%66 + ağ kontur (radius 24dp karta, pill kapsul). */
    val card = Color(0xFFFFFFFF).copy(alpha = 0.66f)
    val cardSolid = Color(0xFFFFFFFF).copy(alpha = 0.70f)
    val cardBorder = Color(0xFFFFFFFF).copy(alpha = 0.80f)
    val radius = RoundedCornerShape(24.dp)
    val pill = RoundedCornerShape(Q.rPill)

    /** Şüşə kart modifikatoru — vahid üzlük (fon + kontur + kölgə). */
    fun glass(modifier: Modifier = Modifier): Modifier = modifier
        .shadow(elevation = 4.dp, shape = radius)
        .background(card, radius)
        .border(1.dp, cardBorder.copy(alpha = 0.95f), radius)
}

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

    // Görüşlər sub-filtr: İştirak etdiyi / Təşkil etdiyi / Saxlanılanlar / Keçmiş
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
    // Paylaşım/Cavablar tabları üçün server datası (0035 RPC)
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

    // maraq idarəetmə paneli (geniş siyahı)
    var interestsOpen by remember { mutableStateOf(false) }

    // D-193: profil üçün reload
    val refreshing by engine.refreshing.collectAsStateWithLifecycle()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { engine.refreshFromServer() },
    ) {
        // Ekran fonu — pastel gradient (cover bu fona yumşaq keçidlə qarışır)
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(PD.bgTop, PD.bgBottom))),
        ) {
            LazyColumn(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = 0.dp, bottom = 132.dp,
                ),
            ) {
                // ═══ A) COVER + şüşə düymələr ═══
                item(key = "profileCover") {
                    Box(Modifier.fillMaxWidth().height(232.dp)) {
                        if (st.coverImageKey.isNotBlank()) {
                            az.qoshul.app.core.ui.CoverImage(
                                coverKey = st.coverImageKey,
                                contentDescription = "Profil cover şəkli",
                                modifier = Modifier.matchParentSize(),
                            )
                        } else {
                            ProfileAuroraCover(Modifier.matchParentSize())
                        }
                        // pastel fona yumşaq keçid (oxunaqlıq qatı)
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.40f to Color.Transparent,
                                        0.72f to PD.bgTop.copy(alpha = 0.42f),
                                        1f to PD.bgTop.copy(alpha = 0.97f),
                                    ),
                                ),
                        )
                        // skrinşot: sağ üstdə 2 ŞÜŞƏ dairə (qələm + dişli)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 10.dp, end = 12.dp),
                        ) {
                            GlassCircleButton(icon = Icons.Filled.Edit,
                                label = "Profili redaktə et") { nav.push(Route.ProfileEdit) }
                            Spacer(Modifier.width(8.dp))
                            GlassCircleButton(icon = Icons.Filled.Settings,
                                label = "Ayarlar") { nav.push(Route.Settings) }
                        }
                    }
                }
                // ═══ B) HERO ŞÜŞƏ KARTI ═══
                item(key = "profileHero") {
                    Box(
                        Modifier
                            .padding(horizontal = 16.dp)
                            .offset(y = (-44).dp),
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .then(PD.glass())
                                .padding(16.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // avatar + XP halqası + online nöqtəsi (skrinşot)
                                Box(Modifier.size(108.dp)) {
                                    XpAvatarRing(progress = prog.pct / 100f) {
                                        AvatarImage(
                                            avatarKey = st.avatar,
                                            contentDescription = st.profileName,
                                            modifier = Modifier.size(96.dp)
                                                .androidxAvatarClip(),
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(17.dp)
                                            .border(2.5.dp, Q.iconOnPhoto, CircleShape)
                                            .background(PD.green, CircleShape),
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(Modifier.weight(1f)) {
                                    // ad + „Yeni“ pill (rank)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            st.profileName.ifBlank { "Salam!" },
                                            style = T.h3.copy(
                                                fontWeight = FontWeight.W800,
                                                color = PD.ink,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        if (st.rank.isNotBlank()) {
                                            Box(
                                                Modifier
                                                    .background(PD.chipBg, PD.pill)
                                                    .padding(horizontal = 9.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    st.rank,
                                                    style = T.chipXs.copy(
                                                        color = PD.ink2,
                                                        fontWeight = FontWeight.W700,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                    if (st.username.isNotBlank()) {
                                        Spacer(Modifier.height(3.dp))
                                        Text(
                                            "@${st.username}",
                                            style = T.metaSm.copy(color = PD.ink3),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    // niyyət pilli — bayraq + mətn (şüşə kapsul)
                                    if (st.intentBadge.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .background(
                                                    Q.iconOnPhoto.copy(alpha = 0.50f),
                                                    PD.pill,
                                                )
                                                .padding(horizontal = 11.dp, vertical = 6.dp),
                                        ) {
                                            Icon(
                                                Icons.Filled.Flag, null,
                                                tint = PD.ink2, modifier = Modifier.size(12.dp),
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                st.intentBadge,
                                                style = T.chipXs.copy(
                                                    color = PD.ink2,
                                                    fontWeight = FontWeight.W600,
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    // məkan sətri — pin ikonu ilə (yalnız məzmun
                                    // VARSA; boş profildə „·“ qalıntısı olmamalıdır)
                                    val locationText = listOfNotNull(
                                        st.city.takeIf { it.isNotBlank() },
                                        engine.statusLabel(st.status).takeIf { it.isNotBlank() },
                                        st.university.takeIf { it.isNotBlank() }
                                            ?: st.workField.takeIf { it.isNotBlank() },
                                    ).joinToString(" · ")
                                    if (locationText.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.Top) {
                                            Icon(
                                                Icons.Filled.LocationOn, null,
                                                tint = PD.ink3,
                                                modifier = Modifier.padding(top = 1.dp).size(13.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                locationText,
                                                style = T.metaSm.copy(color = PD.ink2),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    // bio — italic (skrinşot dili)
                                    if (st.bio.isNotBlank()) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            st.bio,
                                            style = T.metaSm.copy(
                                                color = PD.ink3,
                                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                            ),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            // sosial linklər — funksiya qorunur (kiçik pillər)
                            if (!st.socialLinks.isEmpty) {
                                Spacer(Modifier.height(12.dp))
                                androidx.compose.foundation.layout.FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) { SocialLinksRow(st = st) }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                // kazanılmış nişanlar (yalnız VARSA görünür — kiçik çiplər)
                if (st.earnedBadges.isNotEmpty()) {
                    item(key = "profileBadges") {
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
                // ═══ C) İNFO STRİPİ — təhsil / şəhər / dil ═══
                val infoCells = listOfNotNull(
                    st.university.takeIf { it.isNotBlank() }
                        ?.let { Icons.Filled.School to it },
                    st.city.takeIf { it.isNotBlank() }
                        ?.let { Icons.Filled.LocationOn to it },
                    st.languages.firstOrNull()
                        ?.let { Icons.Filled.Translate to it },
                )
                if (infoCells.isNotEmpty()) {
                    item(key = "profileInfoStrip") {
                        Spacer(Modifier.height(12.dp))
                        Box(Modifier.padding(horizontal = 20.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(PD.glass())
                                    .padding(vertical = 14.dp),
                            ) {
                                infoCells.forEachIndexed { i, (icon, value) ->
                                    if (i > 0) {
                                        Box(
                                            Modifier
                                                .padding(horizontal = 10.dp)
                                                .width(1.dp)
                                                .height(26.dp)
                                                .background(PD.divider),
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(icon, null, tint = PD.ink2, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            value,
                                            style = T.metaSm.copy(
                                                color = PD.ink2,
                                                fontWeight = FontWeight.W500,
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // ═══ D) STATİSTİKA — 4 sütun + progress + peşəkarlıq ═══
                item(key = "profileStats") {
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .then(PD.glass())
                                .padding(16.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                StatCol(
                                    value = "${st.xp}", icon = Icons.Filled.Toll,
                                    label = "Qoşul Coin", modifier = Modifier.weight(1f),
                                )
                                StatDivider()
                                StatCol(
                                    value = "${st.discountXpTotal}", icon = Icons.Filled.Sell,
                                    label = "Endirim", modifier = Modifier.weight(1f),
                                )
                                StatDivider()
                                StatCol(
                                    value = "${st.joined.size}", icon = Icons.Filled.Event,
                                    label = "Tədbir", modifier = Modifier.weight(1f),
                                )
                                StatDivider()
                                StatCol(
                                    value = "${st.loginStreak}g",
                                    icon = Icons.Filled.LocalFireDepartment,
                                    label = "Seriya", modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            // yaşıl gradient progress (skrinşot: hündür kapsul bar)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(PD.pill)
                                    .background(PD.divider),
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(
                                            (prog.pct / 100f).coerceIn(0.03f, 1f),
                                        )
                                        .clip(PD.pill)
                                        .background(
                                            Brush.horizontalGradient(listOf(PD.greenA, PD.greenB)),
                                        ),
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Peşəkarlıq: ${st.rank} • " +
                                    (prog.nextName?.let { "${prog.toNext} Coin qalıb" }
                                        ?: "maksimum səviyyə"),
                                style = T.metaSm.copy(color = PD.ink2),
                            )
                        }
                    }
                }
                // ═══ E) MARAQLAR kartı ═══
                item(key = "profileInterests") {
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .then(PD.glass())
                                .padding(16.dp),
                        ) {
                            // başlıq + „İdarə et ›“
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressable(onClick = { interestsOpen = true }),
                            ) {
                                Text(
                                    "Maraqlar",
                                    style = T.body.copy(
                                        fontWeight = FontWeight.W800, color = PD.ink,
                                    ),
                                )
                                Spacer(Modifier.weight(1f))
                                Text(
                                    "İdarə et",
                                    style = T.metaSm.copy(color = PD.ink3),
                                )
                                Icon(
                                    Icons.Filled.ChevronRight, "Maraqları idarə et",
                                    tint = PD.ink3, modifier = Modifier.size(17.dp),
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (st.interests.isEmpty()) {
                                    InterestPill(
                                        text = "Maraqlar əlavə et",
                                        leading = {
                                            Icon(
                                                Icons.Filled.Add, null,
                                                tint = PD.greenDeep,
                                                modifier = Modifier.size(13.dp),
                                            )
                                        },
                                        onClick = { interestsOpen = true },
                                    )
                                } else {
                                    st.interests.take(6).forEach { interest ->
                                        InterestPill(text = interest, onClick = { interestsOpen = true })
                                    }
                                    if (st.interests.size > 6) {
                                        InterestPill(
                                            text = "+${st.interests.size - 6}",
                                            onClick = { interestsOpen = true },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // ═══ F) ŞƏXSİYYƏT TESTİ sıra-kartı ═══
                item(key = "profileQuiz") {
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(PD.glass())
                                .pressable(onClick = { nav.push(Route.Quiz) })
                                .padding(12.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .background(PD.chipBg, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Psychology, null,
                                    tint = PD.ink2, modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Şəxsiyyət testi",
                                    style = T.body.copy(
                                        fontWeight = FontWeight.W800, color = PD.ink,
                                    ),
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "60 sual · +${XpRules.PERSONALITY_QUIZ_XP} Coin",
                                    style = T.metaSm.copy(color = PD.ink3),
                                )
                            }
                            Text(
                                "+${XpRules.PERSONALITY_QUIZ_XP} Coin",
                                style = T.metaSm.copy(
                                    color = PD.greenDeep, fontWeight = FontWeight.W700,
                                ),
                            )
                            Icon(
                                Icons.Filled.ChevronRight, null,
                                tint = PD.ink3, modifier = Modifier.size(17.dp),
                            )
                        }
                    }
                }
                // nəticə VARSA — 16P nəticə kartı (funksiya qorunur)
                if (st.personality != null) {
                    item(key = "personalityResult") {
                        Spacer(Modifier.height(14.dp))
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
                // ═══ G) QUICK PİLLƏR — Rezerv / Kupon / XP kartım / Tapşırıqlar ═══
                item(key = "profileQuick") {
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        val activeCoupons = st.coupons.count { it.isActive(engine.now()) }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            // BİR sətir (dizayn) — dar ekranda kəsilmə əvəzinə
                            // üfüqi sürüşmə; hər pill öz təbii enindədir
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            QuickPill(
                                icon = Icons.Filled.CalendarMonth,
                                text = "Rezerv (${st.reservations.size})",
                            ) { nav.push(Route.Reservations) }
                            QuickPill(
                                icon = Icons.Filled.ConfirmationNumber,
                                text = "Kupon ($activeCoupons)",
                            ) { nav.push(Route.MyCoupons) }
                            QuickPill(
                                icon = Icons.Filled.CreditCard,
                                text = "XP kartım",
                            ) { nav.push(Route.XpCard) }
                            QuickPill(
                                icon = Icons.Filled.TaskAlt,
                                text = "Tapşırıqlar",
                            ) { nav.push(Route.TaskCenter) }
                        }
                    }
                }
                // ═══ H) TABLAR — şüşə kapsul, ağ aktiv pill ═══
                item(key = "profileTabs") {
                    Spacer(Modifier.height(18.dp))
                    Box(Modifier.padding(horizontal = 20.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(PD.card, PD.pill)
                                .border(1.dp, PD.cardBorder, PD.pill)
                                .padding(4.dp),
                        ) {
                            listOf("Görüşlər", "Paylaşım", "Cavablar", "Dostlar")
                                .forEachIndexed { i, label ->
                                    val sel = tab == i
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(34.dp)
                                            .background(
                                                if (sel) Q.iconOnPhoto
                                                else Color.Transparent,
                                                PD.pill,
                                            )
                                            .pressable(onClick = { tab = i }),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            label,
                                            style = T.metaSm.copy(
                                                color = if (sel) PD.ink else PD.ink3,
                                                fontWeight = if (sel) FontWeight.W800
                                                else FontWeight.W500,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                    if (i < 3) {
                                        Box(
                                            Modifier
                                                .width(1.dp)
                                                .height(20.dp)
                                                .background(PD.divider),
                                        )
                                    }
                                }
                        }
                    }
                }
                when (tab) {
                    // ═══ 0. GÖRÜŞLƏR — sub-filtr + siyahı ═══
                    0 -> {
                        item(key = "meetFilter") {
                            Spacer(Modifier.height(12.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 20.dp),
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        "İştirak etdiyi", "Təşkil etdiyi",
                                        "Saxlanılanlar", "Keçmiş",
                                    ).forEachIndexed { i, label ->
                                        val sel = meetFilter == i
                                        Text(
                                            label,
                                            style = T.chipXs.copy(
                                                color = if (sel) PD.greenDeep else PD.ink3,
                                                fontWeight = if (sel) FontWeight.W700
                                                else FontWeight.W500,
                                            ),
                                            modifier = Modifier
                                                .background(
                                                    Q.iconOnPhoto.copy(
                                                        alpha = if (sel) 0.72f else 0.55f,
                                                    ),
                                                    PD.pill,
                                                )
                                                .border(
                                                    1.5.dp,
                                                    if (sel) PD.green else Color.Transparent,
                                                    PD.pill,
                                                )
                                                .pressable(onClick = { meetFilter = i })
                                                .padding(horizontal = 12.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                        }
                        if (tabList.isEmpty()) {
                            item(key = "meetEmpty") {
                                Spacer(Modifier.height(16.dp))
                                Box(Modifier.padding(horizontal = 20.dp)) {
                                    EmptyState(
                                        icon = Icons.Filled.Event,
                                        text = "Burada hələ görüş yoxdur.\nYeni bir plana qoşulmağa nə deyirsən?",
                                    )
                                }
                            }
                        } else {
                            items(tabList, key = { it.id }) { e ->
                                Spacer(Modifier.height(16.dp))
                                Box(Modifier.padding(horizontal = 20.dp)) {
                                    EventCard(
                                        event = e, joined = e.id in st.joined,
                                        pending = e.id in st.pending,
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
                    // ═══ 1. PAYLAŞIM — posts_by_author ═══
                    1 -> if (myPosts.isEmpty()) {
                        item(key = "postsEmpty") {
                            Box(Modifier.padding(horizontal = 20.dp)) {
                                EmptyState(
                                    icon = Icons.Filled.Edit,
                                    text = "Hələ paylaşımın yoxdur.\n„Axın“ tabında ilk yazını et!",
                                )
                            }
                        }
                    } else {
                        items(myPosts, key = { "my-post-${it.id}" }) { post ->
                            Spacer(Modifier.height(12.dp))
                            Box(Modifier.padding(horizontal = 20.dp)) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .then(PD.glass())
                                        .padding(14.dp),
                                ) {
                                    if (post.contentText.isNotBlank()) {
                                        Text(
                                            post.contentText,
                                            style = T.bodySm.copy(color = PD.ink2),
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row {
                                        Text(
                                            "${post.likesCount} bəyənmə",
                                            style = T.metaSm.copy(color = PD.ink3),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "${post.repliesCount} cavab",
                                            style = T.metaSm.copy(color = PD.ink3),
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            "${post.repostsCount} repost",
                                            style = T.metaSm.copy(color = PD.ink3),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // ═══ 2. CAVABLAR — replies_by_author ═══
                    2 -> if (myReplies.isEmpty()) {
                        item(key = "repliesEmpty") {
                            Box(Modifier.padding(horizontal = 20.dp)) {
                                EmptyState(
                                    icon = Icons.Filled.Edit,
                                    text = "Hələ cavab yazmamısan.\nPaylaşımlara şərh yazaraq iştirak et!",
                                )
                            }
                        }
                    } else {
                        items(myReplies, key = { "my-reply-${it.id}" }) { reply ->
                            Spacer(Modifier.height(12.dp))
                            Box(Modifier.padding(horizontal = 20.dp)) {
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .then(PD.glass())
                                        .padding(14.dp),
                                ) {
                                    Text(reply.body, style = T.bodySm.copy(color = PD.ink2))
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Paylaşım #${reply.postId.takeLast(6)}-ə cavab",
                                        style = T.metaSm.copy(color = PD.ink3),
                                    )
                                }
                            }
                        }
                    }
                    // ═══ 3. DOSTLAR ═══
                    else -> item(key = "friends") {
                        Box(Modifier.padding(horizontal = 20.dp)) { FriendsTab(engine) }
                    }
                }
            }
        }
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
    // — maraqların geniş idarəetmə paneli —
    if (interestsOpen) {
        InterestManageSheet(
            current = st.interests,
            onToggle = { newList -> engine.setInterests(newList) },
            onDismiss = { interestsOpen = false },
        )
    }
}

/* ═══════════════ Dizayn komponentləri (skrinşot dili) ═══════════════ */

/** Şüşə dairəvi başlıq düyməsi — cover üzərində (qələm/dişli). */
@Composable
private fun GlassCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(34.dp)
            .background(Q.iconOnPhoto.copy(alpha = 0.60f), CircleShape)
            .border(1.dp, PD.cardBorder, CircleShape)
            .pressable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = PD.ink2, modifier = Modifier.size(17.dp))
    }
}

/** Statistika sütunu — böyük rəqəm + ikonlu etiket (skrinşot). */
@Composable
private fun StatCol(
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier,
    ) {
        Text(
            value,
            style = T.stat.copy(color = PD.ink, fontWeight = FontWeight.W800),
            maxLines = 1,
        )
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = PD.ink3, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(
                label,
                style = T.chipXs.copy(color = PD.ink3),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Statlar arası incə şaquli ayırıcı. */
@Composable
private fun StatDivider() {
    Box(
        Modifier
            .padding(vertical = 4.dp)
            .width(1.dp)
            .height(30.dp)
            .background(PD.divider),
    )
}

/** Maraq pill-i — yaşıl nöqtə + ad (şüşə kapsul). */
@Composable
private fun InterestPill(
    text: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(PD.cardSolid, PD.pill)
            .pressable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(5.dp))
        } else {
            Box(Modifier.size(5.dp).background(PD.green, CircleShape))
        }
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = T.chipXs.copy(color = PD.ink2, fontWeight = FontWeight.W600),
        )
    }
}

/** Quick pill — ikon + mətn (şüşə kapsul, Rezerv/Kupon/XP/Tapşırıq). */
@Composable
private fun QuickPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .shadow(elevation = 2.dp, shape = PD.pill)
            .background(PD.cardSolid, PD.pill)
            .pressable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
    ) {
        Icon(icon, null, tint = PD.ink, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text,
            style = T.chipXs.copy(color = PD.ink, fontWeight = FontWeight.W600),
            softWrap = false,
        )
    }
}

/** Sosial link pilləri — funksional keçidlər (Instagram/TikTok/Telegram). */
@Composable
private fun SocialLinksRow(st: az.qoshul.app.core.engine.AppUiState) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun openLink(url: String) {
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
        InterestPill(
            text = st.socialLinks.instagram.take(20),
            leading = {
                Icon(
                    Icons.Filled.PhotoCamera, "Instagram",
                    tint = PD.ink2, modifier = Modifier.size(13.dp),
                )
            },
            onClick = {
                openLink(
                    "https://instagram.com/" +
                        st.socialLinks.instagram
                            .removePrefix("@").removePrefix("https://instagram.com/"),
                )
            },
        )
    }
    if (st.socialLinks.tiktok.isNotBlank()) {
        InterestPill(
            text = st.socialLinks.tiktok.take(20),
            leading = {
                Icon(
                    Icons.Filled.MusicNote, "TikTok",
                    tint = PD.ink2, modifier = Modifier.size(13.dp),
                )
            },
            onClick = {
                openLink(
                    "https://tiktok.com/@" + st.socialLinks.tiktok.removePrefix("@"),
                )
            },
        )
    }
    if (st.socialLinks.telegram.isNotBlank()) {
        InterestPill(
            text = st.socialLinks.telegram.take(20),
            leading = {
                Icon(
                    Icons.AutoMirrored.Filled.Send, "Telegram",
                    tint = PD.ink2, modifier = Modifier.size(13.dp),
                )
            },
            onClick = {
                openLink("https://t.me/" + st.socialLinks.telegram.removePrefix("@"))
            },
        )
    }
}

/* ═══════════════ Maraqların idarəetmə paneli ═══════════════ */

/**
 * Maraqların geniş idarəetmə paneli (axtarış + bütün kateqoriyalar;
 * seçilib-seçilməmə bir toxunuşla dəyişilir və dərhal serverə yazılır —
 * setInterests, atomik əvəzetmə, D-152).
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
            androidx.compose.foundation.layout.FlowRow(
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

/* ═══════════════ Dostlar tabı ═══════════════ */

/**
 * Dostlar siyahısı:
 *  • GƏLƏN SORĞULAR — qəbul et / rədd et (respond_friend);
 *  • DOSTLAR — dəvət et (öz tədbirinə DM) / sil (remove_friend);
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
            .background(PD.cardSolid, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, PD.cardBorder, RoundedCornerShape(Q.rLg.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        AvatarImage(
            avatarKey = person.image,
            contentDescription = person.fullName,
            modifier = Modifier.size(44.dp).androidxAvatarClip(),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                person.fullName,
                style = T.body.copy(fontWeight = FontWeight.W700, color = PD.ink),
            )
            val sub = listOfNotNull(
                person.city.ifBlank { null },
                person.interest.ifBlank { null },
            ).joinToString(" · ")
            if (sub.isNotBlank()) {
                Text(sub, style = T.meta, color = PD.ink3, maxLines = 1)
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
                            .background(PD.cardSolid, RoundedCornerShape(Q.rLg.dp))
                            .border(1.dp, PD.cardBorder, RoundedCornerShape(Q.rLg.dp))
                            .pressable(onClick = { onInvite(ev) })
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        Icon(Icons.Filled.Event, null, tint = PD.ink2, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                ev.title,
                                style = T.bodySm.copy(fontWeight = FontWeight.W700, color = PD.ink),
                                maxLines = 1,
                            )
                            Text("${ev.date} · ${ev.time}", style = T.meta, color = PD.ink3, maxLines = 1)
                        }
                        Icon(
                            Icons.Filled.NorthEast,
                            null, tint = PD.ink3, modifier = Modifier.size(15.dp),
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

/**
 * ŞƏXSİYYƏT TESTİ NƏTİCƏSİ KARTI — vahid kart daxilində aydın vizual
 * iyerarxiya: başlıq sətri, 16P tip adı, xülasə, ayırıcı, 4 oxun
 * bar-ları, „Testi yenidən keç“ keçidi.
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
            .background(PD.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, PD.cardBorder, RoundedCornerShape(Q.rLg.dp))
            .padding(16.dp),
    ) {
        // 1) başlıq sətri
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(34.dp).background(PD.chipBg, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Psychology, null,
                    tint = PD.ink2, modifier = Modifier.size(17.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Text(
                "Şəxsiyyət testi — nəticə",
                style = T.metaSm.copy(color = PD.ink3, fontWeight = FontWeight.W700),
            )
        }
        Spacer(Modifier.height(10.dp))
        // 2) 16P tip adı
        Text(pr.type, style = T.h3.copy(color = PD.ink))
        Spacer(Modifier.height(6.dp))
        // 3) xülasə
        Text(
            pr.summary,
            style = T.bodySm.copy(color = PD.ink2),
        )
        // 4) ayırıcı
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(PD.divider))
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
                        Text(label, style = T.chipXs.copy(color = PD.ink3))
                        Text("$v", style = T.chipXs.copy(fontWeight = FontWeight.W600, color = PD.ink2))
                    }
                    Spacer(Modifier.height(6.dp))
                    XpBar(progress = v / 100f, height = 4.dp)
                }
            }
        }
    }
}

/**
 * CANLI AURORA COVER — cover şəkli olmayan profillər üçün brend ləkələri
 * (zümrüd/narıncı/göy) Lissajous trayektoriyaları ilə süzülür, üstündə
 * toxumlu parıltılar qalxır. Splash səhnəsi ilə eyni dil — vahid brend
 * hərəkəti (MOTION birliyi).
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
    androidx.compose.foundation.layout.Box(
        modifier.background(
            Brush.verticalGradient(listOf(PD.bgTop, PD.bgBottom)),
        ),
    ) {
        Canvas(Modifier.matchParentSize()) {
            val t = drift * 2f * Math.PI.toFloat()
            fun blob(cx: Float, cy: Float, r: Float, color: Color, a: Float) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(color.copy(alpha = a), Color.Transparent),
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
 * XP AVATAR HALQASI — 108dp səhnə: fon trayektori, üzərində səviyyə
 * irəliləyişi qövsü (zümrüd→tünd zümrüd sweep qradiyenti) + irəliləyiş
 * ucunda işıqlı nöqtə. Avatar 96dp mərkəzdə. Açılışda pct 0-dan sayılır
 * (countUp dili ilə eyni Motion.D4 əyrisi).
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
            // fon trayektori (skrinşot: açıq boz)
            drawArc(
                color = PD.divider,
                startAngle = -90f, sweepAngle = 360f, useCenter = false,
                topLeft = tl, size = arcSize,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
            )
            val p = (sweep?.value ?: progress).coerceIn(0.003f, 1f)
            if (p > 0.004f) {
                // səviyyə qövsü — yaşıl (skrinşot: #22C55E ailəsi)
                drawArc(
                    brush = Brush.sweepGradient(
                        0f to PD.greenDeep,
                        0.5f to PD.green,
                        1f to PD.greenDeep,
                    ),
                    startAngle = -90f, sweepAngle = 360f * p, useCenter = false,
                    topLeft = tl, size = arcSize,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke),
                )
                // uc nöqtəsi — işıq haləsi ilə
                val angle = Math.toRadians((-90 + 360.0 * p).toDouble())
                val cx = size.width / 2 + (arcSize.width / 2) * kotlin.math.cos(angle).toFloat()
                val cy = size.height / 2 + (arcSize.height / 2) * kotlin.math.sin(angle).toFloat()
                drawCircle(PD.green.copy(alpha = 0.28f), radius = 7.dp.toPx(), center = androidx.compose.ui.geometry.Offset(cx, cy))
                drawCircle(PD.green, radius = 3.5.dp.toPx(), center = androidx.compose.ui.geometry.Offset(cx, cy))
            }
        }
        content()
    }
}

/* ═══════════════ modifikatorlar ═══════════════ */

private fun Modifier.androidxAvatarClip(): Modifier =
    this.then(Modifier.androidxClipCircle())

private fun Modifier.androidxClipCircle(): Modifier =
    this.then(Modifier.clip(CircleShape))

