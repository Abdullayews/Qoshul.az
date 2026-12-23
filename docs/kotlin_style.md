# Kotlin yazma stili — Now in Android (NIA) əsasında

Mənbə: `github.com/android/nowinandroid` (Google-un açıq kodlu nümunə tətbiqi).
Bu sənəd bizim Kotlin stilini NIA ilə eyniləşdirir. Yeni kodlar BURAYA uyğun yazılır.

## 1. Adlandırma
- Ekran state-i: həmişə `XxxUiState` suffiksi (yalnız `State` yox).
- ViewModel: `XxxViewModel`; use-case: `GetXxxUseCase` + `operator fun invoke`.
- Repository: interfeys `XxxRepository`, impl strategiya adlanır (`OfflineFirstXxxRepository`), `internal`; fake: `FakeXxxRepository`.
- Composable funksiyalar: isim CamelCase (`ProfileScreen`, `WalletPanel`).
- Public ViewModel state: `val feedState: StateFlow<...>`; konstantlar: `SYNC_BATCH_SIZE = 40`.
- Callback-lər: `onXxxClick`, `onXxxChanged`, `saveXxx`.

## 2. Faylar / qatlar
- Üç qat: data → domain → UI; data qatının yeganə public API-si repository-dir.
- Bir sinif = bir fayl, fayl sinifin adını daşıyır.
- Hər modulda DI `di/` paketində (`DataModule`, `NetworkModule`).

## 3. State hoisting & dəyişməzlik
- State: `sealed interface` + `data object`/`data class` variantları (`Loading`, `LoadFailed`, `Success`) — bool-yalnız-state YOX.
- State sinifləri dəyişməzdir (yalnız `val`, trailing comma).
- Cold flow → `StateFlow`: `stateIn(scope = viewModelScope, started = SharingStarted.WhileSubscribed(5_000), initialValue = ...)`.
- İki-composable nümunə: stateful wrapper (ViewModel toplayır) + `internal` stateless overload (yalnız state + lambda-lar).

## 4. Compose qaydaları
- `Modifier` birinci OPSİONAL parametrdır: `fun WalletPanel(state: ..., modifier: Modifier = Modifier)`.
- Preview-lər eyni faylın SONUNDA, göstərilən state adı ilə (`ProfileScreenLoading`).
- LazyList bölmələri scope-un extension-funksiyasıdır: `private fun LazyListScope.walletSection(...)`.
- Hər item üçün `contentType` və stabil `key`.

## 5. Korutinlər / Flow
- Oxuma: `Flow` (stream), snapshot YOX. Yazma: `suspend fun` → `Unit`/`Boolean`.
- Dispatcher-lər injeksiya olunur (`@Dispatcher(IO)`), heç vaxt hardcode `Dispatchers.IO` modul daxilində birbaşa YOX (test edilə bilsin).
- ViewModel hadisələri düz metodlardır (`viewModelScope.launch`), SharedFlow event kanalı YOX.

## 6. Sənədləşmə
- KDoc qısadır (1–3 cümlə), hər public API-da; `[Bracketed]` çarpaz-istınadlar.
- `//` şərhləri NİYƏni izah edir, nə etdiyini YOX.

## 7. Format
- Trailing comma məcburidir (çoxsətirli deklarasiyalarda).
- Wildcard import YOX; import sırası: `android` → `androidx` → `com` → `kotlin` → `kotlinx` → `org`.
- Çoxsətirli çağırışlarda adlı arqumentlər (`scope =`, `enabled =`).

## 8. Testlər
- Mock kitabxanası YOX — eyni interfeysi realizə edən FAKE-lər.
- Test adları cümlədir: `stateIsInitiallyLoading()`, `badgeIsGrantedAfterCheckIn()`.
- Korutin testləri: `= runTest { ... }`.

## 9. Xəta / offline-first
- Data qatı tək həqiqət mənbəyidir; UI lokal keşdən oxuyur, şəbəkə yalnız keşi sinxronlaşdırır.
- UI xətaları `UiState` variantları kimi render olunur (exhaustive `when`).

## 10. DI
- Constructor injection hər yerdə; field injection YOX.
- `@Binds` interfeys→impl; `@Provides @Singleton` üçüncü tərəf asılılıqlara.

## Bu repoda tətbiq
- Yeni fayllar bu stilə uyğundur: `RemoteContent.kt`, `TaxonomyRemote.kt`, `ServerTruth.kt`.
- Köhnə böyük fayllar (AppEngine.kt) tədricən bölünəcək — hər düzəlişdə toxunulan hissə stili mənbəyə çəkilir.
