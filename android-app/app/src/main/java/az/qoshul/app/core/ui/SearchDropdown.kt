@file:Suppress("DEPRECATION")

package az.qoshul.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T

/**
 * AXTARIŞLI DROP-DOWN (Loop 22, Faza III — sahib direktivi):
 * „Şəhər, status, universitet, iş sahəsi və digər bütün seçim xarakterli
 * məlumat sahələri axtarış çubuqlu drop-down komponentləri ilə əvəz
 * olunmalıdır. İş prinsipi: istifadəçi sahəyə toxunduqda menyu açılır,
 * ən üstdə aktiv axtarış çubuğu yerləşir, yazmağa başladıqca siyahı
 * avtomatik filtrenilir.“
 *
 * Uzun siyahılar (79 şəhər, 50 universitet, 28 müsaitlik intervalı) artıq
 * „aşağı açılan uzun və yorucu siyahı“ deyil — hər menyunun ƏN ÜSTÜNDƏ
 * axtarış çubuğu var, siyahı canlı filtrlənir.
 *
 * Menyu SheetScaffold dili ilə MODAL SHEET kimi açılır (CityPickerSheet /
 * CreateEventSheet ilə eyni pattern — Robolectric idle sabitliyi sübut
 * olunub; AlertDialog + mətn sahəsi JVM-də idle-a gəlmirdi).
 */

/** Azərbaycan hərflərinə tolereant axtarış açarı (İ → i, D-181 dərsi). */
fun azSearchKey(text: String): String =
    text.replace("İ", "i").lowercase().trim()

/** Axtarış üçün filtrlənmiş siyahı (canlı substring filtri). */
fun filterOptions(options: List<String>, query: String): List<String> {
    val key = azSearchKey(query)
    if (key.isEmpty()) return options
    return options.filter { azSearchKey(it).contains(key) }
}

/**
 * Axtarışlı tək-seçim sahəsi: toxun → menyu (ən üstdə axtarış çubuğu)
 * → yazdıqca filtrlənən siyahı → seçim.
 */
@Composable
fun SearchDropDown(
    label: String,
    options: List<String>,
    selected: String,
    modifier: Modifier = Modifier,
    allowEmpty: Boolean = false,
    emptyLabel: String = "Seçilməyib",
    searchHint: String = "Axtar…",
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val display = selected.ifBlank { emptyLabel }

    Column(modifier) {
        Text(label, style = T.label)
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .androidxSearchFieldShape()
                .clickable { open = true }
                .padding(horizontal = 16.dp),
        ) {
            Icon(
                Icons.Filled.Search, null,
                tint = Q.mutedFg, modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                display,
                style = T.input.copy(
                    color = if (selected.isBlank()) Q.mutedFg else Q.foreground,
                ),
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.KeyboardArrowDown, null,
                tint = Q.mutedFg, modifier = Modifier.size(20.dp),
            )
        }
    }
    if (open) {
        SearchPickSheet(
            title = label,
            options = options,
            selected = selected,
            allowEmpty = allowEmpty,
            emptyLabel = emptyLabel,
            searchHint = searchHint,
            onPick = { open = false; onPick(it) },
            onDismiss = { open = false },
        )
    }
}

/**
 * Axtarışlı seçim menyusu — sheet-in özü (dil seçimi kimi başqa yerlərdə
 * də istifadə olunur).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchPickSheet(
    title: String,
    options: List<String>,
    selected: String,
    allowEmpty: Boolean = false,
    emptyLabel: String = "Seçilməyib",
    searchHint: String = "Axtar…",
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    // hər açılışda yeni filtr state-i (əvvəlki açılışın sorğusu qalmasın)
    var shown by remember { mutableStateOf(options) }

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
            SearchSheetHandle(Modifier.align(Alignment.CenterHorizontally))
            Text(title, style = T.h3)
            Spacer(Modifier.height(12.dp))
            SearchFieldPill(
                query = query,
                searchHint = searchHint,
                onQueryChange = {
                    query = it
                    shown = filterOptions(options, it)
                },
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .androidxSearchListScroll()
            ) {
                if (allowEmpty) {
                    SearchRow(
                        label = emptyLabel,
                        isSelected = selected.isBlank(),
                    ) { onPick("") }
                }
                shown.forEach { opt ->
                    SearchRow(
                        label = opt,
                        isSelected = opt == selected,
                    ) { onPick(opt) }
                }
                if (shown.isEmpty() && !allowEmpty) {
                    Text(
                        "Heç nə tapılmadı",
                        style = T.bodySm.copy(color = Q.mutedFg),
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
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

/** Menyu sətri — seçili halda vurğu + check. */
@Composable
private fun SearchRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                label,
                style = T.bodySm.copy(
                    fontWeight = if (isSelected) FontWeight.W700 else FontWeight.W400,
                    color = if (isSelected) Q.primaryText else Q.foreground,
                ),
            )
        },
        trailingIcon = {
            if (isSelected) {
                Icon(
                    Icons.Filled.CheckCircle, null,
                    tint = Q.primaryText, modifier = Modifier.size(18.dp),
                )
            }
        },
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    )
}

