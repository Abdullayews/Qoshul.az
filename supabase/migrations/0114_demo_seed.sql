set search_path to public, extensions;

-- ═══════════════════════════════════════════════════════════════════
-- 0114_demo_seed.sql — kurasiyalı demo kontent (0036/0041 uyğunlaşdırma).
-- Bələdçi botu + 12 seed profili + 12 məkan + 8 tur + 10 tədbir +
-- 15 paylaşım + təkləflər/kuponlar/rezervlər + demo söhbətlər.
-- Hamısı idempotentdir; seed hesabları GİRİŞSİZDİR (boş parol).
-- ═══════════════════════════════════════════════════════════════════

-- auth.users: parol BOŞ — bu hesablarla giriş MÜMKÜN DEYİL.
INSERT INTO auth.users (id, instance_id, aud, role, email, encrypted_password,
    email_confirmed_at, last_sign_in_at, raw_app_meta_data, raw_user_meta_data,
    created_at, updated_at, confirmation_token, recovery_token, email_change, email_change_token_new)
VALUES
 ('00000000-1111-4000-8000-000000000001', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'qoshul.beledci@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Qoshul","last_name":"Bələdçi"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000001', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed001@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Aysel","last_name":"Məmmədli"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000002', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed002@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Rəsul","last_name":"Quliyev"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000003', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed003@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Nərmin","last_name":"Süleymanlı"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000004', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed004@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Elvin","last_name":"Şıxıyev"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000005', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed005@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Günay","last_name":"İsayeva"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000006', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed006@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Kamran","last_name":"Nağıyev"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000007', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed007@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Ləman","last_name":"Hüseyinova"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000008', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed008@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Orxan","last_name":"Vəliyev"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-000000000009', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed009@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Səbinə","last_name":"Rzayeva"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-00000000000a', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed010@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Teymur","last_name":"Abbasov"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-00000000000b', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed011@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Zəhra","last_name":"Qasımova"}', now(), now(), '', '', '', ''),
 ('a0000000-0000-4000-8000-00000000000c', '00000000-0000-0000-0000-000000000000',
  'authenticated', 'authenticated', 'seed012@qoshul.az', '',
  now(), now(), '{"provider":"email","providers":["email"]}',
  '{"first_name":"Murad","last_name":"Paşayev"}', now(), now(), '', '', '', '')
ON CONFLICT (id) DO NOTHING;

-- Profillər (trigger avtomatik yaradır; biz detal yazırıq).
INSERT INTO public.profiles (id, username, first_name, last_name, city, bio,
    status, onboarded, profile_completed, intent_badge, xp, gender)
VALUES
 ('00000000-1111-4000-8000-000000000001', 'qoshul.beledci', 'Qoshul', 'Bələdçi',
  'Bakı', 'Sənin şəhər bələdçin — planlar, tədbirlər və Coin qaydaları haqqında soruş!',
  'working', true, true, NULL, 0, ''),
 ('a0000000-0000-4000-8000-000000000001', 'seed.aysel', 'Aysel', 'Məmmədli', 'Bakı',
  'Kofe, kitab və uzun gəzintilər. Şənbə planları üçün burada!',
  'working', true, true, 'Dostluq üçün buradayam', 260, 'Qadın'),
 ('a0000000-0000-4000-8000-000000000002', 'seed.resul', 'Rəsul', 'Quliyev', 'Bakı',
  'Dağ yürüşləri və velosiped. Hər həftə sonu marşrut axtarıram.',
  'working', true, true, 'Səyahət yoldaşı axtarıram', 410, 'Kişi'),
 ('a0000000-0000-4000-8000-000000000003', 'seed.nermin', 'Nərmin', 'Süleymanlı', 'Gəncə',
  'Rəssamam — sərgilər və sənət gecələri üçün yoldaş axtarıram.',
  'student', true, true, 'Tədbir axtarıram', 180, 'Qadın'),
 ('a0000000-0000-4000-8000-000000000004', 'seed.elvin', 'Elvin', 'Şıxıyev', 'Sumqayıt',
  'Stolüstü oyunlar, şahmat turnirləri, bilyard.',
  'working', true, true, 'Dostluq üçün buradayam', 320, 'Kişi'),
 ('a0000000-0000-4000-8000-000000000005', 'seed.gunay', 'Günay', 'İsayeva', 'Bakı',
  'Yoga və sağlam həyat tərzi. Səhər qaçışları = enerji.',
  'working', true, true, 'Dostluq üçün buradayam', 220, 'Qadın'),
 ('a0000000-0000-4000-8000-000000000006', 'seed.kamran', 'Kamran', 'Nağıyev', 'Şəki',
  'Turist bələdçisiyəm — Şəkiyi ən yaxşı mən göstərirəm!',
  'working', true, true, 'Səyahət yoldaşı axtarıram', 350, 'Kişi'),
 ('a0000000-0000-4000-8000-000000000007', 'seed.leman', 'Ləman', 'Hüseyinova', 'Xankəndi',
  'Fotoqrafiya və səyahət. Dağ çəkilişləri üçün qrup axtarıram.',
  'student', true, true, 'Tədbir axtarıram', 150, 'Qadın'),
 ('a0000000-0000-4000-8000-000000000008', 'seed.orkhan', 'Orxan', 'Vəliyev', 'Lənkəran',
  'Kaskada və dəniz. Lənkəranın ən yaxşı balıq restoranlarını bilirəm.',
  'working', true, true, 'Dostluq üçün buradayam', 190, 'Kişi'),
 ('a0000000-0000-4000-8000-000000000009', 'seed.sabina', 'Səbinə', 'Rzayeva', 'Quba',
  'Ailəvi gəzintilər və xalça muzeyləri. Qubada sizə yol göstərərəm.',
  'working', true, true, 'Dostluq üçün buradayam', 130, 'Qadın'),
 ('a0000000-0000-4000-8000-00000000000a', 'seed.teymur', 'Teymur', 'Abbasov', 'Bakı',
  'Padel və tennis. Həftəiçi axşam oyunlarına axtarıram.',
  'working', true, true, 'Tədbir axtarıram', 280, 'Kişi'),
 ('a0000000-0000-4000-8000-00000000000b', 'seed.zehra', 'Zəhra', 'Qasımova', 'Şuşa',
  'Tarix və mədəniyyət. Şuşanı gəzmək üçün planlar qururam.',
  'student', true, true, 'Səyahət yoldaşı axtarıram', 110, 'Qadın'),
 ('a0000000-0000-4000-8000-00000000000c', 'seed.murad', 'Murad', 'Paşayev', 'Bakı',
  'Canlı musiqi, caz barları və open-air konsertlər.',
  'working', true, true, 'Dostluq üçün buradayam', 240, 'Kişi')
ON CONFLICT (id) DO UPDATE SET
    username = EXCLUDED.username, first_name = EXCLUDED.first_name,
    last_name = EXCLUDED.last_name, city = EXCLUDED.city, bio = EXCLUDED.bio,
    status = EXCLUDED.status, onboarded = EXCLUDED.onboarded,
    profile_completed = EXCLUDED.profile_completed,
    intent_badge = EXCLUDED.intent_badge, xp = EXCLUDED.xp, gender = EXCLUDED.gender;

UPDATE public.profiles SET
    username = 'qoshul.beledci',
    first_name = 'Qoshul', last_name = 'Bələdçi',
    bio = 'Sənin şəhər bələdçin — planlar, tədbirlər və Coin qaydaları haqqında soruş!',
    onboarded = true, profile_completed = true
 WHERE id = '00000000-1111-4000-8000-000000000001' AND username IS DISTINCT FROM 'qoshul.beledci';

-- MBTI tipləri (16P kart görünümü üçün)
UPDATE public.profiles SET personality = '{"type": "ENFJ — Müəllim", "traits": {"E": 3, "N": 4, "F": 4, "J": 2}}'::jsonb
 WHERE id IN ('a0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000006') AND personality IS NULL;

INSERT INTO public.friendships (requester_id, addressee_id, status) VALUES
 ('a0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000005', 'ACCEPTED'),
 ('a0000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000004', 'ACCEPTED'),
 ('a0000000-0000-4000-8000-000000000003', 'a0000000-0000-4000-8000-000000000007', 'ACCEPTED'),
 ('a0000000-0000-4000-8000-000000000006', 'a0000000-0000-4000-8000-00000000000b', 'ACCEPTED'),
 ('a0000000-0000-4000-8000-000000000008', 'a0000000-0000-4000-8000-000000000009', 'ACCEPTED'),
 ('a0000000-0000-4000-8000-00000000000a', 'a0000000-0000-4000-8000-00000000000c', 'ACCEPTED')
ON CONFLICT (requester_id, addressee_id) DO NOTHING;

-- ═══════════════ 2. 12 PARTNYOR MƏKAN ═══════════════
INSERT INTO public.venues (id, name, category, address, city, deal, hours, image,
    price_range, auto_accept, rating, reviews_count, open_from, open_to,
    discount_percent, xp_per_azn, max_discount_percent, min_bill_azn, location, managed_by)
