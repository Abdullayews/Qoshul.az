package az.qoshul.app.features.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.engine.ProfileEngine
import az.qoshul.app.core.model.TaskTier
import az.qoshul.app.core.model.taskDefs
import az.qoshul.app.core.motion.countUpAsState
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.XpBar

/**
 * Tapşırıqlar Mərkəzi — master-spec §9 (D-155):
 * „Tapşırıqlar bölməsi 3 dərəcəli iyerarxiya üzrə qruplaşdırılmalıdır:
 *  Novice (onboarding) · Daily (gündəlik) · Advanced (irəli)“.
 *
 * Mükafatlar Qoşul Coin (XP) ilə — [taskDefs] kataloqu XpRules ilə sinxrondur.
 * Tamamlanma = engine-in award açarları (idempotent — bir dəfə verilir).
 *
 * Loop 27 (sahib direktivi: „daha çox və müxtəlif tapşırıqlar … real olaraq
 * Qoşul Coin sistemi ilə inteqrasiya olunmalı, tapşırıqlar yerinə yetirildikcə
 * balans avtomatik yenilənməlidir“):
 *  • Kataloq 8 → 14 tapşırıq (Models.kt) — HƏR BİRİNİN awardKey prefiksi
 *    motorun award() çağırışlarına BİRBİRƏ-BİR uyğundur (ölü tapşırıq YOX);
 *  • BALANS KARTI başlıqda: cari Qoşul Coin + Endirim Coin STATE-dən oxunur —
 *    tapşırıq tamamlanan ANda (award → emit) rəqəm avtomatik yenilənir;
 *  • hər səviyyə başlığında irəliləyiş sayığı (məs. „3/5“).
 */
@Composable
fun TaskCenterScreen(engine: ProfileEngine, nav: NavState) {
    // D-155: award açarları AppUiState güzgüsündən
    val st = engine.state.collectAsStateWithLifecycle().value
    val done: Set<String> = st.awardedKeys

    PushScreenScaffold(title = "Tapşırıqlar", onBack = { nav.pop() }) { pad ->
        LazyColumn(
            pad.fillMaxSize().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── Loop 27: BALANS KARTI — tamamlandıqca avtomatik yenilənir ──
            item(key = "balance") {
                BalanceCard(
                    coinXp = st.xp,
                    discountXp = st.discountXpTotal,
                    rank = st.rank,
                    doneCount = taskDefs.count { t -> done.any { k: String -> k.startsWith(t.awardKey) } },
                    totalCount = taskDefs.size,
                )
            }
            item(key = "intro") {
                Text(
                    "Tapşırıqları tamamla, Qoşul Coin qazan. Coin-lər endirim " +
                        "kuponlarına çevrilir — „Endirimlər“ bölməsindən al.",
                    style = T.subtitle,
                )
            }
            for (tier in TaskTier.entries) {
                // §8.2 (Green Campus spec): hər kateqoriyada mükafat üzrə
                // ARTAN sıralama (Başlanğıc/Gündəlik/İrəli — hamısı).
                val tierTasks = taskDefs.filter { it.tier == tier }.sortedBy { it.rewardXp }
                val tierDone = tierTasks.count { t -> done.any { k: String -> k.startsWith(t.awardKey) } }
                item(key = tier.name) {
                    TierHeader(tier, doneCount = tierDone, totalCount = tierTasks.size)
                }
                items(tierTasks, key = { it.id }) { t ->
                    TaskRow(
                        title = t.title,
                        reward = t.rewardXp,
                        done = done.any { k: String -> k.startsWith(t.awardKey) },
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

/**
 * Loop 27: balans kartı — STATE-dən (st.xp / st.discountXpTotal) oxunur;
 * award() emit() çağırır → recompose → rəqəm DƏRHAL yenilənir (avtomatik).
 */
@Composable
private fun BalanceCard(
    coinXp: Int,
    discountXp: Int,
    rank: String,
    doneCount: Int,
    totalCount: Int,
) {
    val coinShown = countUpAsState(coinXp)
    Column(
        Modifier
            .fillMaxWidth()
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(BorderStroke(1.dp, Q.primary.copy(alpha = 0.35f)), RoundedCornerShape(Q.rLg.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text("Qoşul Coin balansın", style = T.chipXs.copy(color = Q.mutedFg, fontWeight = FontWeight.W600))
        Spacer(Modifier.height(4.dp))
        Text("$coinShown", style = T.stat.copy(fontWeight = FontWeight.W800))
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Səviyyə: $rank", style = T.meta.copy(fontWeight = FontWeight.W600))
            Text("Endirim Coin: $discountXp", style = T.meta)
            Text("$doneCount/$totalCount tapşırıq", style = T.meta.copy(color = Q.primaryText, fontWeight = FontWeight.W600))
        }
    }
}

@Composable
private fun TierHeader(tier: TaskTier, doneCount: Int, totalCount: Int) {
    Column(Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.RocketLaunch, null, tint = Q.primaryText, modifier = Modifier.height(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(tier.label, style = T.button.copy(fontWeight = FontWeight.W800))
            Spacer(Modifier.width(8.dp))
            // Loop 27: səviyyə irəliləyişi — başlığın yanında sayğac
            Text(
                "$doneCount/$totalCount",
                style = T.chipXs.copy(color = if (doneCount == totalCount) Q.primaryText else Q.mutedFg, fontWeight = FontWeight.W700),
            )
        }
        Text(tier.hint, style = T.meta, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth()) {
            XpBar(progress = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount, height = 2.dp)
        }
    }
}

@Composable
private fun TaskRow(title: String, reward: Int, done: Boolean) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(
                if (done) BorderStroke(1.dp, Q.primary.copy(alpha = 0.5f))
                else BorderStroke(1.dp, Q.border),
                RoundedCornerShape(Q.rLg.dp),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (done) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                null,
                tint = if (done) Q.primary else Q.mutedFg,
                modifier = Modifier.height(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = T.body)
                Text(
                    if (done) "Tamamlandı" else "+$reward Qoşul Coin",
                    style = T.meta.copy(
                        color = if (done) Q.primary else Q.mutedFg,
                        fontWeight = FontWeight.W600,
                    ),
                )
            }
        }
    }
}
