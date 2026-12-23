package az.qoshul.app.features.profile

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.PhotoCamera
import az.qoshul.app.core.data.RemoteContent
import az.qoshul.app.core.data.Taxonomy
import az.qoshul.app.core.engine.ProfileEngine
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.SearchDropDown
import az.qoshul.app.core.ui.StatusDependentFields
import az.qoshul.app.core.ui.SearchPickSheet
import az.qoshul.app.core.ui.imagePaint
import az.qoshul.app.features.auth.QoshulTextField
import az.qoshul.app.features.auth.qoshulTextFieldColors

/**
 * PROFİL REDAKTƏ EKRANI — D-112 (v0.41.0, istifadəçi direktivi 2026-11-09:
 * „profil edit düyməsi özü bir taba yönləndirsin, ad, soyad, profil şəkli
 * seçimi orda olsun“). Əvvəlki kiçik ad-dialoqu (ProfileScreen AlertDialog)
 * ləğv — redaktə tam ekran push-səhifədir:
 *  - AD və SOYAD ayrıca sahələr (engine.setProfileFullName — vahid
 *    „Ad Soyad“ profileName törəməsi);
 *  - PROFİL ŞƏKLİ seçimi — 4 brend şəkli (imagePaint açarları) arasından
 *    dairə seçici; seçim engine.setAvatar ilə state-ə yazılır;
 *  - „Yadda saxla“ — hər ikisini birlikdə saxlayır və geri qayıdır.
 *
 * D-167 (direktiv: „user ayralardan (əgər google ilə giriş etməyibsə)
 * maili dəyişə bilməlidir…“): e-poçt idarəetməsi əVVƏL burada idi —
 * D-184 (6.3) ilə AYARLAR → HESAB bölməsinə köçürüldü (SettingsScreen).
 *
 * D-184 (Loop 3, 6.4): profil təfərrüatları redaktəyə gəlir —
 *  - DİLLƏR iki siyahı: „Bilənlər“ (languageOptions) + „Öyrəndiklərim“
 *    (hər dilə səviyyə: Başlanğıc/Orta/Yaxşı/Ana dili). Serverdə
 *    languages jsonb massivi — „Dil (Səviyyə)“ formatında saxlanılır
 *    („English (Orta)“) — bir sahə, iki mənalı;
 *  - QRUP ÖLÇÜSÜ — RemoteContent.groupSizes + „Heç nə“ (DB NULL-a qayıdış
 *    yolu — allowEmpty; server tərəfdə p_group_size=NULL keçir);
 *  - BÜDCƏ — hazırkı siyahı + „Fərq etmir“ + „Öz aralığım“ (min<=max
 *    AZN; validasiya: min<=max, hər ikisi ≥0; boş min = yalnız max);
 *  - SƏVİYYƏ — ana dil səviyyəsi seçimi (languageLevels) — profilin
 *    „səviyyə“ göstəricisi.
 *
 * BÜTÜN forma state-i rememberSaveable — proses ölüb diriləndə (məs.
 * kamera/şəkil seçicidən qayıdış) yazılan mətn İT MİR.
 */
