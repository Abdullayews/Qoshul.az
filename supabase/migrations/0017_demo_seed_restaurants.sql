-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0017: D-187 demo seed + venue_reviews oxu bug düzəlişi
--
-- Sahib direktivi: „hər funksiyanı göstərə bilmək üçün databasedə fake data
-- kimi restoran və endirimlər əlavə et“.
--
-- 0. BUG DÜZƏLİŞİ: klient (SupabaseReader.readVenueReviews) venue_reviews
--    üzərindən `author_name, body` oxuyur — cədvəldə yalnız author_id/text
--    var (0001). Rəylər RLS səbəbi ilə boş qayıdırdı. Həll: oxu görünüşü
--    author_name = profiles.first_name || ' ' || last_name, body = text.
-- 1. Restoranlar (8 yeni venue: Bakı mətbəxi — İçərişəhər, Nizami, Badamdar,
--    Port Baku, 28 May, Yasamal) + endirim təklifləri (coupons_offers).
-- 2. Demo istifadəçilər (8 nəfər — kəşf kartları dolu olsun deyə),
--    bakıda lokasiyalı, maraqlı, onboarded.
-- 3. Demo tədbirlər (gələcək tarixlər — events siyahısı boş olmasın).
-- 4. Rezerv slotları, rəylər (APPROVED), XP hesabları.
-- Bütün id-lər `demo-` prefiksilə — təmizləmə asan (delete ... like 'demo-%').
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 0. venue_reviews oxu görünüşü (bug fix) ───────────────────────────────
-- Klientin gözlədiyi sütun adlarını verir; status APPROVED hamıya,
-- PENDING yalnız sahibinə (RLS policy 0006 §6 ilə eyni semantika).
drop view if exists public.venue_reviews_public;
create or replace view public.venue_reviews_public
  with (security_invoker = true) as
select
  vr.id, vr.venue_id, vr.stars, vr.status, vr.created_at,
  (p.first_name || ' ' || coalesce(p.last_name, ''))::text as author_name,
  vr.text as body
from public.venue_reviews vr
join public.profiles p on p.id = vr.author_id
where vr.status = 'APPROVED' or vr.author_id = auth.uid();

grant select on public.venue_reviews_public to authenticated;

-- ╀─ 1. RESTORANLAR (8 yeni venue) ──────────────────────────────────────────
insert into public.venues (
  id, name, category, address, city, deal, hours, image, price_range,
  auto_accept, rating, reviews_count, open_from, open_to, discount_percent,
  location, xp_per_azn, max_discount_percent, min_bill_azn)
