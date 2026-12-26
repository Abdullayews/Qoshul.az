@file:Suppress("DEPRECATION")

package az.qoshul.app.core.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Work
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.MilitaryTech
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import az.qoshul.app.core.data.RemoteContent
import az.qoshul.app.R
import az.qoshul.app.core.model.BadgeDef
import az.qoshul.app.core.glass.glassCard
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.model.ResvStatus
import az.qoshul.app.core.model.XpRules
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.motion.Motion
import az.qoshul.app.core.motion.countUpAsState
import az.qoshul.app.core.motion.scaleTap
import az.qoshul.app.core.theme.Onest

// ═══════════════════ Şəkil açarları → res ═══════════════════

/**
 * Loop 17 (kod yoxlaması — cihaz yükü): URL şəkilləri üçün VAHİD keş +
 * downsamlı decode. Əvvəl hər AvatarImage/VenueImage/CoverImage öz
 * produceState-i ilə yenidən YÜKLƏYİRDİ (LazyRow-dan çıxıb geri qayıdan
 * kart = yeni HTTP sorğu) və tam ölçüdə decode edirdi (12 MP foto →
 * 72dp avatar üçün ~48 MB bitmap). İndi: LruCache (64 şəkil) + hədəf
 * tərəf 1024 px-ə qədər inSampleSize — yaddaş və şəbəkə yükü azalır.
 */
internal object RemoteImages {
    private const val MAX_SIDE = 1024

    /** Loop 18: keş BAYT ilə ölçülür (24 MB — tipik heap-in ~1/8-i).
     *  Əvvəl 64-sayaç limiti var idi → 64 × 4 MB (1024px bitmap) = 256 MB
     *  potensial yaddaş tavanı! allocationByteCount hər şəklin real çəkini
     *  ölçür — evict həqiqi yaddaş həddinə görə işləyir. */
    private const val CACHE_BYTES = 24 * 1024 * 1024
    private val cache = object : android.util.LruCache<String, androidx.compose.ui.graphics.ImageBitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: androidx.compose.ui.graphics.ImageBitmap): Int =
            value.asAndroidBitmap().allocationByteCount
    }

    /** Keşdən və ya şəbəkədən (IO) — downsamlı decode ilə. */
    suspend fun load(url: String): androidx.compose.ui.graphics.ImageBitmap? =
        cache.get(url) ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val conn = java.net.URL(url).openConnection()
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                val bytes = conn.getInputStream().use { it.readBytes() }
                // 1-ci keçid: ölçü (decode yox) → inSampleSize hesabı
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= MAX_SIDE ||
                    bounds.outHeight / (sample * 2) >= MAX_SIDE
                ) {
                    sample *= 2
                }
                // 2-ci keçid: real decode (downsamlı)
                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    ?.asImageBitmap()
            }.getOrNull()
        }?.also { cache.put(url, it) }
}

/** Paket şəkil açarını rəsm resursuna çevirir (models saf qalır). */
@Composable
fun imagePaint(key: String): Painter = when (key) {
    "coffee" -> painterResource(R.drawable.coffee)
    "padel" -> painterResource(R.drawable.padel)
    "tech" -> painterResource(R.drawable.tech)
    // D-187: cover (uzun şəkil) seçimi üçün brend açarı
    "night_city" -> painterResource(R.drawable.night_city)
    else -> painterResource(R.drawable.friends_baku)
}

/**
 * Təməl qayda (2026-11-29 yenidənqurma): İSTİFADƏÇİ ŞƏKLİ — http(s) URL
 * (Supabase Storage `avatars/{uid}/…` public URL-i) ASİNXRON yüklənir;
 * yüklənənə qədər və xətada brend açarı (imagePaint) placeholder qalır.
 *
 * Yükləmə: RemoteImages (LruCache + downsample) — IO dispatcher;
 * Coil/Glide asılılığı YOXDUR — D-023 sıfır-əlavə-asılılıq qaydası.
 */
