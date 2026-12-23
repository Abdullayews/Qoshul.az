# DİAQNOSTİKA LOGU (Loop 68, v0.119.0)

Sahib direktivi (2026-12-21): *„apkda bir sistem yarat ki, proqram istifadə
olunarkən olan hər şeyin loglarını saxlasın … downloads folderində
`qoshul_logs.txt` … sonrakı turda loglar sənə verildikdə bütün problemləri
həll edə biləcək qədər data“*.

Bu sənəd loq sisteminin istifadəçiyə görünən hissəsini (fayl haradadır,
necə göndərilir), yazılanları və diaqnostikanın faylı necə oxumasını
izah edir. Kod: `android-app/app/src/main/java/az/qoshul/app/core/log/`.

---

## 1. Fayl haradadır və necə yenilənir

| Yer | Nə var | Nə vaxt yenilənir |
|---|---|---|
| **`Download/qoshul_logs.txt`** (telefonun „Qovluqlar / Files → Download“) | Sessiya başlığı + son ~2.4 MB loq | Avtomatik: tətbiq **fona keçəndə** (ən çox 30 s-də bir) və **çökmə anında** dərhal; əl ilə: Ayarlar → **„Diaqnostika logları“** |
| Tətbiqin daxili `files/logs/app.log` (+ `app.1.log`, `app.2.log`) | Tam loq, 3 fayl × 1.5 MB (dolanda ən köhnə silinir) | Fasiləsiz — hər hadisə yazılır |

**İstifadəçi üçün ən asan yol:** Ayarlar → „Diaqnostika logları“. Düymə
faylı dərhal yeniləyir və paylaşma pəncərəsini açır (WhatsApp, Telegram,
e-poçt, flash disk — hansı varsa). Fayl onsuz da Download-dadır; düymə
yalnız onu son vəziyyətə gətirir.

Android 10 və yenidə icazə lazım deyil. Android 9 və aşağıda ilk basışda
„Saxlama“ icazəti soruşulur (manifest-də `WRITE_EXTERNAL_STORAGE`,
`maxSdkVersion="28"`).

Faylın adı dəqiq `qoshul_logs.txt` qalır: yeni yazışdan əvvəl köhnə
`qoshul_logs*.txt` sətirləri MediaStore-dan silinir (yoxsa sistem
`qoshul_logs (1).txt` adı yaradırdı).

---

## 2. Nə yazılır (kateqoriyalar)

Hər sətir: `2026-12-21 14:03:05.123 +0400 [KATEQORIYA] mesaj`.
Vaxt **lokal** saat + zona ofsetidir (server loqları UTC-dir; ofset
sətirdə olduğu üçün müqayisə üçün hesab aparmaq lazım gəlmir).

| Etiket | Sahə | Nümunə |
|---|---|---|
| `LIFE` | Tətbiq/Activity həyat dövrü: açılış, ön plan/fon, konfiqurasiya, intent (deep-link) | `MainActivity start → ÖN PLANDA · yaddaş app 58/512 MB · sistemdə 3.1 GB boş · batareya 84% (batareya)` |
| `NAV` | Ekrankeçidləri: push/pop/popAll, tab keçidi | `push TourDetail(a1b2c3d4) · stack=2`, `tab → Xəritə (əvvəlki: Ana səhifə)` |
| `USER` | İstifadəçi əməliyyatı (analitika hadisələrinin güzgüsü) + „Problemi bildir“ anı | `join_event · screen=EventDetail · {"source"="button"}` |
| `AUTH` | Qeydiyyat/giriş/OTP/Google/çıxış, sessiya statusu, profil yüklənmə qərarı | `start qərarı: status=Authenticated · disk sessiyası=true · phase=SignedIn(onboarded=true)` |
| `NET` | **Hər HTTP sorğu və cavab** (metod, yol, status, müddət, sorğu/cavab gövdəsi), şəbəkə qoşuldu/kəsildi | `+ [supabase] POST …/rest/v1/rpc/join_event → 200 (142 ms) istək: {"p_event_id":"…"}` |
| `DB` | RPC-lər (funksiya adı + parametr dəsti + OK/XƏTA + müddət), offline keş yazılışı | `rpc → load_taxonomy {p_v: 3} OK (88 ms)` |
| `RT` | Realtime kanallar (yazır göstəricisi) | `typing kanalı abunə olundu: chat:…` |
| `SYS` | Sistem hadisələri: yaddaş təzyiqi (trimMemory), yeniləmə yoxlaması, crash report göndərişi | `yeniləmə yoxlaması: son buraxılış v0.119.0 · lokal 0.119.0 · yeniləmə yoxdur` |
| `SDK` | supabase-kitabxanasının öz loqları (sessiya yüklənməsi, token yenilənməsi, Realtime qoşulma) | `supabase:d Auth · SessionManager: loading session from storage` |
| `PERF` | Performans ölçmələri (əlavə olunacaq) | — |
| `ERR` | Xəta (qısa stack) + çökmə bloku | `Safety · gemini-chat — java.net.SocketTimeoutException: …` |
| `JNI` | Rust nüvə kitabxanasının yüklənməsi | `libqoshul_jni.so yükləndi (System.loadLibrary)` |

