# QOSHUL V2.0 — Tam Ekosistem Master Spec (Vibe-Coding Bələdçisi)

> **QOSHUL PLATFORMASI • GENİŞLƏNDİRİLMİŞ MƏHSUL MEMARLIĞI VƏ VIBE-CODING BƏLƏDÇİSİ (V2.0)**
>
> Bu sənəd Qoshul tətbiqinin dərin UX auditini, 6 yeni vitrin və sosial funksiyanı, 5 kritik texniki xətanın həllini, Qoshul-un 4 əsas üstünlüyünün gücləndirilməsini, "Şip-Şak" (1x tək səfərlik anlıq foto + 24 saatlıq qeydlər) mexanikasını, Partnyor Məkanlar (B2B), Tur Şirkətləri, İstifadəçi Paylaşımları (Feed) və "boş ekran" problemini tam aradan qaldıran Onboarding + Seed strategiyasını əhatə edir.
>
> | Platforma | Reliz Səviyyəsi | Maskot İdentikliyi | İcra Paketi |
> |---|---|---|---|
> | Qoshul (Hiper-lokal Sosial, Tədbir & Tur Ekosistemi) | V2.0 Genişləndirilmiş Reliz (B2C + B2B + Ephemeral Social) | Yaşıl Kəşfiyyatçı & Narıncı Səyyah (3D Cücə Dueti) | 8 Addımlı Sıfır-Xəta Vibe-Coding Master Promptu |
>
> Mənbə: `Qoshul_V2_Tam_Ekosistem_Texniki_Analiz_ve_Master_Prompt-v2.docx` (məhsul sahibi tərəfindən təqdim edilib, 2026-12-10).

## VIBE-CODING AI ALƏTLƏRİ ÜÇÜN 0-XƏTA İCRA PRİNSİPİ

1. **Kənar Platforma Adları Təmizlənib:** Sənədin və promptların içində heç bir xarici/rəqib tətbiq adı yoxdur. AI agenti yalnız Qoshul-un öz brend dilini (Zümrüdü-yaşıl `#059669` + İsti narıncı `#F59E0B`), öz maskotlarını və öz verilənlər bazası strukturunu oxuyur.
2. **8 Ardıcıl Mərhələ (Addım 1 → Addım 8):** Hər bir addım kiçik, atomik və bir-birinin üzərinə qurulan mühəndislik tapşırığıdır. Bu yanaşma AI-ın mövcud autentifikasiya, xəritə və ya verilənlər bazası əlaqələrini sındırmasının qarşısını 100% alır.
3. **Özünü-Yoxlama Kilidi:** Hər promptun sonunda "VERIFICATION & ZERO-ERROR CHECKLIST" var — AI hər addımdan sonra kompilyator, UI overflow və məlumat axını yoxlaması aparır.

---

## BÖLMƏ 01 — QOSHUL V1 → V2 TAM TEXNİKİ AUDİTİ: 6 YENİ FUNKSİYA, 5 KRİTİK BUG HƏLLİ VƏ 4 ƏSAS ÜSTÜNLÜK

Tətbiqin həm ilk təəssürat və sosial canlılıq qatının yüksəldilməsi, həm də mövcud texniki maneələrin sıfırlanması.

### 1.1. Qoshul-a Əlavə Edilməli 6 Güclü Vitrin və Sosial UX Funksiyası

Qoshul-un arxasındakı ekosistem məntiqi (AI ilə tədbir yaratma, Qoshul Coin iqtisadiyyatı, MBTI xarakter uyğunluğu, B2B biznes qeydiyyatı) son dərəcə dərindir. İstifadəçidə ilk saniyədən güclü vizual təəssürat və yüksək qoşulma (conversion) yaratmaq üçün aşağıdakı 6 konkret UX funksiyası tətbiqə inteqrasiya olunur:

