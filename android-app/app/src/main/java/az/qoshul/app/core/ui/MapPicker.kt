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
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import az.qoshul.app.BuildConfig
import az.qoshul.app.core.theme.Q
import az.qoshul.app.core.theme.T
import az.qoshul.app.features.map.resolveMapBackend
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapType
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState

/**
 * PAYLAŞILAN XƏRİTƏ KONUM SEÇİCİSİ — Loop 30: Loop 29-da AdminApplyScreen-də
 * yaradıldı, indi tur şirkəti müraciət forması da eyni komponentdən istifadə
 * edir (vahid arxitektura: partnyor məkan + tur şirkəti eyni xəritə dili).
 */

/** Xəritə seçici — Robolectric/JVM-də və açar olmadıqda əl koordinatı fallback. */
@Composable
internal fun MapLocationPicker(lat: Double, lng: Double, onPick: (Double, Double) -> Unit) {
    val isJvmTest = remember { Build.FINGERPRINT.contains("robolectric", ignoreCase = true) }
    val backend = remember {
        resolveMapBackend(BuildConfig.MAP_BACKEND, BuildConfig.MAPS_KEY_PRESENT)
    }
    Column {
        Text(
            "Konum: ${"%.5f".format(lat)}, ${"%.5f".format(lng)}",
            style = T.metaSm.copy(color = Q.mutedFg),
        )
        Spacer(Modifier.height(8.dp))
        if (!isJvmTest && backend == "google") {
            GoogleMapLocationPicker(lat = lat, lng = lng, onPick = onPick)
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
 * maps-compose 9.0.1 — xəritədə dəqiq konum seçimi (direktiv 1.2c):
 * xəritəyə toxun / uzun basış pin qoyur; pin sonradan sürüşdürülə bilər
 * (onMarkerDragEnd) — hər dəyişiklikdə konum yuxarıdakı forma state-inə
 * düşür və „ünvan təsdiqi“ məcburi olur.
 */
@Composable
private fun GoogleMapLocationPicker(lat: Double, lng: Double, onPick: (Double, Double) -> Unit) {
    val cameraState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(LatLng(lat, lng), 14f)
    }
    var pin by remember { mutableStateOf(LatLng(lat, lng)) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .background(Q.card, RoundedCornerShape(Q.rLg.dp))
            .border(1.dp, Q.border, RoundedCornerShape(Q.rLg.dp))
            .clip(RoundedCornerShape(Q.rLg.dp)),
    ) {
        GoogleMap(
            cameraPositionState = cameraState,
            properties = MapProperties(mapType = MapType.NORMAL),
            uiSettings = MapUiSettings(zoomControlsEnabled = true),
            onMapClick = {
                pin = it
                onPick(it.latitude, it.longitude)
            },
            onMapLongClick = {
                pin = it
                onPick(it.latitude, it.longitude)
            },
        ) {
            // maps-compose 9.0.1: Marker drag callback-ləri yoxdur — pin
            // xəritəyə toxunuş/uzun basışla qoyulur (onMapClick/y onMapLongClick)
            Marker(
                state = rememberMarkerState(position = pin),
                title = "Məkanın yeri",
            )
        }
    }
}

