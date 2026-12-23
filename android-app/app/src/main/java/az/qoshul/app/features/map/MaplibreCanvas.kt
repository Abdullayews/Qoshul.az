package az.qoshul.app.features.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import az.qoshul.app.core.theme.Q
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.map.AndroidRenderMode
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.eq
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.image
import org.maplibre.compose.expressions.value.SymbolAnchor
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.FeaturesClickHandler
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.StyleLoadState
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Liberty stilinin qlif şrifti (initial hərflər üçün). */
private const val STYLE_TEXT_FONT = "Noto Sans Regular"

/**
 * D-048: OpenFreeMap vektor stili — pulsuz, açarsız.
 * F.2 (D-170): bright — yollar ağ-sarı, su canlı göy, yaşıllıq doyğun.
 * D-183 (P1 §5.3): URL BuildConfig.MAP_STYLE_URL-dan gəlir.
 * D-187 (sahib direktivi: „xəritədə openstreetmap sözünü sil … openstreetmap
 * üçün rəng temasından istifadə et“): DEFAULT stil liberty — OpenFreeMap-in
 * OSM Carto klassik görünüşünə ən yaxın stili (OpenStreetMap.org saytının
 * standart rəng dili: açıq bej torpaq, mavi su, yaşıl yaşıllıq, sarı
 * magistral yollar). „OpenStreetMap“ SÖZÜ xəritə üzərində GÖRÜNMÜR (çip
 * silindi, bax D-187 MapScreen; lisenziya krediti Ayarlar→Haqqında-da
 * qalır — hüquqi tələb qorunur).
 */
internal const val MAP_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

/**
 * Loop 38 (sahib direktivi: „qara moda keçəndə xəritənin özü də qara moda
 * keçməlidir rəng şeması olaraq“): QARA MOD STİLİ — eyni provayderin
 * (OpenFreeMap) tünd stili: tünd torpaq, tünd yollar, zəif işıqlı etiket
 * dili. Stil dəyişəndə xəritə səthi (tiles) tamamilə qara sxemə keçir.
 */
internal const val MAP_STYLE_URL_DARK = "https://tiles.openfreemap.org/styles/dark"

/**
 * D-183 (P1 §5.2): xəritə attribution mətni — OSM + provayder.
 * D-187: xəritə ÜZƏRİNDƏ GÖSTƏRİLMİR (sahib direktivi: „xəritədə
 * openstreetmap sözünü sil“). Sabit yalnız Ayarlar→Haqqında üçün saxlanılır
 * (SettingsScreen D-117 bölməsi — lisenziya krediti tələbi).
 */
internal const val MAP_ATTRIBUTION =
    "© OpenStreetMap contributors · OpenFreeMap"

/**
 * D-197 (sahib direktivi: „openstreetmap ilə əlaqəli ama biz tərəfindən
 * yerləşdirilməyən mətnləri gizlət — görünməsin“): base stildəki BÜTÜN
 * symbol (mətn + POI qlif) layer-ları stildən SİLİNİR — bizim pinlərimiz
 * (qoshul-* prefiksli layerlar) sonradan ayrıca əlavə olunduğundan təsirlənmir.
 * Nəticə: xəritədə görünən YEGANƏ mətnlər bizim yerləşdirdiklərimizdir.
 *
 * Stil JSON-u bir dəfə yüklənib sessiya keşində saxlanılır
 * ([noLabelStyleCache]); [warmNoLabelStyle] app açılışında çağırılır —
 * xəritə ilk açılanda stil artıq hazırdır (yükləmə gözləməsi yox).
 */
@Volatile
private var noLabelStyleCache: String? = null

/** Loop 38: qara mod stili üçün ayrıca keş (hər mod önəridə saxlanılır). */
@Volatile
private var noLabelStyleCacheDark: String? = null

/** D-197: no-label stili gecikməsiz hazırlamaq üçün app açılışında çağırılır.
 *  Loop 38: HƏR İKİ mod istilikləndirilir (qara moda keçid gözləməsizdir). */
private val warmScope = kotlinx.coroutines.MainScope()

fun warmNoLabelStyle() {
    if (noLabelStyleCache == null) warmScope.launch { fetchNoLabelStyle(dark = false) }
    if (noLabelStyleCacheDark == null) warmScope.launch { fetchNoLabelStyle(dark = true) }
}