VALUES
 ('seed-venue-01', 'Nar Qalereya Kafe', 'Kafe', 'Nizami küç. 58, İçərişəhər', 'Bakı',
  'Qoshul istifadəçilərinə 15% endirim', '09:00-23:00', 'coffee', '₼₼', true, 4.8, 124,
  9, 23, 15, 10, 15, 10, st_setsrid(st_makepoint(49.835, 40.366), 4326)::geography, NULL),
 ('seed-venue-02', 'Xəzər Balıq Evi', 'Restoran', 'Səbail rayonu, Neftçilər pr. 21', 'Bakı',
  'Axşam yeməyində 10% endirim', '11:00-00:00', 'coffee', '₼₼₼', true, 4.6, 89,
  11, 24, 10, 8, 12, 20, st_setsrid(st_makepoint(49.872, 40.378), 4326)::geography, NULL),
 ('seed-venue-03', 'Dərviş Çay Evi', 'Çay evi', 'Kichik Qala küç. 12, İçərişəhər', 'Bakı',
  'Çay dəstində 20% endirim', '10:00-22:00', 'coffee', '₼', true, 4.9, 210,
  10, 22, 20, 12, 20, 5, st_setsrid(st_makepoint(49.834, 40.365), 4326)::geography, NULL),
 ('seed-venue-04', 'Qobustan Otel & Spa', 'Otel', 'Qobustan şossesi, km 5', 'Bakı',
  'Spa girişində 15% endirim', '24/7', 'night_city', '₼₼₼', false, 4.5, 67,
  0, 24, 15, 10, 15, 50, st_setsrid(st_makepoint(49.371, 40.074), 4326)::geography, NULL),
 ('seed-venue-05', 'Zaqulba GamesPark', 'Əyləncə Mərkəzi', 'Zaqulba, Dənizkənarı 12', 'Bakı',
  'Bowling 2x1 biletlər çənbə günü', '10:00-23:00', 'padel', '₼₼', true, 4.4, 143,
  10, 23, 25, 8, 25, 15, st_setsrid(st_makepoint(50.003, 40.452), 4326)::geography, NULL),
 ('seed-venue-06', 'Mərdəkan Velopark', 'İdman', 'Mərdəkan, Novxanı yolu 3', 'Bakı',
  'Velosiped saatı 15% endirim', '08:00-20:00', 'padel', '₼', true, 4.7, 95,
  8, 20, 15, 10, 15, 8, st_setsrid(st_makepoint(50.124, 40.422), 4326)::geography, NULL),
 ('seed-venue-07', 'Şəki Xan Sarayı Qonaq Evi', 'Otel', 'Şəki, Yuxarı baş məhəllə', 'Şəki',
  '2 gecəlik qalıqda 10% endirim', '24/7', 'night_city', '₼₼', false, 4.8, 76,
  0, 24, 10, 10, 10, 60, st_setsrid(st_makepoint(47.197, 41.194), 4326)::geography, NULL),
 ('seed-venue-08', 'Gəncə Pəhləvan Çayxanası', 'Çay evi', 'Gəncə, Atatürk pr. 45', 'Gəncə',
  'Səhər çənməsində 15% endirim', '07:00-23:00', 'coffee', '₼', true, 4.7, 156,
  7, 23, 15, 10, 15, 6, st_setsrid(st_makepoint(46.36, 40.683), 4326)::geography, NULL),
 ('seed-venue-09', 'Lənkəran Nar Bağı Restoranı', 'Restoran', 'Lənkəran, Xanbulan yolu 7', 'Lənkəran',
  'Nar dadlı menydə 12% endirim', '10:00-22:00', 'coffee', '₼₼', true, 4.6, 84,
  10, 22, 12, 8, 12, 15, st_setsrid(st_makepoint(48.845, 38.753), 4326)::geography, NULL),
 ('seed-venue-10', 'Quba Toxuculuq Atelyesi', 'Hədiyyə', 'Quba, Şəhər mərkəzi 18', 'Quba',
  'Xalça atelyesində 10% endirim', '09:00-19:00', 'coffee', '₼', true, 4.5, 61,
  9, 19, 10, 8, 10, 10, st_setsrid(st_makepoint(48.514, 41.355), 4326)::geography, NULL),
 ('seed-venue-11', 'Sumqayıt Coworking Loft', 'Coworking', 'Sumqayıt, Səməd Vurğun 33', 'Sumqayıt',
  'Günlük iş yeri 20% endirim', '08:00-22:00', 'tech', '₼', true, 4.3, 48,
  8, 22, 20, 12, 20, 5, st_setsrid(st_makepoint(49.618, 40.586), 4326)::geography, NULL),
 ('seed-venue-12', 'Şuşa Sənət Kafe', 'Kafe', 'Şuşa, Mərkəz küç. 9', 'Şuşa',
  'Milli şirniyyatlarda 15% endirim', '09:00-21:00', 'coffee', '₼', true, 4.9, 132,
  9, 21, 15, 10, 15, 5, st_setsrid(st_makepoint(46.759, 39.823), 4326)::geography, NULL)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.venues (id, name, category, address, city, deal, hours, image,
    price_range, auto_accept, rating, reviews_count, open_from, open_to,
    discount_percent, xp_per_azn, max_discount_percent, min_bill_azn, location, managed_by)
VALUES
 ('seed-venue-01', 'Nar Qalereya Kafe', 'Kafe', 'Nizami küç. 58, İçərişəhər', 'Bakı',
  'Qoshul istifadəçilərinə 15% endirim', '09:00-23:00', 'coffee', '₼₼', true, 4.8, 124,
  9, 23, 15, 10, 15, 10, st_setsrid(st_makepoint(49.835, 40.366), 4326)::geography, NULL),
 ('seed-venue-02', 'Xəzər Balıq Evi', 'Restoran', 'Səbail rayonu, Neftçilər pr. 21', 'Bakı',
  'Axşam yeməyində 10% endirim', '11:00-00:00', 'coffee', '₼₼₼', true, 4.6, 89,
  11, 24, 10, 8, 12, 20, st_setsrid(st_makepoint(49.872, 40.378), 4326)::geography, NULL),
 ('seed-venue-03', 'Dərviş Çay Evi', 'Çay evi', 'Kichik Qala küç. 12, İçərişəhər', 'Bakı',
  'Çay dəstində 20% endirim', '10:00-22:00', 'coffee', '₼', true, 4.9, 210,
  10, 22, 20, 12, 20, 5, st_setsrid(st_makepoint(49.834, 40.365), 4326)::geography, NULL),
 ('seed-venue-04', 'Qobustan Otel & Spa', 'Otel', 'Qobustan şossesi, km 5', 'Bakı',
  'Spa girişində 15% endirim', '24/7', 'night_city', '₼₼₼', false, 4.5, 67,
  0, 24, 15, 10, 15, 50, st_setsrid(st_makepoint(49.371, 40.074), 4326)::geography, NULL),
 ('seed-venue-05', 'Zaqulba GamesPark', 'Əyləncə Mərkəzi', 'Zaqulba, Dənizkənarı 12', 'Bakı',
  'Bowling 2x1 biletlər çənbə günü', '10:00-23:00', 'padel', '₼₼', true, 4.4, 143,
  10, 23, 25, 8, 25, 15, st_setsrid(st_makepoint(50.003, 40.452), 4326)::geography, NULL),
 ('seed-venue-06', 'Mərdəkan Velopark', 'İdman', 'Mərdəkan, Novxanı yolu 3', 'Bakı',
  'Velosiped saatı 15% endirim', '08:00-20:00', 'padel', '₼', true, 4.7, 95,
  8, 20, 15, 10, 15, 8, st_setsrid(st_makepoint(50.124, 40.422), 4326)::geography, NULL),
 ('seed-venue-07', 'Şəki Xan Sarayı Qonaq Evi', 'Otel', 'Şəki, Yuxarı baş məhəllə', 'Şəki',
  '2 gecəlik qalıqda 10% endirim', '24/7', 'night_city', '₼₼', false, 4.8, 76,
  0, 24, 10, 10, 10, 60, st_setsrid(st_makepoint(47.197, 41.194), 4326)::geography, NULL),
 ('seed-venue-08', 'Gəncə Pəhləvan Çayxanası', 'Çay evi', 'Gəncə, Atatürk pr. 45', 'Gəncə',
  'Səhər çənməsində 15% endirim', '07:00-23:00', 'coffee', '₼', true, 4.7, 156,
  7, 23, 15, 10, 15, 6, st_setsrid(st_makepoint(46.36, 40.683), 4326)::geography, NULL),
 ('seed-venue-09', 'Lənkəran Nar Bağı Restoranı', 'Restoran', 'Lənkəran, Xanbulan yolu 7', 'Lənkəran',
  'Nar dadlı menydə 12% endirim', '10:00-22:00', 'coffee', '₼₼', true, 4.6, 84,
  10, 22, 12, 8, 12, 15, st_setsrid(st_makepoint(48.845, 38.753), 4326)::geography, NULL),
 ('seed-venue-10', 'Quba Toxuculuq Atelyesi', 'Hədiyyə', 'Quba, Şəhər mərkəzi 18', 'Quba',
  'Xalça atelyesində 10% endirim', '09:00-19:00', 'coffee', '₼', true, 4.5, 61,
  9, 19, 10, 8, 10, 10, st_setsrid(st_makepoint(48.514, 41.355), 4326)::geography, NULL),
 ('seed-venue-11', 'Sumqayıt Coworking Loft', 'Coworking', 'Sumqayıt, Səməd Vurğun 33', 'Sumqayıt',
  'Günlük iş yeri 20% endirim', '08:00-22:00', 'tech', '₼', true, 4.3, 48,
  8, 22, 20, 12, 20, 5, st_setsrid(st_makepoint(49.618, 40.586), 4326)::geography, NULL),
 ('seed-venue-12', 'Şuşa Sənət Kafe', 'Kafe', 'Şuşa, Mərkəz küç. 9', 'Şuşa',
  'Milli şirniyyatlarda 15% endirim', '09:00-21:00', 'coffee', '₼', true, 4.9, 132,
  9, 21, 15, 10, 15, 5, st_setsrid(st_makepoint(46.759, 39.823), 4326)::geography, NULL)