values
  ('demo-v10','Şirvanşah Restoranı','Restoran','Kışla küç. 5, İçərişəhər','Bakı',
   'Milli mətbəx menyusunda Qoşa Coin ilə 15% endirim','12:00–23:00','restaurant','₼₼₼',
   true,4.7,34,12,23,15,
   st_setsrid(st_makepoint(49.8351,40.3647),4326)::geography,20,20,30),
  ('demo-v11','Xəzər Balıq Evi','Restoran','Neftçilər prospekti 43','Bakı',
   'Balıq seçimində hər 50 AZN-ə 5% bonus','11:00–23:30','restaurant','₼₼₼',
   true,4.5,28,11,23,10,
   st_setsrid(st_makepoint(49.8721,40.3782),4326)::geography,18,20,40),
  ('demo-v12','Nəriman Nanə','Kafe','Nizami küç. 78','Bakı',
   'Səhər menyusu −20% (09:00–12:00)','09:00–22:00','coffee','₼₼',
   true,4.6,41,9,22,20,
   st_setsrid(st_makepoint(49.8666,40.4093),4326)::geography,20,15,15),
  ('demo-v13','Badamdar Pizza Co.','Restoran','Badamdar şossesi 12','Bakı',
   '2-ci pizza 50% endirimli','10:00–23:00','restaurant','₼₼',
   false,4.3,19,10,23,50,
   st_setsrid(st_makepoint(49.8213,40.3618),4326)::geography,15,25,20),
  ('demo-v14','Port Baku Sushi','Restoran','Neftçilər pr. 153, Port Baku','Bakı',
   'Set menyularda 10% + rolls trio','12:00–00:00','restaurant','₼₼₼₼',
   true,4.8,52,12,24,10,
   st_setsrid(st_makepoint(49.8689,40.3744),4326)::geography,25,20,50),
  ('demo-v15','28 May Burger Bar','Kafe','C. Cabbarlı küç. 28','Bakı',
   'Combo menyuda içki pulsuz','10:00–23:30','restaurant','₼₼',
   true,4.2,24,10,23,15,
   st_setsrid(st_makepoint(49.8425,40.3849),4326)::geography,15,15,10),
  ('demo-v16','Yasamal Şirniyyat Evi','Kafe','Ə. Haqverdiyev küç. 15','Bakı',
   'Çay vaxtı üçün paket endirimi','09:00–21:00','coffee','₼',
   true,4.4,17,9,21,10,
   st_setsrid(st_makepoint(49.8531,40.3921),4326)::geography,20,15,10),
  ('demo-v17','Şəki Dadı Filialı','Restoran','Bülbül prospekti 32','Bakı',
   'Şəki paxlavası 1+1 (həftə sonu)','10:00–22:00','restaurant','₼₼',
   false,4.5,22,10,22,50,
   st_setsrid(st_makepoint(49.8489,40.4012),4326)::geography,18,20,25)
on conflict (id) do nothing;

-- ── 2. ENDİRİM TƏKLİFLƏRİ (coupons_offers) ─────────────────────────────────
insert into public.coupons_offers (
  id, venue_id, label, percent, fixed_azn, min_rank_index, xp_price,
  validity_days, auto_by_level)
values
  ('demo-o10','demo-v10','15% milli menyu endirimi',15,0,1,250,30,false),
  ('demo-o11','demo-v10','Pulsuz çay desertlə',0,5,2,180,21,false),
  ('demo-o12','demo-v11','Balıq seçimi 10%',10,0,1,200,30,false),
  ('demo-o13','demo-v12','Səhər menyusu 20%',20,0,0,120,14,false),
  ('demo-o14','demo-v13','2-ci pizza 50%',50,0,0,300,14,false),
  ('demo-o15','demo-v14','Set menyu 10%',10,0,2,350,30,false),
  ('demo-o16','demo-v15','Combo içki pulsuz',0,4,0,100,21,false),
  ('demo-o17','demo-v16','Şirniyyat paketi 10%',10,0,0,90,21,false),
  ('demo-o18','demo-v17','Şəki paxlavası 1+1',50,0,1,150,14,false),
  ('demo-o19','demo-v12','Yeni başlayanlara 5%',5,0,0,0,30,true)
on conflict (id) do nothing;

-- ── 3. DEMO İSTİFADƏÇİLƏR (kəşf kartları üçün 8 profil) ───────────────────
-- auth.users YARADILMIR (login mümkün deyil — sadəcə kart mənbəyi);
-- on_auth_user_created triggeri auth.users-ə aiddir, buraya toxunmur.
-- FK zənciri: profiles.id → auth.users.id — demo kartlar üçün auth sətirləri.
-- Şifrə hash-i RANDOMdür (heç kimin bilmədiyi şifrə) — bu hesablarla LOGIN
-- MÜMKÜN DEYİL; yalnız kəşf kartı/dost/tədbir mənbəyi kimi xidmət edir.
insert into auth.users (id, instance_id, aud, role, email, encrypted_password,
  email_confirmed_at, raw_app_meta_data, raw_user_meta_data, created_at, updated_at)