/** D-197: base stil yüklə → symbol layer-ları sil → keşlə. Yalnız mətnləri
 * deyil, POI ikon qliflərini də gizlədir (istiqamət: „görünməsin“).
 * Loop 38: [dark] — true halda OpenFreeMap DARK stili keşlənir.
 * Loop 39: dark stil BOZUMTUL-TÜND transformu ilə keşlənir (DarkStyle). */
internal suspend fun fetchNoLabelStyle(dark: Boolean = false): String? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        if (dark) {
            noLabelStyleCacheDark?.let { return@withContext it }
        } else {
            noLabelStyleCache?.let { return@withContext it }
        }
        runCatching {
            val txt = java.net.URL(
                if (dark) MAP_STYLE_URL_DARK else MAP_STYLE_URL,
            ).readText()
            val obj = kotlinx.serialization.json.Json.parseToJsonElement(txt)
                as kotlinx.serialization.json.JsonObject
            val layers = (obj["layers"] as? kotlinx.serialization.json.JsonArray)
                ?.filter { layer ->
                    (layer as? kotlinx.serialization.json.JsonObject)
                        ?.get("type")?.jsonPrimitive?.contentOrNull != "symbol"
                } ?: return@runCatching null
            if (layers.size == (obj["layers"] as kotlinx.serialization.json.JsonArray).size) {
                return@runCatching null // symbol yoxdur — stil dəyişməz
            }
            val out = kotlinx.serialization.json.JsonObject(
                obj.toMutableMap() +
                    ("layers" to kotlinx.serialization.json.JsonArray(layers))
            )
            // Loop 39 (sahib direktivi: „tam mat qara yox — tünd, bozumtul bir
            // rəng“): dark stil bozumtul-tündə çevrilir (işıqlılıq qalxır+
            // sıxılır, doyma azalır — yolların torpaqdan ayrımı qorunur).
            // Açıq (liberty) stil dəyişməz qalır.
            val finalStyle = if (dark) DarkStyle.grayify(out.toString()) else out.toString()
            finalStyle.also {
                if (dark) noLabelStyleCacheDark = it else noLabelStyleCache = it
            }
        }.getOrNull()
    }

/** Pin siyahısından GeoJSON feature kolleksiyası. */
private fun pinFeatures(pins: List<MapPin>): FeatureCollection<Point, JsonObject> = FeatureCollection(
    pins.map { pin ->
        Feature(
            geometry = Point(Position(longitude = pin.lng, latitude = pin.lat)),
            properties = buildJsonObject {
                put("key", pin.key())
                if (pin is MapPin.PersonP) {
                    put("initial", pin.p.firstName.take(1))
                    // V0.104.2 (0038): onlaynlıq — xəritə halosu üçün
                    put("on", pin.p.lastSeenMin != null && pin.p.lastSeenMin!! <= 15)
                }
            },
        )
    },
)

/**
 * MAPLIBRE KANVAS — D-048 (MapLibre Compose 0.20 + OpenFreeMap liberty) —
 * D-108-də MapScreen-dən AYRILDI: backend kanvası kimi (google rejimində
 * GoogleMapCanvas onu əvəz edir).
 *
 * D-117 (v0.42.0, direktiv 2026-11-10: „xəritədə openstreetmap xəttini,
 * üst solda olan miqyas göstəricisini və maplibre xəttini gizlət (import
 * konfiqurasiyasında elə ayarlar var)“ + „üst hissədə olan qaranlıq
 * hissəni bərpa et“):
 *  - OVERLAY LƏĞV — MaplibreMap-in default overlay dəsti (MapLibre loqosu,
 * atribusiya ⓘ düyməsi + „OpenFreeMap © OpenMapTiles“ sətri, üst-sol
 * miqyas göstəricisi, compass) maplibre-compose konfiqurasiyasından
 * (overlay parametri — SDK-in öz hissələri) söndürülüb: `overlay = {}`.
 * OSM/OpenFreeMap lisenziya krediti Ayarlar → Haqqında-da qalır (D-117).
 *  - QARA ZOLAQ TAMİRİ — üst ~50dp-dəki saf-qara „deşik“ (SurfaceView
 * kompozitinq bug-ı: xəritə səthi pəncərənin ARXASINDA ayrı qatdadır,
 * ilk kadrla sinxronlaşmayan sahə qara görünür — maplibre-compose#1125
 * „blank/black hole until a redraw“) render rejiminin Surface → TEXTURE
 * keçirilməsi ilə aradan qaldırıldı (AndroidRenderMode.Texture: kanvas
 * adi TextureView kimi pəncərə İÇİNDə kompositə olunur — deşik yoxdur;
 * bonus: glass səthlər artıq xəritəni nümunə görə bilir).
 *
 * Pin qatları (D-027 render dili): seçim halosu → məkan yaşal dot +
 * storefront qlifi → tədbir narıncı dot + təqvim qlifi → insan tünd dot +
 * baş hərf → „mənim yerim“ dotu. Boş toxunma = seçimi buraxır.
 */
