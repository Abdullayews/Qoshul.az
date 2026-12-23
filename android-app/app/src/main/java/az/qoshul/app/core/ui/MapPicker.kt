package az.qoshul.app.core.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import androidx.compose.material3.ButtonDefaults
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.map.AndroidRenderMode
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Position
import az.qoshul.app.features.map.MAP_STYLE_URL
import az.qoshul.app.features.map.MAP_STYLE_URL_DARK
import az.qoshul.app.features.map.fetchNoLabelStyle

/**
 * PAYLAŞILAN XƏRİTƏ KONUM SEÇİCİSİ — Loop 30: Loop 29-da AdminApplyScreen-də
 * yaradıldı, tur şirkəti müraciət forması da eyni komponentdən istifadə edir.
 *
 * Loop 37 (direktiv 4.1 — „OpenStreetMap İnteqrasiyası və Pin Mexanizmi“):
 * kanvas ARTIQ OSM/MAPLIBRE-dır (Google Maps DEYİL) — əsas xəritə ekranı ilə
 * EYNİ OpenFreeMap liberty stili (adı/etiketləri silinmiş, D-197 keşi) və
 * eyni render dili. „MƏRKƏZƏ PİN QOY“ funksiyası AKTİVDİR: istifadəçi
 * xəritəni hərəkət etdirir, mərkəzdəki nişan hədəfi göstərir, düymə
 * məhz MƏRKƏZ koordinatını götürür (Uber/Google-Maps toplanış dili) —
 * həm „Məkan qeydiyyatı“, həm „Tur şirkəti qeydiyyatı“, həm tur başlanğıc
 * nöqtəsi/marşrut nöqtələri üçün vahid dəqiq mexanizm.
 *
 * Robolectric/JVM-də (unit testlər) xəritə render olunmur — koordinat
 * paneli + „Mərkəzə pin qoy“ (şəhər mərkəzi) fallback-u qalır.
 */
@Composable
internal fun MapLocationPicker(lat: Double, lng: Double, onPick: (Double, Double) -> Unit) {
    val isJvmTest = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    Column {
        Text(
            "Konum: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}",
            style = T.metaSm.copy(color = Q.mutedFg),
        )
        Spacer(Modifier.height(8.dp))
        if (!isJvmTest) {
            OsmLocationPicker(lat = lat, lng = lng, onPick = onPick)
        } else {
            // Fallback (test/acsiz): mərkəzə pin qoyma düyməsi — real pin
            // interaktiv xəritədədir (CI-də Robolectric xəritəni çəkmir)
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .background(Q.secondary, RoundedCornerShape(Q.rLg.dp))
                    .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Filled.LocationOn, null, tint = Q.primaryText, modifier = Modifier.size(30.dp))
                Spacer(Modifier.height(6.dp))
                Text("Bu quruluşda xəritə mövcud deyil", style = T.meta, color = Q.mutedFg)
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onPick(40.4093, 49.8671) },
                    shape = RoundedCornerShape(Q.rPill),
                ) { Text("Mərkəzə pin qoy", style = T.button) }
            }
        }
    }
}

/**
 * Loop 37 (direktiv 4.1): OSM/MAPLIBRE konum seçicisi — mərkəz nişanlı
 * (crosshair) xəritə + „Mərkəzə pin qoy“ düyməsi. Xəritə sərbəst hərəkət
 * edir (pan/pinch jestləri açıqdır); kamera dəqiqliyi SDK-nın öz
 * cameraPosition sahəsindən oxunur — hesablama/aproksimasiya YOX.
 */
@Composable
private fun OsmLocationPicker(lat: Double, lng: Double, onPick: (Double, Double) -> Unit) {
    // D-197: ad/etiketlərdən təmizlənmiş liberty stili — sessiya keşindən
    // (əsas xəritə onu artıq yükləyib; açılış gecikməsiz olur)
    // Loop 38: QARA MOD — pin seçicinin xəritəsi də mövzunu izləyir.
    val dark = Q.isDark
    var styleJson by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(dark) { styleJson = fetchNoLabelStyle(dark = dark) }
    val baseStyle: BaseStyle = remember(styleJson) {
        styleJson?.let { BaseStyle.Json(it) }
            ?: BaseStyle.Uri(if (dark) MAP_STYLE_URL_DARK else MAP_STYLE_URL)
    }
    val mapState = rememberMapState(
        baseStyle = baseStyle,
        initialCameraPosition = CameraPosition(
            center = Position(longitude = lng, latitude = lat),
            zoom = 14.0,
        ),
    )
    // forma daxilində koordinat dəyişsə (məs. başqa sahədən gələn dəyər),
    // kamera yeni nöqtəyə uçur — nişan və forma eyni dildə qalır
    LaunchedEffect(lat, lng) {
        mapState.animateCamera(
            CameraUpdate(
                center = Position(longitude = lng, latitude = lat),
                zoom = maxOf(mapState.cameraPosition.zoom, 14.0),
            ),
            CameraAnimation.Ease.Standard,
        )
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            .clip(RoundedCornerShape(Q.rLg.dp)),
    ) {
        MaplibreMap(
            state = mapState,
            modifier = Modifier.fillMaxWidth().height(220.dp),
            uiOptions = MapUiOptions {
                loadColor = Q.tileFallback
                renderMode = AndroidRenderMode.Texture
            },
            overlay = {},
        )
        // MƏRKƏZ NİŞANI (crosshair) — pin məhz burada qoyulacaq
        Icon(
            Icons.Filled.LocationOn,
            "Mərkəz nöqtəsi — pin bura qoyulur",
            tint = Q.mapPin,
            modifier = Modifier
                .align(Alignment.Center)
                .size(34.dp),
        )
    }
    Spacer(Modifier.height(8.dp))
    OutlinedButton(
        onClick = {
            val c = mapState.cameraPosition.center
            onPick(c.latitude, c.longitude)
        },
        shape = RoundedCornerShape(Q.rPill),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Q.secondary, contentColor = Q.primaryText),
    ) {
        Icon(
            Icons.Filled.LocationOn, null,
            tint = Q.primaryText, modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text("Mərkəzə pin qoy", style = T.button)
    }
    Spacer(Modifier.height(4.dp))
    Text(
        "Xəritəni hərəkət etdir, mərkəz nişanını hədəfə gətir və „Mərkəzə pin qoy“ bas.",
        style = T.metaSm.copy(color = Q.mutedFg),
    )
}