ON CONFLICT (id) DO NOTHING;

-- ═══════════════ 3. 8 TUR / EKSKURSİYA (V2 tours) ═══════════════
INSERT INTO public.tours (id, organizer_id, organizer_type, title, category, company,
    description, route_points, duration_text, start_datetime, price_azn,
    included_services, max_participants, start_point, lat, lng)
VALUES
 ('seed-tur-01', 'a0000000-0000-4000-8000-000000000006', 'community_user',
  'Şəki-Gəncə mədəniyyət marafonu', 'Mədəniyyət', 'Şəki Bələdçi Klubu',
  'Xan sarayı, miniatür aləm, Gəncə tarixi mərkəz — 2 günlük rəngarəng marşrut.',
  '["Bakı","Şəki","Gəncə"]', '2 gün / 1 gecə', now() + interval '5 days', 89,
  '["Nəqliyyat","Bələdçi","Səhər yeməyi"]', 20, 'Bakı, 28 May metrosu', 40.4093, 49.8671),
 ('seed-tur-02', 'a0000000-0000-4000-8000-000000000002', 'community_user',
  'Şahdağ dəniz səyahəti', 'Təbiət', 'Dağ Klubu',
  'Şahdağda gündəlik gəzinti, teleferik və dağ restoranında nahar.',
  '["Bakı","Quba","Şahdağ"]', '1 gün', now() + interval '3 days', 65,
  '["Nəqliyyat","Bələdçi","Nahar"]', 25, 'Bakı, Gənclik Mall', 40.4093, 49.8671),
 ('seed-tur-03', 'a0000000-0000-4000-8000-00000000000b', 'community_user',
  'Şuşa ilə tanışlıq səfəri', 'Tarix', 'Qarabağ Tur',
  'Şuşa qalası, Xan qızı bulağı, Cıdır düzü — bərpa olunan tarixin izi ilə.',
  '["Bakı","Füzuli","Şuşa"]', '1 gün', now() + interval '8 days', 45,
  '["Nəqliyyat","Bələdçi"]', 30, 'Bakı, Alat avtovağzalı', 40.4093, 49.8671),
 ('seed-tur-04', 'a0000000-0000-4000-8000-000000000008', 'community_user',
  'Lənkəran çay plantasiyaları', 'Təbiət', 'Lənkəran Travel',
  'Çay fabriki, Xanbulan gölü, Hirkan Milli Parkı — 2 günlük yaşıllıq marşrutu.',
  '["Bakı","Lənkəran","Astara"]', '2 gün / 1 gecə', now() + interval '12 days', 95,
  '["Nəqliyyat","Bələdçi","Səhər yeməyi","Otel"]', 18, 'Bakı, 20 Yanvar metrosu', 40.4093, 49.8671),
 ('seed-tur-05', 'a0000000-0000-4000-8000-000000000004', 'community_user',
  'İçərişəhər foto-səyahəti', 'Foto', 'Baku Photo Walk',
  'Qız qalası, Şirvanşahlar sarayı, kis küçələri — fotoqraf bələdçi ilə.',
  '["Bakı"]', '3 saat', now() + interval '2 days', 25,
  '["Bələdçi","Fotoçəkiliş"]', 15, 'İçərişəhər, Qoşа Qapısı', 40.3660, 49.8350),
 ('seed-tur-06', 'a0000000-0000-4000-8000-00000000000a', 'community_user',
  'Qəbələ avantur həftəsonu', 'İdman', 'Adventure AZ',
  'Nohur gölü, Tufan dağ kompleksi, yamac paraşütü (əlavə ödənişlə).',
  '["Bakı","Qəbələ"]', '2 gün / 1 gecə', now() + interval '9 days', 110,
  '["Nəqliyyat","Bələdçi","Səhər yeməyi"]', 20, 'Bakı, Koroglu metrosu', 40.4093, 49.8671),
 ('seed-tur-07', 'a0000000-0000-4000-8000-000000000007', 'community_user',
  'Quba xalça və almalıq yolu', 'Mədəniyyət', 'Quba Guide',
  'Xalça muzeyi, Qırmızı kənd, almalıq bağlarında çay fasiləsi.',
  '["Bakı","Quba","Qusar"]', '1 gün', now() + interval '6 days', 40,
  '["Nəqliyyat","Bələdçi","Çay fasiləsi"]', 28, 'Bakı, Bakıxanov dairəsi', 40.4093, 49.8671),
 ('seed-tur-08', 'a0000000-0000-4000-8000-000000000001', 'community_user',
  'Abşeron gün batımı veloturu', 'İdman', 'Baku Riders',
  'Bibiheybət, Ateshgah, Yanar dağ — gün batımında velosiped gəzintisi.',
  '["Bakı","Suraxanı","Yanar dağ"]', '4 saat', now() + interval '4 days', 0,
  '["Bələdçi","Velosiped"]', 16, 'Bakı bulvarı, Crystal Hall yanı', 40.4093, 49.8671)
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.tours (id, organizer_id, organizer_type, title, category, company,
    description, route_points, duration_text, start_datetime, price_azn,
    included_services, max_participants, start_point, lat, lng)
VALUES
 ('seed-tur-01', 'a0000000-0000-4000-8000-000000000006', 'community_user',
  'Şəki-Gəncə mədəniyyət marafonu', 'Mədəniyyət', 'Şəki Bələdçi Klubu',
  'Xan sarayı, miniatür aləm, Gəncə tarixi mərkəz — 2 günlük rəngarəng marşrut.',
  '["Bakı","Şəki","Gəncə"]', '2 gün / 1 gecə', now() + interval '5 days', 89,
  '["Nəqliyyat","Bələdçi","Səhər yeməyi"]', 20, 'Bakı, 28 May metrosu', 40.4093, 49.8671),
 ('seed-tur-02', 'a0000000-0000-4000-8000-000000000002', 'community_user',
  'Şahdağ dəniz səyahəti', 'Təbiət', 'Dağ Klubu',
  'Şahdağda gündəlik gəzinti, teleferik və dağ restoranında nahar.',
  '["Bakı","Quba","Şahdağ"]', '1 gün', now() + interval '3 days', 65,
  '["Nəqliyyat","Bələdçi","Nahar"]', 25, 'Bakı, Gənclik Mall', 40.4093, 49.8671),
 ('seed-tur-03', 'a0000000-0000-4000-8000-00000000000b', 'community_user',
  'Şuşa ilə tanışlıq səfəri', 'Tarix', 'Qarabağ Tur',
  'Şuşa qalası, Xan qızı bulağı, Cıdır düzü — bərpa olunan tarixin izi ilə.',
  '["Bakı","Füzuli","Şuşa"]', '1 gün', now() + interval '8 days', 45,
  '["Nəqliyyat","Bələdçi"]', 30, 'Bakı, Alat avtovağzalı', 40.4093, 49.8671),
 ('seed-tur-04', 'a0000000-0000-4000-8000-000000000008', 'community_user',
  'Lənkəran çay plantasiyaları', 'Təbiət', 'Lənkəran Travel',
  'Çay fabriki, Xanbulan gölü, Hirkan Milli Parkı — 2 günlük yaşıllıq marşrutu.',
  '["Bakı","Lənkəran","Astara"]', '2 gün / 1 gecə', now() + interval '12 days', 95,
  '["Nəqliyyat","Bələdçi","Səhər yeməyi","Otel"]', 18, 'Bakı, 20 Yanvar metrosu', 40.4093, 49.8671),
 ('seed-tur-05', 'a0000000-0000-4000-8000-000000000004', 'community_user',
  'İçərişəhər foto-səyahəti', 'Foto', 'Baku Photo Walk',
  'Qız qalası, Şirvanşahlar sarayı, kis küçələri — fotoqraf bələdçi ilə.',
  '["Bakı"]', '3 saat', now() + interval '2 days', 25,
  '["Bələdçi","Fotoçəkiliş"]', 15, 'İçərişəhər, Qoşа Qapısı', 40.3660, 49.8350),
 ('seed-tur-06', 'a0000000-0000-4000-8000-00000000000a', 'community_user',
  'Qəbələ avantur həftəsonu', 'İdman', 'Adventure AZ',
  'Nohur gölü, Tufan dağ kompleksi, yamac paraşütü (əlavə ödənişlə).',
  '["Bakı","Qəbələ"]', '2 gün / 1 gecə', now() + interval '9 days', 110,
  '["Nəqliyyat","Bələdçi","Səhər yeməyi"]', 20, 'Bakı, Koroglu metrosu', 40.4093, 49.8671),
 ('seed-tur-07', 'a0000000-0000-4000-8000-000000000007', 'community_user',
  'Quba xalça və almalıq yolu', 'Mədəniyyət', 'Quba Guide',
  'Xalça muzeyi, Qırmızı kənd, almalıq bağlarında çay fasiləsi.',
  '["Bakı","Quba","Qusar"]', '1 gün', now() + interval '6 days', 40,
  '["Nəqliyyat","Bələdçi","Çay fasiləsi"]', 28, 'Bakı, Bakıxanov dairəsi', 40.4093, 49.8671),
 ('seed-tur-08', 'a0000000-0000-4000-8000-000000000001', 'community_user',
  'Abşeron gün batımı veloturu', 'İdman', 'Baku Riders',
  'Bibiheybət, Ateshgah, Yanar dağ — gün batımında velosiped gəzintisi.',
  '["Bakı","Suraxanı","Yanar dağ"]', '4 saat', now() + interval '4 days', 0,
  '["Bələdçi","Velosiped"]', 16, 'Bakı bulvarı, Crystal Hall yanı', 40.4093, 49.8671)