@Composable
internal fun MaplibreCanvas(
    // §4.3: kontrol düymələrinin vertical ofseti (filtr hündürlüyündən).
    controlsTop: androidx.compose.ui.unit.Dp = 170.dp,
    pins: List<MapPin>,
    myLat: Double,
    myLng: Double,
    // G.2 (D-170): dəqiqlik dairəsi (metr) + istiqamət (dərəcə); null = yox
    myAccuracyM: Float? = null,
    myBearing: Float? = null,
    selectedKey: String?,
    pendingCamera: Pair<Double, Double>?,
    // D-184: izləmə rejimi („Mənim yerim“ + jest ləğvi)
    followMe: Boolean = false,
    onUserGesture: () -> Unit = {},
    onPinTap: (MapPin) -> Unit,
    onPinDismiss: () -> Unit,
    onCameraConsumed: () -> Unit,
    onMyLocationRequest: () -> Unit,
) {
    // D-061: key(mapRetry) — „Yenidən dənə“ bütün xəritə alt-ağacını
    // (rememberMapState daxil) söküb yenidən qurur: təzə stil yükləmə cəhdi.
    var mapRetry by remember { mutableIntStateOf(0) }
    // D-197: no-label stil — keşdədirsə birbaşa Json (yükləməsiz); deyilsə
    // URI ilə başlayır, fetch bitəndə təmiz stilə keçir (ilk açılış).
    //
    // Loop 38 (sahib direktivi: „qara moda keçəndə xəritənin özü də qara
    // moda keçməlidir“): stil Q.isDark-a görə SEÇİLİR — dark keşindən /
    // dark URL-dən. Mövzu dəyişəndə LaunchedEffect(dark) yeni modun stilini
    // qoyur və key(mapRetry, dark) xəritəni tünd sxemlə YENİDƏN qurur.
    val dark = Q.isDark
    var styleJson by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(dark) {
        styleJson = if (dark) noLabelStyleCacheDark else noLabelStyleCache
        if (styleJson == null) {
            styleJson = fetchNoLabelStyle(dark = dark)
        }
    }
    val baseStyle: BaseStyle = remember(styleJson) {
        styleJson?.let { BaseStyle.Json(it) }
            ?: BaseStyle.Uri(if (dark) MAP_STYLE_URL_DARK else MAP_STYLE_URL)
    }
    key(mapRetry, dark) {
        val mapState = rememberMapState(
            baseStyle = baseStyle,
            initialCameraPosition = CameraPosition(
                center = Position(longitude = myLng, latitude = myLat),
                zoom = 13.0,
            ),
        ) {
            QoshulPinLayers(
                pins = pins,
                myLat = myLat,
                myLng = myLng,
                selectedKey = selectedKey,
                onPinTap = onPinTap,
                accuracyM = myAccuracyM,
                // V2 (Addım 8): istiqamət konusu (bələdci oxu)
                bearingDeg = myBearing,
            )
        }

        // D-061 „nə olar əgər…“: stil yüklənməsə (offline/DNS/server 503)
        // fallback kart (MapScreen-də render olunur — styleFailed state-i
        // burada izlənilir). loadState = MutableState-backed (maplibre-compose
        // 0.20 classes.jar sübutu — D-061-in düzəlişi).
        var styleFailed by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            snapshotFlow { mapState.style.loadState }
                .collect { state -> styleFailed = state is StyleLoadState.Failed }
        }

        // D-050: fokus istəyi → kameranı pinə uçur (zoom ≥ 15).
        // D-184 (Loop 3): „Mənim yerimə get“ → zoom 16 (küçə səviyyəsi,
        // master prompt §6.5: 16-17 aralığının alt həddi — pinç-zoom
        // hələ də istifadəçinin ixtiyarındadır).
        LaunchedEffect(pendingCamera) {
            val pos = pendingCamera ?: return@LaunchedEffect
            mapState.animateCamera(
                CameraUpdate(
                    center = Position(longitude = pos.first, latitude = pos.second),
                    zoom = maxOf(mapState.cameraPosition.zoom, 15.0),
                ),
                CameraAnimation.Ease.Standard,
            )
            onCameraConsumed()
        }

        // D-184: İZLƏMƏ REJİMİ — followMe=true olanda kamera hər yeni GPS
        // fix-də istifadəçini izləyir (zoom 16, küçə səviyyəsi — master
        // prompt §6.5). İstifadəçi xəritəni əl ilə hərəkət etdirsə
        // (pan/pinch/rotate) izləmə DAYANDIRILIR — kamera müdaxiləsi
        // istifadəçinin jestinə üstün gəlmir (Snapchat/Google Maps
        // davranışı). Jest aşkarlanması DƏQİQ SDK API-si ilə:
        // cameraMoveReason == Gesture (maplibre-compose 0.20 ZoomButtons
        // pariteti — heuristikası yox, SDK öz bildirir).
        if (followMe) {
            LaunchedEffect(myLat, myLng) {
                mapState.animateCamera(
                    CameraUpdate(
                        center = Position(longitude = myLng, latitude = myLat),
                        zoom = 16.0,
                    ),
                    CameraAnimation.Ease.Standard,
                )
            }
            LaunchedEffect(mapState.isCameraMoving, mapState.cameraMoveReason) {
                if (mapState.isCameraMoving &&
                    mapState.cameraMoveReason == CameraMoveReason.Gesture
                ) {
                    onUserGesture()
                }
            }
        }

        // animateCamera suspend-dir — zoom həbləri coroutine scope-da işə düşür
        val scope = rememberCoroutineScope()

        // Kanvas kökü — align() (zoom/atribusiya/fail kart) BoxScope tələb edir
        Box(Modifier.fillMaxSize()) {
        // — REAL xəritə: MapLibre vektor render (D-048) —
        // D-117: uiOptions — Texture rejimi (qara zolaq təmiri) + yüklənmə
        // rəngi; overlay = {} — SDK öz widget-ləri (loqo/atribusiya/miqyas/
        // compass) çəkmir (bax sinif KDoc). Xəritə üzərindəkilərin hamısı
        // bizim xromdur (filtr paneli, zoom/düzləşdirmə həbləri, sayğac).
        MaplibreMap(
            state = mapState,
            modifier = Modifier.fillMaxSize(),
            uiOptions = MapUiOptions {
                loadColor = Q.tileFallback
                renderMode = AndroidRenderMode.Texture
            },
            overlay = {},
            interactions = MapInteractions {
                callbacks {
                    click {
                        // heç bir qat tutmadı → seçimi burax
                        onUnhandled { onPinDismiss(); ClickResult.Pass }
                    }
                }
            },
        )

        // — kamera həbləri (D-143: +/− ləğv; düzləşdirmə üst, „mənim
        // yerim“ alt) — kamera animasiyası ilə —
        MapControls(
            top = controlsTop,
            onResetBearing = {
                scope.launch {
                    // D-117: fırlanmış/əyilmiş xəritəni şimala düzləşdir
                    // (CameraUpdate hissəvi yeniləmədir — center/zoom saxlanılır)
                    mapState.animateCamera(
                        CameraUpdate(bearing = 0.0, pitch = 0.0),
                        CameraAnimation.Ease.Standard,
                    )
                }
            },
            onMyLocation = onMyLocationRequest,
        )

        // D-061: stil yüklenmə xətası — fallback kart + təkrar cəhd
        if (styleFailed) {
            MapLoadFailedCard(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                onRetry = { mapRetry++ },
            )
        }
        } // Box (kanvas kökü)
    }
}

