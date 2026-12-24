package az.qoshul.app.features.coupons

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.RemoveCircle
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.motion.pressable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import az.qoshul.app.core.engine.QrEngine
import az.qoshul.app.core.model.XpLedgerEntry
import az.qoshul.app.core.motion.countUpAsState
import az.qoshul.app.core.glass.glassCard
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.EmptyState
import az.qoshul.app.core.ui.NavState
import az.qoshul.app.core.ui.Route
import az.qoshul.app.core.ui.PushScreenScaffold
import az.qoshul.app.core.ui.QrCode
import az.qoshul.app.core.ui.SectionHeading
import az.qoshul.app.core.ui.ViewHeading

/**
 * KUPONLARIM — Loop 28 (sahib direktivi 3.1–3.3, 2026-12-03):
 * Profilin „Tapşırıqlar Mərkəzi“ düyməsinin birbaşa yanındakı düymədən
 * açılır. İstifadəçiyə qazandığı Qoşul Coin-ləri və aktiv kuponları
 * İDARƏ ETMƏK imkanı verir — iki vahid bölmədə:
 *
 *  1) QOŞUL COİN (3.2): peşəkarlıq balansı (səviyyə ilə birlikdə, countUp
 *     animasiyası ilə) + hər partnyor məkanın Endirim Coin balansı +
 *     son hərəkətlərin TARİXÇƏSİ (ledger — qazanma/xərcləmə, qalan balans,
 *     vaxt; bütün məkanların ledger-i vaxta görə birləşdirilmiş).
 *  2) AKTİV KUPONLAR (3.3): bütün kuponların siyahısı — statusu
 *     (AKTİV / İSTİFADƏ OLUNDU / VAXTIBİTMİŞ), qalan günlər və
 *     istifadə üçün QR kodu (kassada göstərilir). Yeni kupon almaq üçün
 *     birbaşa „Endirimlər“ keçidi (Route.Coupons — Coin ilə alış axını).
 */