@Composable
fun AvatarImage(
    avatarKey: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val url = avatarKey.takeIf { it.startsWith("http") }
    val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null, url,
    ) {
        if (url == null) return@produceState
        value = RemoteImages.load(url)
    }
    if (bmp != null) {
        Image(
            painter = androidx.compose.ui.graphics.painter.BitmapPainter(bmp!!),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Image(
            painter = imagePaint(avatarKey),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    }
}

/**
 * D-177: məkan şəkli — paket açarından AYRI server URL-i (venues.image_url).
 *  • imageUrl DOLUDUR → URL şəkli ASİNXRON yüklənir (IO dispatcher; yüklənə
 *    vaxt kateqoriya placeholder görünür; xətada placeholder qalır).
 *  • imageUrl NULL → KATEQORİYA İKONLU PLACEHOLDER (brend assetə düşmür:
 *    köhnə `image ?: "friends"` fallback boş məkana "Dostlar Bakıda" şəkli
 *    qoyurdu — yanlış məzmun idi).
 *
 * Kateqoriya ikonu: qrup adına görə (RemoteContent.groupOf — İdman →
 * DirectionsRun, Yemək və içki → Restaurant, ...). Coil/Glide asılılığı
 * YOXDUR (D-023 sıfır-əlavə-asılılıq qaydası; produceState + IO).
 */
@Composable
fun VenueImage(
    imageUrl: String?,
    assetKey: String,
    category: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val url = imageUrl?.takeIf { it.isNotBlank() && it.startsWith("http") }
    // Asinxron yükləmə — RemoteImages keşi (IO dispatcher, main bloklanmır)
    val bmp by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null, url,
    ) {
        if (url == null) return@produceState
        value = RemoteImages.load(url)
    }
    if (bmp != null) {
        Image(
            painter = androidx.compose.ui.graphics.painter.BitmapPainter(bmp!!),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
        return
    }
    // KATEQORİYA İKONLU PLACEHOLDER — boz səth + böyük ikon (+ kateqoriya adı)
    Box(
        modifier = modifier.background(Q.muted),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            Icon(
                venueCategoryIcon(category), null,
                tint = Q.mutedFg, modifier = androidx.compose.ui.Modifier.size(34.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                category, style = T.chipXs.copy(color = Q.mutedFg),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** D-177: kateqoriya → ikon (placeholder üçün; Taxonomy qrupları). */
fun venueCategoryIcon(category: String): androidx.compose.ui.graphics.vector.ImageVector =
    when (az.qoshul.app.core.data.RemoteContent.groupOf(category)) {
        "İdman" -> Icons.Filled.DirectionsRun
        "Təbiət" -> Icons.Filled.Park
        "Yemək və içki" -> Icons.Filled.Restaurant
        "Texnologiya" -> Icons.Filled.Memory
        "Biznes və karyera" -> Icons.Filled.Work
        "Təhsil" -> Icons.Filled.School
        "Sənət" -> Icons.Filled.Palette
        "Musiqi" -> Icons.Filled.MusicNote
        "Oyun və əyləncə" -> Icons.Filled.SportsEsports
        else -> Icons.Filled.Storefront
    }

// ═══════════════════ Kiçik tip köməkçiləri ═══════════════════
// U3.2 (UI-07): tStyle() helper-i LƏĞV — bütün çağırışlar T tokenlarına keçdi
// (token olmayan ölçü qadağandır — QAYDA U1; audit F4/Ui.kt:92-93).

// ═══════════════════ .section-heading + .section-link ═══════════════════

@Composable
fun SectionHeading(
    title: String,
    icon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // D-063: başlıq→məzmun 12dp; bölmə ayrımı = 16dp Spacer + 4dp top = 20dp
            .padding(top = 4.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = T.h2)
        trailing?.invoke()
    }
}

@Composable
fun SectionLink(text: String, icon: ImageVector? = null, onClick: (() -> Unit)? = null) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .scaleTap(interaction)
            .clickable(interactionSource = interaction, indication = null) { onClick?.invoke() }
            .defaultMinSize(minWidth = 44.dp, minHeight = 44.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, style = T.chipXs.copy(fontWeight = FontWeight.W600, color = Q.primaryText))
    }
}

// ═══════════════════ .rank-badge ═══════════════════

@Composable
fun RankBadge(label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(Q.rankBadgeBg, RoundedCornerShape(Q.rPill))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Icon(Icons.Filled.EmojiEvents, null, tint = Q.accentFg, modifier = Modifier.size(13.5.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = T.chipXs.copy(fontWeight = FontWeight.W700, color = Q.accentFg))
    }
}

// ═══════════════════ .xp-line + .xp-track ═══════════════════

@Composable
fun XpTrack(xp: Int) {
    val prog = XpRules.xpProgress(xp)
    val shownXp = countUpAsState(xp)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("$shownXp XP", style = T.label)
            Text(
                if (prog.nextName == null) "Ən yüksək səviyyədəsən!"
                else "${prog.nextName} səviyyəsinə ${prog.toNext} XP",
                style = T.meta,
            )
        }
        Spacer(Modifier.height(6.dp))
        XpBar(progress = prog.pct / 100f, height = 6.dp)
    }
}