| # | Yeni UX Funksiyası | Texniki və Vizual Təsvir (Qoshul V2.0 Standartı) |
|---|---|---|
| 01 | **Tədbir Səhifəsində Video Karusel + 3-lü Sürətli Məlumat Kartı** | • Tədbir detal səhifəsinin yuxarısında sürüşdürülən (swipeable) media karuseli yerləşir: həm yüksək keyfiyyətli fotolar, həm də avtomatik/kliklə oynadılan qısa video önizləməsi (inline short video player).<br>• Medianın dərhal altında 3 yan-yana sürətli məlumat kartı göstərilir: **[Müddət: məs. 2 saat] \| [Tarix & Saat: məs. 26 Dekabr, 19:00] \| [Qiymət: məs. 25 ₼ və ya Ödənişsiz]**.<br>• "Birlikdə yeni plan quraq" (tədbir yaratma) pəncərəsinə şəkil və qısa video yükləmə modulu əlavə olunur ki, təşkilatçılar bu vitrini özləri doldura bilsinlər. |
| 02 | **Ünvan Kopyalama + Daxili Mini-Xəritə + Yapışqan (Sticky) Alt Panel** | • Tədbir səhifəsində məkan ünvanının sağında 1-toxunuşla "Ünvanı kopyala" ikonu yerləşir (basıldıqda "Ünvan kopyalandı!" bildirişi çıxır).<br>• Ünvanın dərhal altında pin qoyulmuş daxili mini-xəritə görünür (toxunduqda tam xəritəyə və ya naviqasiya tətbiqinə yönləndirir).<br>• Ekranın ən altında skroll zamanı itməyən sabit yapışqan (Sticky) panel dayanır: geniş zümrüdü "Qoşulmaq üçün sorğu göndər" düyməsi + Paylaş (Share) + Repost + Yadda saxla (Favorit/Ürək). |
| 03 | **Tədbirlər Bölməsində 7 Günlük Üfüqi Tarix Lenti & Sürətli Açarlar** | • İstifadəçi ağır təqvim menyusunu açmadan ekranın ən yuxarısında 7 günlük üfüqi sürətli keçid zolağı ("B.e 10 – B. 16") görür — bir toxunuşla həmin günün tədbirlərini süzür.<br>• Tarix lentinin altında bir-toxunuşlu filtr açarları (Toggle Pills) yerləşir: "Yaxınlıqda", "Partnyor Məkan", "Ödənişsiz", "Turlar & Ekskursiyalar" və "Kateqoriyalar". İstifadəçi "bu axşam nə var?" sualına 1 saniyədə cavab tapır. |
| 04 | **Söhbətlər (Chats) Bölməsində Mascot Bələdçi Botu + Şəhər İcması Çatı** | • Söhbətlər bölməsi heç vaxt boş açılmır: ən yuxarıda tac/rəsmi nişanlı "Qoshul Bələdçi" botu (Yaşıl Kəşfiyyatçı & Narıncı Səyyah maskot ikonu ilə) salamlama mesajı, Coin qazanma qaydaları və yaxın tədbir tövsiyələri ilə sabit dayanır.<br>• İstifadəçinin şəhərinə uyğun avtomatik "Şəhər İcması Çatı" (məs: "Xankəndi İcması", "Bakı İcması", "Gəncə İcması", "Sumqayıt İcması") siyahıda hazır görünür.<br>• Tanış olmayan istifadəçilərdən gələn ilk salam və tədbir sorğuları üçün "Mesaj İstəkləri (Requests)" ayrı tabda saxlanılır. |
| 05 | **Xəritədə Canlı Görünürlük Açarları və İstiqamət Konusu** | • Xəritədə istifadəçinin mavi mövqe nöqtəsinin baxdığı istiqaməti göstərən şəffaf mavi konus (heading cone) əlavə olunur.<br>• Ayarlar menyusunun içində gizlənmiş "Məsafəmi göstər (~2 km)" seçimi birbaşa Xəritə ekranının aşağısına çıxarılır: "Hamını gör / Yalnız onlayn" keçidi və "Məni hamıya göstər" canlı gizlilik açarı birbaşa xəritənin üzərində idarə olunur. |
| 06 | **Profil Şəkli Üzərində Məqsəd Nişanı və İştirakçı Avatarları** | • İstifadəçinin profil şəklinin yuxarı hissəsində rəngli "Məqsəd Nişanı" (Intent Badge) görünür: məs. "Dostluq üçün buradayam", "Tədbir axtarıram", "Səyahət yoldaşı axtarıram".<br>• Hər tədbir kartında canlı yer sayğacı ("7/26 yer") + qoşulmuş iştirakçıların dairəvi avatarları ("+3") göstərilir — insanlar boş elana yox, real simaların qoşulduğu tədbirə yazılırlar. |

### 1.2. Mövcud Versiyada Aşkarlanan 5 Kritik Texniki Boşluğun Dərhal Həlli

| Aşkarlanan Texniki Problem | Kök Səbəb | V2.0 Qəti Mühəndislik Həlli |
|---|---|---|
| 1. Açılışda 2.5 san. ağ ekran | İlkin məlumatlar yüklənərkən brend ekranı göstərilmir. | Zümrüdü-yaşıl fon üzərində Yaşıl Kəşfiyyatçı & Narıncı Səyyah maskotları + "Bir salamla başla!" animasiyalı Splash Screen; data arxa planda asinxron yüklənir. |
| 2. Ana Ekranda Öz-Özünə Uyğunlaşma (Self-Match) | Tövsiyə sorğusunda cari istifadəçinin ID-si çıxarılmayıb. | Həm server sorğusunda, həm də UI səviyyəsində mütləq `user.id !== currentUser.id` və gizli/bloklanmış hesabların filtrasiyası. |
| 3. "Boş Ekran" (Cold-Start) effekti (Ana Menyu, Tədbirlər, Xəritə) | 10 km radiusda tədbir/məkan olmadıqda "0 nəticə" göstərilir. | Radiusda nəticə 0 olarsa, avtomatik fallback: "Bütün Azərbaycan üzrə Populyar Tədbirlər", "Keçmiş Uğurlu Görüşlər (Past Events)" arxivi və "İlk Planı Sən Yarat" kartı. |
| 4. "Birlikdə yeni plan quraq" Modalında Kəsilmiş Alt Düymə | Sabit hündürlüklü modalda klaviatura açıldıqda alt sahələr sıxılır. | 92vh hündürlüklü sürüşdürülən Bottom-Sheet modal, klaviatura uyğunlaşması (SafeArea) və ekranın altında daimi sabit (sticky) "Planı Paylaş" düyməsi. |
| 5. Profildə 25+ Açıq Maraq Teqi və Boy/Çəki Sahələri | Bütün teqlər açıq göstərilir və vacib blokları aşağı itələyir. | Maksimum 6 maraq teqi + "+N daha" açılan düyməsi. Boy/Çəki əsas vitrindən çıxarılır; yerinə Bio və Sosial şəbəkə linkləri gəlir. 16Personalities, Qoshul Coin və Tədbirlərim yuxarı qaldırılır. |

### 1.3. Qoshul-un Qorunmalı və Daha da Gücləndirilməli 4 Əsas Üstünlüyü