@Composable
fun MyCouponsScreen(engine: QrEngine, nav: NavState) {
    val st by engine.state.collectAsStateWithLifecycle()
    var qrCoupon by remember { mutableStateOf<az.qoshul.app.core.model.UserCoupon?>(null) }
    // §8.4: genişlənən kupon kartı ID-si
    var expandedId by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    // 3.2: bütün məkanların son hərəkətləri — vaxta görə birləşdirilir
    val history = remember(st.version) {
        st.venueXp.values
            .flatMap { acct -> acct.recentLedger }
            .sortedByDescending { it.at }
            .take(12)
    }
    val accounts = remember(st.version) {
        st.venueXp.values.sortedByDescending { it.balance }
    }
    // A2: status/vaxt yoxlamaları vahid clock-dan
    val now = engine.now()
    val active = st.coupons.filter { it.isActive(now) }

    PushScreenScaffold(title = "Kuponlarım", onBack = { nav.pop() }) { mod ->
        LazyColumn(
            mod.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 20.dp, end = 20.dp, top = 21.dp, bottom = 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "heading") {
                ViewHeading(
                    title = "Kuponlarım",
                    subtitle = "Qoşul Coin-lərinin tarixçəsi və kuponların — bir yerdə, " +
                        "tam nəzarət altında.",
                )
            }

            // ═══ 3.2: Qoşul Coin idarəetməsi — balans ═══
            item(key = "coinBalance") {
                CoinBalanceCard(
                    coinXp = st.xp,
                    rank = st.rank,
                    discountXp = st.discountXpTotal,
                    activeCount = active.size,
                )
            }
            // — hər məkanın Endirim Coin balansı —
            if (accounts.isNotEmpty()) {
                item(key = "coinAccountsHeading") {
                    SectionHeading(title = "Məkan balanslarım", icon = Icons.Filled.Storefront)
                }
                itemsIndexed(accounts, key = { _, a -> "acct-${a.venueId}" }) { _, acct ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassCard(RoundedCornerShape(Q.rLg.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Icon(
                            Icons.Filled.Storefront, null,
                            tint = Q.primaryText, modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            acct.venueName,
                            style = T.bodySm.copy(fontWeight = FontWeight.W600),
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        Text(
                            "${acct.balance} Coin",
                            style = T.bodySm.copy(
                                fontWeight = FontWeight.W800, color = Q.primaryText,
                            ),
                        )
                    }
                }
            }
            // — Coin hərəkətlərinin tarixçəsi (ledger) —
            item(key = "coinHistoryHeading") {
                SectionHeading(title = "Coin hərəkətləri", icon = Icons.Filled.Toll)
            }
            if (history.isEmpty()) {
                item(key = "coinHistoryEmpty") {
                    Text(
                        "Hərəkət yoxdur — tədbirlərə qoşul, rezerv et, Qoşul Coin qazan.",
                        style = T.meta.copy(color = Q.mutedFg),
                    )
                }
            } else {
                itemsIndexed(history, key = { _, e -> "led-${e.id}" }) { _, e ->
                    LedgerRow(e)
                }
            }

            // ═══ 3.3: Kuponlar — siyahı + status + istifadə ═══
            item(key = "couponsHeading") {
                SectionHeading(
                    title = "Kuponlarım (${st.coupons.size})",
                    icon = Icons.Filled.ConfirmationNumber,
                )
            }
            if (st.coupons.isEmpty()) {
                item(key = "couponsEmpty") {
                    // 0046 (dizayn-audit): passiv boş state YOX — subtitle
                    // kontekst + CTA kupon mağazasına aparır.
                    EmptyState(
                        icon = Icons.Filled.ConfirmationNumber,
                        text = "Hələ kuponun yoxdur",
                        subtitle = "Tədbirlərdə iştirak et, Qoşul Coin qazan və endirim kuponu al.",
                        action = {
                            androidx.compose.material3.Button(onClick = { nav.push(Route.Coupons) }) {
                                androidx.compose.material3.Text("Kupon mağazası")
                            }
                        },
                    )
                }
            } else {
                itemsIndexed(st.coupons, key = { _, c -> "cpn-${c.id}" }) { _, c ->
                    // §8.4: kart GENİŞLƏNƏ/DARALA BİLƏR — bir toxunuş açır,
                    // ikinci toxunuş bağlayır (təkrar-təkrar, proqnozlaşa bilən).
                    MyCouponCard(
                        coupon = c, now = now,
                        expanded = expandedId == c.id,
                        onToggle = { expandedId = if (expandedId == c.id) null else c.id },
                        onQr = { qrCoupon = c },
                    )
                }
            }
            item(key = "buyLink") {
                OutlinedButton(
                    onClick = { nav.push(Route.Coupons) },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(Q.rPill),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Q.card, contentColor = Q.foreground,
                    ),
                ) {
                    Icon(Icons.Filled.NorthEast, null, tint = Q.primaryText, modifier = Modifier.height(17.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Yeni kupon al — Coin ilə", style = T.button)
                }
            }
            item(key = "note") {
                Text(
                    "Vaxtı bitən istifadə olunmamış kupon üçün Qoşul Coin geri qaytarılmır.",
                    textAlign = TextAlign.Center, style = T.meta,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    // — istifadə: QR kassada göstərilir —
    qrCoupon?.let { c ->
        // Loop 33 (direktiv 4.2): imzalı server tokeni (qr_issue, 0017) —
        // hər açılışda təzə; altında 6 rəqəmli nitq kodu fallback.
        var qrPair by remember { mutableStateOf<Pair<String, String>?>(null) }
        androidx.compose.runtime.LaunchedEffect(c.id) {
            engine.qrIssueCoupon(c.id) { token, code ->
                qrPair = (token ?: "") to (code ?: c.code)
            }
        }
        AlertDialog(
            onDismissRequest = { qrCoupon = null },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(c.venueName, style = T.personName.copy(fontWeight = FontWeight.W800))
                    Spacer(Modifier.height(10.dp))
                    // §8.4: QR ƏVVƏLDƏ, BÖYÜK; altında kod izahı YOX
                    QrCode(payload = qrPair?.first ?: c.code)
                }
            },
            confirmButton = {
                TextButton(onClick = { qrCoupon = null }) { Text("Bağla", style = T.button) }
            },
        )
    }
}

/** 3.2: ümumi balans kartı — peşəkarlıq Coin-i + endirim Coin-i + aktiv kupon sayı. */
@Composable
private fun CoinBalanceCard(
    coinXp: Int,
    rank: String,
    discountXp: Int,
    activeCount: Int,
) {
    val coinShown = countUpAsState(coinXp)
    val discountShown = countUpAsState(discountXp)
    Column(
        Modifier
            .fillMaxWidth()
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text("Qoşul Coin balansın", style = T.chipXs.copy(color = Q.mutedFg, fontWeight = FontWeight.W600))
        Spacer(Modifier.height(4.dp))
        Text("$coinShown", style = T.stat.copy(fontWeight = FontWeight.W800))
        Spacer(Modifier.height(4.dp))
        Text("Səviyyə: $rank · səviyyə üçün istifadə olunur, xərclənmir", style = T.meta)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Endirim Coin: $discountShown", style = T.meta.copy(fontWeight = FontWeight.W600))
            Text(
                "Aktiv kupon: $activeCount",
                style = T.meta.copy(color = Q.primaryText, fontWeight = FontWeight.W600),
            )
        }
    }
}

/** 3.2: bir Coin hərəkəti — qazanma/xərcləmə + qalan balans + vaxt. */
@Composable
private fun LedgerRow(e: XpLedgerEntry) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .glassCard(RoundedCornerShape(Q.rLg.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Icon(
            if (e.grant) Icons.Filled.AddCircle else Icons.Filled.RemoveCircle, null,
            tint = if (e.grant) Q.primaryText else Q.destructive,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(e.note, style = T.bodySm, maxLines = 1)
            Text(
                "%02d.%02d %02d:%02d · qalıq ${e.balanceAfter}".format(
                    e.at.dayOfMonth, e.at.monthValue, e.at.hour, e.at.minute,
                ),
                style = T.metaSm.copy(color = Q.mutedFg),
            )
        }
        Text(
            (if (e.grant) "+" else "−") + "${e.amount}",
            style = T.bodySm.copy(
                fontWeight = FontWeight.W800,
                color = if (e.grant) Q.primaryText else Q.destructive,
            ),
        )
    }
}

/** 3.3: kupon kartı — status + qalan gün + QR göstər (istifadə). */
@Composable
private fun MyCouponCard(
    coupon: az.qoshul.app.core.model.UserCoupon,
    now: java.time.LocalDateTime,
    expanded: Boolean,
    onToggle: () -> Unit,
    onQr: () -> Unit,
) {
    val activeCp = coupon.isActive(now)
    Column(
        Modifier
            .fillMaxWidth()
            .background(
                if (activeCp) Q.secondary else Q.card,
                RoundedCornerShape(Q.rLg.dp),
            )
            .border(
                androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (activeCp) Q.primary.copy(alpha = 0.5f) else Q.border,
                ),
                RoundedCornerShape(Q.rLg.dp),
            )
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(44.dp)
                    .background(
                        if (activeCp) Q.accent else Q.muted,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (activeCp) Icons.Filled.ConfirmationNumber else Icons.Filled.Block,
                    null,
                    tint = if (activeCp) Q.accentFg else Q.mutedFg,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(
                Modifier
                    .weight(1f)
                    // §8.4: toxunuş → genişlən/daral (təkrar işləyir)
                    .pressable(onClick = onToggle),
            ) {
                Text(coupon.label, style = T.bodySm.copy(fontWeight = FontWeight.W800), maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Text(
                    // §8.4: daxili kod gizlədilir
                    coupon.venueName,
                    style = T.metaSm.copy(color = Q.mutedFg), maxLines = 1,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    coupon.statusLabel(now),
                    style = T.chipXs.copy(
                        fontWeight = FontWeight.W800,
                        color = if (activeCp) Q.primaryText else Q.mutedFg,
                    ),
                )
                if (activeCp) {
                    Text(
                        "${coupon.daysLeft(now)} gün qalıb",
                        style = T.metaSm.copy(color = Q.mutedFg),
                    )
                }
            }
        }
        // §8.4: detal + QR düyməsi yalnız GENİŞLƏNƏNDƏ görünür
        if (activeCp && expanded) {
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onQr,
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg,
                ),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    horizontal = 14.dp, vertical = 6.dp,
                ),
                modifier = Modifier.height(34.dp),
            ) { Text("QR göstər — kassada istifadə et", style = T.chipXs.copy(fontWeight = FontWeight.W700)) }
        }
    }
}