/** Animasiyalı progress zolağı (TweenAnimationBuilder portu). D-058: default 6dp — reference dolma barı miqyası (track açıq boz + fill primary, kapsul uclar). */
@Composable
fun XpBar(progress: Float, height: Dp = 6.dp) {
    val target by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(Motion.D4, easing = Motion.ease),
        label = "xpBar",
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(Q.border)
    ) {
        Box(
            Modifier
                .fillMaxWidth(target)
                .height(height)
                .background(Q.primary, CircleShape)
        )
    }
}

// ═══════════════════ .segmented ═══════════════════

@Composable
fun Segmented(labels: List<String>, active: Int, onChanged: (Int) -> Unit) {
    // D-090 (istifadəçi direktifi 2026-11-07): arxa trackin boz qalıntısı
    // SİLİNDİ — fond 100% şəffafdır, yalnız aktiv ağ kapsul görünür.
    // ("seçimə basdıqda arxa planda boşluqlarına görə boz kimi qalıntı qalır")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 16.dp)
            .background(Q.muted, RoundedCornerShape(10.dp))
            .padding(2.dp)
    ) {
        labels.forEachIndexed { i, label ->
            val isActive = i == active
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .background(
                        if (!isActive) Color.Transparent else if (Q.isDark) Q.border else Q.card,
                        RoundedCornerShape(8.dp),
                    )
                    .clickable { onChanged(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = T.bodyXs.copy(
                        fontWeight = if (isActive) FontWeight.W700 else FontWeight.W500,
                        color = Q.foreground),
                )
            }
        }
    }
}

// ═══════════════════ .search-bar (D-029 cilalı) ═══════════════════

@Composable
fun SearchBarField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = T.input.copy(color = Q.foreground),
        cursorBrush = SolidColor(Q.primaryText),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .background(Q.muted, RoundedCornerShape(12.dp))
                    .border(
                        1.dp,
                        if (focused) Q.primaryText else Color.Transparent,
                        RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 14.dp),
            ) {
                Icon(
                    Icons.Filled.Search, null,
                    tint = if (focused) Q.primaryText else Q.mutedFg,
                    modifier = Modifier.size(19.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(hint, style = T.input.copy(color = Q.mutedFg), maxLines = 1)
                    }
                    inner()
                }
            }
        },
    )
}

// ═══════════════════ .category-chip ═══════════════════