/**
 * Pin qatları — MapLibre stil kompozisiyası (rememberMapState content).
 *
 * Render ardıcıllığı (elan sırası): seçim halosu → məkan dot+qlif →
 * tədbir dot+qlif → insan dot+baş hərf → „mənim yerim“ dotu.
 */
@Composable
private fun QoshulPinLayers(
    pins: List<MapPin>,
    myLat: Double,
    myLng: Double,
    selectedKey: String?,
    onPinTap: (MapPin) -> Unit,
    /** G.2 (D-170): dəqiqlik radiusu (m) — null = dairə yoxdur (stale). */
    accuracyM: Float? = null,
    /** V2 (Addım 8): istiqamət (dərəcə) — null = konus yoxdur. */
    bearingDeg: Float? = null,
) {
    val pinByKey = remember(pins) { pins.associateBy { it.key() } }

    // Qat klikləri: feature „key“ xassəsindən pin tapılır
    val pinClick: FeaturesClickHandler = { feats ->
        feats.firstNotNullOfOrNull { f ->
            pinByKey[f.properties?.get("key")?.jsonPrimitive?.contentOrNull]
        }?.let(onPinTap)
        ClickResult.Consume
    }

    val venues = pins.filterIsInstance<MapPin.Venue>()
    val events = pins.filterIsInstance<MapPin.Event>()
    val people = pins.filterIsInstance<MapPin.PersonP>()
    // V2 (Addım 8): tur pinləri — Loop 30 MapPin.Tour artıq öz qatını alır
    val tours = pins.filterIsInstance<MapPin.Tour>()

    val allSource = rememberGeoJsonSource(
        remember(pins) { GeoJsonData.Features(pinFeatures(pins)) },
    )
    val venueSource = rememberGeoJsonSource(
        remember(venues) { GeoJsonData.Features(pinFeatures(venues)) },
    )
    val eventSource = rememberGeoJsonSource(
        remember(events) { GeoJsonData.Features(pinFeatures(events)) },
    )
    val peopleSource = rememberGeoJsonSource(
        remember(people) { GeoJsonData.Features(pinFeatures(people)) },
    )
    val tourSource = rememberGeoJsonSource(
        remember(tours) { GeoJsonData.Features(pinFeatures(tours)) },
    )
    val meSource = rememberGeoJsonSource(
        remember(myLat, myLng) {
            GeoJsonData.Features(
                FeatureCollection(
                    listOf(
                        Feature(
                            geometry = Point(Position(longitude = myLng, latitude = myLat)),
                            properties = null,
                        ),
                    ),
                ),
            )
        },
    )

    // — seçilmiş pinin halosu —
    if (selectedKey != null) {
        CircleLayer(
            id = "qoshul-selected-halo",
            source = allSource,
            filter = feature["key"] eq const(selectedKey),
            radius = const(24.dp),
            color = const(Q.mapPin.copy(alpha = 0.30f)),
            blur = const(0.65f),
        )
    }

    // — məkan pinləri — V2 (Addım 8): QIZILI-ZÜMRÜDÜ partnyor (gold dolgu
    // + zümrüd kontur — spec: „Gold-Emerald Premium Partner pins“) —
    if (venues.isNotEmpty()) {
        CircleLayer(
            id = "qoshul-venue-dot",
            source = venueSource,
            radius = const(17.dp),
            color = const(az.qoshul.app.core.ui.V2Brand.amber),
            strokeColor = const(az.qoshul.app.core.ui.V2Brand.emeraldDeep),
            strokeWidth = const(2.5.dp),
            onClick = pinClick,
            hitPadding = 6.dp,
        )
        SymbolLayer(
            id = "qoshul-venue-glyph",
            source = venueSource,
            iconImage = image(
                rememberVectorPainter(Icons.Filled.Storefront),
                size = DpSize(16.dp, 16.dp),
                colorFilter = ColorFilter.tint(Q.mapPin),
            ),
            iconAllowOverlap = const(true),
            iconIgnorePlacement = const(true),
            onClick = pinClick,
            hitPadding = 6.dp,
        )
    }

    // — tədbir pinləri — V2 (Addım 8): ZÜMRÜD (spec: „emerald location
    // pin“) + təqvim qlifi —
    if (events.isNotEmpty()) {
        CircleLayer(
            id = "qoshul-event-dot",
            source = eventSource,
            radius = const(17.dp),
            color = const(az.qoshul.app.core.ui.V2Brand.emerald),
            strokeColor = const(Q.mapPin),
            strokeWidth = const(2.5.dp),
            onClick = pinClick,
            hitPadding = 6.dp,
        )
        SymbolLayer(
            id = "qoshul-event-glyph",
            source = eventSource,
            iconImage = image(
                rememberVectorPainter(Icons.Filled.Event),
                size = DpSize(16.dp, 16.dp),
                colorFilter = ColorFilter.tint(Q.mapPin),
            ),
            iconAllowOverlap = const(true),
            iconIgnorePlacement = const(true),
            onClick = pinClick,
            hitPadding = 6.dp,
        )
    }

    // — insan pinləri — V2 (Addım 8): DOSTCANLI GÖY (spec: „friendly blue
    // markers for people“) + adın baş hərfi —
    if (people.isNotEmpty()) {
        CircleLayer(
            id = "qoshul-people-dot",
            source = peopleSource,
            radius = const(17.dp),
            color = const(az.qoshul.app.core.ui.V2Brand.azure),
            strokeColor = const(Q.mapPin),
            strokeWidth = const(2.5.dp),
            onClick = pinClick,
            hitPadding = 6.dp,
        )
        // V0.104.2 (0038): ONLAYN HALOSU — göy dot-un ətrafında zümrüd aypara;
        // yalnız „on“ xassəli (son 15 dəqiqədə aktiv) istifadəçilər
        CircleLayer(
            id = "qoshul-people-online",
            source = peopleSource,
            filter = feature["on"] eq const(true),
            radius = const(23.dp),
            color = const(az.qoshul.app.core.ui.V2Brand.emerald.copy(alpha = 0.30f)),
            blur = const(0.6f),
        )
        SymbolLayer(
            id = "qoshul-people-initial",
            source = peopleSource,
            textField = feature["initial"].asString(),
            textFont = const(listOf(STYLE_TEXT_FONT)),
            textSize = const(13.sp),
            textAnchor = const(SymbolAnchor.Center),
            textColor = const(Q.mapPin),
            textAllowOverlap = const(true),
            textIgnorePlacement = const(true),
            onClick = pinClick,
            hitPadding = 6.dp,
        )
    }

    // — V2 (Addım 8): TUR pinləri — NARINCI markerlər (spec: „distinct
    // amber markers for tours“) + hiking qlifi —
    if (tours.isNotEmpty()) {
        CircleLayer(
            id = "qoshul-tour-dot",
            source = tourSource,
            radius = const(17.dp),
            color = const(az.qoshul.app.core.ui.V2Brand.amberDeep),
            strokeColor = const(Q.mapPin),
            strokeWidth = const(2.5.dp),
            onClick = pinClick,
            hitPadding = 6.dp,
        )
        SymbolLayer(
            id = "qoshul-tour-glyph",
            source = tourSource,
            iconImage = image(
                rememberVectorPainter(Icons.Filled.Hiking),
                size = DpSize(16.dp, 16.dp),
                colorFilter = ColorFilter.tint(Q.mapPin),
            ),
            iconAllowOverlap = const(true),
            iconIgnorePlacement = const(true),
            onClick = pinClick,
            hitPadding = 6.dp,
        )
    }

    // — „mənin yerim“ dəqiqlik halosu (G.2, D-170): accuracyM > 0 olanda
    // dot-un arxasında yarımşəffaf dairə (radius metr → piksel təxmini:
    // zoom 13-də ~1m ≈ 0.12dp; real hesab kamera zoom-u tələb edir, amma
    // sabit təxmini göstəriş kifayətdir — dəqiqlik HİSSİ göstərilir)
    if (accuracyM != null && accuracyM > 0f) {
        CircleLayer(
            id = "qoshul-me-accuracy",
            source = meSource,
            // təxmini: hər 10 metr ≈ 8dp (zoom ~13-15 aralığı üçün)
            radius = const((8 + (accuracyM / 10f) * 8).dp),
            color = const(Q.myLocation.copy(alpha = 0.12f)),
            strokeColor = const(Q.myLocation.copy(alpha = 0.30f)),
            strokeWidth = const(1.dp),
        )
    }

    // — „mənim yerim“ (üst qat) —
    CircleLayer(
        id = "qoshul-me-dot",
        source = meSource,
        radius = const(10.dp),
        color = const(Q.myLocation),
        strokeColor = const(Q.mapPin),
        strokeWidth = const(3.dp),
    )
    // — V2 (Addım 8): İSTİQAMƏT KONUSU — istifadəçinin baxış istiqamətini
    // göstərən zümrüd bələdçi oxu (spec: „gradient direction cone showing
    // the user's current heading“; Navigation qlifi bearing ilə fırlanır) —
    if (bearingDeg != null) {
        SymbolLayer(
            id = "qoshul-me-heading",
            source = meSource,
            iconImage = image(
                rememberVectorPainter(Icons.Filled.Navigation),
                size = DpSize(26.dp, 26.dp),
                colorFilter = ColorFilter.tint(
                    az.qoshul.app.core.ui.V2Brand.emerald.copy(alpha = 0.85f),
                ),
            ),
            iconAllowOverlap = const(true),
            iconIgnorePlacement = const(true),
            iconRotate = const(bearingDeg),
            onClick = { _ -> ClickResult.Pass },
        )
    }
}
