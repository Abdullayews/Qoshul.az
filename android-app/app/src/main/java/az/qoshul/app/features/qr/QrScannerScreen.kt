package az.qoshul.app.features.qr

/*
 * ══════════════════════════════════════════════════════════════════════
 * QR SKANER — Loop 33 (direktiv 4.2): „təşkilatçı/partnyor tərəfi isə kamera
 * ilə bu QR kodu skan edib təsdiqləyə bilməlidir“.
 *
 * purpose="ticket"  → təşkilatçı iştirakçının QR biletini oxuyur →
 *                     qr_verify (0017) check-in edir + XP mükafatları.
 * purpose="coupon"  → partnyor müştərinin kupon QR-unu oxuyur →
 *                     qr_verify kuponu USED edir (endirim tətbiqi).
 * Kamera işləməyəndə: 6 rəqəmli nitq kodu ilə təsdiq (fallback).
 * ══════════════════════════════════════════════════════════════════════
 */

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.engine.QrEngine
import az.qoshul.app.core.engine.SyncEngine
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.core.ui.NavState

@Composable
fun QrScannerScreen(qr: QrEngine, sync: SyncEngine, nav: NavState, purpose: String, ref: String?) {
    var result by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var manualCode by remember { mutableStateOf("") }
    val title = if (purpose == "ticket") "QR check-in" else "QR endirim"

    fun verify(token: String) {
        if (token.isBlank()) return
        qr.qrVerify(token, purpose, ref) { ok, msg ->
            result = ok to msg
            if (ok) sync.refreshFromServer()
        }
    }

    val scanLauncher = rememberLauncherForActivityResult(
        com.journeyapps.barcodescanner.ScanContract(),
    ) { r ->
        val contents = r.contents
        if (!contents.isNullOrBlank()) verify(contents)
    }

    Box(Modifier.fillMaxSize().background(Q.background)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { nav.pop() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Geri")
                }
                Spacer(Modifier.width(8.dp))
                Text(title, style = T.h1)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                if (purpose == "ticket")
                    "İştirakçının QR biletini kamera ilə oxu, ya da aşağıdakı sahəyə 6 rəqəmli kodu yaz."
                else
                    "Müştərinin kupon QR-unu kamera ilə oxu, ya da 6 rəqəmli kodu yaz — endirim tətbiq olunur.",
                style = T.body,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    scanLauncher.launch(
                        com.journeyapps.barcodescanner.ScanOptions()
                            .setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
                            .setPrompt("QR kodu çərçivəyə sal")
                            .setBeepEnabled(false),
                    )
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Q.primary, contentColor = Q.primaryFg),
            ) {
                Icon(Icons.Filled.QrCodeScanner, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Kamera ilə skan et", style = T.button)
            }
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = manualCode,
                onValueChange = { manualCode = it },
                singleLine = true,
                placeholder = { Text("və ya 6 rəqəmli kodu yaz", style = T.bodySm) },
                shape = RoundedCornerShape(Q.rPill),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { verify(manualCode) },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(Q.rPill),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Q.card, contentColor = Q.foreground),
                border = androidx.compose.foundation.BorderStroke(1.dp, Q.border),
            ) {
                Icon(Icons.Filled.Verified, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Kod ilə təsdiq et", style = T.button)
            }
            result?.let { (ok, msg) ->
                Spacer(Modifier.height(18.dp))
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Q.card, RoundedCornerShape(Q.rLg.dp))
                        .border(
                            1.dp,
                            if (ok) Q.primary else Q.destructive,
                            RoundedCornerShape(Q.rLg.dp),
                        )
                        .padding(16.dp),
                ) {
                    Icon(
                        Icons.Filled.Verified, null,
                        tint = if (ok) Q.primaryText else Q.destructive,
                        modifier = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (ok) "TƏSDİQ OLUNDU" else "ALINMADI",
                        style = T.titleLg.copy(
                            fontWeight = FontWeight.W800,
                            color = if (ok) Q.primaryText else Q.destructive,
                        ),
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(msg, style = T.body)
                }
            }
        }
    }
}