1. **"Tədbiri AI ilə doldur" Funksiyası:** İstifadəçinin yazdığı bircə qısa cümlədən avtomatik başlıq, ətraflı təsvir, kateqoriya, uyğun teqlər və tövsiyə olunan müddət/qiymət çıxaran AI köməkçisi (indi həm adi tədbirlər, həm də turlar/ekskursiyalar üçün işləyəcək).
2. **Qoshul Coin + Tapşırıqlar (Novice, Daily, Advanced) + Real Endirim Kuponları:** Gündəlik giriş seriyası, tapşırıq sistemləri və toplanan Qoshul Coin-lərin partnyor məkanlarda QR kodla real endirim kuponlarına çevrilməsi istifadəçini tətbiqə bağlayan əsas iqtisadi mexanizmdir.
3. **16Personalities (MBTI) Xarakter Uyğunluğu:** Sadəcə ortaq hobbi deyil, psixoloji xarakter uyğunluğu faizinin (məs: 50%, 82%) və qısa uyğunluq izahının göstərilməsi Qoshul-u sıradan elan tətbiqindən fərqləndirir.
4. **Tətbiqdaxili B2B Qeydiyyat ("Şirkət hesabına keç" / "Tur şirkəti kimi keç"):** Restoran, kafe, otel, əyləncə mərkəzi və tur şirkətlərinin tutum, iş saatı, xüsusiyyətlər (Wi-Fi, terras, canlı musiqi, stolüstü oyunlar) və xəritə pini ilə birbaşa tətbiqdən müraciət edib partnyor vitrini yaratması hazır B2B infrastrukturudur.

---

## BÖLMƏ 02 — "ŞİP-ŞAK" (1X TƏK SƏFƏRLİK ANLIQ FOTO) VƏ 24 SAATLIQ QEYDLƏR SİSTEMİNİN TAM MEMARLIĞI

Tədbirlərdən canlı, gülməli və səmimi anların yalnız qarşılıqlı dostlar arasında tək səfərlik paylaşılması.

Planlaşdırılmış rəsmi postlardan fərqli olaraq, tədbir zamanı və ya gün ərzində dostların bir-birinə göndərdiyi anlıq, gülməli və filtrsiz fotolar tətbiqdə gündəlik aktivliyi kəskin artırır. Qoshul-da bu mexanika Söhbətlər (Chats) ekranının ən yuxarısında yerləşən "Şip-Şak & Qeydlər Zolağı" üzərindən işləyir.

### 2.1. UI Komponentləri və İstifadəçi Axını (Step-by-Step UX)

1. **Söhbətlər Ekranının Yuxarı Zolağı:** Axtarış (Search) çubuğunun dərhal altında, "Əsas / İstəklər / Qruplar" tablarının isə yuxarısında üfüqi sürüşdürülən (horizontal scroll) dairəvi avatar lenti yerləşir.
2. **Öz Kartın ("Sənin Qeydin & Şip-Şak"):** Birinci dairədə cari istifadəçinin avatarı görünür. Avatarın yuxarısında bulud formalı 24 saatlıq qeyd balonu (maks. 60 simvol — məs: "Bu axşam Bulvarda çay içən var? ☕"), avatarın sağ-aşağı küncündə isə zümrüdü-yaşıl Kamera ikonu ("Şip-Şak çək") yerləşir.
3. **Dostların Şip-Şak Halqaları və "1x" Nişanı:** Dostların avatarlarının üzərində onların 24 saatlıq qeydləri görünür. Dost yeni "Şip-Şak" anlıq fotosu paylaşdıqda, avatarının ətrafında canlı zümrüdü-narıncı gradient halqa yanır, içində bulanıq (Gaussian blur) önizləmə və "1x" nişanı göstərilir.
4. **Canlı Kamera Kilidi (Saxta Qalereya Şəkillərinə Yox):** Kamera ikonuna toxunduqda tam ekran (9:16) tətbiqdaxili canlı kamera açılır (ön/arxa kamera çevirmə, flaş, çəkiliş düyməsi). Çəkilişdən sonra foto üzərinə qısa mətn stiker, aktiv tədbir və ya partnyor məkan teqi əlavə etmək, auditoriyanı seçmək ("Bütün Dostlarım" və ya "Yalnız Seçilmiş Dostlar") və "Şip-Şak Paylaş" düyməsinə basmaq mümkündür.
5. **Tək Səfərlik Baxış (1x View-Once) və Anti-Screenshot Qoruması:** Dost "Şip-Şak" dairəsinə toxunduqda tam ekran görüntü 6 saniyəlik yuxarı irəliləyiş xətti ilə açılır. Açıldığı saniyə backend-də `viewed_by` siyahısına yazılır — ekran bağlandıqdan sonra halqa boz rəngə çevrilir və həmin foto bir daha açılmır. Baxış zamanı ekran görüntüsü (screenshot) və ya tab dəyişikliyi aşkarlanarsa, görüntü dərhal gizlədilir və paylaşan istifadəçiyə sistem bildirişi göndərilir.
6. **Sürətli Emoji Reaksiyaları və Birbaşa Çat Cavabı:** Şip-Şak ekranının aşağısında 6 sürətli emoji (😂, 🔥, ❤️, 😍, 👏, 😮) və "Cavab yaz..." sahəsi var; göndərilən reaksiya və ya mesaj birbaşa həmin dostla olan şəxsi söhbətə düşür. Günün ilk Şip-Şak paylaşımı istifadəçiyə avtomatik +15 Qoshul Coin qazandırır.

### 2.2. Verilənlər Bazası Sxemi (user_notes & ship_shak_snaps)

| Kolleksiya | Sahə (Field) | Tip | Təsvir və Məxfilik Qaydası |
|---|---|---|---|
| `user_notes` | `user_id / user_name / avatar` | string | Qeydi paylaşan istifadəçinin profil məlumatları (hər user üçün 1 aktiv qeyd). |
| `user_notes` | `text` | string (max 60) | 24 saatlıq qısa status mətni və ya əhval-ruhiyyə qeydi. |
| `user_notes` | `audience / expires_at` | enum / timestamp | "friends" və ya "close_friends"; created_at + 24 saat sonra avtomatik silinir. |
| `ship_shak_snaps` | `snap_id / sender_id` | uuid / string | Anlıq fotonun unikal ID-si və müəllif ID-si. |
| `ship_shak_snaps` | `media_url / caption` | string | Müvəqqəti imzalı storage linki + foto üzərindəki qısa yazı (maks. 80 simvol). |
| `ship_shak_snaps` | `linked_event_id / venue_id` | string (nullable) | Foto hansı tədbirdən və ya partnyor məkandan çəkilibsə onun keçidi. |
| `ship_shak_snaps` | `allowed_viewers[]` | array&lt;string&gt; | Yalnız qarşılıqlı dostların və ya seçilmiş yaxın dostların ID siyahısı. |
| `ship_shak_snaps` | `viewed_by[]` | array&lt;object&gt; | `{user_id, viewed_at}` — buraya düşən istifadəçi bir daha aça bilməz. |
| `ship_shak_snaps` | `expires_at` | timestamp | Maksimum 24 saat (bütün dostlar baxdıqda daha tez təmizlənir). |

