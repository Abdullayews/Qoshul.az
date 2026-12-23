package az.qoshul.app.features.events

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.TourEngine
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import kotlinx.coroutines.launch

/*
 * ════════════════════════════════════════════════════════════════════
 * V2 (Addım 6): „ÖZ EKSKURSİYANI QUR“ — icma istifadəçisi öz turunu
 * yayar (tours_create; avtomatik „Səyahət Qrup Çatı“ serverdə yaranır).
 *
 * AI-DƏSTƏKLİ DOLDURMA: başlıq + marşrut + müddət + qiymət + tutum
 * 1 kliklə — GeminiClient struktur cavabı (TITLE/ROUTE/DURATION/
 * PRICE/CAPACITY) UNTRUSTED INPUT kimi parse olunur; AI gəlməsə
 * şablon fallback (CreateFinishSheets.aiFill dili).
 * ════════════════════════════════════════════════════════════════════
 */

@Composable
fun CommunityTourForm(
    engine: TourEngine,
    initialIdea: String = "",
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    var idea by remember { mutableStateOf(initialIdea) }
    var title by remember { mutableStateOf("") }
    var route by remember { mutableStateOf("") } // „Bakı → Şəki → Qax“
    var durationText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") } // YYYY-MM-DD
    var timeText by remember { mutableStateOf("09:00") }
    var priceText by remember { mutableStateOf("0") }
    var capacityText by remember { mutableStateOf("15") }
    var startPoint by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var whatsapp by remember { mutableStateOf("") }
    var services by remember { mutableStateOf("") } // vergüllə
    var description by remember { mutableStateOf("") }
    var aiBusy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun aiFill() {
        scope.launch {
            aiBusy = true
            val prompt = "Azərbaycan dilində icma ekskursiyası təklifi yaz. İdeya: \"" +
                idea.trim().ifBlank { "şəhərdən kənara bir günlük səyahət" } + "\". " +
                "Cavabı YALNIZ bu formatda ver, başqa heç nə yazma:\n" +
                "TITLE: qısa cəlbedici tur başlığı (max 60 simvol)\n" +
                "ROUTE: marşrut şəhərləri → ilə (maks 4)\n" +
                "DURATION: müddət (məs. „1 gün“)\n" +
                "PRICE: AZN qiyməti (yalnız rəqəm; ödənişsiz isə 0)\n" +
                "CAPACITY: 5-40 arası iştirakçı limiti (yalnız rəqəm)\n" +
                "DESC: 2 cümləlik təsvir"
            val reply = runCatching {
                az.qoshul.app.core.backend.GeminiClient.chat(prompt)
            }.getOrDefault("")
            val titleM = Regex("TITLE:\\s*(.+)", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.trim()?.take(80)
            val routeM = Regex("ROUTE:\\s*(.+)", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.trim()?.take(80)
            val durM = Regex("DURATION:\\s*(.+)", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.trim()?.take(40)
            val priceM = Regex("PRICE:\\s*(\\d{1,4})", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.toIntOrNull()
            val capM = Regex("CAPACITY:\\s*(\\d{1,2})", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.toIntOrNull()
            val descM = Regex("DESC:\\s*(.+)", RegexOption.IGNORE_CASE)
                .find(reply)?.groupValues?.get(1)?.trim()?.take(400)
            if (titleM.isNullOrBlank()) {
                title = "Şəhərdən kənara birgə səyahət"
                route = "Bakı → Qəbələ"
                durationText = "1 gün"
                priceText = "50"
                capacityText = "15"
                description = "Təbiət qolu, orta çətinlik. Yoldaş axtaran hər kəs qoşula bilər."
            } else {
                title = titleM
                routeM?.let { route = it }
                durM?.let { durationText = it }
                priceM?.let { priceText = it.toString() }
                capM?.let { capacityText = it.coerceIn(5, 40).toString() }
                descM?.let { description = it }
            }
            aiBusy = false
        }
    }

    fun submit() {
        val date = dateText.trim()
        val price = priceText.trim().toIntOrNull() ?: 0
        val cap = capacityText.trim().toIntOrNull() ?: 10
        if (title.isBlank()) { error = "Tur başlığını yaz."; return }
        if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) { error = "Tarixi YYYY-MM-DD formatında yaz (məs. 2027-06-12)."; return }
        if (cap < 2 || cap > 100) { error = "İştirakçı limiti 2-100 arası olmalıdır."; return }
        engine.createTourEco(
            title = title, category = "Tur", company = "",
            description = description, routePoints = route.split("→").map { it.trim() },
            durationText = durationText,
            startIso = "${date}T${if (Regex("\\d{2}:\\d{2}").matches(timeText.trim())) timeText.trim() else "09:00"}:00Z",
            priceAzn = price, depositAzn = 0,
            includedServices = services.split(",").map { it.trim() }.filter { it.isNotBlank() },
            maxParticipants = cap, busType = "", seatCount = 0,
            phone = phone, whatsapp = whatsapp,
            startPoint = startPoint.ifBlank { route.substringBefore("→").trim() },
            lat = null, lng = null,
        )
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Q.background,
        title = {
            Row {
                Icon(Icons.Filled.Hiking, null, tint = Q.primaryText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Öz Ekskursiyanı Qur", style = T.h3)
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = idea, onValueChange = { idea = it },
                    label = { Text("Turun ideyası (AI doldurma üçün)") },
                    textStyle = T.input.copy(color = Q.foreground),
                    shape = RoundedCornerShape(Q.rMd.dp),
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { aiFill() },
                    enabled = !aiBusy,
                    shape = RoundedCornerShape(Q.rPill),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (aiBusy) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(15.dp))
                    } else {
                        Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(15.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("AI ilə doldur (başlıq, marşrut, qiymət)", style = T.button)
                }
                Spacer(Modifier.height(10.dp))
                TourField("Tur başlığı *", title) { title = it }
                TourField("Marşrut (→ ilə)", route) { route = it }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TourField("Müddət", durationText, Modifier.weight(1f)) { durationText = it }
                    TourField("Başlanğıc nöqtəsi", startPoint, Modifier.weight(1f)) { startPoint = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TourField("Tarix (YYYY-MM-DD) *", dateText, Modifier.weight(1f)) { dateText = it }
                    TourField("Saat", timeText, Modifier.weight(1f)) { timeText = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TourField("Qiymət (AZN)", priceText, Modifier.weight(1f)) { priceText = it }
                    TourField("İştirakçı limiti *", capacityText, Modifier.weight(1f)) { capacityText = it }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TourField("Telefon", phone, Modifier.weight(1f)) { phone = it }
                    TourField("WhatsApp", whatsapp, Modifier.weight(1f)) { whatsapp = it }
                }
                TourField("Daxil olan xidmətlər (vergüllə)", services) { services = it }
                TourField("Təsvir", description) { description = it }
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(error, style = T.bodySm.copy(color = Q.destructive))
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Yayınlanan tur avtomatik „Səyahət Qrup Çatı“ alır — iştirakçılar qoşulanda çata düşür.",
                    style = T.metaSm.copy(color = Q.mutedFg),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { submit() },
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg),
            ) { Text("Turu Yayımla", style = T.button) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Ləğv et", style = T.button) }
        },
    )
}

@Composable
private fun TourField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onChange: (String) -> Unit,
) {
    Column(modifier.padding(bottom = 8.dp)) {
        Text(label, style = T.label)
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = value, onValueChange = onChange,
            textStyle = T.input.copy(color = Q.foreground, fontWeight = FontWeight.W500),
            shape = RoundedCornerShape(Q.rMd.dp),
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
    }
}