@Composable
fun CategoryChip(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .scaleTap(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .height(44.dp)
            .background(
                if (active) Q.primary else Q.muted,
                RoundedCornerShape(Q.rPill),
            )
            .padding(horizontal = 14.dp),
    ) {
        Icon(icon, null, tint = if (active) Q.primaryFg else Q.mutedFg, modifier = Modifier.size(14.5.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, style = if (active) T.chipActive else T.chip)
    }
}

// ═══════════════════ .community-banner (sol yaşıl zolaqlı) ═══════════════════

@Composable
fun CommunityBanner(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp)
            .scaleTap(interaction, enabled = onClick != null)
            .clickable(interactionSource = interaction, indication = null, enabled = onClick != null) {
                onClick?.invoke()
            }
            .background(Q.secondary)
            .border(1.dp, Color.Transparent)
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        // Sol yaşıl zolaq (web border-left: 3px primary)
        Box(
            Modifier
                .width(3.dp)
                .height(44.dp)
                .background(Q.primary)
        ) { }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(40.dp)
                .background(Q.card, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = T.personName)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, style = T.chipXs.copy(color = Q.mutedFg))
        }
        trailing?.invoke()
    }
}

// ═══════════════════ .ai-box ═══════════════════

@Composable
fun AiBox(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp)
            .background(Q.aiBoxBg, RoundedCornerShape(Q.rAiBox.dp))
            .border(1.dp, Q.primaryText, RoundedCornerShape(Q.rAiBox.dp))
            .padding(12.dp)
    ) { content() }
}

// ═══════════════════ .empty-state ═══════════════════

/**
 * Boş vəziyyət (M3 praktikası): ikon + başlıq + ixtiyari SUBTITLE + CTA.
 * `subtitle` kontekst verir (nə üçün boşdur), `action` istifadəçini irəli
 * aparır — passiv boş ekran YOX (dizayn-audit 2026-12-13: hər boş state
 * bir addım təklif etməlidir).
 */
@Composable
fun EmptyState(
    icon: ImageVector,
    text: String,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 45.dp),
    ) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.size(38.dp))
        Spacer(Modifier.height(14.dp))
        Text(
            text, textAlign = TextAlign.Center,
            style = T.subtitle,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                textAlign = TextAlign.Center,
                style = T.metaSm.copy(color = Q.mutedFg),
            )
        }
        if (action != null) {
            Spacer(Modifier.height(18.dp))
            action()
        }
    }
}

// ═══════════════════ .skeleton ═══════════════════

/**
 * Skeleton yükləmə (M3 „loading ladder“: 1-10 saniyə üçün pulsasiya
 * placeholder — spinner YOX). Yüngül infinite alpha pulse; kart
 * formalıdırsa [Q.rCard] radiusu ilə yumşaldılır (çağıran tərəf).
 */
@Composable
fun SkeletonBlock(height: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.2f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(650),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "alpha",
    )
    Box(
        modifier
            .height(height)
            .background(Q.muted.copy(alpha = alpha), RoundedCornerShape(12.dp)),
    )
}

/** Kart sırası üçün hazır skeleton siyahısı (feed yüklənərkən). */
@Composable
fun SkeletonList(rows: Int = 3, rowHeight: androidx.compose.ui.unit.Dp = 96.dp) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        repeat(rows) {
            SkeletonBlock(rowHeight, Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
        }
    }
}

// ═══════════════════ .safety-note ═══════════════════

@Composable
fun SafetyNote() {
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp),
    ) {
        Icon(Icons.Filled.VerifiedUser, null, tint = Q.primaryText, modifier = Modifier.size(14.5.dp))
        Spacer(Modifier.width(6.dp))
        Text("Birlikdə daha güvənli, birlikdə daha gözəl.", style = T.chipXs.copy(color = Q.mutedFg))
    }
}

// ═══════════════════ .form-field ═══════════════════

@Composable
fun FormFieldX(
    label: String,
    hint: String? = null,
    content: @Composable () -> Unit,
) {
    // D-063: 4dp-grid — forma sahələri arası 16dp, etiket→sahə 8dp
    Column(Modifier.padding(top = 16.dp)) {
        Text(label, style = T.bodyXs.copy(color = Q.mutedFg))
        Spacer(Modifier.height(8.dp))
        content()
        if (hint != null) {
            Spacer(Modifier.height(6.dp))
            Text(hint, style = T.meta)
        }
    }
}