### Sessiya başlığı (hər açılışda bir dəfə)

```
======= QOSHUL SESSİYA #12 ===========
başlanğıc : 2026-12-21 14:02:58.100 +0400
app       : 0.119.0 (131) debug=false · az.qoshul.app
android   : 15 (API 35) · qurğusu: Xiaomi 2312DRA50G […
ekran     : 393×873dp @ 440dpi · font=1.0 · işıqlı rejim
dil       : az · saat zonası: Asia/Baku
yaddaş    : app 41/512 MB · sistemdə 3.4 GB boş
batareya  : 84% (batareya)
disk      : 47 GB boş
quraşdırma: 2026-12-18 09:12 · son yenilənmə 2026-12-21 13:40
əvvəlki sessiya: ANORMAL bitib (ön planda ikən — çökmə və ya sistem tərəfindən bağlanma)
analitika sessiyası: 3f9c1a7b2d4e5f60
==============================================
```

`əvvəlki sessiya` sətri çökmə diaqnostikasının açarıdır: `ANORMAL` =
istifadəçi tətbiqi normal bağlamadan proses bitib (çökmə, ANR, sistem
tərəfindən sonlandırma). `təmiz` = istifadəçi fon vəziyyətində idi.

### Çökmə bloku

Çökmə anında fayla tam stack trace + yaddaş/batareya + **son 120 loq
sətri** yazılır və fayl dərhal Download-a güzgülənir (istifadəçi
tətbiqi yenidən açmasa belə çökmə faylda qalır):

```
======= ÇÖKMƏ (uncaught) =====
thread: main (id 2)
java.lang.NullPointerException: …
    at az.qoshul.app.features.…(…)
    …
-- son 120 loq sətri (çökmədən əvvəl) --
…
```

---

## 3. Məxfilik: STRUKTUR YAZILIR, MƏZMUN YOX

Loq istifadəçinin Download qovluğunda adi mətn faylıdır və sahibə
mesajla göndərilir. Ona görə hər sətir fayla düşməzdən əvvəl
`LogRedactor`-dan keçir (vahid nöqtə — çağıran kod nə yazarsa yazsın):

| Nə maskalanır | Necə görünür |
|---|---|
| Şifrə, OTP, PIN, token, API açarı, authorization (`"password":"x"`, `otp=…`, `access_token=…`) | `***` |
| `Bearer …` / `Basic …` | `***` |
| JWT (açarsız qalıb belə) | `[jwt]` |
| Supabase / Google / OpenAI / GitHub açar formatları | `[sb-key]`, `[google-key]`, `[sk-key]`, `[gh-token]` |
| Söhbət mətni, AI sualı, bio, şəkil yazısı (`text`, `content`, `query`, `last_message`…) | `[text 42]` (yalnız simvol sayı) |
| E-poçt | `e***@gmail.com` (ilk simvol + domen) |

**Loqa yazılmır:** HTTP header-ləri (Authorization, apikey), şəkil/audio
gövdələri (yalnız ölçü), Realtime mesaj payload-ları (typing broadcast),
başqa istifadəçilərin şəxsi mətni.

**Loqa yazılır (diaqnostika üçün lazım olan strukturlar):** sorğunun
metodu/yolu/statusu/müddəti, RPC adı və parametr **açarları**, server
xəta mesajları (`message`, `code`, `hint` — PGRST kodları diaqnoz üçün
vacibdir), ekran adları, istifadəçi/obyekt identifikatorları.

Testlər: `app/src/test/java/az/qoshul/app/core/log/LogRedactorTest.kt`.

---

## 4. HTTP sətiri necə oxunur

Hər sorğu iki sətir yaradır (sorğu + cavab), xətada bir:

```
+ [supabase] POST https://….supabase.co/rest/v1/rpc/join_event → 200 (142 ms) istək: {"p_event_id":"7f3a…"}
→ [supabase] 200 POST join_event cavab: {"ok":true}
- [m4] GET https://…/m4/config — XƏTA: HttpRequestTimeoutException: … (20001 ms)
```