ON CONFLICT (id) DO NOTHING;

-- Tur iştirakçıları (canlı yer sayğacı üçün)
INSERT INTO public.tour_participants (tour_id, profile_id)
SELECT v.tour_id, v.profile_id FROM (VALUES
 ('seed-tur-01', 'a0000000-0000-4000-8000-000000000001'::uuid),
 ('seed-tur-01', 'a0000000-0000-4000-8000-000000000003'::uuid),
 ('seed-tur-01', 'a0000000-0000-4000-8000-000000000007'::uuid),
 ('seed-tur-01', 'a0000000-0000-4000-8000-00000000000b'::uuid),
 ('seed-tur-02', 'a0000000-0000-4000-8000-000000000002'::uuid),
 ('seed-tur-02', 'a0000000-0000-4000-8000-000000000004'::uuid),
 ('seed-tur-02', 'a0000000-0000-4000-8000-00000000000a'::uuid),
 ('seed-tur-03', 'a0000000-0000-4000-8000-00000000000b'::uuid),
 ('seed-tur-03', 'a0000000-0000-4000-8000-000000000009'::uuid),
 ('seed-tur-05', 'a0000000-0000-4000-8000-000000000007'::uuid),
 ('seed-tur-05', 'a0000000-0000-4000-8000-000000000001'::uuid),
 ('seed-tur-06', 'a0000000-0000-4000-8000-00000000000a'::uuid),
 ('seed-tur-06', 'a0000000-0000-4000-8000-000000000006'::uuid),
 ('seed-tur-07', 'a0000000-0000-4000-8000-000000000009'::uuid),
 ('seed-tur-08', 'a0000000-0000-4000-8000-000000000002'::uuid),
 ('seed-tur-08', 'a0000000-0000-4000-8000-00000000000c'::uuid)
) AS v(tour_id, profile_id)
ON CONFLICT (tour_id, profile_id) DO NOTHING;

INSERT INTO public.tour_participants (tour_id, profile_id)
SELECT v.tour_id, v.profile_id FROM (VALUES
 ('seed-tur-01', 'a0000000-0000-4000-8000-000000000001'::uuid),
 ('seed-tur-01', 'a0000000-0000-4000-8000-000000000003'::uuid),
 ('seed-tur-01', 'a0000000-0000-4000-8000-000000000007'::uuid),
 ('seed-tur-01', 'a0000000-0000-4000-8000-00000000000b'::uuid),
 ('seed-tur-02', 'a0000000-0000-4000-8000-000000000002'::uuid),
 ('seed-tur-02', 'a0000000-0000-4000-8000-000000000004'::uuid),
 ('seed-tur-02', 'a0000000-0000-4000-8000-00000000000a'::uuid),
 ('seed-tur-03', 'a0000000-0000-4000-8000-00000000000b'::uuid),
 ('seed-tur-03', 'a0000000-0000-4000-8000-000000000009'::uuid),
 ('seed-tur-05', 'a0000000-0000-4000-8000-000000000007'::uuid),
 ('seed-tur-05', 'a0000000-0000-4000-8000-000000000001'::uuid),
 ('seed-tur-06', 'a0000000-0000-4000-8000-00000000000a'::uuid),
 ('seed-tur-06', 'a0000000-0000-4000-8000-000000000006'::uuid),
 ('seed-tur-07', 'a0000000-0000-4000-8000-000000000009'::uuid),
 ('seed-tur-08', 'a0000000-0000-4000-8000-000000000002'::uuid),
 ('seed-tur-08', 'a0000000-0000-4000-8000-00000000000c'::uuid)
) AS v(tour_id, profile_id)
ON CONFLICT (tour_id, profile_id) DO NOTHING;

-- ═══════════════ 4. 10 İCMA TƏDBİRİ (keçmiş + gələcək) ═══════════════
INSERT INTO public.events (id, title, category, city, location, location_geo,
    epoch_day, event_time, event_date, capacity, description, price_azn,
    age_limit, language, level, format, approval, recurring, image, host_profile_id)