// ═══════════════════ .view-heading ═══════════════════

@Composable
fun ViewHeading(title: String, subtitle: String, leading: (@Composable () -> Unit)? = null) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(8.dp))
            }
            Text(title, style = T.h1)
        }
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = T.subtitle)
    }
}

// ═══════════════════ .chat-message ═══════════════════

@Composable
fun ChatBubble(sender: String, body: String, mine: Boolean, status: String? = null) {
    Box(
        Modifier
            .fillMaxWidth()
            // D-063: balonlar arası 15→10dp — sıx söhbət ritmi
            .padding(top = 10.dp),
        contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Column(
            Modifier
                // Loop 77: mini margin — sabit 0.8f eni yox, maks 300dp
                .widthIn(max = 300.dp)
                .background(
                    if (mine) Q.secondary else Q.muted,
                    RoundedCornerShape(Q.rLg.dp),
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text(sender, style = T.metaSm.copy(fontWeight = FontWeight.W700, color = Q.primaryText))
            Spacer(Modifier.height(4.dp))
            Text(body, style = T.body)
            if (mine && status != null) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (status == "oxundu") Icons.Filled.DoneAll else Icons.Filled.Done,
                        null,
                        tint = if (status == "oxundu") Q.primaryText else Q.mutedFg,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(status, style = T.metaSm)
                }
            }
        }
    }
}

// ═══════════════════ .live-badge ═══════════════════

@Composable
fun LiveBadge(text: String) {
    // U3.5 (UI-26): glass 13% dəyişən şəkil üzərində kontrast itmə riski —
    // opaq tünd scrim (photoShade 60%) + ağ W800 mətn (design-spec §2 qeydi).
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(Q.photoShade.copy(alpha = 0.6f), RoundedCornerShape(Q.rPill))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        // D-057: yaşıl canlı nöqtə (əvvəl narıncı idi, Feed inline nüsxəsi yaşıl)
        Box(Modifier.size(5.dp).background(Q.primary, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(text, style = T.badge.copy(color = Q.photoFg))
    }
}

// ═══════════════════ Şəkil + kölgə qradiyenti ═══════════════════

@Composable
fun ShadedImage(assetKey: String, height: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
    ) {
        Image(
            painter = imagePaint(assetKey),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().height(height),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .background(
                    Brush.verticalGradient(
                        0.0f to Q.photoShade.copy(alpha = 0f),
                        1.0f to Q.photoShade.copy(alpha = 0.5f),
                        startY = 0f,
                        // U3 (UI-29): endY PİKSEL gözlənilir — height.value DP
                        // verirdi (dp↔px qarışması); DPI-uyğun toPx ilə düzəldildi.
                        endY = with(LocalDensity.current) { height.toPx() } * 2.5f,
                    )
                )
        )
    }
}

// ═══════════════════ ROL widgetları (rol.dart portu) ═══════════════════