---

## BÖLMƏ 03 — GENİŞMİQYASLI EKOSİSTEM: PARTNYOR MƏKANLAR, TUR ŞİRKƏTLƏRİ VƏ İSTİFADƏÇİ PAYLAŞIMLARI

B2B biznes sahibləri, turizm təşkilatçıları və şəhər sakinlərini eyni rəqəmsal dövriyyədə birləşdirən sistem.

### 3.1. Partnyor Məkanlar Sistemi (Restoran, Kafe, Otel, Əyləncə Mərkəzləri, Coworking)

- **Tətbiqdaxili Biznes Qeydiyyatı ("Partnyor Məkan Kimi Qoşul"):** Biznes sahibi tətbiqdən çıxmadan müraciət göndərir: Məkan adı, kateqoriya (Restoran, Kafe, Otel, Əyləncə Mərkəzi, Coworking), xəritə üzərində dəqiq pin seçimi, iş saatları, orta hesab kateqoriyası, ümumi tutum, xüsusiyyətlər (Wi-Fi, Terras, Canlı Musiqi, Stolüstü Oyunlar, Ailəvi, Parkinq) və 3–6 məkan fotosu.
- **Partnyor Profil Vitrini və Qoshul Coin Kuponları:** Təsdiqlənmiş partnyor məkanların səhifəsində foto karusel, Qızılı-Zümrüdü "Qoshul Partnyor" nişanı, ünvan (1-klik kopyalama + mini-xəritə), məkanda keçiriləcək tədbirlər və "Qoshul İstifadəçilərinə Özəl Endirim Kuponları" yer alır. İstifadəçilər Qoshul Coin xərcləyərək tətbiqdaxili QR endirim bileti yaradırlar.
- **Ana Ekran və Xəritə İnteqrasiyası:** Partnyor məkanlar Ana Ekranda "Seçilmiş Partnyor Məkanlar" üfüqi karuselində ön sırada çıxır və xəritədə xüsusi Qızılı-Zümrüdü tac/ulduz pini ilə seçilir.

### 3.2. Tur Şirkətləri və İcma Ekskursiyaları Modulu

- **İkili Səyahət Ekosistemi:** Həm rəsmi "Tur Şirkətləri" (peşəkar turlar), həm də adi istifadəçilərin yaratdığı "Öz Ekskursiyanı Qur" (icma səfərləri) vahid, yüksək vizual standartlı kartlarla təqdim olunur.
- **Tur Kartı və Detal Səhifəsi:** Marşrut xətti etiketi (məs: "Bakı → Şəki → Qax"), müddət ("2 gün / 1 gecə"), çıxış tarixi və saatı, qiymət ("89 ₼" və ya "Ödənişsiz"), daxil olan xidmətlər (Nəqliyyat, Bələdçi, Səhər yeməyi, Fotoçəkiliş), canlı yer sayğacı ("14/20 yer") + iştirakçı avatarları və "Tura Qoşul" CTA düyməsi.
- **Avtomatik Tur Qrup Çatı:** İstifadəçi tura qoşulduğu an avtomatik olaraq həmin turun "Səyahət Qrup Çatı"na daxil edilir.

### 3.3. İstifadəçi Paylaşımları (Community Social Feed — Posts & Replies)

- **Canlı Sosial Lent:** İstifadəçilər tədbirlərdən sonrakı fotolarını, səyahət təəssüratlarını, məkan tövsiyələrini və anlıq çağırışlarını ("Bu axşam 2 nəfər stolüstü oyuna axtarılır") paylaşa bilirlər.
- **Post Kartı Strukturu:** Müəllif avatarı + adı + MBTI tipi + vaxt nişanı; paylaşım mətni; 1–4 şəkillik grid/karusel; əgər post bir tədbirə və ya partnyor məkana bağlanıbsa, altında kliklənə bilən "Əlaqəli Tədbir / Partnyor Məkan" etiketi; aşağıda Bəyənmə (Like), Şərh (Comment), Repost və Yadda saxla (Bookmark) düymələri.
- **Profil Tablarının Tam İşləməsi:** Hər istifadəçinin profilində aşağıda 3 tab aktiv işləyir: "Görüşlər" (İştirak etdiyi / Təşkil etdiyi / Keçmiş), "Paylaşımlar" (Posts) və "Cavablar" (Replies).

---

## BÖLMƏ 04 — YENİ İSTİFADƏÇİLƏR ÜÇÜN ONBOARDING AKIŞI VƏ SEED KONTENT STRATEGİYASI

Yeni istifadəçinin 30 saniyədə aktiv mühitə düşməsi və heç vaxt "0 nəticə" görməməsi.

Yeni sosial və tədbir platformalarının ən böyük düşməni "Cold-Start" (boş ekran) effektidir. İstifadəçi tətbiqi yükləyib içəri girdikdə boş xəritə və ya "0 tədbir" yazısı görürsə, dərhal silir. Bunun qarşısını almaq üçün Qoshul V2.0-da 4 pilləli Onboarding və Ağıllı Seed Kontent arxitekturası tətbiq edilir:

