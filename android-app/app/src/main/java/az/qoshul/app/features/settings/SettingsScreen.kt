package az.qoshul.app.features.settings

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.BusinessCenter
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RadioButtonChecked
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.BuildConfig
import az.qoshul.app.core.data.Taxonomy
import az.qoshul.app.core.engine.AuthEngine
import az.qoshul.app.core.engine.PeopleEngine
import az.qoshul.app.core.engine.ProfileEngine
import az.qoshul.app.core.engine.XpEngine
import az.qoshul.app.core.model.MapVisibility
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.DesignColor
import az.qoshul.app.core.theme.DesignMode
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.theme.Onest
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.TermsContent
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.Route
import androidx.compose.material.icons.filled.People
import az.qoshul.app.features.events.CityPickerSheet
import az.qoshul.app.features.auth.QoshulTextField

/**
 * Loop 68: Download/qoshul_logs.txt-ni dərhal yeniləyib paylaşma pəncərəsini
 * açır (mesenger/e-poçt/flash disk). Yazma IO thread-də; UI-a nəticə mətni
 * qalır. Heç bir halda exception atmır.
 */
private fun writeAndShareDiagLogs(
    ctx: android.content.Context,
    onMsg: (String) -> Unit,
) {
    az.qoshul.app.core.log.AppLog.user("Ayarlar", "Diaqnostika logları düyməsi")
    val app = ctx.applicationContext as? android.app.Application
    if (app == null) {
        onMsg("Loglar yazıla bilmədi (application konteksti yoxdur)")
        return
    }
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
        val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            az.qoshul.app.core.log.LogExport.exportBlocking(app)
        }
        when (res) {
            is az.qoshul.app.core.log.LogExport.Result.Saved -> {
                az.qoshul.app.core.log.AppLog.sys(
                    "diaqnostika loqu yazıldı: ${res.displayPath} · ${res.bytes} bayt",
                )
                onMsg("Yazıldı: ${res.displayPath} (${res.bytes / 1024} KB) — paylaşma pəncərəsi açılır")
                runCatching {
                    ctx.startActivity(
                        az.qoshul.app.core.log.LogExport.shareIntent(res.uri)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.onFailure {
                    onMsg("Fayl yazıldı: ${res.displayPath} (paylaşma pəncərəsi açılmadı — faylı Qovluqlar → Download-dən göndərin)")
                }
            }
            is az.qoshul.app.core.log.LogExport.Result.NeedsPermission ->
                onMsg("Yazma icazəsi lazımdır (Android 9 və aşağı)")
            is az.qoshul.app.core.log.LogExport.Result.Failed -> {
                az.qoshul.app.core.log.AppLog.err("diaqnostika loqu yazıla bilmədi: ${res.reason}")
                onMsg("Loglar yazıla bilmədi: ${res.reason}")
            }
        }
    }
}

/**
 * Ayarlar — Flutter settings_screen.dart portu (ROL TAB 5):
 * Hesab / Məxfilik (D-027 3-seçimli) / Bildirişlər / Təhlükəsizlik / sil-çıxış.
 * A1 düzəlişi: "Haqqında" versiyası BuildConfig-dən oxunur.
 */
