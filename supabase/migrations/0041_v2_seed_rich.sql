-- ══════════════════════════════════════════════════════════════════════
-- 0041_v2_seed_rich.sql — „BÜTÜN XÜSUSİYYƏTLƏRİ TEST ETMƏK ÜÇÜN DATA“
-- (istifadəçi direktivi, V0.98)
--
-- MƏQSƏD: hər DB xüsusiyyəti real məlumatla sınaqlana bilsin — app daxilində
-- STATIC data YOXDUR (bütün məzmun DB-dən gəlir). Boş qalan cədvəllər:
-- reviews (0), venue_reviews (1), ship_shak_snaps (0), user_coupons (0),
-- venue_xp_accounts (0), user_notes (az), reservations (1), matches,
-- notifications, friendships.
--
-- İDEMPOTENTDIR: təkrar tətbiqdə heç nə dublikat etmir (ON CONFLICT /
-- NOT EXISTS qoruyucuları). Mövcud seed istinadları: istifadəçilər
-- a0000000-0000-4000-8000-00000000000X, tədbirlər seed-evt-*, məkanlar
-- seed-venue-*, təkləflər o1..o3.
-- Şəkil URL-ləri: picsum.photos (sabit seed-lərlə — hər dəfə eyni şəkil).
-- ══════════════════════════════════════════════════════════════════════

-- ── 1) DOSTLUQLAR — seed istifadəçilər arasında (ACCEPTED şəbəkəsi) ──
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

-- ── 2) MATCH-lər — tapışdırma kartlarının testi üçün ──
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

-- ── 3) 24S QEYDLƏRİ (user_notes) — Şip-Şak zolağı dolu olsun ──
insert into public.user_notes (user_id, user_name, user_avatar, text, audience, expires_at)
select r.uid::uuid, r.uname, '', r.txt, r.aud, now() + r.hrs * interval '1 hour'
from (values
    ('a0000000-0000-4000-8000-000000000001','Aysel Məmmədli','Bu axşam bulvara kim gəlir? 🌊','friends',18::int),
    ('a0000000-0000-4000-8000-000000000002','Rəsul Əliyev','Stolüstü oyun axtarıram, 2 yer var','friends',12::int),
    ('a0000000-0000-4000-8000-000000000003','Nərmin Süleymanlı','Yeni kəşf etdiyim kafenin adı: Məşəl ☕','close_friends',20::int),
    ('a0000000-0000-4000-8000-000000000005','Günay Quliyeva','Şənbə tur üçün yer ayrıldı, qatılan?','friends',22::int)
) as r(uid, uname, txt, aud, hrs)
where not exists (select 1 from public.user_notes n where n.user_id = r.uid::uuid);

-- ── 4) ŞİP-ŞAK SNAP-LARI — 24səlik görünən şəkillər ──
-- (media_url https:// tələbi — picsum sabit seed; expires_at created_at+24s)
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

-- ── 5) TƏDBİR RƏYLƏRİ (reviews) — APPROVED, keçmiş tədbirlər üçün ──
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

-- ── 6) MƏKAN RƏYLƏRİ (venue_reviews) — APPROVED, müxtəlif ulduzlar ──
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

-- FIX (0046-era tapıntı): coupons_offers o1/o2/o3 heç bir miqrasiyada
-- yaradılmırdı → user_coupons FK-sı TƏZƏ bazada 0041-i qırırdı. İdempotent.
insert into public.coupons_offers (id, venue_id, label, percent, min_rank_index, xp_price, validity_days, active)
select r.oid, r.ven, r.lbl, r.pc, r.mri, r.xp, r.vd, r.act
from (values
    ('o1', 'seed-venue-01', '2+1 çay təklifi', 33, 0, 30, 30, true),
    ('o2', 'seed-venue-03', '7 AZN-ə 2 oyun', 40, 0, 45, 21, true),
    ('o3', 'seed-venue-02', 'Balıq yeməyinə 10% endirim', 10, 1, 60, 30, true)
) as r(oid, ven, lbl, pc, mri, xp, vd, act)
where not exists (select 1 from public.coupons_offers c where c.id = r.oid);

-- ── 7) İSTİFADƏÇİ KUPONLARI (user_coupons) — ACTIVE + istifadə olunmuş ──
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
-- istifadə olunmuş (USED) nümunə — keçmiş tarixli (expires > purchased)
insert into public.user_coupons (profile_id, offer_id, venue_id, code, status, purchased_at, expires_at, used_at, venue_name, label)
select 'a0000000-0000-4000-8000-000000000002', 'o1', 'seed-venue-01', 'QSH-SEED-KUP-04',
       'USED', now() - interval '5 day', now() - interval '2 day', now() - interval '2 day',
       'Məşəl Kafe', '2+1 çay təklifi'
where not exists (select 1 from public.user_coupons c where c.code = 'QSH-SEED-KUP-04');

-- ── 8) XP HESABLARI (venue_xp_accounts) — məkan XP balansları ──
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

-- ── 9) REZERVASİYALAR — müxtəlif statuslar (PENDING/CONFIRMED/USED) ──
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
-- USED (keçmiş) nümunə — təqvim/tarixçə testi üçün
insert into public.reservations
    (profile_id, venue_id, event_id, resv_date, resv_time, party, note, status, qr_code, share_token)
select 'a0000000-0000-4000-8000-000000000004', 'seed-venue-01', null,
       current_date - 3, '18:00', 3, 'Ad günü üçün', 'USED',
       'QSH-SEED-RSV-05', 'shr-seed-QSH-SEED-RSV-05'
where not exists (select 1 from public.reservations v where v.qr_code = 'QSH-SEED-RSV-05');

-- ── 10) BİLDİRİŞLƏR — seed istifadəçiləri üçün nümunə məzmun ──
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