| Mərhələ | İstifadəçi Təcrübəsi (Onboarding & Seed Mexanikası) | Məqsəd və Məhsul Nəticəsi |
|---|---|---|
| **Addım A: 30 Saniyəlik Məqsəd & Şəhər Seçimi** | Qeydiyyatdan dərhal sonra 3 sürətli kart açılır: 1) Şəhərini seç (Bakı, Xankəndi, Gəncə, Sumqayıt, Şəki, Lənkəran və s.). 2) Hazırkı məqsədini seç (Profil şəklinin üzərindəki Məqsəd Nişanı olur): "Dostluq üçün buradayam", "Tədbirlərə qoşulmaq istəyirəm", "Səyahət yoldaşı axtarıram". 3) Ən azı 3 maraq sahəsi seç (+50 Qoshul Coin xoşgəldin bonusu). | Profil ilk dəqiqədən dolu görünür və şəhər icma çatına avtomatik qoşulma təmin edilir. |
| **Addım B: Avtomatik Şəhər İcması & Maskot Salamı** | İstifadəçi Ana Ekrana keçdiyi saniyə Söhbətlər (Chats) bölməsində 2 aktiv dialoq hazır olur: 1) "Qoshul Bələdçi" (Yaşıl Kəşfiyyatçı & Narıncı Səyyah): Şəxsi salamlama və ilk tapşırıq. 2) Seçdiyi şəhərin ümumi icma çatı (məs: "Xankəndi İcması" və ya "Bakı İcması"). | Söhbətlər bölməsi heç vaxt boş açılmır; istifadəçi ilk gündən canlı icma hissini yaşayır. |
| **Addım C: Radius Fallback + Past Events Arxivi** | Tədbirlər və Ana Ekranda yaxın 10 km radiusda aktiv tədbir sayı 3-dən az olarsa, sistem avtomatik olaraq: • "Azərbaycan üzrə Populyar Tədbirlər və Turlar" bölməsini, • "Keçmiş Uğurlu Görüşlər (Past Events)" vitrinini (iştirakçı avatarları ilə birlikdə) göstərir. | Platformada real görüşlərin keçirildiyini sübut edir (Social Proof) və "0 tədbir" məyusluğunu aradan qaldırır. |
| **Addım D: Curated Seed Kontent Paketi** | İlkin buraxılışda verilənlər bazasında regionlar üzrə realistik, zəngin seed kontent yerləşdirilir: 12+ seçilmiş partnyor məkan (kafe, restoran, əyləncə), 8+ həftəsonu turu/ekskursiyası, 10+ keçmiş/qarşıdan gələn icma görüşü və 15+ icma paylaşımı. | Yeni istifadəçilər və partnyor məkan sahibləri tətbiqin bütün funksiyalarını canlı nümunələr üzərində görür. |

---

## BÖLMƏ 05 — VIBE-CODING AI ALƏTLƏRİ ÜÇÜN 8 ADDIMLI "0 XƏTA PAYI" MASTER PROMPT PAKETİ

> Cursor, Windsurf, Bolt, Lovable və ya Claude Code-a Addım 1-dən Addım 8-ə qədər ardıcıl kopyalayıb verin.
>
> Hər bir prompt blokunu olduğu kimi kopyalayıb AI kod redaktorunuza yapışdırın. Bir addım tam bitib brauzerdə/simulyatorda yoxlanılmadan növbəti addıma keçməyin. Promptlarda heç bir kənar brend adı yoxdur və hər birinin sonunda avtomatik 0-xəta yoxlama siyahısı mövcuddur.

### ADDIM 1 / 8 — Kritik Bug-ların Təmizlənməsi, Brend Splash Screen və Self-Match Həlli

**Məqsəd:** 2.5 san. ağ ekranı, öz-özünə uyğunlaşmanı (Self-Match) və kəsilən modal düyməsini düzəltmək.

**TASK:** Read the existing Qoshul codebase structure first, preserve all existing authentication and database connections, and fix the critical V1 UI/UX bugs without breaking current routes.

**STRICT BRAND & DESIGN LOCK:**

- Brand Name: "Qoshul" (never mention any external app names).
- Color Palette: Primary Emerald Green (`#059669`), Dark Emerald (`#064E3B`), Soft Mint (`#ECFDF5`), Secondary Warm Amber (`#F59E0B`).
- Mascot Identity: "Yaşıl Kəşfiyyatçı" (mint-green 3D chick with compass explorer cap & brown notebook) and "Narıncı Səyyah" (amber-orange 3D chick with hiking backpack & world-map flag).

**IMPLEMENTATION STEPS:**

1. **Branded Splash Screen:** Eliminate the 2.5-second blank white screen on app startup. Render an immediate emerald-to-white branded Splash Screen featuring the Qoshul mascot duo emblem and the tagline "Bir salamla başla!" while initial auth and data queries load asynchronously in the background.
2. **Fix Self-Match Bug on Home Screen:** In "Sənə uyğun insanlar" (Recommended People), strictly exclude the currently logged-in user (`candidate.id !== currentUser.id`) as well as blocked or hidden profiles.
3. **Fix "Birlikdə yeni plan quraq" (Quick Event Creation) Modal Overflow & Media Upload:**
   - Refactor the modal into a responsive scrollable bottom-sheet (`max-height: 92vh`) with safe-area padding and keyboard avoidance so inputs like "İştirak haqqı" and "Yaş həddi" are never clipped on small screens.
   - Add a multi-media uploader (photos + short video preview) inside the event creation form.
   - Keep the primary emerald "Planı Paylaş" submit button permanently pinned in a sticky footer bar alongside the "Tədbiri AI ilə doldur" button.
4. **Refactor User Profile Above-the-Fold Hierarchy:**
   - Collapse the 25+ interest tags into a compact 2-row display showing a maximum of 6 primary tags plus an interactive "+N daha" expand/collapse pill.
   - Remove "Boy / Çəki" from the public profile showcase and replace them with: (a) an "Intent Badge" ("Məqsəd Nişanı") pill overlapping the profile avatar (e.g., "Dostluq üçün buradayam", "Tədbir axtarıram", "Səyahət yoldaşı axtarıram"), (b) user Bio text, and (c) clickable Social Media links.
   - Move the 16Personalities (MBTI) compatibility card, Qoshul Coin balance card, and "Tədbirlərim" tabs higher up so they are immediately visible without excessive scrolling.