@Composable
fun ProfileEditScreen(engine: ProfileEngine, nav: NavState) {
    val st by engine.state.collectAsStateWithLifecycle()
    // D-184: rememberSaveable — proses death bərpası (6.1 tələbi)
    var first by rememberSaveable { mutableStateOf(st.firstName) }
    var last by rememberSaveable { mutableStateOf(st.lastName) }
    // Loop 37 (direktiv 1.2 — „Bio“): redaktordan yazılır, profildə görünür
    var bio by rememberSaveable { mutableStateOf(st.bio) }
    var avatar by rememberSaveable { mutableStateOf(st.avatar) }
    // D-187: cover (uzun şəkil) seçimi — profil başlığı fonu
    var cover by rememberSaveable { mutableStateOf(st.coverImageKey) }
    // — profil təfərrüatları (D-184 / 6.4) —
    var langsKnown by rememberSaveable { mutableStateOf(st.languages) }
    var groupSize by rememberSaveable { mutableStateOf(st.groupSize) }
    var budget by rememberSaveable { mutableStateOf(st.budget) }
// §7.6: ana dili səviyyəsi state-i SILINDI (Dillər bolmesi qalir)
    // Loop 22 (Faza III/IV): şəhər + təhsil/iş sahələri — axtarışlı
    // drop-down + statusa bağlı dinamik sahələr (D-207: bu məlumatlar
    // yalnız Profili redaktə et bölməsində qalır)
    var city by rememberSaveable { mutableStateOf(st.city) }
    var university by rememberSaveable { mutableStateOf(st.university) }
    var workField by rememberSaveable { mutableStateOf(st.workField) }

    // 0014 (Loop 27): boy/çəki — Information bloku (xam mətn kimi saxlanılır:
    // "" = boş; yalnız rəqəm qəbul edilir; sm/kq vahidi etiketdə)
    var heightText by rememberSaveable { mutableStateOf(st.heightCm?.toString() ?: "") }
    var weightText by rememberSaveable { mutableStateOf(st.weightKg?.toString() ?: "") }
    val heightValid = heightText.isBlank() || (heightText.toIntOrNull() in 120..250)
    val weightValid = weightText.isBlank() || (weightText.toIntOrNull() in 30..300)

    // ── V2 (Addım 1): Məqsəd Nişanı + sosial linklər — profil vitrinində
    // Boy/Çəki-nin əvəzi kimi göstərilən sahələr (0034 columns) ──
    var intentBadge by rememberSaveable { mutableStateOf(st.intentBadge) }
    var ig by rememberSaveable { mutableStateOf(st.socialLinks.instagram) }
    var tt by rememberSaveable { mutableStateOf(st.socialLinks.tiktok) }
    var tg by rememberSaveable { mutableStateOf(st.socialLinks.telegram) }

    // „Öz aralığım“ büdcə sahələri (yalnız custom rejim aktiv olanda görsənir)
    var budgetCustom by rememberSaveable { mutableStateOf(false) }
    var budgetMin by rememberSaveable { mutableStateOf("") }
    var budgetMax by rememberSaveable { mutableStateOf("") }

    val avatarOptions = listOf("coffee", "padel", "tech", "friends_baku")
    // D-187: cover seçimləri — uzun (cover) brend şəkilləri
    val coverOptions = listOf("night_city", "friends_baku", "coffee", "padel", "tech")
    // Loop 25 qeydi: username format qapısı onClick səviyyəsindədir (burada
    // local `username` hələ declare olunmayıb — Kotlin lokal düzülüşü pozur)
    val canSave = first.isNotBlank()

    /** Dil əlavə dialoqu („+“ düyməsi) — dil + səviyyə seçimi. */
    var addLangOpen by remember { mutableStateOf(false) }
    var addLangLevelOpen by remember { mutableStateOf(false) }
    var pendingLang by remember { mutableStateOf<String?>(null) }

    // ── Təməl qayda (2026-11-29): İSTİFADƏÇİ ŞƏKLİ — Supabase Storage
    // `avatars/{uid}/avatar-{ts}.jpg` (public oxunuş, yazma yalnız öz
    // qovluğuna). Photo Picker (icazə YOXDUR — sistem seçici).
    var photoUploading by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val uiScope = rememberCoroutineScope()
    // Loop 22 (Faza II): profil şəkli seçildiyi an MƏCBURİ MƏRKƏZİ POP-UP
    // redaktor açılır (zoom/sürüşdür/kəs → yadda saxla → set_avatar).
    // Əvvəlki tam-ekran ImageEditor push-u avatar üçün ləğv; „Şəkil əlavə
    // et (maks 6)” qalereya sahəsi isə Faza II ilə TAM LƏĞV EDİLDİ
    // (tək „Profil şəkli” qutusu qaldı).
    var avatarEditUri by remember { mutableStateOf<String?>(null) }
    val photoPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) avatarEditUri = uri.toString()
    }

    // D-203: cover seçicisi — EDITOR-a ötürür (cover ayrı xüsusiyyətdir:
    // profil başlığının uzun şəkli — Faza II-nin „profil şəkli” deyil)
    val coverPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        nav.push(Route.ImageEditor("COVER", uri.toString()))
    }

    PushScreenScaffold(
        title = "Profili redaktə et",
        onBack = { nav.pop() },
    ) { mod ->
        Column(
            mod
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(18.dp))
            // — cari profil şəkli (böyük önizləmə + dəyişmə düyməsi) —
            // http URL → AvatarImage asinxron yükləyir; brend açarı → res.
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    Modifier
                        .size(96.dp)
                        .background(Q.card, CircleShape)
                        .border(4.dp, Q.card, CircleShape)
                        .border(2.dp, Q.primaryText, CircleShape),
                ) {
                    az.qoshul.app.core.ui.AvatarImage(
                        avatarKey = avatar,
                        contentDescription = "Profil şəkli",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                }
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.OutlinedButton(
                    onClick = {
                        photoPicker.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    },
                    enabled = !photoUploading,
                ) {
                    if (photoUploading) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Yüklənir…")
                    } else {
                        Icon(Icons.Filled.PhotoCamera, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Profil şəkli seçin")
                    }
                }
                photoError?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        it, style = T.chipXs.copy(color = Q.mutedFg),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            // Loop 22 (Faza II): şəkil seçilib təsdiq edilən AN məcburi
            // pop-up redaktor (zoom/sürüşdür/kəs → yadda saxla → set_avatar).
            avatarEditUri?.let { uri ->
                az.qoshul.app.features.media.ProfilePhotoCropDialog(
                    uri = uri,
                    engine = engine,
                    onSaved = { url ->
                        avatar = url
                        avatarEditUri = null
                    },
                    onDismiss = { avatarEditUri = null },
                )
            }
            Spacer(Modifier.height(10.dp))
            // — D-203 cover: profil başlığının uzun şəkli (ayrı xüsusiyyət —
            // Faza II-nin ləğv etdiyi çoxşəkilli qalereya sahəsi DEYİL) —
            androidx.compose.material3.OutlinedButton(
                onClick = {
                    coverPicker.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ))
                },
                enabled = !photoUploading,
            ) {
                Icon(Icons.Filled.PhotoCamera, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Örtük şəkli seçin")
            }
            Spacer(Modifier.height(18.dp))
            // — profil şəkli: alternativ brend avatarları (yükləmə üstündə) —
            if (az.qoshul.app.core.backend.BackendConfig.photoUploadEnabled) {
                Text("Və ya hazır avatar seç", style = T.label)
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    avatarOptions.forEach { key ->
                        val label = key.replaceFirstChar { it.uppercase() }
                        val sel = key == avatar
                        val interaction = remember { MutableInteractionSource() }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .androidxAvatarPick(interaction, sel) {
                                    avatar = key
                                }
                                .padding(vertical = 8.dp),
                        ) {
                            Image(
                                painter = imagePaint(key),
                                contentDescription = key,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (sel) Modifier.border(2.dp, Q.primaryText, CircleShape)
                                        else Modifier
                                    ),
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (sel) {
                                    Icon(
                                        Icons.Filled.CheckCircle, null,
                                        tint = Q.primaryText, modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    label,
                                    style = T.chipXs.copy(
                                        fontWeight = if (sel) FontWeight.W700 else FontWeight.W500,
                                        color = if (sel) Q.primaryText else Q.mutedFg,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            // ═══ D-187: COVER (uzun şəkil) seçimi ═══
            // Sahib direktivi: „userin özünün seçdiyi uzun şəkil … ətrafını
            // yuvarlaqlaşdır“. Profil başlığının fonu — yumru künc ilə
            // göstərilir (ProfileScreen); kəşf kartının üz şəkli də budur.
            Spacer(Modifier.height(22.dp))
            Text("Uzun şəkil (cover)", style = T.label)
            Spacer(Modifier.height(4.dp))
            Text(
                "Profil başlığının fonu — kart üzündə də görünür.",
                style = T.chipXs.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            ) {
                coverOptions.forEach { key ->
                    val sel = key == cover
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .androidxCoverPick(sel) { cover = key },
                    ) {
                        Image(
                            painter = imagePaint(key),
                            contentDescription = key,
                            contentScale = ContentScale.Crop,
                            // D-187: YUMRU KÜNC — uzun şəkil seçimidə
                            modifier = Modifier
                                .size(width = 96.dp, height = 64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .then(
                                    if (sel) Modifier.border(2.dp, Q.primaryText, RoundedCornerShape(12.dp))
                                    else Modifier
                                ),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (sel) "Seçilib" else key.replaceFirstChar { it.uppercase() },
                            style = T.chipXs.copy(
                                fontWeight = if (sel) FontWeight.W700 else FontWeight.W500,
                                color = if (sel) Q.primaryText else Q.mutedFg,
                            ),
                        )
                    }
                }
            }

            // — ad / soyad —
            Spacer(Modifier.height(10.dp))
            Text("Ad", style = T.label)
            Spacer(Modifier.height(8.dp))
            QoshulTextField(value = first, onValueChange = { if (it.length <= 30) first = it },
                hint = "Adın")
            Text("Soyad", style = T.label)
            Spacer(Modifier.height(8.dp))
            QoshulTextField(value = last, onValueChange = { if (it.length <= 30) last = it },
                hint = "Soyadın")

            // ═══ Loop 37 (direktiv 1.2 — „Bio“): özü haqqında mətn — profil
            // redaktəsində yazılır, profildə ayrıca kartda görünür; serverdə
            // profiles.bio-da saxlanılır (save_profile p_bio, 0014). ═══
            Spacer(Modifier.height(14.dp))
            Text("Bio", style = T.label)
            Spacer(Modifier.height(8.dp))
            // §7.4/§9.1 (Green Campus spec): bio limiti 280 simvol YOX —
            // 80 SÖLDÜR; sayağ sağ-altda; izah mətni SİL; input eyni yumru
            // ağ kart üslubunda (kvadrat blok YOX).
            androidx.compose.material3.OutlinedTextField(
                value = bio,
                onValueChange = { v ->
                    if (v.trim().split(Regex("\\s+")).count { it.isNotBlank() } <= 80) bio = v
                },
                placeholder = {
                    Text(
                        "Özün haqqında qısa yaz — maraqların, işin, həyat tərzin…",
                        style = T.input.copy(color = Q.mutedFg),
                    )
                },
                textStyle = T.input.copy(color = Q.foreground),
                shape = RoundedCornerShape(26.dp),
                colors = qoshulTextFieldColors(),
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${bio.trim().split(Regex("\\s+")).count { it.isNotBlank() }}/80 söz",
                style = T.metaSm.copy(color = Q.mutedFg),
                modifier = Modifier.fillMaxWidth(),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )

            // ═══ V2 (Addım 1): MƏQSƏD NİŞANI — profil şəklinin üstündəki
            // niyyət etiketi (3 variant; boş = nişan yoxdur). Profildə
            // DynamicStatus altında rəngli həb kimi görünür. ═══
            Spacer(Modifier.height(18.dp))
            Text("Məqsəd Nişanı", style = T.label)
            Spacer(Modifier.height(4.dp))
            Text(
                "Profil şəklinin üstündə görünən niyyət etiketi.",
                style = T.chipXs.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                // „Heç biri“ çipi — nişanı silir
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(
                            if (intentBadge.isBlank()) Q.primary else Q.card,
                            RoundedCornerShape(Q.rPill.dp),
                        )
                        .border(
                            1.dp,
                            if (intentBadge.isBlank()) Q.primary else Q.border,
                            RoundedCornerShape(Q.rPill.dp),
                        )
                        .clickable { intentBadge = "" }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        "Heç biri",
                        style = T.chipXs.copy(
                            color = if (intentBadge.isBlank()) Q.primaryFg else Q.mutedFg,
                            fontWeight = FontWeight.W600,
                        ),
                    )
                }
                az.qoshul.app.core.model.intentBadgeOptions.forEach { option ->
                    val sel = option == intentBadge
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(
                                if (sel) az.qoshul.app.core.ui.V2Brand.mint else Q.card,
                                RoundedCornerShape(Q.rPill.dp),
                            )
                            .border(
                                1.dp,
                                if (sel) az.qoshul.app.core.ui.V2Brand.emerald else Q.border,
                                RoundedCornerShape(Q.rPill.dp),
                            )
                            .clickable { intentBadge = if (sel) "" else option }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            option,
                            style = T.chipXs.copy(
                                color = if (sel) az.qoshul.app.core.ui.V2Brand.emeraldDeep else Q.foreground,
                                fontWeight = if (sel) FontWeight.W700 else FontWeight.W500,
                            ),
                        )
                    }
                }
            }

            // ═══ V2 (Addım 1): SOSIAL ŞƏBƏKƏ LİNKLƏRİ — Boy/Çəki vitrin
            // əvəzi; yalnız istifadəçi adı yazılır (tam URL yox) ═══
            Spacer(Modifier.height(18.dp))
            Text("Sosial şəbəkə linkləri", style = T.label)
            Spacer(Modifier.height(4.dp))
            Text(
                "Profilində kliklənən çiplər kimi görünür — yalnız adını yaz.",
                style = T.chipXs.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(8.dp))
            QoshulTextField(
                value = ig,
                onValueChange = { ig = it.trimStart('@').take(40) },
                hint = "Instagram adı (məs: aysel.i)",
            )
            Spacer(Modifier.height(8.dp))
            QoshulTextField(
                value = tt,
                onValueChange = { tt = it.trimStart('@').take(40) },
                hint = "TikTok adı",
            )
            Spacer(Modifier.height(8.dp))
            QoshulTextField(
                value = tg,
                onValueChange = { tg = it.trimStart('@').take(40) },
                hint = "Telegram adı",
            )

            // ═══ D-196: USERNAME (ad.soyad nöqtə formatı — asan axtarış) ═══
            // Qrup formatından TAM AYRIDIR (qruplarda alt xətt var, burada
            // nöqtə ayırıcı MƏCBURİDİR deyil — amma a-z0-9+noxta). Boş
            // buraxılsa server avto-generasiya edir (Şəbnəm→sebnem.quliyeva).
            var username by androidx.compose.runtime.saveable.rememberSaveable(st.username) {
                androidx.compose.runtime.mutableStateOf(st.username)
            }
            Text("İstifadəçi adı", style = T.label)
            Spacer(Modifier.height(8.dp))
            QoshulTextField(
                value = username,
                onValueChange = { u ->
                    username = u.lowercase().replace(usernameSanitizeRegex, "").take(30)
                },
                hint = "məs: aysel.memmedli",
            )
            val usernameValid = username.isBlank() ||
                username.matches(usernameValidRegex)
            if (!usernameValid) {
                Text(
                    "Yalnız kiçik hərf, rəqəm və nöqtə — 3-30 simvol",
                    style = T.bodySm.copy(color = Q.destructive),
                )
            }

            // ═══ D-184 (6.4): PROFİL TƏFƏRRÜATLARI ═══

            // — Loop 22 (Faza III): ŞƏHƏR — axtarışlı drop-down (79 şəhər
            // uzun siyahı deyil — axtarış çubuğu ilə seçilir) —
            Spacer(Modifier.height(22.dp))
            SearchDropDown(
                label = "Şəhər",
                options = RemoteContent.cities.map { it.name },
                selected = city,
                allowEmpty = true,
                emptyLabel = "Seçilməyib",
            ) { city = it }

            // — STATUS (D-207: Ayarlar-dan buraya KÖÇÜRÜLDÜ — sahib direktivi:
            // „bu məlumatlar yalnız və yalnız Profili redaktə et bölməsində
            // qalmalıdır“) — Loop 22 (Faza III): axtarışlı drop-down —
            Spacer(Modifier.height(14.dp))
            SearchDropDown(
                label = "Status",
                options = RemoteContent.statuses.map { RemoteContent.statusLabel(it) },
                selected = RemoteContent.statusLabel(st.status),
                allowEmpty = true,
                emptyLabel = "Seçilməyib",
            ) { picked ->
                val code = RemoteContent.statuses.firstOrNull {
                    RemoteContent.statusLabel(it) == picked
                } ?: ""
                engine.setStatus(code)
            }

            // — Loop 22 (Faza IV): STATUSA BAĞLI dinamik sahələr —
            // „Məktəbli” → Məktəb adı, „Tələbə” → Universitet adı,
            // iş statusları → İş sahəsi (axtarışlı drop-down) —
            Spacer(Modifier.height(14.dp))
            StatusDependentFields(
                status = st.status,
                education = university,
                work = workField,
                onEducation = { university = it },
                onWork = { workField = it },
            )

            // — 0014 (Loop 27): BOY / ÇƏKİ — Information bloku —
            Spacer(Modifier.height(22.dp))
            Text("Boy (sm)", style = T.label)
            Spacer(Modifier.height(8.dp))
            QoshulTextField(
                value = heightText,
                onValueChange = { if (it.all(Char::isDigit) && it.length <= 3) heightText = it },
                hint = "məs: 175",
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                ),
            )
            if (!heightValid) {
                Text(
                    "Boy 120-250 sm aralığında olmalıdır",
                    style = T.chipXs.copy(color = Q.destructive),
                )
            }
            Text("Çəki (kq)", style = T.label)
            Spacer(Modifier.height(8.dp))
            QoshulTextField(
                value = weightText,
                onValueChange = { if (it.all(Char::isDigit) && it.length <= 3) weightText = it },
                hint = "məs: 68",
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                ),
            )
            if (!weightValid) {
                Text(
                    "Çəki 30-300 kq aralığında olmalıdır",
                    style = T.chipXs.copy(color = Q.destructive),
                )
            }

            // — QRUP ÖLÇÜSÜ („Heç nə“ = DB NULL) —
            Spacer(Modifier.height(22.dp))
            SearchDropDown(
                label = "Qrup ölçüsü",
                options = RemoteContent.groupSizes,
                selected = groupSize,
                allowEmpty = true,
                emptyLabel = "Heç nə",
            ) { groupSize = it }

            // — BÜDCƏ („Fərq etmir“ + „Öz aralığım“) —
            Spacer(Modifier.height(16.dp))
            if (!budgetCustom) {
                SearchDropDown(
                    label = "Büdcə",
                    options = RemoteContent.budgets,
                    selected = budget,
                    allowEmpty = true,
                    emptyLabel = "Seçilməyib",
                ) { pick ->
                    if (pick == "Öz aralığım") {
                        // custom rejimə keç — hazırki dəyərdən min/max törət
                        val nums = Regex("\\d+").findAll(budget).map { it.value }.toList()
                        budgetMin = nums.firstOrNull() ?: ""
                        budgetMax = nums.lastOrNull() ?: ""
                        budgetCustom = true
                    } else budget = pick
                }
            } else {
                Text("Büdcə — öz aralığın (AZN)", style = T.label)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QoshulTextField(
                        value = budgetMin,
                        onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) budgetMin = it },
                        hint = "min",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        ),
                    )
                    QoshulTextField(
                        value = budgetMax,
                        onValueChange = { if (it.all(Char::isDigit) && it.length <= 5) budgetMax = it },
                        hint = "max",
                        modifier = Modifier.weight(1f),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                        ),
                    )
                    androidx.compose.material3.IconButton(
                        onClick = { budgetCustom = false; budget = "" },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(Icons.Filled.Close, "Aralığı sil", tint = Q.mutedFg)
                    }
                }
                val mn = budgetMin.toIntOrNull()
                val mx = budgetMax.toIntOrNull()
                if (mn != null && mx != null && mn > mx) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Minimum maksimumdan böyük ola bilməz",
                        style = T.chipXs.copy(color = Q.destructive),
                    )
                }
            }

            // §7.6 (Green Campus spec): „Ana dili səviyyəsi“ sahəsi və
            // „Seçilməyib“ sətri TAM SİL — Dillər bölməsi qalır.

            // — DİLLƏR: bilənlər + öyrəndiklərim —
            Spacer(Modifier.height(22.dp))
            Text("Dillər", style = T.label)
            Spacer(Modifier.height(4.dp))
            Text(
                "Bilənlər və öyrəndiklərin — hər dilə səviyyə qeyd et.",
                style = T.chipXs.copy(color = Q.mutedFg),
            )
            Spacer(Modifier.height(8.dp))
            // cari seçilmiş dillər — çip kimi, "+" ilə əlavə
            // Loop 37 (direktiv 3.1 — „etiketlərin ekran kənarına çıxması və
            // „+ Əlavə et“ düyməsinin yoxa çıxması“): düz Row LƏĞV — FLEXBOX
            // WRAP (FlowRow) ilə əvəz olundu; 3-cü dildən sonra çiplər
            // avtomatik alt sətrə keçir, „+ Əlavə et“ həmişə görünən qalır.
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                langsKnown.forEach { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(Q.secondary, RoundedCornerShape(Q.rPill.dp))
                            .border(1.dp, Q.primaryText, RoundedCornerShape(Q.rPill.dp))
                            .clickable {
                                langsKnown = langsKnown - entry
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text(
                            entry,
                            style = T.chipXs.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.Close, "Sil", tint = Q.primaryText,
                            modifier = Modifier.size(12.dp))
                    }
                }
                // „+“ çipi — dil əlavə et
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clickable { addLangOpen = true }
                        .background(Q.card, RoundedCornerShape(Q.rPill.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Filled.Add, "Dil əlavə et", tint = Q.primaryText,
                        modifier = Modifier.size(14.dp))
                    Text("Əlavə et", style = T.chipXs.copy(color = Q.primaryText))
                }
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    engine.setProfileFullName(first.trim(), last.trim())
                    // Loop 37 (direktiv 1.2): bio — serverdə profiles.bio
                    engine.setBio(bio)
                    // V2 (Addım 1): Məqsəd Nişanı + sosial linklər
                    // (serverdə 0034 sütunları — save_profile)
                    engine.setIntentBadge(intentBadge)
                    engine.setSocialLinks(
                        az.qoshul.app.core.model.SocialLinks(
                            instagram = ig.trim(), tiktok = tt.trim(), telegram = tg.trim(),
                        ),
                    )
                    // D-196: username serverə yazılır (save_profile
                    // p_username; unikal yoxlaması serverdə — USERNAME_MESGUL)
                    if (username.isNotBlank() && usernameValid) {
                        engine.setUsername(username.trim())
                    }
                    engine.setAvatar(avatar)
                    // D-187: cover seçimi serverə yazılır (set_cover)
                    engine.setCover(cover)
                    // Loop 22 (Faza III/IV): şəhər + statusa bağlı təhsil/iş
                    // sahələri də profildən idarə olunur (axtarışlı DDL)
                    engine.setCity(city)
                    engine.setUniversity(university)
                    engine.setWorkField(workField)
                    // 0014 (Loop 27): boy/çəki — boş = sil (DB NULL),
                    // dolu = dəyər; ilk ikisi dolu olanda +15 (body-info)
                    engine.setBodyInfo(heightText.toIntOrNull(), weightText.toIntOrNull())
                    // D-184: qrup ölçüsü — „Heç nə“ → DB NULL (boş string
                    // p_group_size=null kimi ötürülür — server coalesce
                    // saxlayır, amma bizim RPC yeni parametrlə NULL
                    // yazmağı dəstəkləyir: 0015 miqrasiyası)
                    engine.setGroupSize(groupSize)
                    // büdcə: custom aralıq → „min–max AZN“ formatına birləşdir
                    val budgetOut = if (budgetCustom) {
                        val mn = budgetMin.toIntOrNull()
                        val mx = budgetMax.toIntOrNull()
                        when {
                            mn != null && mx != null && mn <= mx -> "$mn–$mx AZN"
                            mx != null -> "$mx AZN-ə qədər"
                            mn != null -> "$mn AZN-dən"
                            else -> ""
                        }
                    } else budget
                    engine.setBudget(budgetOut)
                    // dillər: səviyyə + ana dili birləşdir → languages massivi
                    val langList = langsKnown.distinct()
                    engine.setLanguages(langList)
                    nav.pop()
                },
                // custom büdcə rejimində min>max olanda saxlama bloklanır;
                // boy/çəki aralıq xarici olanda da bloklanır (0014)
                enabled = canSave && heightValid && weightValid && !(budgetCustom && run {
                    val mn = budgetMin.toIntOrNull(); val mx = budgetMax.toIntOrNull()
                    mn != null && mx != null && mn > mx
                }),
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg,
                    disabledContainerColor = Q.muted, disabledContentColor = Q.mutedFg,
                ),
            ) {
                Text("Yadda saxla", style = T.button)
            }
            if (!canSave) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "Ad boş ola bilməz",
                    style = T.chipXs.copy(color = Q.mutedFg),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    // ═══ Dil əlavə et dialoqları (iki mərhələ: dil → səviyyə) ═══
    // Loop 22 (Faza III): dil seçimi də AXTARIŞLI drop-down dialoqudur
    // (14 dil — axtarış çubuğu ilə filtrlənir).
    if (addLangOpen) {
        SearchPickSheet(
            title = "Dil seç",
            options = RemoteContent.languageOptions.filter { l ->
                // artıq əlavə olunmuş dili gizlət
                langsKnown.none { it.startsWith(l) }
            },
            selected = "",
            searchHint = "Dil axtar…",
            onPick = { lang ->
                addLangOpen = false
                pendingLang = lang.ifBlank { null }
                if (pendingLang != null) addLangLevelOpen = true
            },
            onDismiss = { addLangOpen = false },
        )
    }
    if (addLangLevelOpen && pendingLang != null) {
        SearchPickSheet(
            title = "Səviyyə — $pendingLang",
            options = RemoteContent.languageLevels,
            selected = "",
            searchHint = "Səviyyə axtar…",
            onPick = { lvl ->
                addLangLevelOpen = false
                val lang = pendingLang
                if (lvl.isNotBlank() && lang != null) {
                    langsKnown = langsKnown + "$lang ($lvl)"
                    pendingLang = null
                }
            },
            onDismiss = { addLangLevelOpen = false },
        )
    }
}