@Composable
fun SettingsScreen(auth: AuthEngine, profile: ProfileEngine, people: PeopleEngine, xp: XpEngine, nav: NavState) {
    val st by auth.state.collectAsStateWithLifecycle()
    // P0.2 (D-182): signOut üçün context — kompozisiya fazasında götürülür
    // (LocalContext.current YALNIZ @Composable kontekstdə çağırıla bilər;
    // onClick lambda-sı içində deyil)
    val signOutCtx = androidx.compose.ui.platform.LocalContext.current
    var showVisibility by remember { mutableStateOf(false) }
    var showBlocked by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    // §9.2: parol AYRI dialoqda (e-poçt bölməsində parol YOX)
    var passwordOpen by remember { mutableStateOf(false) }
    // §9.5: dil seçimi — kompakt səth (tema seçici üslubu)
    var langOpen by remember { mutableStateOf(false) }
    // D-115 → Loop 29: şirkət dialoqu ləğv — birbaşa müraciət forması
    var showTerms by remember { mutableStateOf(false) }
    // D-131: Biznes rejimi sheet-i (şirkət dialoqundan açılır)
    var cityOpen by remember { mutableStateOf(false) }
    // D-207 (Loop 16, sahib direktivi): büdcə/qrup ölçüsü/status/dillər
    // Ayarlar-dan TAMAMILƏ SİLİNDİ — bu məlumatlar yalnız və yalnız
    // „Profili redaktə et“ bölməsində qalır (ProfileEditScreen).
    var inviteOpen by remember { mutableStateOf(false) }
    // D-119: dizayn seçim dialoqları (rəng + mod)
    var showDesignColor by remember { mutableStateOf(false) }
    var showDesignMode by remember { mutableStateOf(false) }
    // D-184 (6.3): e-poçt/şifrə idarəetməsi (ProfileEdit-dən köçürülüb)
    var email by rememberSaveable { mutableStateOf("") }
    var emailLoaded by remember { mutableStateOf(false) }
    var hasEmailIdentity by remember { mutableStateOf<Boolean?>(null) }
    var emailOpen by remember { mutableStateOf(false) }
    var newPass by rememberSaveable { mutableStateOf("") }
    var mailBusy by remember { mutableStateOf(false) }
    var mailMsg by rememberSaveable { mutableStateOf<String?>(null) }
    var mailErr by rememberSaveable { mutableStateOf<String?>(null) }
    val mailScope = rememberCoroutineScope()
    // Loop 68: „Diaqnostika logları“ nəticə mətni + API ≤ 28 icazə launcher-i
    var diagLogMsg by rememberSaveable { mutableStateOf<String?>(null) }
    val diagLogPerm = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            writeAndShareDiagLogs(signOutCtx) { diagLogMsg = it }
        } else {
            diagLogMsg = "Yazma icazəsi verilmədi — loglar Download qovluğuna yazıla bilmədi"
        }
    }

    // Cari e-poçt + identitet növü (bir dəfə, ekrana girəndə — D-167 portu)
    LaunchedEffect(Unit) {
        if (az.qoshul.app.core.backend.BackendConfig.isConfigured &&
            az.qoshul.app.core.backend.SupabaseBackend.client != null
        ) {
            val _r1 = runCatching {
                email = az.qoshul.app.core.backend.SupabaseBackend.currentEmail() ?: ""
                hasEmailIdentity = az.qoshul.app.core.backend.SupabaseBackend.hasEmailIdentity()
            }
            emailLoaded = true
        }
    }

    fun saveMail() {
        val v = email.trim()
        mailErr = null; mailMsg = null
        if (v.isBlank() || !v.contains("@")) {
            mailErr = "Düzgün e-poçt ünvanı yaz."
            return
        }
        mailScope.launch {
            mailBusy = true
            try {
                if (hasEmailIdentity == true) {
                    az.qoshul.app.core.backend.SupabaseBackend.updateUserEmail(v)
                    mailMsg = "Təsdiq məktubu yeni ünvana göndərildi. " +
                        "Hər iki ünvanda təsdiqləyəndə dəyişiklik tamamlanar."
                } else {
                    az.qoshul.app.core.backend.SupabaseBackend.linkEmailIdentity(v)
                    mailMsg = "Təsdiq məktubu göndərildi. Ünvanı təsdiqləyib " +
                        "şifrə qoyandan sonra eyni hesabla e-poçt ilə də daxil ola bilərsən."
                }
            } catch (t: Throwable) {
                mailErr = t.message?.take(140) ?: "Əməliyyat alınmadı."
            } finally {
                mailBusy = false
            }
        }
    }

    fun savePassword() {
        mailErr = null; mailMsg = null
        if (newPass.length < 8) {
            mailErr = "Şifrə ən azı 8 simvol olmalıdır."
            return
        }
        mailScope.launch {
            mailBusy = true
            try {
                az.qoshul.app.core.backend.SupabaseBackend.updatePassword(newPass)
                newPass = ""
                mailMsg = "Şifrə yeniləndi. Artıq e-poçt + şifrə ilə də daxil ola bilərsən."
            } catch (t: Throwable) {
                mailErr = t.message?.take(140) ?: "Əməliyyat alınmadı."
            } finally {
                mailBusy = false
            }
        }
    }

    PushScreenScaffold(title = "Ayarlar", onBack = { nav.pop() }) { mod ->
        LazyColumn(
            modifier = mod.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                // Loop 72 (VLM audit): alt siyahı sonunun kəsilməməsi üçün
                // bottom 24 → 96dp — son "Dil" sətri cihazda tam görünür
                start = 20.dp, end = 20.dp, top = 21.dp, bottom = 96.dp
            ),
        ) {
            item { SectionLabel(az.qoshul.app.core.ui.L10n.t("Hesab", "Аккаунт", "Account")) }
            item {
                SettingsCard {
                    RowItem(Icons.Filled.Person, "Ad", st.profileName)
                    DividerLine()
                    // D-055: şəhər sətri artıq KLİKLƏNƏBİLİR — CityPickerSheet açır
                    // (25 şəhər; setCity feed/map/aktiv tədbirləri dəyişir)
                    NavRow(Icons.Filled.LocationCity, "Şəhər", value = st.city) {
                        cityOpen = true
                    }
                    DividerLine()
                    // D-184 (6.3): E-POÇT idarəetməsi ProfileEdit-dən
                    // (D-167) AYARLARA köçürüldü — hesab məlumatı profil
                    // redaktəsində deyil, hesab bölməsində idarə olunur.
                    // emailLoaded=false → server konfiqurasiyası yoxdur
                    // (demo rejim) — sətirlər gizli qalır.
                    if (emailLoaded) {
                        NavRow(
                            Icons.Filled.Email, "E-poçt",
                            if (hasEmailIdentity == true) (email.ifBlank { "qeyd olunmayıb" })
                            else "Google hesabı — e-poçt əlavə et",
                        ) { emailOpen = true }
                        DividerLine()
                        NavRow(Icons.Filled.Lock, "Şifrə",
                            if (hasEmailIdentity == true) "Dəyiş" else "Qeyd et — e-poçt girişi üçün",
                        ) { passwordOpen = true }
                        DividerLine()
                    }
                    // D-207 (sahib direktivi): status/dillər/qrup ölçüsü/büdcə
                    // NavRow-ları AYARLARDAN silindi — yalnız Profili redaktə-də
                    // (ProfileEditScreen: Status, Dillər, Qrup ölçüsü, Büdcə).
                    RowItem(Icons.Filled.WorkspacePremium, "Səviyyə", st.rank)
                    DividerLine()
                    // D-056: dost dəvəti — INVITE_XP (+100) əvvəl heç bir UI-a bağlı deyildi
                    // Loop 31: dəvət LINK-ləri (yeni coin sistemi)
                    NavRow(Icons.Filled.Share, "Dəvət linkləri", value = "+${XpRules.INVITE_XP} Qoşul Coin") {
                        nav.push(Route.Referrals)
                    }
                    // Loop 31: bütün funksiyaların tarixçəsi
                    NavRow(Icons.Filled.History, "Tarixçəm", null) {
                        nav.push(Route.History)
                    }
                    // D-167 (direktiv: „ayarlarda user ilə əlaqəsiz məlumat
                    // yəni məsələn server modunda olması kimi artıq məlumat
                    // vermə“): „Server statusu“ sətri SİLİNDİ — texniki
                    // detal istifadəçiyə aid deyil.
                }
            }
            // §9.2 (Green Campus spec): telefon təsdiqi/ödəniş axını SİL —
            // e-poçt təsdiqi əvəz edir (E-poçt sətri yuxarıda).
            item { SectionLabel(az.qoshul.app.core.ui.L10n.t("Məxfilik", "Конфиденциальность", "Privacy")) }
            item {
                SettingsCard {
                    NavRow(
                        Icons.Filled.Map, "Xəritədə görünmə", null,
                        subtitle = "${st.mapVisibility.label} — ${st.mapVisibility.hint}",
                    ) { showVisibility = true }
                    DividerLine()
                    SwitchRow(Icons.Filled.NearMe, "Məsafəmi göstər (~2 km)",
                        st.showDistance) { profile.setShowDistance(it) }
                }
            }
            item {
                // §4.5 (Green Campus spec): KÖHNE mətn „dəqiq koordinat heç
                // kimə göstərilmir“ YALNış idi — məsafələr DƏQIQ koordinatlarla
                // hesablanır; görünüş məxfilik ayarları ilə idarə olunur.
                Text(
                    "Məkan və tədbir məsafələri dəqiq koordinatlardan hesablanır. " +
                        "Kimin səni xəritədə görə biləcəyi „Xəritədə görünmə“ ayarı ilə idarə olunur.",
                    style = T.chipXs.copy(color = Q.mutedFg),
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
                )
            }
            item { SectionLabel(az.qoshul.app.core.ui.L10n.t("Dizayn", "Оформление", "Design")) }
            item {
                // D-119 (direktiv 2026-11-10: „ayarlarda dizayn bölməsində ağ və
                // qara modu əlavə olunacaq, seçim olaraq rənglər #008b2d
                // (default) və #eac66c“): rəng × mod seçimi — dərhal tətbiq
                // olunur (Q.apply — bütün app recompose).
                SettingsCard {
                    NavRow(
                        Icons.Filled.Palette, "Rəng", value = st.designColor.label,
                        subtitle = "Brend rəngi — Yaşıl (#008B2D) və ya Qızılı (#EAC66C)",
                    ) { showDesignColor = true }
                    DividerLine()
                    NavRow(
                        Icons.Filled.DarkMode, "Mod", value = st.designMode.label,
                        subtitle = "Ağ, Qara və ya Amoled (tam qara) üzlük",
                    ) { showDesignMode = true }
                }
            }
            item { SectionLabel(az.qoshul.app.core.ui.L10n.t("Təhlükəsizlik və dəstək", "Безопасность и поддержка", "Safety & support")) }
            item {
                SettingsCard {
                    NavRow(Icons.Outlined.HealthAndSafety, "İlk görüş məsləhətləri", null) {
                        nav.push(Route.Safety)
                    }
                    DividerLine()
                    NavRow(Icons.Filled.Block, "Bloklananlar (${st.blocked.size})", null,
                        subtitle = if (st.blocked.isEmpty()) "Heç kim bloklamamısınız"
                        else "Bəzi istifadəçilər bloklanıb") { showBlocked = true }
                    DividerLine()
                    NavRow(Icons.Filled.Language, "Dil", null,
                        subtitle = when (st.uiLang) { "ru" -> "Русский"; "en" -> "English"; else -> "Azərbaycan dili" })
                    { langOpen = true }
                    DividerLine()
                    // §9.5: „Haqqında“ „Şərtlər və məxfilik“-dən ALTDADIR;
                    // „Xəritə məlumatları“ sətri SİLİNDİ.
                    NavRow(Icons.Filled.Description, "Şərtlər və məxfilik", null) { showTerms = true }
                    DividerLine()
                    // Loop 65 (istehsalat standartı): self-update yoxlaması —
                    // GitHub latest release açılışda yoxlanılır (UpdateChecker);
                    // yeni versiya olanda banner göstərilir.
                    val upd = az.qoshul.app.core.safety.UpdateChecker.pendingUpdate
                    if (upd != null) {
                        NavRow(Icons.Filled.Refresh, "Yeni versiya: v${upd.versionName}", null,
                            subtitle = "Cari: v${BuildConfig.VERSION_NAME}") {
                            az.qoshul.app.core.safety.UpdateChecker.openDownload(
                                signOutCtx, upd.apkUrl)
                        }
                        DividerLine()
                    }
                    DividerLine()
                    NavRow(Icons.Filled.Info, "Haqqında (v${BuildConfig.VERSION_NAME})", null,
                        subtitle = "Native (Compose)")
                }
            }
            // §9.5 (Green Campus spec): „Şirkət hesabına keç“ və „Tur
            // şirkəti kimi keç“ düymələri SİLİNDİ.
            item {
                Spacer(Modifier.height(16.dp))
                // Loop 65: əl ilə problem bildirmə (crash report kimi qeyd
                // olunur, növbəti açılışda m4-ə göndərilir).
                OutlinedButton(
                    onClick = {
                        az.qoshul.app.core.safety.CrashReporter.reportManual(
                            signOutCtx, "manual-report", null)
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                ) {
                    Icon(Icons.Filled.Warning, null, modifier = Modifier.height(16.dp))
                    Spacer(Modifier.padding(4.dp))
                    Text("Problemi bildir", style = T.button)
                }
                Spacer(Modifier.height(12.dp))
                // Loop 68: diaqnostika logları — Download/qoshul_logs.txt-ni
                // dərhal yeniləyir + paylaşır (API ≤ 28-də əvvəlcə icazə).
                OutlinedButton(
                    onClick = {
                        val app = signOutCtx.applicationContext as? android.app.Application
                        if (app != null && az.qoshul.app.core.log.LogExport.permissionNeeded(app)) {
                            diagLogPerm.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            writeAndShareDiagLogs(signOutCtx) { diagLogMsg = it }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                ) {
                    Icon(Icons.Filled.Info, null, modifier = Modifier.height(16.dp))
                    Spacer(Modifier.padding(4.dp))
                    Text("Diaqnostika logları", style = T.button)
                }
                diagLogMsg?.let { m ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        m,
                        style = T.bodyXs,
                        color = Q.mutedFg,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { showDelete = true },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = Q.destructive),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.destructive),
                ) {
                    Icon(Icons.Filled.DeleteOutline, null, modifier = Modifier.height(16.dp))
                    Spacer(Modifier.padding(4.dp))
                    Text("Hesabı silmək", style = T.button)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                            val _r2 = runCatching {
                                az.qoshul.app.core.backend.SupabaseBackend.signOut(signOutCtx)
                            }
                            auth.signOut()
                            nav.popAll()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Q.card, contentColor = Q.foreground),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, modifier = Modifier.height(16.dp)) // U4-4: AutoMirrored
                    Spacer(Modifier.padding(4.dp))
                    Text("Çıxış et", style = T.button)
                }
            }
        }
    }

    // — D-027: görünüş dialoqu —
    if (showVisibility) {
        AlertDialog(
            onDismissRequest = { showVisibility = false },
            title = { Text("Xəritədə görünmə") },
            text = {
                Column {
                    MapVisibility.entries.forEach { v ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .androidxVisRow { profile.setMapVisibility(v); showVisibility = false }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                        ) {
                            Icon(
                                if (st.mapVisibility == v) Icons.Filled.RadioButtonChecked
                                else Icons.Filled.RadioButtonUnchecked, null,
                                tint = if (st.mapVisibility == v) Q.primaryText else Q.mutedFg,
                                modifier = Modifier.height(19.dp),
                            )
                            Spacer(Modifier.padding(8.dp))
                            Column {
                                Text(v.label, style = T.bodyBold)
                                Text(v.hint, style = T.chipXs.copy(color = Q.mutedFg))
                            }
                        }
                    }
                }
            },
            // U1.6 (UI-32): heç bir affirmativ düyməsi olmayan dialoq — „Bağla“
            // düyməsi əlavə olundu (əvvəl confirmButton = {} — boş idi).
            confirmButton = { TextButton(onClick = { showVisibility = false }) { Text("Bağla") } },
        )
    }

    // — D-119: dizayn seçim dialoqları (rəng × mod — dərhal tətbiq) —
    if (showDesignColor) {
        AlertDialog(
            onDismissRequest = { showDesignColor = false },
            title = { Text("Rəng") },
            text = {
                Column {
                    DesignColor.entries.forEach { c ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .androidxVisRow { profile.setDesignColor(c); showDesignColor = false }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                        ) {
                            // nümayiş rəngi (swatch) — seçimin görünən təsdiqi
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .background(c.swatch, CircleShape)
                                    .border(1.5.dp, if (st.designColor == c) Q.primaryText else Q.border, CircleShape)
                            )
                            Spacer(Modifier.padding(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.label, style = T.bodyBold)
                                Text(
                                    if (c == DesignColor.GREEN) "Brend yaşılı — düymələr və vurğular"
                                    else "Qızılı — isti, günəşli alternativ",
                                    style = T.chipXs.copy(color = Q.mutedFg),
                                )
                            }
                            Icon(
                                if (st.designColor == c) Icons.Filled.RadioButtonChecked
                                else Icons.Filled.RadioButtonUnchecked, null,
                                tint = if (st.designColor == c) Q.primaryText else Q.mutedFg,
                                modifier = Modifier.height(19.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDesignColor = false }) { Text("Bağla") } },
        )
    }

    if (showDesignMode) {
        AlertDialog(
            onDismissRequest = { showDesignMode = false },
            title = { Text("Mod") },
            text = {
                Column {
                    DesignMode.entries.forEach { m ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .androidxVisRow { profile.setDesignMode(m); showDesignMode = false }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                        ) {
                            Icon(
                                // D-123: üç mod — Ağ / Qara / Amoled (tam qara, OLED)
                                when (m) {
                                    DesignMode.LIGHT -> Icons.Filled.LightMode
                                    DesignMode.DARK -> Icons.Filled.DarkMode
                                    DesignMode.AMOLED -> Icons.Filled.Contrast
                                }, null,
                                tint = if (st.designMode == m) Q.primaryText else Q.mutedFg,
                                modifier = Modifier.height(19.dp),
                            )
                            Spacer(Modifier.padding(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.label, style = T.bodyBold)
                                Text(
                                    when (m) {
                                        DesignMode.LIGHT -> "Ağ fon, tünd mətn (default)"
                                        DesignMode.DARK -> "Qara fon, işıq mətn — gecə gözləri üçün"
                                        DesignMode.AMOLED -> "Tam qara fon — AMOLED ekranda batareya qənaəti"
                                    },
                                    style = T.chipXs.copy(color = Q.mutedFg),
                                )
                            }
                            Icon(
                                if (st.designMode == m) Icons.Filled.RadioButtonChecked
                                else Icons.Filled.RadioButtonUnchecked, null,
                                tint = if (st.designMode == m) Q.primaryText else Q.mutedFg,
                                modifier = Modifier.height(19.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDesignMode = false }) { Text("Bağla") } },
        )
    }

    if (showBlocked) {
        AlertDialog(
            onDismissRequest = { showBlocked = false },
            title = { Text("Bloklananlar") },
            text = {
                Column {
                    // Loop 17: hər bloklu id üçün people firstOrNull (O(B×P))
                    // əvəzinə bir dəfə qurulmuş xəritə (O(B+P))
                    val nameById = remember(st.blocked) {
                        profile.dataSource.people.associateBy { it.id }
                    }
                    st.blocked.forEach { id ->
                        val name = nameById[id]?.fullName ?: id
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            Text(name, Modifier.weight(1f),
                                style = T.bodyXs)
                            TextButton(onClick = { people.unblockUser(id); showBlocked = false }) {
                                Text("Blokdan çıxar")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBlocked = false }) { Text("Bağla") }
            },
        )
    }

    // §9.2: telefon təsdiqi dialoqu SİLİNDİ (e-poçt təsdiqi əvəz edir).
    // — D-055: şəhər seçimi sheeti —
    if (cityOpen) {
        CityPickerSheet(engine = profile, onDismiss = { cityOpen = false })
    }

    // — D-207 (sahib direktivi): profil təfərrüatları seçim dialoqları
    // (status/dillər/qrup/büdcə) Ayarlar-dan SİLİNDİ — yalnız Profili redaktə-də.
    // D-184 (6.3): e-poçt/şifrə idarəetmə dialoqu (D-167-dən köçürülüb)
    if (emailOpen) {
        AlertDialog(
            onDismissRequest = { emailOpen = false },
            title = { Text(if (hasEmailIdentity == true) "E-poçt və şifrə" else "E-poçt əlavə et") },
            text = {
                Column {
                    if (hasEmailIdentity != true) {
                        Text(
                            "Google ilə daxil olubsan. E-poçt əlavə edib şifrə qoyasan, " +
                                "eyni hesabla e-poçt ilə də daxil ola bilərsən.",
                            style = T.chipXs.copy(color = Q.mutedFg),
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    az.qoshul.app.features.auth.QoshulTextField(
                        value = email,
                        onValueChange = { email = it },
                        hint = "ad@example.com",
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Email,
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { saveMail() },
                        enabled = !mailBusy && email.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(Q.rPill),
                    ) {
                        Text(if (hasEmailIdentity == true) "E-poçtu dəyiş" else "E-poçtu əlavə et",
                            style = T.button)
                    }
                    mailMsg?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = T.chipXs.copy(color = Q.primaryText))
                    }
                    mailErr?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = T.chipXs.copy(color = Q.destructive))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {},
        )
    }
    // §9.2: PAROL idarəsi — AYRI dialoq (e-poçt bölməsində parol YOX).
    if (passwordOpen) {
        AlertDialog(
            onDismissRequest = { passwordOpen = false },
            title = { Text(if (hasEmailIdentity == true) "Şifrəni dəyiş" else "Şifrə qeyd et") },
            text = {
                Column {
                    az.qoshul.app.features.auth.QoshulTextField(
                        value = newPass,
                        onValueChange = { if (it.length <= 64) newPass = it },
                        hint = if (hasEmailIdentity == true) "Yeni şifrə (ən azı 8)"
                        else "Şifrə qoy (ən azı 8) — e-poçt girişi üçün",
                        passwordToggle = true, // D-191: görünürlük keçidi
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password,
                        ),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { savePassword() },
                        enabled = !mailBusy && newPass.length >= 8,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(Q.rPill),
                    ) {
                        Text(if (hasEmailIdentity == true) "Şifrəni yenilə" else "Şifrəni qeyd et",
                            style = T.button)
                    }
                    mailMsg?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = T.chipXs.copy(color = Q.primaryText))
                    }
                    mailErr?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = T.chipXs.copy(color = Q.destructive))
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { passwordOpen = false }) { Text("Bağla") }
            },
        )
    }

    // §9.5: DİL seçimi — kompakt səth (görünmə dialoqu üslubunda);
    // AZ/RU/EN — dərhal tətbiq + hesabda saxlanılır.
    if (langOpen) {
        AlertDialog(
            onDismissRequest = { langOpen = false },
            title = { Text("Dil") },
            text = {
                Column {
                    listOf(
                        Triple("az", "Azərbaycan dili", "Azerbaijani"),
                        Triple("ru", "Русский", "Russian"),
                        Triple("en", "English", "English"),
                    ).forEach { (code, label, native) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .androidxVisRow { profile.setUiLang(code); langOpen = false }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                        ) {
                            Icon(
                                if (st.uiLang == code) Icons.Filled.RadioButtonChecked
                                else Icons.Filled.RadioButtonUnchecked, null,
                                tint = if (st.uiLang == code) Q.primaryText else Q.mutedFg,
                                modifier = Modifier.height(19.dp),
                            )
                            Spacer(Modifier.padding(8.dp))
                            Text(label, style = T.bodyBold)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { langOpen = false }) { Text("Bağla") } },
        )
    }

    // — D-207: qrup ölçüsü/büdcə dialoqları silindi (yalnız Profili redaktə-də) —

    // — D-056: dost dəvəti dialoqu (INVITE_XP əvvəl heç bir UI-a bağlı deyildi) —
    if (inviteOpen) {
        var invited by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { inviteOpen = false },
            title = { Text("Dostunu dəvət et") },
            text = {
                Text(
                    if (invited)
                        "Dəvət göndərildi (+${XpRules.INVITE_XP} Qoşul Coin hesabına düşdü. " +
                            "Dostun qoşulanda tədbirləri birlikdə planlayın!"
                    else
                        "Qoshul.az-ı dostlarınla bölüş — hər dəvət sənə +${XpRules.INVITE_XP} Qoşul Coin " +
                            "gətirir (bir dəfə). Paylaş:\n\n\"Qoshul.az — Bakıda və bütün Azərbaycanda " +
                            "maraq görüşləri, endirim Coin-ləri və yeni tanışlıqlar.\"",
                    style = T.subtitle.copy(lineHeight = 21.sp),
                )
            },
            confirmButton = {
                if (invited) {
                    TextButton(onClick = { inviteOpen = false }) { Text("Bağla", style = T.button) }
                } else {
                    Button(
                        onClick = {
                            xp.inviteFriend()
                            invited = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Q.primary, contentColor = Q.primaryFg),
                    ) { Text("Paylaş (+${XpRules.INVITE_XP} Qoşul Coin)", style = T.button) }
                }
            },
            dismissButton = {
                TextButton(onClick = { inviteOpen = false }) { Text("İmtina", style = T.button) }
            },
        )
    }

    // — P0 spec (master-spec 4.3): Şərtlər və məxfilik hüquqi mətnləri —
    // GDPR + AR qanunvericiliyi, məkan məlumatları razılığı, davranış qaydaları.
    // D-209: hüquqi mətnlər VAHİD TermsContent-dən (Onboarding consent ilə eyni mənbə)
    if (showTerms) {
        AlertDialog(
            onDismissRequest = { showTerms = false },
            title = { Text("Şərtlər və məxfilik") },
            text = { TermsContent() },
            confirmButton = {
                TextButton(onClick = { showTerms = false }) { Text("Bağla", style = T.button) }
            },
        )
    }

    // Loop 29 (sahib direktivi 1.1): D-115 şirkət dialoqu LƏĞV — düymə
    // birbaşa məkan qeydiyyatı/müraciət formasını (aktivdirsə PIN qapısından
    // admin paneli) açır. Biznes (işçi) rejimi girişi müraciət ekranının
    // altındakı və admin panelin Ayarlar tabındakı keçidə köçürülüb.
}