**VERIFICATION & ZERO-ERROR CHECKLIST:**

- Run TypeScript and build checks; ensure zero compiler or runtime errors.
- Verify the current user never appears inside "Sənə uyğun insanlar".
- Verify the event creation form scrolls smoothly and the sticky "Planı Paylaş" button is 100% clickable on a 360px mobile viewport.

### ADDIM 2 / 8 — V2.0 Tam Ekosistem Verilənlər Bazası Sxemləri və Məxfilik Qaydaları

**Məqsəd:** Şip-Şak, Qeydlər, Partnyor Məkanlar, Turlar, Postlar və Qoshul Coin üçün təmiz data qatı yaratmaq.

**TASK:** Define strongly-typed interfaces, data service helpers, and security rules in Qoshul's backend layer for the complete V2.0 ecosystem.

**DATABASE ENTITIES TO IMPLEMENT:**

1. `user_notes`: `{ id, user_id, user_name, user_avatar, text (max 60 chars), audience ('friends' | 'close_friends'), created_at, expires_at (created_at + 24h) }`.
2. `ship_shak_snaps`: `{ id, sender_id, sender_name, sender_avatar, media_url, caption (max 80 chars), linked_event_id (nullable), linked_venue_id (nullable), allowed_viewer_ids (string[]), viewed_by (Array<{ user_id: string, viewed_at: string }>), created_at, expires_at (created_at + 24h) }`.
3. `partner_venues`: `{ id, owner_user_id, name, category ('restaurant' | 'cafe' | 'hotel' | 'entertainment' | 'coworking'), description, address, lat, lng, working_hours, price_tier, capacity, amenities (string[]), photos (string[]), is_verified_partner (boolean), active_coupons (Array<{ id, title, discount_text, coin_cost, qr_code_secret }>), rating, created_at }`.
4. `tours_excursions`: `{ id, organizer_id, organizer_type ('tour_company' | 'community_user'), title, route_points (string[]), duration_text, start_datetime, price_azn (number), included_services (string[]), max_participants (number), participants (Array<{ user_id, avatar, name }>), status ('upcoming' | 'past'), chat_room_id }`.
5. `community_posts`: `{ id, author_id, author_name, author_avatar, author_mbti, content_text, media_urls (string[]), linked_event_id (nullable), linked_venue_id (nullable), likes_count, liked_by (string[]), replies_count, reposts_count, created_at }`.
6. `coin_transactions`: `{ id, user_id, amount (number), action_type ('daily_login' | 'onboarding_complete' | 'mbti_test' | 'first_ship_shak' | 'create_event' | 'partner_qr_scan' | 'coupon_redeem' | 'event_boost'), description, created_at }`.

**STRICT PRIVACY & QUERY RULES:**

- `ship_shak_snaps` visibility: A user can ONLY read a snap if `currentUser.id` is in `allowed_viewer_ids`, NOT in `viewed_by`, and `expires_at > now()`.
- All list queries must return safe empty arrays `[]` on error and never throw unhandled exceptions.

**VERIFICATION & ZERO-ERROR CHECKLIST:**

- Export all interfaces from a central types/ecosystem file.
- Confirm zero compilation errors across all service helpers.

### ADDIM 3 / 8 — Onboarding Akışı və "Boş Ekran" (Cold-Start) Problemini Həll Edən Seed Kontent Mühərriki

**Məqsəd:** Yeni istifadəçilər üçün 30 saniyəlik onboarding və avtomatik Fallback + Seed kontent qurulması.

**TASK:** Build a high-conversion 3-step Onboarding flow for new users and a smart Cold-Start Fallback + Regional Seed Content engine so Qoshul never displays empty "0 results" screens.

**ONBOARDING FLOW (FOR NEWLY REGISTERED USERS):**

- Step 1 (Şəhər Seçimi): Select home city (Bakı, Xankəndi, Gəncə, Sumqayıt, Şəki, Lənkəran, Quba, Şuşa).
- Step 2 (Məqsəd Nişanı): Pick profile avatar Intent Badge ("Dostluq üçün buradayam", "Tədbirlərə qoşulmaq istəyirəm", "Səyahət yoldaşı axtarıram").
- Step 3 (Maraq Sahələri): Select at least 3 interests and immediately award +50 Qoshul Coin welcome bonus.
- Auto-Enrollment: Upon completing onboarding, automatically enroll the user into their selected city's Community Group Chat (e.g., "Xankəndi İcması" or "Bakı İcması") and create a welcome thread from "Qoshul Bələdçi".

**COLD-START FALLBACK & SEED CONTENT ENGINE:**

- Whenever local radius search (10km) returns fewer than 3 events or 0 partner venues, automatically display: (1) "Azərbaycan üzrə Populyar Tədbirlər və Turlar", (2) "Keçmiş Uğurlu Görüşlər (Past Events)" archive with participant avatars for social proof, and (3) a prominent CTA card "İlk Planı Sən Yarat!".
- Provide a structured Azerbaijani seed dataset helper containing 12 realistic partner venues, 8 weekend tours/excursions, 10 upcoming/past community events, and 12 community posts so initial environments look vibrant and authentic.

**VERIFICATION & ZERO-ERROR CHECKLIST:**

- Test new user registration flow end-to-end and verify city chat enrollment and +50 Coin reward.
- Verify Home, Events, and Map screens never show dead "0 events / 0 venues" screens.

### ADDIM 4 / 8 — "Şip-Şak" (1x Tək Səfərlik Anlıq Foto) və 24 Saatlıq Qeydlər Sisteminin Qurulması

