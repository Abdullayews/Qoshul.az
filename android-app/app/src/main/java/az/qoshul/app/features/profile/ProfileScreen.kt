package az.qoshul.app.features.profile

import androidx.compose.foundation.Image
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.engine.AppEngine
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.badgeDefs
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.PopIn
import az.qoshul.app.core.motion.countUpAsState
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.OpenSans
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.model.QoshulEvent
import az.qoshul.app.core.ui.CommunityBanner
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.RankBadge
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.Segmented
import az.qoshul.app.core.ui.XpBar
import az.qoshul.app.core.ui.BadgeChip
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.ViewHeading
import az.qoshul.app.core.ui.imagePaint
import az.qoshul.app.features.auth.QoshulTextField
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Psychology
import az.qoshul.app.features.events.EventCard
import az.qoshul.app.features.events.EventDetailSheet

/**
 * Profil — Flutter profile_screen.dart portu: başlıq, maraqlar, şəxsiyyət
 * testi, nişanlar, 3 tez keçid, statistika (CountUp), XP progress, 3 tab.
 * D-054: nişanlar və maraqlar FlowRow ilə yan-yana düzülür (əvvəl Column —
 * istifadəçi şikayəti: nişanlar alt-alta düşürdü; indi sətir dolunca qırılır).
 * D-055: "Tədbirlərim" kartları artıq detala açılır (əvvəl onOpen={} idi);
 *        onOpenChat — qrup söhbətinə keçid eyni sheetdən işləyir.
 * D-056: şəxsiyyət testi banneri (personality == null) — Route.Quiz.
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
    val prog = remember(st.xp) { az.qoshul.app.core.model.XpRules.xpProgress(st.xp) }

    val mine = st.events.filter { it.id in st.joined || it.id in st.pending }
    val saved = st.events.filter { it.id in st.saved }
    val tabList = if (tab == 1) saved else mine

    // D-193 (sahib direktivi: „profil … üçün reload sistemi əlavə et“)
    val refreshing by engine.refreshing.collectAsStateWithLifecycle()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { engine.refreshFromServer() },
    ) {
    LazyColumn(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            // D-063: alt 128→132dp — bütün tab ekranlarında vahid (Feed/Events 132)
            start = 20.dp, end = 20.dp, top = 13.dp, bottom = 132.dp
        ),
    ) {
        // redaktə / ayarlar — D-112: redaktə artıq DİALOQ deyil, ayrıca
        // push-ekrandır (ad, soyad, profil şəkli seçimi — Route.ProfileEdit)
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { nav.push(Route.ProfileEdit) }) {
                    // D-063: app-header ikonları ilə vahid 22dp (əvvəl 20)
                    Icon(Icons.Filled.Edit, "Profili redaktə et", modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = { nav.push(Route.Settings) }) {
                    Icon(Icons.Filled.Settings, "Ayarlar", modifier = Modifier.size(22.dp))
                }
            }
        }
        // profil başlığı
        item {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Loop 15 (sahib: „user cover profil yerinin arxasında
                // olmalıdır“ + „profil şəkli 1.5 boyuna gətirilməlidir“):
                // COVER arxa planda, avatar onun ALT kənarında ÜST-ÜSTƏ;
                // avatar 84dp → 126dp (1.5×). Boş coverda yumşaq zemin.
                Box(Modifier.fillMaxWidth()) {
                    if (st.coverImageKey.isNotBlank()) {
                        az.qoshul.app.core.ui.CoverImage(
                            coverKey = st.coverImageKey,
                            contentDescription = "Profil cover şəkli",
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .height(150.dp)
                                .clip(RoundedCornerShape(Q.rLg.dp)),
                        )
                    } else {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .height(150.dp)
                                .background(Q.card, RoundedCornerShape(Q.rLg.dp)),
                        )
                    }
                    // D-204: avatar 1.5× (84 → 126dp) — cover-in alt
                    // kənarını yarıdan örtür (63dp) — cover ARXADADIR
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 0.dp)
                            .size(126.dp)
                            .androidxAvatarRing(),
                    ) {
                        az.qoshul.app.core.ui.AvatarImage(
                            avatarKey = st.avatar, contentDescription = st.profileName,
                            modifier = Modifier.size(126.dp).androidxAvatarClip(),
                        )
                    }
                }
                // Loop 21: iki bitişik 12dp spacer → tək 24dp (eyni vizual,
                // təmiz ritm — vahid 4dp şəbəkəsi)
                Spacer(Modifier.height(24.dp))
                // D-175 (ikinci dalğa): ad boş olanda (server fallback YOX —
                // A.1/D-170) boş başlıq yox, „Salam!“ göstərilir. Feed-dəki
                // salamlaşma bloku D-115 ilə silindiyindən yeganə ad-başlıq
                // buradadır; boş ad ekranda „, !“ kimi qırıq görünmür.
                Text(st.profileName.ifBlank { "Salam!" }, style = T.h1)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RankBadge(label = st.rank)
                    if (st.phoneVerified) {
                        Spacer(Modifier.width(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(Q.secondary, RoundedCornerShape(Q.rPill))
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                        ) {
                            Icon(Icons.Filled.Verified, null, tint = Q.primaryText, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Təsdiqlənmiş", style = T.chipXs.copy(fontWeight = FontWeight.W700, color = Q.primaryText))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    st.city + " · " + engine.statusLabel(st.status) +
                        (if (st.university.isNotEmpty()) " · ${st.university}"
                         else if (st.workField.isNotEmpty()) " · ${st.workField}" else ""),
                    style = T.subtitle,
                )
            }
        }
        // maraqlar (D-054: FlowRow — yan-yana, sətir dolanda qırılır)
        if (st.interests.isNotEmpty()) {
            item {
                // D-063: identiklik qrupu içində 16dp (əvvəl 20 — qeyri-vahid ritm)
                Spacer(Modifier.height(16.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    st.interests.forEach { i ->
                        Text(i, style = T.chipXs.copy(color = Q.primaryText),
                            modifier = Modifier
                                .background(Q.secondary, RoundedCornerShape(Q.rPill))
                                .padding(horizontal = 11.dp, vertical = 7.dp))
                    }
                }
            }
        }
        // şəxsiyyət testi — D-056: nəticə YOXDURSA CTA banneri, VARSA nəticə + zolaqlar
        if (st.personality == null) {
            item {
                // D-063: bölmə ayrımı 20dp (banner müstəqil bölmədir)
                Spacer(Modifier.height(20.dp))
                CommunityBanner(
                    icon = Icons.Filled.Psychology,
                    title = "Şəxsiyyət testi",
                    subtitle = "60 sual · psixometrik model. Nəticə profilində görünür, şəkil+bio+maraqlar varsa +${XpRules.PERSONALITY_QUIZ_XP} Qoşa Coin.",
                    onClick = { nav.push(Route.Quiz) },
                    trailing = { Icon(Icons.Filled.NorthEast, null, tint = Q.primaryText, modifier = Modifier.height(20.dp)) },
                )
            }
        } else {
            item {
                // D-063: bölmə ayrımı 20dp
                Spacer(Modifier.height(20.dp))
                // D-061: !! əvəzinə yerli dəyişən — personality recompose
                // arasında null olsa (nə olar əgər) banner sadəcə gizlənir.
                val pr = st.personality
                if (pr != null) {
                    CommunityBanner(
                        icon = Icons.Filled.AutoAwesome,
                        title = pr.type,
                        subtitle = pr.summary,
                    )
                    Spacer(Modifier.height(10.dp))
                    TraitBars(pr.traits, engine.dataSource.traitLabels)
                }
            }
        }
        // nişanlar (D-054: FlowRow — yan-yana, alt-alta YOX)
        item {
            // D-063: 18→16dp (heading top 4 ilə = 20dp vahid)
            Spacer(Modifier.height(16.dp))
            SectionHeading(title = "Nişanlar", icon = Icons.Filled.MilitaryTech)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                badgeDefs.forEachIndexed { i, b ->
                    PopIn(delayMs = Motion.STAGGER_STEP * i, key = b.id) {
                        BadgeChip(badge = b, earned = b.id in st.earnedBadges)
                    }
                }
            }
        }
        // tez keçidlər
        item {
            // D-063: bölmə ayrımı 20dp (nişanlar→tez keçidlər)
            Spacer(Modifier.height(20.dp))
            Row {
                QuickCard(icon = Icons.Filled.TableRestaurant, title = "Rezervlərim",
                    value = "${st.reservations.size}", modifier = Modifier.weight(1f),
                    onClick = { nav.push(Route.Reservations) })
                Spacer(Modifier.width(10.dp))
                QuickCard(icon = Icons.Filled.QrCode, title = "XP kartım",
                    value = "${st.discountXpTotal} Qoşa Coin", modifier = Modifier.weight(1f),
                    onClick = { nav.push(Route.XpCard) })
                Spacer(Modifier.width(10.dp))
                QuickCard(icon = Icons.Filled.ConfirmationNumber, title = "Kuponlarım",
                    value = "${st.coupons.count { it.isActive(engine.now()) }}", modifier = Modifier.weight(1f), // A2: vahid clock
                    onClick = { nav.push(Route.Coupons) })
            }
        }
        // statistika
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    // D-063: 20→16dp — statistika bloku həddindən artıq hündür idi
                    // (vizual audit: "vertical padding 30-40dp — wasteful")
                    .padding(top = 16.dp)
                    .androidxStatsBorders()
                    .padding(vertical = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    StatCount(st.xp, "Peşəkarlıq Qoşa Coin")
                    StatCount(st.discountXpTotal, "Endirim Qoşa Coin")
                    StatCount(st.joined.size, "Tədbir")
                    Stat(st.rank, "Səviyyə")
                    // D-185 (P3.2): giriş seriyası — Snapchat Streaks paritetinin
                    // bizim modeli (girişə bağlı, B2). Nöqtə + gün sayı; motor
                    // AppEngine.dailyLogin-da idi, UI-da heç yerə görünmürdü.
                    // (Alov emoji/★ fontda qlif yoxdur — CI qoshul-fonts audit;
                    // • U+2022 OpenSans-də mövcuddur, EXTRA icazəlidir.)
                    Stat("• ${st.loginStreak}", "Giriş seriyası (gün)")
                }
            }
        }
        // XP progress
        item {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(prog.nextName ?: "Maksimum",
                    style = T.chipXs.copy(fontWeight = FontWeight.W600))
                Text(prog.nextName?.let { "${prog.toNext} Qoşa Coin qalıb" } ?: "", style = T.meta)
            }
            Spacer(Modifier.height(6.dp))
            XpBar(progress = prog.pct / 100f, height = 4.dp)
            Spacer(Modifier.height(10.dp))
            // D-155 (master-spec §9): Tapşırıqlar Mərkəzi giriş —
            // 3 səviyyə (Novice/Daily/Advanced), mükafat Qoşa Coin.
            OutlinedButton(
                onClick = { nav.push(Route.TaskCenter) },
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(Q.rPill),
                border = BorderStroke(1.dp, Q.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Q.card, contentColor = Q.foreground),
            ) {
                Icon(Icons.Filled.TaskAlt, null, modifier = Modifier.height(18.dp), tint = Q.primaryText)
                Spacer(Modifier.width(8.dp))
                Text("Tapşırıqlar Mərkəzi", style = T.button)
            }
        }
        // tablar
        item {
            Segmented(
                labels = listOf("Tədbirlərim", "Yadda saxlanılanlar", "Nailiyyətlər"),
                active = tab, onChanged = { tab = it },
            )
        }
        if (tab == 2) {
            item {
                CommunityBanner(
                    icon = Icons.Filled.EmojiEvents, title = st.rank,
                    subtitle = "${st.xp} Qoşa Coin topladın. Növbəti görüşə qoşul, yeni səviyyəyə yüksəl!",
                )
            }
            items(badgeDefs, key = { it.id }) { b ->
                val earned = b.id in st.earnedBadges
                Row(Modifier.padding(bottom = 8.dp)) {
                    Icon(
                        if (earned) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null,
                        tint = if (earned) Q.primaryText else Q.mutedFg, modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${b.name} — ${b.description}",
                        style = T.bodySm.copy(color = if (earned) Q.foreground else Q.mutedFg))
                }
            }
        } else if (tabList.isEmpty()) {
            item {
                EmptyState(icon = Icons.Filled.Event,
                    text = "Burada hələ tədbir yoxdur.\nYeni bir plana qoşulmağa nə deyirsən?")
            }
        } else {
            items(tabList, key = { it.id }) { e ->
                EventCard(
                    event = e, joined = e.id in st.joined, pending = e.id in st.pending,
                    saved = e.id in st.saved, showLevel = false,
                    onToggleSave = { engine.toggleSave(e.id) },
                    // D-055: ölü klik YOX — kart tədbir detal sheetini açır
                    onOpen = { detailEvent = e },
                    onJoin = { engine.join(e.id) },
                )
                Spacer(Modifier.height(16.dp))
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
    }
}

@Composable
private fun StatCount(value: Int, label: String) {
    val shown = countUpAsState(value)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$shown", style = T.stat)
        Spacer(Modifier.height(3.dp))
        Text(label, style = T.meta)
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = T.stat)
        Spacer(Modifier.height(3.dp))
        Text(label, style = T.meta)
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
            Text(title, style = T.metaBold)
            Text(value, style = T.titleLg)
        }
    }
}

@Composable
private fun TraitBars(traits: Map<String, Int>, labels: Map<String, String>) {
    Column {
        labels.forEach { (key, label) ->
            traits[key]?.let { v ->
                // D-063: sətir arası 10→12dp, etiket→bar 4→6dp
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

private fun Modifier.androidxGreenRing(): Modifier = this.then(
    Modifier.border(2.dp, Q.primaryText, CircleShape)
)

private fun Modifier.androidxAvatarClip(): Modifier =
    this.then(Modifier.androidxClipCircle())

private fun Modifier.androidxStatsBorders(): Modifier = this.then(
    Modifier
        .androidxStatTopBorder()
        .androidxStatBottomBorder()
)

private fun Modifier.androidxStatTopBorder(): Modifier = this.then(
    Modifier.border(1.dp, Q.border)
)

private fun Modifier.androidxStatBottomBorder(): Modifier = this.then(
    Modifier.border(1.dp, Q.border)
)

private fun Modifier.androidxClipCircle(): Modifier =
    this.then(Modifier.clip(CircleShape))

private fun Modifier.androidxQuickBg(): Modifier = this.then(
    Modifier
        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
        .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
)