values
  ('11111111-aaaa-4aaa-8aaa-111111111101','00000000-0000-0000-0000-000000000000','authenticated','authenticated',
   'demo.aysel@demo.qoshul.az','$2b$10$X7dQmF2vJ8kLpR4wN9sT3uH5yZ6aB1cD2eF3gH4iJ5kL6','now()','{"provider":"email","providers":["email"]}','{"first_name":"Aysel"}','now()','now()'),
  ('11111111-aaaa-4aaa-8aaa-111111111102','00000000-0000-0000-0000-000000000000','authenticated','authenticated',
   'demo.reshad@demo.qoshul.az','$2b$10$X7dQmF2vJ8kLpR4wN9sT3uH5yZ6aB1cD2eF3gH4iJ5kL6','now()','{"provider":"email","providers":["email"]}','{"first_name":"Rəşad"}','now()','now()'),
  ('11111111-aaaa-4aaa-8aaa-111111111103','00000000-0000-0000-0000-000000000000','authenticated','authenticated',
   'demo.nurlan@demo.qoshul.az','$2b$10$X7dQmF2vJ8kLpR4wN9sT3uH5yZ6aB1cD2eF3gH4iJ5kL6','now()','{"provider":"email","providers":["email"]}','{"first_name":"Nurlan"}','now()','now()'),
  ('11111111-aaaa-4aaa-8aaa-111111111104','00000000-0000-0000-0000-000000000000','authenticated','authenticated',
   'demo.leman@demo.qoshul.az','$2b$10$X7dQmF2vJ8kLpR4wN9sT3uH5yZ6aB1cD2eF3gH4iJ5kL6','now()','{"provider":"email","providers":["email"]}','{"first_name":"Ləman"}','now()','now()'),
  ('11111111-aaaa-4aaa-8aaa-111111111105','00000000-0000-0000-0000-000000000000','authenticated','authenticated',
   'demo.kamran@demo.qoshul.az','$2b$10$X7dQmF2vJ8kLpR4wN9sT3uH5yZ6aB1cD2eF3gH4iJ5kL6','now()','{"provider":"email","providers":["email"]}','{"first_name":"Kamran"}','now()','now()'),
  ('11111111-aaaa-4aaa-8aaa-111111111106','00000000-0000-0000-0000-000000000000','authenticated','authenticated',
   'demo.sabina@demo.qoshul.az','$2b$10$X7dQmF2vJ8kLpR4wN9sT3uH5yZ6aB1cD2eF3gH4iJ5kL6','now()','{"provider":"email","providers":["email"]}','{"first_name":"Səbinə"}','now()','now()'),
  ('11111111-aaaa-4aaa-8aaa-111111111107','00000000-0000-0000-0000-000000000000','authenticated','authenticated',
   'demo.elnur@demo.qoshul.az','$2b$10$X7dQmF2vJ8kLpR4wN9sT3uH5yZ6aB1cD2eF3gH4iJ5kL6','now()','{"provider":"email","providers":["email"]}','{"first_name":"Elnur"}','now()','now()'),
  ('11111111-aaaa-4aaa-8aaa-111111111108','00000000-0000-0000-0000-000000000000','authenticated','authenticated',
   'demo.zehra@demo.qoshul.az','$2b$10$X7dQmF2vJ8kLpR4wN9sT3uH5yZ6aB1cD2eF3gH4iJ5kL6','now()','{"provider":"email","providers":["email"]}','{"first_name":"Zəhra"}','now()','now()')
on conflict (id) do nothing;

insert into public.profiles (
  id, first_name, last_name, city, bio, gender, status, university, work_field,
  goals, languages, group_size, budget, availability, onboarded, xp,
  map_visibility, last_location, photo_count, cover_image_key)
