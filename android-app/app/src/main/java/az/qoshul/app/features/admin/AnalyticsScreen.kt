package az.qoshul.app.features.admin

@file:Suppress("DEPRECATION")

/*
 * ════════════════════════════════════════════════════════════════════
 * ANALİTİKA — ADMIN PANEL (Loop 31, sahib direktivi 2026-12-04:
 * „analitiklər və user izlənməsi … əlavə et“).
 *
 * Aqreqat dashboard: gündəlik aktiv istifadəçilər (DAU), top hadisələr,
 * top ekranlar, reklam statistikası (impression/klik/mükafat). Yalnız
 * SAYLAR — şəxsi məlumat YOX (serverdə analytics_dashboard RPC).
 * Giriş: admin panelindən (PIN-qapılı axın).
 * ════════════════════════════════════════════════════════════════════
 */

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdsClick
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import az.qoshul.app.core.analytics.Analytics
import az.qoshul.app.core.analytics.DashboardData
import az.qoshul.app.core.analytics.parseDashboard
import az.qoshul.app.core.motion.StaggerIn
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.PushScreenScaffold

/** Admin analitika dashboard-u (aqreqat). */
@Composable
fun AnalyticsScreen(nav: NavState) {
    var data by remember { mutableStateOf<DashboardData?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        loading = true
        data = parseDashboard(Analytics.dashboard(days = 14))
        loading = false
    }

    PushScreenScaffold(title = "Analitika", onBack = { nav.pop() }) { m ->
        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Yüklənir...", style = T.subtitle)
            }
            return@PushScreenScaffold
        }
        val d = data
        if (d == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        Icons.Filled.QueryStats, null,
                        tint = Q.mutedFg, modifier = Modifier
                            .fillMaxWidth(0.12f)
                            .height(44.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Analitika hələ toplanmayıb.", style = T.subtitle)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "İstifadəçilər tətbiqi işlətdikcə məlumat yığılır.",
                        style = T.metaSm,
                    )
                }
            }
            return@PushScreenScaffold
        }
        AnalyticsBody(d)
    }
}

@Composable
private fun AnalyticsBody(d: DashboardData) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // — ümumi kartlar —
        item(key = "stats") {
            StaggerIn(0) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard(
                        icon = Icons.Filled.Today,
                        value = d.todayUsers.toString(),
                        label = "Bugün aktiv",
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        value = d.activeUsers.toString(),
                        label = "14 gün aktiv",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        item(key = "stats2") {
            StaggerIn(1) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatCard(
                        icon = Icons.Filled.Analytics,
                        value = d.totalEvents.toString(),
                        label = "Ümumi hadisə",
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        icon = Icons.Filled.AdsClick,
                        value = d.adImpressions.toString(),
                        label = "Reklam baxışı",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        // — DAU —
        item(key = "dau") {
            StaggerIn(2) {
                SectionCard(title = "Gündəlik aktiv istifadəçilər (14 gün)") {
                    val max = (d.dau.maxOfOrNull { it.users } ?: 0).coerceAtLeast(1)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        d.dau.takeLast(14).forEach { day ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    day.day.takeLast(5),
                                    style = T.metaSm.copy(color = Q.mutedFg),
                                    modifier = Modifier.width(44.dp),
                                )
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(Q.rPill))
                                        .background(Q.secondary),
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(day.users.toFloat() / max)
                                            .height(14.dp)
                                            .clip(RoundedCornerShape(Q.rPill))
                                            .background(Q.primary),
                                    )
                                }
                                Text(
                                    day.users.toString(),
                                    style = T.metaSm.copy(fontWeight = FontWeight.W700),
                                    modifier = Modifier.width(34.dp),
                                )
                            }
                        }
                        if (d.dau.isEmpty()) {
                            Text("Hələ məlumat yoxdur.", style = T.metaSm)
                        }
                    }
                }
            }
        }
        // — top hadisələr —
        item(key = "events") {
            StaggerIn(3) {
                SectionCard(title = "Ən çox hadisələr") {
                    CountRows(d.topEvents)
                }
            }
        }
        // — top ekranlar —
        item(key = "screens") {
            StaggerIn(4) {
                SectionCard(title = "Ən çox açılan ekranlar") {
                    CountRows(d.topScreens)
                }
            }
        }
        // — reklam —
        item(key = "ads") {
            StaggerIn(5) {
                SectionCard(title = "Reklam statistikası") {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        AdStat("Baxış", d.adImpressions, Icons.Filled.Visibility)
                        AdStat("Klik", d.adClicks, Icons.Filled.AdsClick)
                        AdStat("Mükafat", d.adRewards, Icons.AutoMirrored.Filled.TrendingUp)
                    }
                }
            }
        }
    }
}

/** Stat kartı — ikon + böyük rəqəm + etiket. */
@Composable
private fun StatCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .padding(14.dp),
    ) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.height(20.dp).fillMaxWidth(0.14f))
        Spacer(Modifier.height(8.dp))
        Text(value, style = T.titleLg.copy(fontWeight = FontWeight.W800))
        Text(label, style = T.metaSm.copy(color = Q.mutedFg))
    }
}

/** Bölmə kartı. */
@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .padding(14.dp),
    ) {
        Text(title, style = T.body.copy(fontWeight = FontWeight.W700))
        Spacer(Modifier.height(10.dp))
        content()
    }
}

/** Say siyahısı — ad + bar + say. */
@Composable
private fun CountRows(items: List<az.qoshul.app.core.analytics.DashboardCount>) {
    val maxCount = items.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.name,
                    style = T.bodySm,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .width(120.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(Q.rPill))
                        .background(Q.secondary),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(item.count.toFloat() / maxCount)
                            .height(10.dp)
                            .clip(RoundedCornerShape(Q.rPill))
                            .background(Q.primary),
                    )
                }
                Text(
                    item.count.toString(),
                    style = T.metaSm.copy(fontWeight = FontWeight.W700),
                    modifier = Modifier.width(36.dp),
                )
            }
        }
        if (items.isEmpty()) Text("Hələ məlumat yoxdur.", style = T.metaSm)
    }
}

/** Reklam stat göstəricisi. */
@Composable
private fun AdStat(label: String, value: Int, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = Q.primaryText, modifier = Modifier.height(20.dp).fillMaxWidth(0.16f))
        Spacer(Modifier.height(6.dp))
        Text(value.toString(), style = T.titleLg.copy(fontWeight = FontWeight.W800))
        Text(label, style = T.metaSm.copy(color = Q.mutedFg))
    }
}