// Loop 17 (kod yoxlaması): username Regex-ləri fayl səviyyəsində bir dəfə
// yığılır — əvvəl hər klaviatura vuruşunda yenidən compile olunurdu.
private val usernameSanitizeRegex = Regex("[^a-z0-9.]")
private val usernameValidRegex = Regex("^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$")

/** Seçilə bilən avatar kartı fonu: seçili secondary + primary kontur. */
private fun Modifier.androidxAvatarPick(
    interaction: MutableInteractionSource,
    selected: Boolean,
    onClick: () -> Unit,
): Modifier = this.then(
    Modifier
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
        .background(
            if (selected) Q.secondary else Q.card,
            RoundedCornerShape(Q.rLg.dp),
        )
        .border(
            if (selected) 1.2.dp else 1.dp,
            if (selected) Q.primaryText else Q.border,
            RoundedCornerShape(Q.rLg.dp),
        )
)

/**
 * D-187: cover seçim kartı — seçili halda secondary fon + primary kontur;
 * ripple YOX (D-121 indication=null dili), scale-tap pressable ilə.
 */
private fun Modifier.androidxCoverPick(
    selected: Boolean,
    onClick: () -> Unit,
): Modifier = this.then(
    Modifier
        .background(
            if (selected) Q.secondary else Q.card,
            RoundedCornerShape(Q.rLg.dp),
        )
        .border(
            if (selected) 1.2.dp else 1.dp,
            if (selected) Q.primaryText else Q.border,
            RoundedCornerShape(Q.rLg.dp),
        )
        .padding(6.dp)
        .pressable(onClick = onClick)
)
