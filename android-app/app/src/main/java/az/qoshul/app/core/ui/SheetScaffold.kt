@file:Suppress("DEPRECATION")

package az.qoshul.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.theme.Q

/**
 * Vahid modal bottom sheet — Flutter showModalBottomSheet portu:
 * card fon, üst radius 8 (Q.rLg), drag handle YOX, tutmaq xətti.
 *
 * D-089: [overlay] — sheet-in KÖK Box-una son uşaq kimi çəkilən qat
 * (DropdownLine pick panelləri üçün): bütün forma məzmununun ÜZƏRİNƏ
 * düşür, heç bir sahəyə görə sıxılmır.
 *
 * V2 (Addım 1): [footer] — daimi sabit (sticky) alt panel. Footer
 * verildikdə sheet maksimum EKRANIN 92%-i qədər yüksəlir, məzmun
 * scrollable kölgədə qalır, footer isə klaviatura açılanda da (imePadding
 * + SafeArea) görünən və kliklənən qalır („Planı Paylaş“ düyməsi heç
 * vaxt kəsilmir — köhnə modalda klaviatura alt düymələri sıxırdı).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetScaffold(
    onDismiss: () -> Unit,
    scrollable: Boolean = true,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    /** V2: sticky alt panel (düymə zolağı); null = köhnə vahid-scroll rejimi. */
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // Loop 73: containerColor Q.card (0.85 aq white tint) — Loop 72 dərsi
        // (tam şəffaf YOX, arxadan məzmun görünürdü) + Haze buzu: sheet
        // səthi 0.96 alfa tint ilə demək-opaq, kontent üstündə refraksiyalı
        // GlassCard/çiplər isə hazeSource görür. Robolectric-də bu rəng
        // fallback kimi çəkilir (deterministik).
        containerColor = Q.card.copy(alpha = 0.96f),
        shape = RoundedCornerShape(topStart = Q.rLg.dp, topEnd = Q.rLg.dp),
        dragHandle = null,
        scrimColor = Q.foreground.copy(alpha = 0.45f),
    ) {
        Box(Modifier.fillMaxWidth()) {
            if (footer != null) {
                // ── V2: STICKY FOOTER rejimi — 92vh + scrollable məzmun ──
                Column(
                    Modifier
                        .fillMaxWidth()
                        // max-height: 92vh (spec dili) — kiçik ekranda da
                        // tam-ekran sheet-den fərqlənir, alt düymə həmişə görünür
                        .heightIn(
                            max = (LocalConfiguration.current.screenHeightDp * 0.92f).dp,
                        )
                        // D-053 fix: imePadding — klaviatura FOOTER-i örtmür;
                        // qayda: navigationBarsPadding + imePadding = max(nav, ime)
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    // tutamaq xətti
                    Box(
                        Modifier
                            .padding(top = 10.dp, bottom = 14.dp)
                            .width(36.dp)
                            .height(4.dp)
                            .align(Alignment.CenterHorizontally)
                            .background(Q.border, RoundedCornerShape(2.dp))
                    )
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                    ) {
                        content()
                        // scroll məzmununun footer-in altında itməməsi üçün
                        // son boşluq (footer padding-i özündə daşıyır)
                        Spacer(Modifier.height(8.dp))
                    }
                    footer()
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                        // D-053 fix: imePadding — mətn sahəli sheet-lərdə (Yarat, Rezerv,
                        // rəy) klaviatura məzmunu örtürdü. Inset istehlakı qaydasına görə
                        // navigationBarsPadding + imePadding = max(nav, ime) — klaviatura
                        // açıqda yalnız ime, qapalıyken yalnız nav tətbiq olunur.
                        .navigationBarsPadding()
                        .imePadding()
                        // D-063: 12→24dp — son düymə/sahə sheet-in alt kənarından
                        // uzaq dursun (gesture nav təhlükəsi, vizual audit tapıntısı)
                        .padding(bottom = 24.dp)
                ) {
                    // tutamaq xətti (Flutter-dəki 36x4 qapaq)
                    Box(
                        Modifier
                            .padding(top = 10.dp, bottom = 14.dp)
                            .width(36.dp)
                            .height(4.dp)
                            .align(Alignment.CenterHorizontally)
                            .background(Q.border, RoundedCornerShape(2.dp))
                    )
                    content()
                }
            }
            // D-089: pick overlay qatı — formanın ÜZƏRİNƏ (D-062 dərsi: bu qat
            // scroll Column-un İÇINDƏ deyil, yanında — sıxılma mümkün deyil).
            overlay?.invoke(this)
        }
    }
}