**Məqsəd:** Söhbətlər ekranında canlı kamera ilə çəkilən, 1 dəfə baxıldıqdan sonra silinən anlıq foto mexanikası.

**TASK:** Implement the "Şip-Şak & Qeydlər" (1x View-Once Ephemeral Photo + 24h Status Notes) feature at the top of the Chats screen in Qoshul.

**UI/UX & INTERACTION SPECIFICATION:**

1. **Horizontal Tray at Top of Chats Screen:**
   - Position directly below the Search input and above the chat filter tabs ("Əsas", "İstəklər", "Qruplar").
   - First Item ("Sənin Qeydin & Şip-Şak"): Circular avatar of current user with a floating 24h speech-bubble note above it (tap to write/edit a 60-character status note) and a bright emerald-green Camera badge on the bottom-right corner (tap to open live camera).
   - Friend Items: Circular avatars of mutual friends and active event companions. Render their 24h note bubble above their avatar. If a friend has an unviewed "Şip-Şak" snap, render an animated emerald-to-amber gradient ring around the avatar, a Gaussian-blurred preview inside, and a "1x" badge.
2. **In-App Live Camera Capture ("Şip-Şak Çək"):**
   - Tapping the camera badge opens a full-screen 9:16 live camera interface (front/rear camera switch, flash toggle, shutter button). Restrict uploads to live camera capture for authentic spontaneous moments.
   - Post-capture screen: Allow adding a short caption overlay, optionally tagging an active Qoshul event or partner venue, choosing audience ("Bütün Dostlarım" or "Yalnız Seçilmiş Dostlar"), and tapping "Şip-Şak Paylaş".
   - Award +15 Qoshul Coin automatically on the user's first "Şip-Şak" share of the day.
3. **Full-Screen 1x View-Once Viewer & Anti-Screenshot Guard:**
   - Tapping an unviewed friend snap opens a full-screen 9:16 modal with a 6-second top progress bar.
   - Immediately record `currentUser.id` in `viewed_by` so the snap can NEVER be re-opened (after closing, the avatar ring becomes muted gray).
   - Add visibility-change / screenshot key detection: if triggered while viewing, immediately hide the image and send a system notice to the sender.
   - Bottom Overlay in Viewer: 6 quick-reaction emoji buttons (😂, 🔥, ❤️, 😍, 👏, 😮) and a "Cavab yaz..." input that delivers the reaction/reply directly into their 1-on-1 chat.

**VERIFICATION & ZERO-ERROR CHECKLIST:**

- Verify that reloading the app after viewing a "Şip-Şak" keeps it permanently locked/viewed.
- Verify emoji reactions and text replies appear immediately inside the 1-on-1 chat thread.

### ADDIM 5 / 8 — Tədbirlər Vitrini: 7 Günlük Üfüqi Tarix Lenti, Video Karusel və Sticky Alt Panel

**Məqsəd:** 7 günlük sürətli tarix seçimi, 3-lü məlumat kartı, ünvan kopyalama + mini-xəritə və yapışqan alt panel.

**TASK:** Upgrade the Events discovery list and Event Detail page in Qoshul for maximum clarity and conversion.

1. **Events Discovery Screen:**
   - Add a 7-day horizontal date selector strip ("B.e 10" through "B. 16" dynamically starting from today) at the top of the Events screen for 1-tap date filtering.
   - Place quick toggle filter pills directly below the date strip: "Yaxınlıqda", "Partnyor Məkan", "Ödənişsiz", "Turlar & Ekskursiyalar", and "Kateqoriyalar".
   - Upgrade every Event Card to show live slot progress ("7/26 yer") + overlapping circular avatars of joined participants ("+3").
2. **Event Detail Page Standard Architecture:**
   - Top Media Carousel: Swipeable gallery supporting both photos and an inline short video player, with category pills overlaid at the bottom-left.
   - 3-Column Quick Info Row: Directly below the media carousel, render 3 equal-width cards side-by-side: **[Müddət: e.g., 2 saat] | [Tarix & Saat: e.g., 26 Dek, 19:00] | [Qiymət: e.g., 25 ₼ / Ödənişsiz]**.
   - Location Block: Display full street address with a 1-tap Copy Address icon button (showing a "Ünvan kopyalandı!" toast) + an embedded interactive mini-map with an emerald location pin.
   - Bottom Sticky Action Bar: Pin a persistent action bar at the bottom of the screen containing a wide emerald CTA button "Qoşulmaq üçün sorğu göndər" alongside Share, Repost, and Save (Heart) icon buttons.

**VERIFICATION & ZERO-ERROR CHECKLIST:**

- Verify the sticky bottom bar has proper bottom padding on the page body so description text is never obscured.
- Verify 1-tap address copy works cleanly across mobile and desktop browsers.

### ADDIM 6 / 8 — Partnyor Məkanlar (B2B) və Tur Şirkətləri / Ekskursiyalar Ekosistemi

**Məqsəd:** Restoran, kafe, otel, əyləncə mərkəzləri, QR endirim kuponları və tur/ekskursiya modulu.

**TASK:** Build the complete Partner Venues (B2B) and Tours & Excursions modules in Qoshul.

1. **Partner Venues (Restoran, Kafe, Otel, Əyləncə Mərkəzi, Coworking):**
   - Upgrade the "Partnyor Məkan Kimi Qoşul" registration flow with: Venue Name, Category, interactive map pin picker, working hours, price tier, seating capacity, amenity chips (Wi-Fi, Terras, Canlı Musiqi, Stolüstü Oyunlar, Ailəvi, Parkinq), and multi-photo upload.
   - Partner Venue Detail Page: Photo carousel, Gold-Emerald "Qoshul Partnyor" verified badge, working hours, amenities grid, address with 1-tap Copy + mini-map, "Qoshul İstifadəçilərinə Özəl Kuponlar" (redeemable with Qoshul Coins to generate an in-app QR discount pass), and "Bu Məkanda Tədbirlər" list.
   - Add a "Seçilmiş Partnyor Məkanlar" horizontal showcase strip on the Home Screen.