values
  ('11111111-aaaa-4aaa-8aaa-111111111101','Aysel','Məmmədova','Bakı',
   'Kino və fotoqrafiya sevən, yeni məkanlar kəşf etməyi xoşlayan.','Qadın','student',
   'ADA Universiteti','',
   '["Sosiallaşmaq","Yeni dostluqlar"]'::jsonb,
   '["Azərbaycan dili (ana dili)","English (Orta)"]'::jsonb,
   '2-4 nəfər','0–20 AZN','["Şənbə","Bazar"]'::jsonb,true,145,'EVERYONE',
   st_setsrid(st_makepoint(49.8432,40.3954),4326)::geography,2,'night_city'),
  ('11111111-aaaa-4aaa-8aaa-111111111102','Rəşad','Quliyev','Bakı',
   'İdman salonu, padel və qaçış. Səhər aktivliklərini sevirəm.','Kişi','working',
   '','IT',
   '["İdman partnyoru"]'::jsonb,
   '["Azərbaycan dili (ana dili)"]'::jsonb,
   '2-4 nəfər','20–40 AZN','["Çərşənbə axşamı","Şənbə"]'::jsonb,true,230,'EVERYONE',
   st_setsrid(st_makepoint(49.8522,40.3709),4326)::geography,1,'padel'),
  ('11111111-aaaa-4aaa-8aaa-111111111103','Nurlan','Səfərov','Bakı',
   'Caz barlar, kitablar və qəhvə. Sakit söhbətlər üstünlük təşkil edir.','Kişi','working',
   'UNEC','Maliyyə',
   '["İş şəbəkəsi","Bilənlərlə danışıq"]'::jsonb,
   '["Azərbaycan dili (ana dili)","English (Yaxşı)"]'::jsonb,
   '5+ nəfər','40+ AZN','["Cümə axşamı"]'::jsonb,true,310,'FRIENDS',
   st_setsrid(st_makepoint(49.8660,40.4090),4326)::geography,2,'coffee'),
  ('11111111-aaaa-4aaa-8aaa-111111111104','Ləman','Əliyeva','Bakı',
   'Rəssam. Qalereya və sərgilərə gedirəm, yaradıcı insanları axtarıram.','Qadın','student',
   'Azərbaycan Dövlət Rəssamlıq Akademiyası','',
   '["Yaradıcılıq"]'::jsonb,
   '["Azərbaycan dili (ana dili)","Russian (Orta)"]'::jsonb,
   'Heç nə','Fərq etmir','["Bazar"]'::jsonb,true,95,'EVERYONE',
   st_setsrid(st_makepoint(49.8352,40.3649),4326)::geography,1,'night_city'),
  ('11111111-aaaa-4aaa-8aaa-111111111105','Kamran','Hüseynov','Bakı',
   'Səyahət və dağ turizmi. Həftə sonları şəhərdən çıxıram.','Kişi','working',
   '','Logistika',
   '["Səyahət partnyoru","Təbiət qrupları"]'::jsonb,
   '["Azərbaycan dili (ana dili)","English (Başlanğıc)"]'::jsonb,
   '2-4 nəfər','20–40 AZN','["Şənbə","Bazar"]'::jsonb,true,180,'EVERYONE',
   st_setsrid(st_makepoint(49.8012,40.3488),4326)::geography,2,'friends_baku'),
  ('11111111-aaaa-4aaa-8aaa-111111111106','Səbinə','Kərimova','Bakı',
   'Qastronomiya həvəskarı. Yeni restoranları sınaqdan keçirirəm.','Qadın','working',
   'Bakı Slavyan Universiteti','Tərcümə',
   '["Qastronomiya dostları"]'::jsonb,
   '["Azərbaycan dili (ana dili)","English (Yaxşı)","Turkish (Orta)"]'::jsonb,
   '2-4 nəfər','40+ AZN','["Çərşənbə","Şənbə"]'::jsonb,true,415,'EVERYONE',
   st_setsrid(st_makepoint(49.8685,40.3740),4326)::geography,3,'coffee'),
  ('11111111-aaaa-4aaa-8aaa-111111111107','Elnur','Babayev','Bakı',
   'Texnologiya, startaplar və networking. Techno Hub dəvaməniyəm.','Kişi','working',
   'ADNSU','Proqramçı',
   '["Networking","Texnologiya söhbətləri"]'::jsonb,
   '["Azərbaycan dili (ana dili)","English (Yaxşı)"]'::jsonb,
   '5+ nəfər','0–20 AZN','["Çərşənbə axşamı"]'::jsonb,true,520,'EVERYONE',
   st_setsrid(st_makepoint(49.8451,40.3770),4326)::geography,1,'tech'),
  ('11111111-aaaa-4aaa-8aaa-111111111108','Zəhra','İsmayılova','Bakı',
   'Yoga və meditasiya. Sağlam həyat tərzi partnyorları axtarıram.','Qadın','student',
   'BDU','Psixologiya',
   '["Sağlam həyat"]'::jsonb,
   '["Azərbaycan dili (ana dili)"]'::jsonb,
   '2-4 nəfər','0–20 AZN','["Çərşənbə","Cümə"]'::jsonb,true,120,'FRIENDS',
   st_setsrid(st_makepoint(49.8310,40.3846),4326)::geography,2,'friends_baku')