VALUES
 ('seed-evt-01', 'Şənbə səhəri İçərişəhər gəzintisi', 'Gəzinti', 'Bakı', 'İçərişəhər, Qoşа Qapısı',
  st_setsrid(st_makepoint(49.8350, 40.3660), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 2, '10:00', current_date + 2, 20,
  'Kis küçələrində rəngarəng gəzinti, sonunda çay evində görüş.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'coffee', 'a0000000-0000-4000-8000-000000000001'),
 ('seed-evt-02', 'Bulvarda səhər qaçışı', 'İdman', 'Bakı', 'Bakı Bulvarı, Milli Park girişi',
  st_setsrid(st_makepoint(49.8680, 40.3670), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 1, '07:30', current_date + 1, 25,
  '5 km asan temp + 10 km seçim. Yeni başlayanlar üçün qrup da var.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'padel', 'a0000000-0000-4000-8000-000000000005'),
 ('seed-evt-03', 'Stolüstü oyunlar gecəsi', 'Oyun', 'Bakı', 'Sumqayıt Coworking Loft, Səməd Vurğun 33',
  st_setsrid(st_makepoint(49.6180, 40.5860), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 3, '19:00', current_date + 3, 16,
  'Katlımma, Kaskadiyer, Uno — gülüş zəmanətli.', 5,
  '16+', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'padel', 'a0000000-0000-4000-8000-000000000004'),
 ('seed-evt-04', 'Şəkidə xalça sənəti workshop', 'Sənət', 'Şəki', 'Şəki Xan Sarayı yanında atelye',
  st_setsrid(st_makepoint(47.1970, 41.1940), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 7, '14:00', current_date + 7, 12,
  'Xalça toxuma ənənələri — öz mini-xalçanı toxu.', 20,
  'Hamı üçün', 'Azərbaycan dili', 'Başlanğıc', 'Oflayn', false, 'Bir dəfəlik',
  'tech', 'a0000000-0000-4000-8000-000000000006'),
 ('seed-evt-05', 'Padel turniri — cütlüklər', 'İdman', 'Bakı', 'Zaqulba Padel Klubu',
  st_setsrid(st_makepoint(49.8500, 40.4780), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 5, '18:00', current_date + 5, 24,
  'Maraqlı səviyyəli cütlük turniri — 4 oyun zəmanəti.', 15,
  '16+', 'Azərbaycan dili', 'Orta', 'Oflayn', false, 'Bir dəfəlik',
  'padel', 'a0000000-0000-4000-8000-00000000000a'),
 ('seed-evt-06', 'Gəncədə şeir axşamı', 'Mədəniyyət', 'Gəncə', 'Gəncə Dövlət Dram Teatrı lobbi',
  st_setsrid(st_makepoint(46.3600, 40.6830), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 9, '19:30', current_date + 9, 30,
  'Müasir Azərbaycan şeiri — açıq mikrofon.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'coffee', 'a0000000-0000-4000-8000-000000000003'),
 ('seed-evt-07', 'Caz gecəsi — canlı musiqi', 'Musiqi', 'Bakı', 'Dərviş Çay Evi, İçərişəhər',
  st_setsrid(st_makepoint(49.8340, 40.3650), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 4, '20:00', current_date + 4, 40,
  'Baku Jazz Trio + açıq improvizasiya.', 10,
  '18+', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'night_city', 'a0000000-0000-4000-8000-00000000000c'),
 -- KEÇMİŞ uğurlu görüşlər (social proof: „Keçmiş Uğurlu Görüşlər“ arxivi)
 ('seed-evt-08', 'Yanvarda Xankəndi qar turu', 'Təbiət', 'Xankəndi', 'Xankəndi, Meydan',
  st_setsrid(st_makepoint(46.7590, 39.8230), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint - 20, '09:00', current_date - 20, 22,
  'Qarlı dağ marşrutu — 18 nəfər iştirak etdi, hamısı geri qayıtdı.', 30,
  'Hamı üçün', 'Azərbaycan dili', 'Orta', 'Oflayn', false, 'Bir dəfəlik',
  'friends_baku', 'a0000000-0000-4000-8000-000000000007'),
 ('seed-evt-09', 'Lənkəran nar festivalı', 'Mədəniyyət', 'Lənkəran', 'Lənkəran, Meydan',
  st_setsrid(st_makepoint(48.8450, 38.7530), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint - 12, '11:00', current_date - 12, 50,
  'Nar yarmarkası, milli rəqslər, uşaq yarışları — şəhər bayramı oldu.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'coffee', 'a0000000-0000-4000-8000-000000000008'),
 ('seed-evt-10', 'Quba almalıqında piknik', 'Təbiət', 'Quba', 'Quba, Almalıq bağı',
  st_setsrid(st_makepoint(48.5140, 41.3550), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint - 6, '12:00', current_date - 6, 18,
  'Alma yığımı + bağ çayı + ailəvi piknik — 16 nəfər iştirak etdi.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'friends_baku', 'a0000000-0000-4000-8000-000000000009')
ON CONFLICT (id) DO NOTHING;

INSERT INTO public.events (id, title, category, city, location, location_geo,
    epoch_day, event_time, event_date, capacity, description, price_azn,
    age_limit, language, level, format, approval, recurring, image, host_profile_id)
VALUES
 ('seed-evt-01', 'Şənbə səhəri İçərişəhər gəzintisi', 'Gəzinti', 'Bakı', 'İçərişəhər, Qoşа Qapısı',
  st_setsrid(st_makepoint(49.8350, 40.3660), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 2, '10:00', current_date + 2, 20,
  'Kis küçələrində rəngarəng gəzinti, sonunda çay evində görüş.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'coffee', 'a0000000-0000-4000-8000-000000000001'),
 ('seed-evt-02', 'Bulvarda səhər qaçışı', 'İdman', 'Bakı', 'Bakı Bulvarı, Milli Park girişi',
  st_setsrid(st_makepoint(49.8680, 40.3670), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 1, '07:30', current_date + 1, 25,
  '5 km asan temp + 10 km seçim. Yeni başlayanlar üçün qrup da var.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'padel', 'a0000000-0000-4000-8000-000000000005'),
 ('seed-evt-03', 'Stolüstü oyunlar gecəsi', 'Oyun', 'Bakı', 'Sumqayıt Coworking Loft, Səməd Vurğun 33',
  st_setsrid(st_makepoint(49.6180, 40.5860), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 3, '19:00', current_date + 3, 16,
  'Katlımma, Kaskadiyer, Uno — gülüş zəmanətli.', 5,
  '16+', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'padel', 'a0000000-0000-4000-8000-000000000004'),
 ('seed-evt-04', 'Şəkidə xalça sənəti workshop', 'Sənət', 'Şəki', 'Şəki Xan Sarayı yanında atelye',
  st_setsrid(st_makepoint(47.1970, 41.1940), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 7, '14:00', current_date + 7, 12,
  'Xalça toxuma ənənələri — öz mini-xalçanı toxu.', 20,
  'Hamı üçün', 'Azərbaycan dili', 'Başlanğıc', 'Oflayn', false, 'Bir dəfəlik',
  'tech', 'a0000000-0000-4000-8000-000000000006'),
 ('seed-evt-05', 'Padel turniri — cütlüklər', 'İdman', 'Bakı', 'Zaqulba Padel Klubu',
  st_setsrid(st_makepoint(49.8500, 40.4780), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 5, '18:00', current_date + 5, 24,
  'Maraqlı səviyyəli cütlük turniri — 4 oyun zəmanəti.', 15,
  '16+', 'Azərbaycan dili', 'Orta', 'Oflayn', false, 'Bir dəfəlik',
  'padel', 'a0000000-0000-4000-8000-00000000000a'),
 ('seed-evt-06', 'Gəncədə şeir axşamı', 'Mədəniyyət', 'Gəncə', 'Gəncə Dövlət Dram Teatrı lobbi',
  st_setsrid(st_makepoint(46.3600, 40.6830), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 9, '19:30', current_date + 9, 30,
  'Müasir Azərbaycan şeiri — açıq mikrofon.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'coffee', 'a0000000-0000-4000-8000-000000000003'),
 ('seed-evt-07', 'Caz gecəsi — canlı musiqi', 'Musiqi', 'Bakı', 'Dərviş Çay Evi, İçərişəhər',
  st_setsrid(st_makepoint(49.8340, 40.3650), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint + 4, '20:00', current_date + 4, 40,
  'Baku Jazz Trio + açıq improvizasiya.', 10,
  '18+', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'night_city', 'a0000000-0000-4000-8000-00000000000c'),
 -- KEÇMİŞ uğurlu görüşlər (social proof: „Keçmiş Uğurlu Görüşlər“ arxivi)
 ('seed-evt-08', 'Yanvarda Xankəndi qar turu', 'Təbiət', 'Xankəndi', 'Xankəndi, Meydan',
  st_setsrid(st_makepoint(46.7590, 39.8230), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint - 20, '09:00', current_date - 20, 22,
  'Qarlı dağ marşrutu — 18 nəfər iştirak etdi, hamısı geri qayıtdı.', 30,
  'Hamı üçün', 'Azərbaycan dili', 'Orta', 'Oflayn', false, 'Bir dəfəlik',
  'friends_baku', 'a0000000-0000-4000-8000-000000000007'),
 ('seed-evt-09', 'Lənkəran nar festivalı', 'Mədəniyyət', 'Lənkəran', 'Lənkəran, Meydan',
  st_setsrid(st_makepoint(48.8450, 38.7530), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint - 12, '11:00', current_date - 12, 50,
  'Nar yarmarkası, milli rəqslər, uşaq yarışları — şəhər bayramı oldu.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'coffee', 'a0000000-0000-4000-8000-000000000008'),
 ('seed-evt-10', 'Quba almalıqında piknik', 'Təbiət', 'Quba', 'Quba, Almalıq bağı',
  st_setsrid(st_makepoint(48.5140, 41.3550), 4326)::geography,
  (extract(epoch from now()) / 86400)::bigint - 6, '12:00', current_date - 6, 18,
  'Alma yığımı + bağ çayı + ailəvi piknik — 16 nəfər iştirak etdi.', 0,
  'Hamı üçün', 'Azərbaycan dili', 'Hamı üçün', 'Oflayn', false, 'Bir dəfəlik',
  'friends_baku', 'a0000000-0000-4000-8000-000000000009')
ON CONFLICT (id) DO NOTHING;

-- Keçmiş tədbirlərin iştirakçıları (avatar stack + social proof)
INSERT INTO public.event_participants (event_id, profile_id, status, checked_in_at)
SELECT v.event_id, v.profile_id, 'JOINED', now() FROM (VALUES
 ('seed-evt-08', 'a0000000-0000-4000-8000-000000000007'::uuid),
 ('seed-evt-08', 'a0000000-0000-4000-8000-00000000000b'::uuid),
 ('seed-evt-08', 'a0000000-0000-4000-8000-000000000002'::uuid),
 ('seed-evt-09', 'a0000000-0000-4000-8000-000000000008'::uuid),
 ('seed-evt-09', 'a0000000-0000-4000-8000-000000000009'::uuid),
 ('seed-evt-10', 'a0000000-0000-4000-8000-000000000009'::uuid),
 ('seed-evt-10', 'a0000000-0000-4000-8000-000000000004'::uuid)
) AS v(event_id, profile_id)
ON CONFLICT (event_id, profile_id) DO NOTHING;

INSERT INTO public.event_participants (event_id, profile_id, status, checked_in_at)
SELECT v.event_id, v.profile_id, 'JOINED', now() FROM (VALUES
 ('seed-evt-08', 'a0000000-0000-4000-8000-000000000007'::uuid),
 ('seed-evt-08', 'a0000000-0000-4000-8000-00000000000b'::uuid),
 ('seed-evt-08', 'a0000000-0000-4000-8000-000000000002'::uuid),
 ('seed-evt-09', 'a0000000-0000-4000-8000-000000000008'::uuid),
 ('seed-evt-09', 'a0000000-0000-4000-8000-000000000009'::uuid),
 ('seed-evt-10', 'a0000000-0000-4000-8000-000000000009'::uuid),
 ('seed-evt-10', 'a0000000-0000-4000-8000-000000000004'::uuid)
) AS v(event_id, profile_id)
ON CONFLICT (event_id, profile_id) DO NOTHING;

-- Gələcək tədbirlərə qoşulmalar (canlı sayğac üçün)
INSERT INTO public.event_participants (event_id, profile_id, status)
SELECT v.event_id, v.profile_id, 'JOINED' FROM (VALUES
 ('seed-evt-01', 'a0000000-0000-4000-8000-000000000003'::uuid),
 ('seed-evt-01', 'a0000000-0000-4000-8000-000000000007'::uuid),
 ('seed-evt-02', 'a0000000-0000-4000-8000-000000000005'::uuid),
 ('seed-evt-02', 'a0000000-0000-4000-8000-000000000001'::uuid),
 ('seed-evt-03', 'a0000000-0000-4000-8000-000000000004'::uuid),
 ('seed-evt-04', 'a0000000-0000-4000-8000-000000000006'::uuid),
 ('seed-evt-05', 'a0000000-0000-4000-8000-00000000000a'::uuid),
 ('seed-evt-07', 'a0000000-0000-4000-8000-00000000000c'::uuid)
) AS v(event_id, profile_id)
ON CONFLICT (event_id, profile_id) DO NOTHING;

INSERT INTO public.event_participants (event_id, profile_id, status)
SELECT v.event_id, v.profile_id, 'JOINED' FROM (VALUES
 ('seed-evt-01', 'a0000000-0000-4000-8000-000000000003'::uuid),
 ('seed-evt-01', 'a0000000-0000-4000-8000-000000000007'::uuid),
 ('seed-evt-02', 'a0000000-0000-4000-8000-000000000005'::uuid),
 ('seed-evt-02', 'a0000000-0000-4000-8000-000000000001'::uuid),
 ('seed-evt-03', 'a0000000-0000-4000-8000-000000000004'::uuid),
 ('seed-evt-04', 'a0000000-0000-4000-8000-000000000006'::uuid),
 ('seed-evt-05', 'a0000000-0000-4000-8000-00000000000a'::uuid),
 ('seed-evt-07', 'a0000000-0000-4000-8000-00000000000c'::uuid)
) AS v(event_id, profile_id)
ON CONFLICT (event_id, profile_id) DO NOTHING;

-- ═══════════════ 5. 15 İCMA PAYLAŞIMI ═══════════════
INSERT INTO community_posts (id, author_id, content_text, media_urls,
    linked_event_id, linked_venue_id, likes_count, replies_count, reposts_count)
VALUES
 ('seed-pst-01', 'a0000000-0000-4000-8000-000000000001',
  'Şənbə səhəri İçərişəhər gəzintisindən möhtəşəm kadrlar! Növbəti gəzintidə sizi də görmək istəyirik.',
  '[]'::jsonb, 'seed-evt-01', NULL, 12, 2, 1),
 ('seed-pst-02', 'a0000000-0000-4000-8000-000000000002',
  'Şahdağ marşrutu üçün 2 yer qaldı — biletimi paylaşan yoxdur, birləşək!',
  '[]'::jsonb, NULL, NULL, 8, 3, 2),
 ('seed-pst-03', 'a0000000-0000-4000-8000-000000000003',
  'Gəncədəki şeir axşamına qatılanlar — əslinə qol vurub əsər paylaşan olarsa, şərhə atın.',
  '[]'::jsonb, 'seed-evt-06', NULL, 15, 1, 0),
 ('seed-pst-04', 'a0000000-0000-4000-8000-000000000004',
  'Katlımma gecəsində 3-cü yer! Yeni oyun həvəskarları üçün növbəti görüş yaxında.',
  '[]'::jsonb, NULL, NULL, 9, 1, 0),
 ('seed-pst-05', 'a0000000-0000-4000-8000-000000000005',
  'Bulvarda səhər qaçışı qrupu hər gün böyüyür — 07:30-da Milli Park girişindəyik.',
  '[]'::jsonb, 'seed-evt-02', NULL, 18, 4, 3),
 ('seed-pst-06', 'a0000000-0000-4000-8000-000000000006',
  'Şəki xalça atelyesində ilk mini-xalçamı toxudum — workshop haqqında hər şeyi yazdım.',
  '[]'::jsonb, 'seed-evt-04', NULL, 22, 5, 2),
 ('seed-pst-07', 'a0000000-0000-4000-8000-000000000007',
  'Xankəndi qar turundan 18 nəfərlik şəkil — ən yaxşı icma hissi!',
  '[]'::jsonb, 'seed-evt-08', NULL, 25, 3, 4),
 ('seed-pst-08', 'a0000000-0000-4000-8000-000000000008',
  'Lənkəran nar festivalı keçən həftə 300+ insan topladı — şəhər bayramı idi.',
  '[]'::jsonb, 'seed-evt-09', 'seed-venue-09', 20, 2, 1),
 ('seed-pst-09', 'a0000000-0000-4000-8000-000000000009',
  'Quba almalıqında ailəvi piknik — uşaqlar üçün ən yaxşı həftəsonu planı.',
  '[]'::jsonb, 'seed-evt-10', NULL, 14, 2, 1),
 ('seed-pst-10', 'a0000000-0000-4000-8000-00000000000a',
  'Zaqulbada padel turnirinə cütlük axtarıram — orta səviyyə, məsuliyyətli oyun!',
  '[]'::jsonb, 'seed-evt-05', NULL, 7, 5, 0),
 ('seed-pst-11', 'a0000000-0000-4000-8000-00000000000b',
  'Şuşa səfərindən ən təsirli an — Cıdır düzündə gün batımı.',
  '[]'::jsonb, NULL, NULL, 28, 6, 5),
 ('seed-pst-12', 'a0000000-0000-4000-8000-00000000000c',
  'Dərviş Çay Evinin caz gecəsi — şənbə 20:00, biletlər tələsir.',
  '[]'::jsonb, 'seed-evt-07', 'seed-venue-03', 11, 1, 2),
 ('seed-pst-13', 'a0000000-0000-4000-8000-000000000001',
  'Bu axşam 2 nəfər stolüstü oyuna axtarılır — Zaqulba GamesPark, 19:00.',
  '[]'::jsonb, NULL, 'seed-venue-05', 6, 4, 0),
 ('seed-pst-14', 'a0000000-0000-4000-8000-000000000006',
  'Abşeron veloturu ilə gün batımını izlədik — 4 saatlıq ən yaxşı investisiya.',
  '[]'::jsonb, NULL, NULL, 16, 2, 3),
 ('seed-pst-15', 'a0000000-0000-4000-8000-000000000003',
  'Yeni gələnlərə tövsiyə: Məqsəd Nişanınızı seçinsiz — uyğun insanları tapmaq asanlaşır.',
  '[]'::jsonb, NULL, NULL, 10, 3, 2)
ON CONFLICT (id) DO NOTHING;


-- ═══ ADAPTASİYALAR (yeni sxemaya) ═══

-- 1) Tədbir slug-ları (tarix + başlıq + id6)
update public.events
set slug = to_char(event_date, 'YYYYMMDD') || '-' ||
           coalesce(public.az_slugify(title, 40), 'tedbir') || '-' || right(id, 6)
where slug = '' and id like 'seed-evt-%';

-- 2) Tur söhbət otaqları (GROUP conversations)
insert into public.conversations (kind, tour_id, title)
select 'GROUP', t.id, t.title from public.tours t
where t.chat_room_id is null
on conflict do nothing;
update public.tours t
set chat_room_id = c.id
from public.conversations c
where c.tour_id = t.id and c.kind = 'GROUP' and t.chat_room_id is null;
insert into public.conversation_participants (conversation_id, profile_id)
select c.id, tp.profile_id
from public.tours t
join public.conversations c on c.tour_id = t.id
join public.tour_participants tp on tp.tour_id = t.id
on conflict do nothing;

-- 3) Bələdçi botunun profili (guide_bot_ensure üçün)
insert into public.profiles (id, first_name, username, bio, onboarded, photo_urls)
values ('00000000-1111-4000-8000-000000000001', 'Qoshul Bələdçi', 'qoshul.beledci',
        'Rəsmi bələdçi assistenti — sual ver, uyğun tədbir tapım!', true,
        '["https://picsum.photos/seed/qoshulbot/400/400"]'::jsonb)
on conflict (id) do nothing;

-- 4) Kupon təkləfləri (o1-o3 — köhnə 0041 FK xətasının düzəlişi)
insert into public.coupons_offers (id, venue_id, label, percent, min_rank_index, xp_price, validity_days)
values
  ('o1', 'seed-venue-01', 'Səhər kafe 10% endirim', 10, 0, 100, 14),
  ('o2', 'seed-venue-04', 'Şam yeməyi 15% endirim', 15, 1, 200, 14),
  ('o3', 'seed-venue-07', 'Coworking günəşi 20%', 20, 2, 300, 30)
on conflict (id) do nothing;

-- 5) Demo söhbətlər (yeni çat sistemi: DM)
insert into public.conversations (kind, dm_key)
select 'DM', least(p.a, p.b) || ':' || greatest(p.a, p.b)
from (values
  ('a0000000-0000-4000-8000-000000000001'::uuid, 'a0000000-0000-4000-8000-000000000002'::uuid),
  ('a0000000-0000-4000-8000-000000000003'::uuid, 'a0000000-0000-4000-8000-000000000004'::uuid)
) p(a, b)
where not exists (select 1 from public.conversations c
                  where c.dm_key = least(p.a, p.b) || ':' || greatest(p.a, p.b));

insert into public.conversation_participants (conversation_id, profile_id)
select c.id, u.uid
from public.conversations c
join (values
  ('a0000000-0000-4000-8000-000000000001'::uuid, 'a0000000-0000-4000-8000-000000000002'::uuid),
  ('a0000000-0000-4000-8000-000000000003'::uuid, 'a0000000-0000-4000-8000-000000000004'::uuid)
) p(a, b) on c.dm_key = least(p.a, p.b) || ':' || greatest(p.a, p.b)
cross join lateral (values (p.a), (p.b)) as u(uid)
on conflict do nothing;

insert into public.chat_messages (conversation_id, sender_id, body, created_at)
select c.id, p.a, p.body, now() - p.mins * interval '1 minute'
from public.conversations c
join (values
  ('a0000000-0000-4000-8000-000000000001'::uuid, 'a0000000-0000-4000-8000-000000000002'::uuid,
   'Salam! Şənbə İçərişəhər gəzintisinə gəlirsən?', 45::int),
  ('a0000000-0000-4000-8000-000000000002'::uuid, 'a0000000-0000-4000-8000-000000000001'::uuid,
   'Əlbəttə, saat 10-da görüşək!', 30::int),
  ('a0000000-0000-4000-8000-000000000003'::uuid, 'a0000000-0000-4000-8000-000000000004'::uuid,
   'Caz gecəsinə biletim var, gəlirsən?', 90::int)
) p(a, b, body, mins)
  on c.dm_key = least(p.a, p.b) || ':' || greatest(p.a, p.b) and c.kind = 'DM'
where not exists (select 1 from public.chat_messages cm
                  where cm.conversation_id = c.id and cm.sender_id = p.a
                    and cm.body = p.body);

update public.conversations c
set last_message_at = m.created_at
from (select conversation_id, max(created_at) as created_at
      from public.chat_messages group by 1) m
where m.conversation_id = c.id;

-- ── 6) Seed maraqları (people_for_you skoru üçün) ──
insert into public.user_interests (profile_id, category_slug)
select u.uid, c.slug
from (values
  ('a0000000-0000-4000-8000-000000000001'::uuid, 'yurus'),
  ('a0000000-0000-4000-8000-000000000001'::uuid, 'muzey'),
  ('a0000000-0000-4000-8000-000000000001'::uuid, 'kofe'),
  ('a0000000-0000-4000-8000-000000000002'::uuid, 'qaçis'),
  ('a0000000-0000-4000-8000-000000000002'::uuid, 'velosiped'),
  ('a0000000-0000-4000-8000-000000000003'::uuid, 'stolustu-tennis'),
  ('a0000000-0000-4000-8000-000000000003'::uuid, 'sahmat'),
  ('a0000000-0000-4000-8000-000000000004'::uuid, 'stolustu-tennis'),
  ('a0000000-0000-4000-8000-000000000004'::uuid, 'boulinq'),
  ('a0000000-0000-4000-8000-000000000005'::uuid, 'padel'),
  ('a0000000-0000-4000-8000-000000000005'::uuid, 'tennis'),
  ('a0000000-0000-4000-8000-000000000006'::uuid, 'muzey'),
  ('a0000000-0000-4000-8000-000000000006'::uuid, 'qus-musahidesi'),
  ('a0000000-0000-4000-8000-000000000007'::uuid, 'kemping'),
  ('a0000000-0000-4000-8000-000000000007'::uuid, 'alpinizm'),
  ('a0000000-0000-4000-8000-000000000008'::uuid, 'kofe'),
  ('a0000000-0000-4000-8000-000000000008'::uuid, 'muzey'),
  ('a0000000-0000-4000-8000-000000000009'::uuid, 'yurus'),
  ('a0000000-0000-4000-8000-000000000009'::uuid, 'piknik'),
  ('a0000000-0000-4000-8000-00000000000a'::uuid, 'padel'),
  ('a0000000-0000-4000-8000-00000000000b'::uuid, 'kofe'),
  ('a0000000-0000-4000-8000-00000000000b'::uuid, 'yurus'),
  ('a0000000-0000-4000-8000-00000000000c'::uuid, 'muzey'),
  ('a0000000-0000-4000-8000-00000000000c'::uuid, 'kofe')
) u(uid, slug)
join public.categories c on true
join public.profiles p on p.id = u.uid
where c.slug in ('yurus','muzey','kofe','qaçis','velosiped','stolustu-tennis','sahmat',
                 'boulinq','padel','tennis','qus-musahidesi','kemping','alpinizm','piknik')
  and c.slug = u.slug
  and not exists (select 1 from public.user_interests ui
                  where ui.profile_id = u.uid and ui.category_slug = c.slug)
on conflict do nothing;

-- ═══ 0041-dən demo data (V0041 sınaq-kontraktı) ═══



-- ═══ 0041-dən demo data (V0041 sınaq-kontraktı) ═══

insert into public.friendships (requester_id, addressee_id, status)
select r.rid::uuid, r.aid::uuid, 'ACCEPTED'
from (values
    ('a0000000-0000-4000-8000-000000000001','a0000000-0000-4000-8000-000000000002'),
    ('a0000000-0000-4000-8000-000000000001','a0000000-0000-4000-8000-000000000003'),
    ('a0000000-0000-4000-8000-000000000002','a0000000-0000-4000-8000-000000000004'),
    ('a0000000-0000-4000-8000-000000000002','a0000000-0000-4000-8000-000000000005'),
    ('a0000000-0000-4000-8000-000000000003','a0000000-0000-4000-8000-000000000006'),
    ('a0000000-0000-4000-8000-000000000004','a0000000-0000-4000-8000-000000000007'),
    ('a0000000-0000-4000-8000-000000000005','a0000000-0000-4000-8000-000000000008'),
    ('a0000000-0000-4000-8000-000000000006','a0000000-0000-4000-8000-000000000009')
) as r(rid, aid)
where not exists (
    select 1 from public.friendships f
    where f.requester_id = r.rid::uuid and f.addressee_id = r.aid::uuid
);


insert into public.matches (a_id, b_id)
select r.a::uuid, r.b::uuid
from (values
    ('a0000000-0000-4000-8000-000000000001','a0000000-0000-4000-8000-000000000002'),
    ('a0000000-0000-4000-8000-000000000003','a0000000-0000-4000-8000-000000000004'),
    ('a0000000-0000-4000-8000-000000000005','a0000000-0000-4000-8000-000000000006')
) as r(a, b)
where not exists (
    select 1 from public.matches m where m.a_id = r.a::uuid and m.b_id = r.b::uuid
);


insert into public.user_notes (user_id, user_name, user_avatar, text, audience, expires_at)
select r.uid::uuid, r.uname, '', r.txt, r.aud, now() + r.hrs * interval '1 hour'
from (values
    ('a0000000-0000-4000-8000-000000000001','Aysel Məmmədli','Bu axşam bulvara kim gəlir? 🌊','friends',18::int),
    ('a0000000-0000-4000-8000-000000000002','Rəsul Əliyev','Stolüstü oyun axtarıram, 2 yer var','friends',12::int),
    ('a0000000-0000-4000-8000-000000000003','Nərmin Süleymanlı','Yeni kəşf etdiyim kafenin adı: Məşəl ☕','close_friends',20::int),
    ('a0000000-0000-4000-8000-000000000005','Günay Quliyeva','Şənbə tur üçün yer ayrıldı, qatılan?','friends',22::int)
) as r(uid, uname, txt, aud, hrs)
where not exists (select 1 from public.user_notes n where n.user_id = r.uid::uuid);


insert into public.ship_shak_snaps
    (sender_id, sender_name, sender_avatar, media_url, caption,
     linked_event_id, linked_venue_id, allowed_viewer_ids, expires_at)
select r.sid::uuid, r.sname, '', r.url, r.cap, null, null, r.viewers::uuid[],
       now() + r.hrs * interval '1 hour'
from (values
    ('a0000000-0000-4000-8000-000000000001','Aysel Məmmədli','https://picsum.photos/seed/qoshul-snap-1/540/860','İçərişəhərdən görüntü 🏛️','{a0000000-0000-4000-8000-000000000002,a0000000-0000-4000-8000-000000000003}'::text[],14::int),
    ('a0000000-0000-4000-8000-000000000004','Elvin Həsənli','https://picsum.photos/seed/qoshul-snap-2/540/860','Qaçışdan sonra 🏃','{a0000000-0000-4000-8000-000000000002,a0000000-0000-4000-8000-000000000005}'::text[],9::int),
    ('a0000000-0000-4000-8000-000000000006','Kamran Səfərov','https://picsum.photos/seed/qoshul-snap-3/540/860','Nar festivalı 🍊','{a0000000-0000-4000-8000-000000000003,a0000000-0000-4000-8000-000000000009}'::text[],20::int)
) as r(sid, sname, url, cap, viewers, hrs)
where not exists (select 1 from public.ship_shak_snaps s where s.sender_id = r.sid::uuid);


insert into public.reviews (event_id, author_id, rating, body, status, xp_awarded, created_at)
select r.evt, r.aid::uuid, r.rating, r.body, 'APPROVED', true, now() - r.days * interval '1 day'
from (values
    ('seed-evt-08','a0000000-0000-4000-8000-000000000001',5,'Xankəndi səfəri möhtəşəm təşkil olunmuşdu, qrup əla idi!',3::int),
    ('seed-evt-08','a0000000-0000-4000-8000-000000000004',4,'Yol biraz uzun idi amma dəyərdi, bələdçi çox mehriban idi.',2::int),
    ('seed-evt-09','a0000000-0000-4000-8000-000000000002',5,'Nar festivalı super idi, uşaqlar üçün də əyləncəli oldu.',5::int),
    ('seed-evt-09','a0000000-0000-4000-8000-000000000005',4,'Təşkilat yaxşı idi, sadəcə izdiham çox idi.',4::int),
    ('seed-evt-10','a0000000-0000-4000-8000-000000000003',5,'Qubada almalığı görmək unudulmaz idi 🍎',6::int),
    ('seed-evt-10','a0000000-0000-4000-8000-000000000006',4,'Marşrut gözəl idi, fasilələr yerində idi.',1::int)
) as r(evt, aid, rating, body, days)
where not exists (
    select 1 from public.reviews v
    where v.event_id = r.evt and v.author_id = r.aid::uuid
);


insert into public.venue_reviews (venue_id, author_id, stars, text, status, created_at)
select r.ven, r.aid::uuid, r.stars, r.txt, 'APPROVED', now() - r.days * interval '1 day'
from (values
    ('seed-venue-01','a0000000-0000-4000-8000-000000000001',5,'Kofeləri əla, staff çox diqqətlidir. Sessiya üçün ideal.',2::int),
    ('seed-venue-01','a0000000-0000-4000-8000-000000000003',4,'Sakit mühit var, sadəcə axşam izdihamlı olur.',7::int),
    ('seed-venue-02','a0000000-0000-4000-8000-000000000002',5,'Balıq yeməyi üçün ən yaxşı yer, dəniz mənzərəsi əlavədir.',3::int),
    ('seed-venue-02','a0000000-0000-4000-8000-000000000006',4,'Yemək dadlı, servis bir az yavaş idi amma dəyər.',8::int),
    ('seed-venue-03','a0000000-0000-4000-8000-000000000004',5,'Bowling zalları təzə təmir edilib, cəmi 7 AZN!',4::int),
    ('seed-venue-03','a0000000-0000-4000-8000-000000000008',3,'Oyuncaqlar maraqlıdı amma havalandırma zəif idi.',9::int),
    ('seed-venue-04','a0000000-0000-4000-8000-000000000005',4,'Səhər qaçışından sonra smoothie üçün əla dayanacaq.',1::int)
) as r(ven, aid, stars, txt, days)
where not exists (
    select 1 from public.venue_reviews v
    where v.venue_id = r.ven and v.author_id = r.aid::uuid
);


insert into public.user_coupons (profile_id, offer_id, venue_id, code, status, expires_at, venue_name, label)
select r.pid::uuid, r.off, r.ven, r.code, r.st, now() + r.days * interval '1 day', r.vname, r.lbl
from (values
    ('a0000000-0000-4000-8000-000000000001','o1','seed-venue-01','QSH-SEED-KUP-01','ACTIVE',12::int,'Məşəl Kafe','2+1 çay təklifi'),
    ('a0000000-0000-4000-8000-000000000001','o2','seed-venue-03','QSH-SEED-KUP-02','ACTIVE',6::int,'Boulinq Mərkəzi','7 AZN-ə 2 oyun'),
    ('a0000000-0000-4000-8000-000000000002','o3','seed-venue-02','QSH-SEED-KUP-03','ACTIVE',20::int,'Xəzər Balıq Evi','Balıq yeməyinə 10% endirim')
) as r(pid, off, ven, code, st, days, vname, lbl)
where not exists (
    select 1 from public.user_coupons c where c.code = r.code
);


insert into public.reservations
    (profile_id, venue_id, event_id, resv_date, resv_time, party, note, status, qr_code, share_token)
select r.pid::uuid, r.ven, null, current_date + r.daysoff, r.tm, r.ppl, r.note, r.st,
       r.qr, 'shr-seed-' || r.qr
from (values
    ('a0000000-0000-4000-8000-000000000001','seed-venue-01',2,'19:00',4,'Pəncərə yanı masa xahiş edirəm','CONFIRMED','QSH-SEED-RSV-01'),
    ('a0000000-0000-4000-8000-000000000002','seed-venue-03',5,'20:30',6,'Bowling üçün 2 lane lazımdır','PENDING','QSH-SEED-RSV-02'),
    ('a0000000-0000-4000-8000-000000000003','seed-venue-02',1,'13:00',2,'Balıq şorbası olan menyu?','CONFIRMED','QSH-SEED-RSV-03'),
    ('a0000000-0000-4000-8000-000000000005','seed-venue-04',3,'09:30',1,'Sakit künc, laptop üçün','PENDING','QSH-SEED-RSV-04')
) as r(pid, ven, daysoff, tm, ppl, note, st, qr)
where not exists (
    select 1 from public.reservations v where v.qr_code = r.qr
);


insert into public.notifications (profile_id, notif_type, title, body, read, created_at)
select r.pid::uuid, r.nt, r.title, r.body, r.rd, now() - r.hrs * interval '1 hour'
from (values
    ('a0000000-0000-4000-8000-000000000001','MATCH','Yeni match!','Rəsul Əliyev də səni bəyəndi 🎉',false,2::int),
    ('a0000000-0000-4000-8000-000000000001','MESSAGE','Yeni mesaj','Aysel sənə yazdı: „Bulvara gəlirsən?“',false,1::int),
    ('a0000000-0000-4000-8000-000000000001','EVENT_REMINDER','Xatırlatma','İçərişəhər gəzintisi 24 saatdan sonra!',false,5::int),
    ('a0000000-0000-4000-8000-000000000002','LEVEL_UP','Səviyyə 5!','Yeni səviyyəyə keçdin — 3 yeni nişan açıldı 🏅',true,10::int),
    ('a0000000-0000-4000-8000-000000000002','COUPON_EXPIRING','Kupon vaxtı','Boulinq kuponun 2 gün sonra bitir!',true,20::int),
    ('a0000000-0000-4000-8000-000000000003','RESV_REMINDER','Rezerv xatırlatması','Masa rezervin bu axşam 19:00-dur.',false,3::int),
    ('a0000000-0000-4000-8000-000000000004','EVENT_APPROVAL','Təsdiq edildi','„Stolüstü oyunlar gecəsi“ iştirakın təsdiqləndi ✓',true,26::int),
    ('a0000000-0000-4000-8000-000000000005','NEARBY_EVENT','Yaxınlıqda tədbir','5 km məsafədə yeni qaçış qrupu yaranıb.',false,8::int)
) as r(pid, nt, title, body, rd, hrs)
where not exists (
    select 1 from public.notifications n
    where n.profile_id = r.pid::uuid and n.title = r.title
);


-- ═══ 0041-dən venue_xp_accounts (V0041 kontraktı) ═══

insert into public.venue_xp_accounts (profile_id, venue_id, balance)
select r.pid::uuid, r.ven, r.bal
from (values
    ('a0000000-0000-4000-8000-000000000001','seed-venue-01',140),
    ('a0000000-0000-4000-8000-000000000002','seed-venue-02',85),
    ('a0000000-0000-4000-8000-000000000004','seed-venue-03',210),
    ('a0000000-0000-4000-8000-000000000005','seed-venue-01',60)
) as r(pid, ven, bal)
where not exists (
    select 1 from public.venue_xp_accounts x where x.profile_id = r.pid::uuid and x.venue_id = r.ven
);

