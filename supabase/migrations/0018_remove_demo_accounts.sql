-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0018: D-192 demo hesabların kökdən silinməsi
--
-- Sahib direktivi (2026-11-29): „Default, demo yada o tipli hesab məntiqini
-- kökdən sil“.
--
-- 0017 (D-187) 8 ədəd DEMO İSTİFADƏÇİ yaratmışdı — auth.users-ə birbaşa
-- insert (encrypted_password ilə!) + profiles + tədbir iştirakları +
-- rəylər. Bu, „default/demo hesab“ məntiqinin köküdür:
--   * auth.users-də real giriş mümkün olan (random şifrəli) hesablar;
--   * kəşf kartları/taqım siyahıları bu fake profillərə bağlanır.
--
-- Bu migration hamısını KASKAD silir:
--   1. auth.users → profiles (on delete cascade) → event_participants,
--      venue_reviews, swipes/matches/friendships ... (bütün FK cascade);
--   2. `demo-` prefiksli venues/events/slotlar/coupons (0017-nin məhsulu);
--   3. demo istifadəçi ID şablonuna uyşayan qalan aramsız sətirlər.
--
-- Qorunan: REAL istifadəçi məlumatları (demo ID-lər `11111111-aaaa-...`
-- şablonlu və `demo-` prefikslidir — real UUID-lər heç vaxt bu formada
-- ola bilməz).
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1. Demo auth.users (8 hesab) — FK kaskadı profiles + asılı cədvəlləri
--       birlikdə aparır (0001: bütün FK-lar on delete cascade) ─────────────
delete from auth.users
 where id::text like '11111111-aaaa-%';

-- ── 2. `demo-` prefiksli məzmun (venues, events, slots, coupons, rəylər) ──
delete from public.venue_slots   where venue_id like 'demo-%';
delete from public.venue_reviews where venue_id like 'demo-%';
delete from public.coupons_offers where venue_id like 'demo-%';
delete from public.event_participants where event_id like 'demo-%';
delete from public.events        where id like 'demo-%';
delete from public.venues        where id like 'demo-%';

-- ── 3. Təhlükəsizlik barmaq izi: heç bir demo şablon qalmasın ─────────────
do $$
declare
  n_users  int;
  n_pro    int;
  n_demo   int;
begin
  select count(*) into n_users from auth.users;
  select count(*) into n_pro from public.profiles where id::text like '11111111-aaaa-%';
  select count(*) into n_demo from public.venues where id like 'demo-%';
  if n_users = 0 and n_pro = 0 and n_demo = 0 then
    raise notice 'D-192: demo hesablar tam təmizləndi (auth.users boş, demo profil/venue yoxdur)';
  else
    raise notice 'D-192 diqqət: qalan demo izləri — users:%, profiller:%, venue:%', n_users, n_pro, n_demo;
  end if;
end $$;
