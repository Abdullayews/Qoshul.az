package az.qoshul.app.features.history

/*
 * ════════════════════════════════════════════════════════════════════
 * TARİXÇƏ — BÜTÜN FUNKSİYALAR ÜÇÜN VAHİD JURNAL (Loop 31, sahib
 * direktivi 2026-12-04: „bütün funksiyalar üçün tarixcə sistemi yarat“).
 *
 * Hər əməliyyat (swipe, mesaj, tədbir, coin, rezerv, kupon, referal,
 * moderasiya, giriş, reklam) mərkəzi activity_log-a düşür (engine-in
 * logActivity + report() kanalı). Bu ekran: gün qruplaşması, kateqoriya
 * filtri çipləri, kursorla „daha çox yüklə“.
 * ════════════════════════════════════════════════════════════════════
 */

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TableRestaurant
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.engine.HistoryEngine
import az.qoshul.app.core.model.ActivityCategory
import az.qoshul.app.core.model.ActivityEntry
import az.qoshul.app.core.motion.StaggerIn
import az.qoshul.app.core.motion.pressable
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import java.time.LocalDateTime

/** Tarixçə ekranı — bütün funksiyaların vahid jurnalı. */
@Composable
fun HistoryScreen(engine: HistoryEngine, nav: NavState) {
    val st by engine.state.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf<ActivityCategory?>(null) }

    LaunchedEffect(Unit) { engine.loadActivity() }

    val entries = st.activity.filter { filter == null || it.category == filter }

    PushScreenScaffold(title = "Tarixçə", onBack = { nav.pop() }) { m ->
        LazyColumn(
            modifier = m,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            // — başlıq + izah —
            item(key = "head") {
                Column(Modifier.padding(top = 12.dp, bottom = 8.dp)) {
                    Text(
                        "Bütün əməliyyatların jurnalı",
                        style = T.metaSm.copy(color = Q.mutedFg),
                    )
                }
            }
            // — kateqoriya filtri (çiplər) —
            item(key = "filters") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    FilterChip(label = "Hamısı", selected = filter == null) { filter = null }
                    ActivityCategory.entries.forEach { c ->
                        FilterChip(label = c.label, selected = filter == c) { filter = c }
                    }
                }
            }
            if (entries.isEmpty()) {
                item(key = "empty") {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 60.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Filled.History, null,
                            tint = Q.mutedFg, modifier = Modifier.size(44.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Hələ qeyd yoxdur.", style = T.subtitle)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Əməliyyatlar etdikcə burada toplanır.",
                            style = T.metaSm,
                        )
                    }
                }
            } else {
                itemsIndexed(entries, key = { _, e -> e.id }) { i, e ->
                    StaggerIn(i.coerceIn(0, 8)) {
                        val showDay = i == 0 || dayLabel(entries[i - 1]) != dayLabel(e)
                        if (showDay) DayHead(dayLabel(e))
                        ActivityRow(e)
                    }
                }
                item(key = "more") {
                    if (st.activity.size >= 100) {
                        Text(
                            "Son 100 qeyd göstərilir.",
                            style = T.metaSm.copy(color = Q.mutedFg),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Tarixçə sətri — kateqoriya ikonu + əməliyyat + vaxt. */
@Composable
private fun ActivityRow(e: ActivityEntry) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Q.secondary),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                categoryIcon(e.category), null,
                tint = Q.primaryText, modifier = Modifier.size(19.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                e.action.ifBlank { e.category.label },
                style = T.body.copy(fontWeight = FontWeight.W600),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                e.category.label + if (e.entityId.isNotBlank()) " · ${e.entityId.take(12)}" else "",
                style = T.metaSm.copy(color = Q.mutedFg),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (timeShort(e).isNotBlank()) {
            Text(timeShort(e), style = T.metaSm.copy(color = Q.mutedFg))
        }
    }
}

/** Gün başlığı — mərkəzli kapsul. */
@Composable
private fun DayHead(label: String) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            label,
            style = T.metaSm.copy(fontWeight = FontWeight.W700, color = Q.mutedFg),
            modifier = Modifier
                .background(Q.muted, RoundedCornerShape(Q.rPill))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

/** Filtr çipi — seçili halda brend dolğu. */
@Composable
private fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = T.label.copy(
            color = if (selected) Q.primaryFg else Q.primaryText,
            fontWeight = if (selected) FontWeight.W700 else FontWeight.W500,
        ),
        modifier = Modifier
            .padding(end = 8.dp)
            .pressable(onClick = onClick)
            .background(
                if (selected) Q.primary else Q.secondary,
                RoundedCornerShape(Q.rPill),
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Kateqoriya → ikon. */
private fun categoryIcon(c: ActivityCategory) = when (c) {
    ActivityCategory.CHAT -> Icons.Filled.ChatBubbleOutline
    ActivityCategory.MATCH -> Icons.Filled.FavoriteBorder
    ActivityCategory.EVENT -> Icons.Filled.Event
    ActivityCategory.COIN -> Icons.Filled.Celebration
    ActivityCategory.RESERVATION -> Icons.Filled.TableRestaurant
    ActivityCategory.COUPON -> Icons.Filled.ConfirmationNumber
    ActivityCategory.REFERRAL -> Icons.Filled.Share
    ActivityCategory.AUTH -> Icons.Filled.HowToReg
    ActivityCategory.MODERATION -> Icons.Filled.Shield
    ActivityCategory.ADS -> Icons.Filled.AdsClick
    ActivityCategory.OTHER -> Icons.AutoMirrored.Filled.Notes
}

/** Qeydin gün etiketi (Bu gün / Dünən / tarix). */
private fun dayLabel(e: ActivityEntry): String {
    if (e.createdAt.isBlank()) return "Bu gün"
    return runCatching {
        val t = java.time.OffsetDateTime.parse(e.createdAt).toLocalDateTime()
        val now = LocalDateTime.now()
        when {
            t.toLocalDate() == now.toLocalDate() -> "Bu gün"
            t.toLocalDate() == now.toLocalDate().minusDays(1) -> "Dünən"
            else -> t.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM"))
        }
    }.getOrDefault("Bu gün")
}

/** Qeydin qısa vaxtı (14:32). */
private fun timeShort(e: ActivityEntry): String {
    if (e.createdAt.isBlank()) return ""
    return runCatching {
        java.time.OffsetDateTime.parse(e.createdAt)
            .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
    }.getOrDefault("")
}