/** Rezerv status çipi — rəng ROL E statusuna görə. */
@Composable
fun ResvStatusChip(status: ResvStatus) {
    val (bg, fg) = when (status) {
        ResvStatus.PENDING -> Q.rankBadgeBg to Q.accentFg
        ResvStatus.CONFIRMED -> Q.secondary to Q.primaryText
        ResvStatus.USED, ResvStatus.CANCELLED -> Q.muted to Q.mutedFg
        ResvStatus.NO_SHOW, ResvStatus.REJECTED -> Q.resvRejectedBg to Q.destructive
    }
    Text(
        status.label,
        style = T.metaSm.copy(fontWeight = FontWeight.W700, color = fg),
        modifier = Modifier
            .background(bg, RoundedCornerShape(Q.rPill))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** Ulduz reytingi (yalnız göstəriş). */
@Composable
fun RatingStars(rating: Double, size: Dp = 14.dp) {
    Row {
        for (i in 1..5) {
            Icon(
                Icons.Filled.Star, null,
                tint = if (i <= kotlin.math.round(rating).toInt()) Q.accent else Q.border,
                modifier = Modifier.size(size),
            )
        }
    }
}

/** Nişan çipi (ROL F badges). */
@Composable
fun BadgeChip(badge: BadgeDef, earned: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .background(
                if (earned) Q.secondary else Q.muted,
                RoundedCornerShape(Q.rPill),
            )
            .border(
                1.dp, if (earned) Q.primaryText else Q.border,
                RoundedCornerShape(Q.rPill),
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Icon(
            if (earned) Icons.Filled.MilitaryTech else Icons.Outlined.MilitaryTech,
            null, tint = if (earned) Q.primaryText else Q.mutedFg,
            modifier = Modifier.size(15.5.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(badge.name, style = T.chipXs.copy(fontWeight = FontWeight.W700, color = if (earned) Q.primaryText else Q.mutedFg))
    }
}

/** Məkan mini kartı (Kəşf "Populyar məkanlar" / Xəritə alt kartı / Məkanlar lent). */
@Composable
fun VenueMiniCard(
    imageKey: String, name: String, category: String, priceRange: String,
    rating: Double, discount: Int? = null, onClick: (() -> Unit)? = null,
    imageUrl: String? = null,
    // D-205 (sahib direktivi: „hər məkan kartında məsafə mütləq göstərilməlidir“):
    // server distance_m-dən formatlanmış etiket („850 m“ / „2.1 km“); null = gizli
    distanceLabel: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        Modifier
            .width(174.dp)
            .scaleTap(interaction, enabled = onClick != null)
            .clickable(interactionSource = interaction, indication = null, enabled = onClick != null) {
                onClick?.invoke()
            }
            // Loop 78: glass səth — ayrıca shadow YOX (Haze öz
            // dərinliyini verir; ikitərtibli kölgə Loop 71-də ləğv edilib)
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
    ) {
        Box(Modifier.fillMaxWidth().height(98.dp)) {
            VenueImage(
                imageUrl = imageUrl, assetKey = imageKey, category = category,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().height(98.dp),
            )
            if (discount != null && discount > 0) {
                Text(
                    "-$discount%",
                    style = T.badge.copy(color = Q.accentFg),
                    modifier = Modifier
                        .padding(8.dp)
                        .background(Q.rankBadgeBg, RoundedCornerShape(Q.rPill))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        // D-063: məlumat bloku 11→12dp (şəkil full-bleed qalır)
        Column(Modifier.padding(12.dp)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = T.personName)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Star, null, tint = Q.accent, modifier = Modifier.size(12.5.dp))
                Spacer(Modifier.width(4.dp))
                Text(String.format(java.util.Locale.US, "%.1f", rating), style = T.chipXs.copy(fontWeight = FontWeight.W600))
                Spacer(Modifier.width(6.dp))
                Text(
                    "$category · $priceRange",
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = T.meta,
                    modifier = Modifier.weight(1f),
                )
            }
            // D-205: məsafə sətri — kartda MÜTLƏQ (sahib direktivi)
            if (distanceLabel != null) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.NearMe, null,
                        tint = Q.mutedFg, modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(distanceLabel, style = T.meta)
                }
            }
        }
    }
}

/**
 * D-204: COVER şəkli — http URL (istifadəçi yükləməsi, Storage covers)
 * və ya paket açarı (brend). AvatarImage patterni (asinxron, keşsiz UI).
 */
@Composable
fun CoverImage(
    coverKey: String,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    if (coverKey.startsWith("http")) {
        val url = coverKey
        val bmp by androidx.compose.runtime.produceState<
            androidx.compose.ui.graphics.ImageBitmap?>(initialValue = null, url) {
            value = RemoteImages.load(url)
        }
        if (bmp != null) {
            Image(
                painter = androidx.compose.ui.graphics.painter.BitmapPainter(bmp!!),
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = modifier,
            )
            return
        }
    }
    Image(
        painter = imagePaint(coverKey.ifBlank { "cover_city" }),
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

/** Şəxs mini kartı (Kəşf "Sənə uyğun insanlar"). */
@Composable
fun PersonMiniCard(
    imageKey: String, name: String, age: Int, distanceLabel: String,
    matchPercent: Int, onClick: (() -> Unit)? = null,
    /** D-204: serverdən real foto URL — boşdursa paket ikonu (imageKey). */
    photoUrl: String = "",
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(132.dp)
            .scaleTap(interaction, enabled = onClick != null)
            .clickable(interactionSource = interaction, indication = null, enabled = onClick != null) {
                onClick?.invoke()
            }
            // Loop 78: glass səth — ayrıca shadow YOX (Haze öz
            // dərinliyini verir; ikitərtibli kölgə Loop 71-də ləğv edilib)
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            // D-063: mini kart daxili 11→12dp (vahid mini-kart padding-i)
            .padding(12.dp),
    ) {
        Box {
            if (photoUrl.startsWith("http")) {
                // D-202: real istifadəçi fotosu (storage URL)
                AvatarImage(
                    avatarKey = photoUrl, contentDescription = null,
                    modifier = Modifier.size(72.dp).clip(CircleShape),
                )
            } else Image(
                painter = imagePaint(imageKey), contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(72.dp).clip(CircleShape),
            )
            Text(
                "$matchPercent%",
                style = T.badge.copy(color = Q.primaryFg),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .background(Q.primary, RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text("$name, $age", maxLines = 1, overflow = TextOverflow.Ellipsis, style = T.bodySmW)
        Spacer(Modifier.height(4.dp))
        Text(distanceLabel, style = T.meta)
    }
}

/** Təklif kartı (Endirimlər bölməsi). */
@Composable
fun OfferCard(
    venueName: String, label: String, requirement: String,
    autoByLevel: Boolean, unlocked: Boolean, action: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            // Loop 78: glass səth — ayrıca shadow YOX (Haze öz
            // dərinliyini verir; ikitərtibli kölgə Loop 71-də ləğv edilib)
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .border(
                1.dp, if (unlocked) Q.border else Q.muted,
                RoundedCornerShape(Q.rLg.dp),
            )
            .padding(14.dp),
    ) {
        Box(
            Modifier
                .size(46.dp)
                .background(
                    if (unlocked) Q.rankBadgeBg else Q.muted,
                    RoundedCornerShape(Q.rMd.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (autoByLevel) Icons.Filled.WorkspacePremium else Icons.Filled.ConfirmationNumber,
                null, tint = if (unlocked) Q.accentFg else Q.mutedFg,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = T.personName)
                if (autoByLevel) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Səviyyən ilə açıq",
                        style = T.category,
                        modifier = Modifier
                            .background(Q.secondary, RoundedCornerShape(Q.rPill))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("$venueName · $requirement", maxLines = 1, overflow = TextOverflow.Ellipsis, style = T.meta)
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            action()
        }
    }
}

// ═══════════════════ Brend (brand.dart portu) ═══════════════════

/**
 * Brend nişanı (D-144, direktiv 2026-11-14: „hər yerdə köhnə loqonu sil“)
 * — köhnə favicon portu (yaşıl kvadrat + halqalar, ic_logo_mark.xml)
 * LƏĞV; yeni launcher ikonunun (istifadəçi dizaynı, D-143) full-bleed
 * foreground şəkli brend nişanı kimi çəkilir (drawable-nodpi/brand_mark).
 * Auth/Onboarding ekranlarında wordmark ilə birlikdə.
 */
@Composable
fun LogoMark(size: Dp = 56.dp) {
    Image(
        painter = painterResource(R.drawable.brand_mark),
        contentDescription = null,
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(Q.rXl.dp)),
    )
}

/**
 * Loop 28 (sahib direktivi: „sol küncdə dairəvi çərçivə daxilində Qoşul loqosu
 * yerləşdirilir; tətbiqin adı (Qoşul.az / .az uzantısı) tamamilə silinir“):
 * brend loqosu DAİRƏVİ ÇƏRÇİVƏ daxilində — Wordmark (ad mətni) tam ləğv.
 * [ring]=true — dairəvi kontur (header dili); false — sadə dairəvi klip.
 */
@Composable
fun QoshulLogo(size: Dp = 36.dp, ring: Boolean = true) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(if (ring) Modifier.border(1.dp, Q.border, CircleShape) else Modifier)
    ) {
        Image(
            painter = painterResource(R.drawable.brand_mark),
            contentDescription = "Qoşul loqosu",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

// ═══════════════════ D-184: vahid dropdown (QRDropDown) ═══════════════════

/**
 * VAHİD DROPDOWN KOMPONENTİ — D-184 (Loop 3, master prompt §6.2):
 * Material3 `ExposedDropdownMenuBox` üzərində brend dilimiz (ağ kart,
 * pill forma, Q border palitrası). Bütün seçim sahələri (status, qrup
 * ölçüsü, büdcə, səviyyə…) üçün tək komponent — hər ekranda fərqli
 * dialoq/dropdown olmaz.
 *
 * Əlçatanlıq: sahə hündürlüyü 56dp (min 48dp toxunma hədəfi), seçilən
 * dəyər `weight(1f)` ilə kəsilib (overflow ellips), açılan menyuda
 * hər item 48dp-dən az olmayan padding-lə toxunulur.
 *
 * @param label    sahə etiketi (yuxarıda kiçik başlıq, T.label stili)
 * @param options  seçim siyahısı (bütün seçilə bilən dəyərlər)
 * @param selected cari seçim; options-da OLMAYAN dəyər (məs. serverdən
 *                 gələn köhnə dəyər) aşağıda „hazırkı“ kimi göstərilir
 * @param onPick   seçim hadisəsi (dəyər + index)
 * @param allowEmpty true olanda siyahının başında boş seçim („Seçilməyib“)
 *                 də var — DB NULL-a qayıtmaq üçün (qrup ölçüsü „Heç nə“)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QRDropDown(
    label: String,
    options: List<String>,
    selected: String,
    modifier: Modifier = Modifier,
    allowEmpty: Boolean = false,
    emptyLabel: String = "Seçilməyib",
    onPick: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    // cari seçim options-da yoxdursa (köhnə server dəyəri) onu siyahıya
    // əlavə etmək əvəzinə sahədə göstərib menyuda seçilə bilən saxlayırıq
    val shown = selected.ifBlank { "" }
    val display = shown.ifBlank { emptyLabel }
    val menuOptions = if (allowEmpty) listOf("") + options else options
    androidx.compose.foundation.layout.Column(modifier) {
        Text(label, style = T.label)
        Spacer(Modifier.height(8.dp))
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = it },
        ) {
            OutlinedTextField(
                value = display,
                onValueChange = {},
                readOnly = true,
                textStyle = T.input.copy(
                    color = if (shown.isBlank()) Q.mutedFg else Q.foreground,
                ),
                shape = RoundedCornerShape(Q.rPill),
                colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(
                    unfocusedBorderColor = Q.border,
                    focusedBorderColor = Q.primaryText,
                    unfocusedContainerColor = Q.card,
                    focusedContainerColor = Q.card,
                ),
                trailingIcon = {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    .height(56.dp),
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                menuOptions.forEach { opt ->
                    val isSel = opt == shown
                    DropdownMenuItem(
                        text = {
                            Text(
                                opt.ifBlank { emptyLabel },
                                style = T.bodySm.copy(
                                    fontWeight = if (isSel) FontWeight.W700 else FontWeight.W400,
                                    color = if (isSel) Q.primaryText else Q.foreground,
                                ),
                            )
                        },
                        onClick = { onPick(opt); expanded = false },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 16.dp, vertical = 12.dp,
                        ),
                    )
                }
            }
        }
    }
}