2. **Tours & Excursions Module (Tur Şirkətləri & İcma Ekskursiyaları):**
   - Support both verified "Tur Şirkəti" packages and user-created "Öz Ekskursiyanı Qur" trips (also integrated with "Tədbiri AI ilə doldur").
   - Tour Card & Detail Page: Route pill (e.g., "Bakı → Şəki → Qax"), duration badge ("2 gün / 1 gecə"), departure date/time, price badge, included services icons (Nəqliyyat, Bələdçi, Yemək, Fotoçəkiliş), live capacity counter ("14/20 yer") with participant avatars, and a sticky "Tura Qoşul" CTA button.
   - Auto-Chat Enrollment: Joining a tour automatically adds the user to that tour's group chat room.

**VERIFICATION & ZERO-ERROR CHECKLIST:**

- Verify redeeming a Qoshul Coin coupon deducts the exact coin cost, logs a `coin_transactions` entry, and displays a scannable QR discount pass.
- Verify joining a tour immediately creates/opens its group chat.

### ADDIM 7 / 8 — İstifadəçi Paylaşımları (Community Feed: Posts, Replies) və Profil Tabları

**Məqsəd:** Sosial paylaşım lenti, tədbir/məkan teqləmə və profilin 3 alt tabının (Görüşlər, Paylaşımlar, Cavablar) bağlanması.

**TASK:** Build the interactive Community Social Feed (Posts & Replies) and connect it to User Profiles in Qoshul.

1. **Community Feed ("Paylaşımlar"):**
   - Add a "Paylaşımlar" (Community Feed) section/tab accessible from the Home/Events hub where users can publish text posts, up to 4 photos, and optional tags linking to an Event or Partner Venue.
   - Post Card Design: Author avatar + full name + MBTI badge + relative timestamp; post text; responsive 1-to-4 image grid/carousel; clickable linked Event or Partner Venue pill; and interactive Like, Comment (opens reply drawer), Repost, and Bookmark buttons.
2. **Profile Bottom Tabs Integration:**
   - Wire up the 3 clean tabs at the bottom of every User Profile: "Görüşlər" (with sub-filters: İştirak etdiyi / Təşkil etdiyi / Keçmiş), "Paylaşımlar" (user's posts), and "Cavablar" (user's comments/replies).

**VERIFICATION & ZERO-ERROR CHECKLIST:**

- Test creating a post tagged with a Partner Venue and verify tapping the venue pill navigates to that Partner Venue's detail page.
- Confirm Like, Comment, and Bookmark states persist cleanly.

### ADDIM 8 / 8 — Canlı Radar Xəritə İdarəetməsi, Mascot Bələdçi Botu və Final 0-Xəta Cilalama

**Məqsəd:** Xəritədə istiqamət konusu + canlı gizlilik açarları, Mascot Bələdçi botu, Şəhər Çatları və final yoxlama.

**TASK:** Complete Qoshul V2.0 by upgrading the Live Radar Map controls, finalizing the Mascot Guide Bot & City Community Chats, and running a full responsive & compilation audit.

1. **Live Radar Map Enhancements:**
   - Render the user's blue location dot with a subtle directional heading cone.
   - Color-coded map pins: Emerald Green (Community Events), Gold-Emerald (Partner Venues), Warm Amber (Tours & Excursions), Blue Avatars (Nearby Online Users).
   - Floating Map Bottom Controls (directly above the bottom nav bar): "Hamını gör / Yalnız onlayn" segmented switch, "Məni hamıya göstər" (Live Visibility toggle — replacing the hidden Settings toggle), and "Filtrlər" button.
2. **Chats Hub Polish (Mascot Bot & City Chats):**
   - Pin "Qoshul Bələdçi" (with the Yaşıl Kəşfiyyatçı & Narıncı Səyyah mascot avatar and official verified badge) at the top of the "Əsas" chat list.
   - Display active regional "Şəhər İcması" group chats ("Xankəndi İcması", "Bakı İcması", "Gəncə İcması", "Sumqayıt İcması") and keep "İstəklər" (Message Requests) in its own clean tab.
3. **Global Bottom Navigation & Final Zero-Error Audit:**
   - Standardize the 5-item bottom navigation bar: "Ana Səhifə", "Tədbirlər", "Xəritə" (center emerald pin), "Söhbətlər" (with unread badge), and "Profil".
   - Audit all Azerbaijani characters (ə, ı, ö, ü, ğ, ş, ç), ensure zero horizontal overflow on 360px–430px viewports, and verify clean build output.

**FINAL VERIFICATION & ZERO-ERROR CHECKLIST:**

- Zero compilation errors, zero unhandled promise rejections, zero clipped buttons.
- Full end-to-end user flow verified: Splash → Onboarding → Home → Events/Tours → Partner Coupon QR → Map Visibility → Chats ("Şip-Şak" 1x Snap + City Community) → Profile.

---

## GITHUB VƏ VIBE-CODING İCRA TÖVSİYƏSİ (100% TƏHLÜKƏSİZ REJİM)

- **Atomik Commit Strategiyası:** Hər addımı icra edib yoxladıqdan sonra GitHub-da ayrı commit edin (məs: `feat(v2): step-1 splash and core bugfixes`, `feat(v2): step-4 ship-shak 1x camera snaps`). Hər hansı addımda dizaynı dəyişmək istəsəniz, yalnız həmin addıma qayıtmaq kifayət edəcək.
- **Sənədin Bütöv İstifadəsi:** Bu Word faylını birbaşa layihə qovluğuna `docs/QOSHUL_V2_MASTER_SPEC.md` kimi əlavə edib AI agentinə "docs/QOSHUL_V2_MASTER_SPEC.md sənədini oxu və Addım 1-dən başlayaraq icra et" deyə bilərsiniz.