on conflict (id) do nothing;

-- ── 4. DEMO TƏDBİRLƏR (gələcək — events siyahısı boş olmasın) ─────────────
-- epoch_day = current_date + N; event_date uyğun tarix.
insert into public.events (
  id, title, category, city, location, location_geo, epoch_day, event_time,
  event_date, capacity, description, price_azn, image, host_profile_id, venue_id, tags)
values
  ('demo-e1','İçərişəhər gəzintisi + çatışma','Yürüş','Bakı','Qız Qalası meydanı',
   st_setsrid(st_makepoint(49.8356,40.3646),4326)::geography,
   (extract(epoch from current_date)/86400)::bigint + 2,'11:00',
   current_date + 2,12,
   'İçərişəhərin dar küçələrində gəzintidən sonra Şirvanşah restoranında birlikdə nahar.',
   25,'hike','11111111-aaaa-4aaa-8aaa-111111111101','demo-v10','["gezi","nahar"]'),
  ('demo-e2','Padel turniri — yeni başlayanlar','İdman','Bakı','Padel Arena',
   st_setsrid(st_makepoint(49.8599,40.4044),4326)::geography,
   (extract(epoch from current_date)/86400)::bigint + 4,'10:00',
   current_date + 4,8,
   'Təcrübəsizlər üçün padel tanışlıq matçları. Raketlər məkanda mövcuddur.',
   20,'padel','11111111-aaaa-4aaa-8aaa-111111111102','v1','["idman","padel"]'),
  ('demo-e3','Caz axşamı — Nəriman Nanə','Musiqi','Bakı','Nizami küç. 78',
   st_setsrid(st_makepoint(49.8666,40.4093),4326)::geography,
   (extract(epoch from current_date)/86400)::bigint + 5,'19:30',
   current_date + 5,15,
   'Canlı caz ifası, qəhvə və desserts. Sakit şəbəkə gecəsi.',
   15,'music','11111111-aaaa-4aaa-8aaa-111111111103','demo-v12','["caz","musiqi"]'),
  ('demo-e4','Port Baku sushi dadımı','Yemək və içki','Bakı','Port Baku Retail Park',
   st_setsrid(st_makepoint(49.8689,40.3744),4326)::geography,
   (extract(epoch from current_date)/86400)::bigint + 6,'19:00',
   current_date + 6,10,
   'Sushi setlərinin sınağı — qrup endirimi ilə. Qastronomiya həvəskarları üçün.',
   40,'restaurant','11111111-aaaa-4aaa-8aaa-111111111106','demo-v14','["yemek","sushi"]'),
  ('demo-e5','Şənbə yoga + brunch','İdman','Bakı','Yasamal parkı',
   st_setsrid(st_makepoint(49.8531,40.3921),4326)::geography,
   (extract(epoch from current_date)/86400)::bigint + 7,'09:30',
   current_date + 7,14,
   'Açıq havada yoga məşqi, ardınca Yasamal Şirniyyat Evinə brunch.',
   null,'sport','11111111-aaaa-4aaa-8aaa-111111111108',null,'["yoga","saglamliq"]')