- `[etag]` hansı klientdir: `supabase` (PostgREST/Auth/Realtime), `m4`
  (mikroservis: /m4/config, /m4/crash), `gemini` (POST /ai/chat),
  `update` (GitHub latest), `crash-report`.
- `→ 200 (142 ms)` — status və tam müddət (şəbəkə + server).
- `istək:` sorğu gövdəsinin ilk 300 simvolu (maskalı), `cavab:` cavabın ilk
  1200 simvolu (yalnız JSON/mətn; 4 KB-dan böyük/ikili gövdə oxunmur).

Təkrarlanan sətirlər (eyni sorğu 40-dan çox dəfə 15 s içində)
yazılmır; pəncərə bitəndə sayı göstərilir: `[+37 oxşar]`.

---

## 5. Nə vaxt hansı sətirə baxmaq (diaqnostika resepti)

| Şikayət | Axtarılan |
|---|---|
| „Giriş etmək olmur“ | `[AUTH]` — `start qərarı`, `giriş UĞURSUZ`, `sessiya statusu → NotAuthenticated`; `[NET]` auth sorğularının statusu |
| „Ana menyu yox, onboarding açılır“ | `[AUTH] profil yükləndi · onboarded=…` və `start qərarı … phase=` sətirləri |
| „Səhifə boş qalır / dönmə dayanır“ | `[NET]`-də həmin RPC/table sorğusu və statusu; `[DB] rpc → … XƏTA`; `[SYS] trimMemory` |
| „Tətbiq bağlanır (çökmə)“ | `ÇÖKMƏ` bloku + `əvvəlki sessiya: ANORMAL`; blokdan əvvəlki son 20-30 sətir |
| „Şəbəkə var, amma yüklənmir“ | `[NET] şəbəkə QOŞULDU/KƏSİLDİ` (transport, `doğrulanıb`), sonra timeout/xəta sətirləri |
| „Yazır… göstəricisi işləmir“ | `[RT] typing kanalı abunə olundu/olunmadı` |
| „Kupon/XP düzgün deyil“ | `[USER]` hadisələri + `[NET]`-də həmin RPC-yə gedən parametr açarları və cavab statusu |
| „Tətbiq yavaşdır“ | `LIFE … start → ÖN PLANDA` yaddaş sətri, `SYS trimMemory`, `[NET]` müddətləri |

Faylı göndərəndə izahat yazın: nə etdiniz, nə gözləyirdiniz, nə oldu —
loqdakı vaxtla (`14:03:05`) izahatdakı anı birləşdirmək diaqnozu
sürətləndirir.

---

## 6. Məhdudiyyətlər

- Loq **yalnız tətbiqin öz prosesində** baş verənləri saxlayır. Sistem
  səviyyəli hadisələr (Android-in tətbiqi yaddaşa görə bağlaması) yalnız
  nəticə ilə görünür: növbəti açılışda `əvvəlki sessiya: ANORMAL`.
- Çökmə `installCrashHandler`-dən əvvəl baş veribsə (Application.onCreate-in
  ilk sətirinə qədər — prinsipcə mümkün deyil, amma nəzəri hal) bloku
  faylda olmur.
- Android 9 və aşağı: istifadəçi saxlama icazəsini verməsə, fayl
  Download-a yazıla bilməz; daxili `files/logs/app.log` onsuz da
  yenilənir.
- iOS hələ ki yoxdur (yalnız Android APK).
- `PERF` kateqoriyası ayrılıb, amma bu versiyada ölçmə nöqtələri
  qoşulmayıb.

---

## 7. Tərtibatçı üçün

- API: `AppLog.nav("…")`, `AppLog.auth("…")`, `AppLog.err("başlıq", e)`,
  `AppLog.user("əməliyyat", "detal")` — istənilən thread, heç vaxt
  bloklamır və exception atmır. Başlamadan əvvəl (JVM testləri) bütün
  çağırışlar səssiz no-op-dur.
- HTTP klientinə qoşulma: `HttpClient(CIO) { appNetLog("etag") }`.
- `AppLog.init(application)` `Application.onCreate`-in **ilk sətridir**.
- Rate-limit: `NET`/`SDK`/`RT` üçün imza üzrə 40 sətir / 15 s.
- Testlər: `app/src/test/java/az/qoshul/app/core/log/` — maskalayıcı,
  format, fayl yazıcısı (rotasiya, kəsilmə, eksport sırası), limit.