@Composable
private fun SectionLabel(title: String) {
    Text(title, style = T.bodyXs.copy(color = Q.mutedFg),
        modifier = Modifier.padding(start = 16.dp, bottom = 8.dp, top = 24.dp))
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().androidxSettingsCard()) { content() }
}

@Composable
private fun IconTile(icon: ImageVector) {
    Box(
        Modifier.size(30.dp).background(Q.primary, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Q.primaryFg, modifier = Modifier.size(18.dp)) }
    Spacer(Modifier.width(12.dp))
}

@Composable
private fun RowItem(icon: ImageVector, label: String, value: String,
    valueColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        IconTile(icon)
        Text(label, Modifier.weight(1f), style = T.body)
        Text(value, style = T.body.copy(color = Q.mutedFg), color = valueColor)
    }
}

@Composable
private fun NavRow(
    icon: ImageVector, label: String, value: String? = null,
    subtitle: String? = null,
    enabled: Boolean = true,
    valueColor: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    onClick: (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .androidxNavRowTap(enabled, onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        IconTile(icon)
        Column(Modifier.weight(1f)) {
            Text(label, style = T.body)
            if (subtitle != null) Text(subtitle, style = T.bodyXs.copy(color = Q.mutedFg))
        }
        if (value != null) Text(value, style = T.body.copy(color = Q.mutedFg), color = valueColor)
        if (enabled && onClick != null) Icon(Icons.Filled.ChevronRight, null, tint = Q.mutedFg, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, label: String, value: Boolean, onChanged: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 12.dp),
    ) {
        IconTile(icon)
        Text(label, Modifier.weight(1f), style = T.body)
        Switch(
            checked = value, onCheckedChange = onChanged,
            colors = SwitchDefaults.colors(checkedTrackColor = Q.primaryText),
        )
    }
}

@Composable
private fun DividerLine() {
    Box(Modifier.fillMaxWidth().padding(start = 58.dp).height(0.5.dp).androidxDivider())
}

private fun Modifier.androidxSettingsCard(): Modifier = this.then(
    Modifier.background(Q.card, RoundedCornerShape(12.dp))
)

// U1.6 (UI-40): onClick nullable — null olduqda sətir kliklənmir, ripple YOX
private fun Modifier.androidxNavRowTap(enabled: Boolean, onClick: (() -> Unit)?): Modifier =
    this.then(if (enabled && onClick != null) Modifier.pressable(enabled = enabled, onClick = onClick) else Modifier)

private fun Modifier.androidxDivider(): Modifier = this.then(Modifier.background(Q.border))

private fun Modifier.androidxVisRow(onClick: () -> Unit): Modifier =
    this.then(Modifier.pressable(onClick = onClick))