/**
 * Axtarışlı ÇOX-seçim sahəsi (müsaitlik günləri/saatları kimi): açılan
 * menyu axtarışla filtrlənir, elementlər işarətlənir, „Tamam“ ilə
 * təsdiqlənir. Sahədə seçilmişlərin sayı göstərilir.
 */
@Composable
fun MultiSearchDropDown(
    label: String,
    options: List<String>,
    selected: List<String>,
    modifier: Modifier = Modifier,
    searchHint: String = "Axtar…",
    onConfirm: (List<String>) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, style = T.label)
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .androidxSearchFieldShape()
                .clickable { open = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Icon(
                Icons.Filled.Search, null,
                tint = Q.mutedFg, modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                if (selected.isEmpty()) "Seçilməyib"
                else "${selected.size} seçim: " + selected.joinToString(", "),
                style = T.input.copy(
                    color = if (selected.isEmpty()) Q.mutedFg else Q.foreground,
                ),
                modifier = Modifier.weight(1f),
            )
            Icon(
                Icons.Filled.KeyboardArrowDown, null,
                tint = Q.mutedFg, modifier = Modifier.size(20.dp),
            )
        }
    }
    if (open) {
        MultiSearchPickSheet(
            title = label,
            options = options,
            initial = selected,
            searchHint = searchHint,
            onConfirm = { open = false; onConfirm(it) },
            onDismiss = { open = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MultiSearchPickSheet(
    title: String,
    options: List<String>,
    initial: List<String>,
    searchHint: String,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(options) }
    var picked by remember { mutableStateOf(initial.toSet()) }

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
            SearchSheetHandle(Modifier.align(Alignment.CenterHorizontally))
            Text(title, style = T.h3)
            Spacer(Modifier.height(12.dp))
            SearchFieldPill(
                query = query,
                searchHint = searchHint,
                onQueryChange = {
                    query = it
                    shown = filterOptions(options, it)
                },
            )
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .androidxSearchListScroll()
            ) {
                shown.forEach { opt ->
                    val isSelected = opt in picked
                    DropdownMenuItem(
                        text = {
                            Text(
                                opt,
                                style = T.bodySm.copy(
                                    fontWeight = if (isSelected) FontWeight.W700
                                    else FontWeight.W400,
                                    color = if (isSelected) Q.primaryText else Q.foreground,
                                ),
                            )
                        },
                        trailingIcon = {
                            if (isSelected) {
                                Icon(
                                    Icons.Filled.CheckCircle, null,
                                    tint = Q.primaryText,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                        onClick = {
                            picked = if (isSelected) picked - opt else picked + opt
                        },
                        contentPadding = PaddingValues(
                            horizontal = 16.dp, vertical = 12.dp,
                        ),
                    )
                }
                if (shown.isEmpty()) {
                    Text(
                        "Heç nə tapılmadı",
                        style = T.bodySm.copy(color = Q.mutedFg),
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = onDismiss) { Text("Ləğv et", style = T.button) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onConfirm(picked.toList()) }) {
                    Text("Tamam", style = T.button)
                }
            }
        }
    }
}

/** Sheet tutamaq xətti (SheetScaffold dilində: 36×4dp). */
@Composable
private fun SearchSheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(top = 10.dp, bottom = 14.dp)
            .width(36.dp)
            .height(4.dp)
            .background(Q.border, RoundedCornerShape(2.dp)),
    )
}

/**
 * Axtarış çubuğu — menyunun ƏN ÜSTÜNDƏKİ aktiv giriş (Search ikonu +
 * placeholder; yüngül BasicTextField — M3 OutlinedTextField modal
 * kontekstdə Robolectric idle-na gəlmirdi).
 */
@Composable
private fun SearchFieldPill(
    query: String,
    searchHint: String,
    onQueryChange: (String) -> Unit,
) {
    androidx.compose.foundation.text.BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = T.input.copy(color = Q.foreground),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Q.primaryText),
        decorationBox = { inner ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Q.card, RoundedCornerShape(Q.rPill))
                    .border(1.dp, Q.border, RoundedCornerShape(Q.rPill))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Icon(
                    Icons.Filled.Search, null,
                    tint = Q.mutedFg, modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(searchHint, style = T.input.copy(color = Q.mutedFg))
                    }
                    inner()
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Siyahının scrollu — sheet daxilində sadə verticalScroll. */
@Composable
private fun Modifier.androidxSearchListScroll(): Modifier = this.then(
    Modifier.verticalScroll(rememberScrollState())
)

/** Axtarış sahəsinin görünüşü — QRDropDown ilə eyni vizual dil (56dp pill). */
private fun Modifier.androidxSearchFieldShape(): Modifier = this
    .background(Q.card, RoundedCornerShape(Q.rPill))
    .border(1.dp, Q.border, RoundedCornerShape(Q.rPill))