on conflict (id) do nothing;

-- tədbir iştirakçıları (demo userlər bir-birinin tədbirlərində)
insert into public.event_participants (event_id, profile_id, status)
values
  ('demo-e2','11111111-aaaa-4aaa-8aaa-111111111105','JOINED'),
  ('demo-e3','11111111-aaaa-4aaa-8aaa-111111111106','JOINED'),
  ('demo-e3','11111111-aaaa-4aaa-8aaa-111111111101','JOINED'),
  ('demo-e4','11111111-aaaa-4aaa-8aaa-111111111103','JOINED'),
  ('demo-e5','11111111-aaaa-4aaa-8aaa-111111111104','JOINED')
on conflict do nothing;

-- ── 5. REZERV SLOTLARI (demo restoranlar üçün növbəti 7 gün) ──────────────
insert into public.venue_slots (id, venue_id, slot_date, slot_time, capacity)
select
  'demo-slot-' || v.id || '-' || d || '-' || t,
  v.id,
  current_date + d,
  t,
  8
from public.venues v
cross join generate_series(0, 6) as d
cross join unnest(array['12:00','14:00','16:00','18:00','20:00']) as t
where v.id like 'demo-v%'
on conflict do nothing;

-- ── 6. RƏYLƏR (APPROVED — hamıya görünür) ─────────────────────────────────
insert into public.venue_reviews (id, venue_id, author_id, stars, text, status)
values
  ('demo-r1','demo-v10','11111111-aaaa-4aaa-8aaa-111111111106',5,
   'Milli menyular əla, sadəcə axşam saatları kalabax olur. Qoşa Coin endirimi də dərhal tətbiq olundu!','APPROVED'),
  ('demo-r2','demo-v10','11111111-aaaa-4aaa-8aaa-111111111101',4,
   'Atmosfer çox xoş, İçərişəhər mənzərəsi super. Xidmət bir az ləng.','APPROVED'),
  ('demo-r3','demo-v11','11111111-aaaa-4aaa-8aaa-111111111105',5,
   'Balıq təzədir, Xəzər mənzərəsi möhtəşəmdir. Balıq seçimi endirimi də yaxşı bonusdur.','APPROVED'),
  ('demo-r4','demo-v12','11111111-aaaa-4aaa-8aaa-111111111103',4,
   'Səhər menyusu uyğun qiymətlidir, kofe güclüdür. Çalışqan personal.','APPROVED'),
  ('demo-r5','demo-v14','11111111-aaaa-4aaa-8aaa-111111111106',5,
   'Set menyular dolğun, dəniz məhsulları birinci dərəcəli. Ən sevimli sushi məkanım.','APPROVED'),
  ('demo-r6','demo-v13','11111111-aaaa-4aaa-8aaa-111111111102',4,
   'Pizza xəmiri yüngüldür, 2-ci pizza 50% təklifi ailə üçün əladır.','APPROVED'),
  ('demo-r7','demo-v17','11111111-aaaa-4aaa-8aaa-111111111104',5,
   'Şəki paxlavası əsl dad! 1+1 həftə sonu təklifi çox sərfəlidir.','APPROVED')
on conflict (id) do nothing;

-- ── 7. XP HESABLARI (endirim funksiyası nümayişi üçün) ────────────────────
-- Yalnız 1 demo hesab — cari istifadəçinin hesabı deyil (RLS: öz hesabları).
-- NOT: bu, gələcək istifadəçilər üçün nümunə olaraq qeydiyyatdan keçə bilməz;
-- venue_xp_accounts profilə bağlıdır — boş saxlanılır. Yerine:
-- (boş — öz hesabın tədbir bitirmə/XP kartı ilə yığılır)
