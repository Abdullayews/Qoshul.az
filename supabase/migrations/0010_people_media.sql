-- ══════════════════════════════════════════════════════════════════
-- 0010: Sənə uyğun insanlar (server tərəfli) + media sistemi (D-202, Loop 15)
--
-- SAHİB DİREKTİVİ: „sənə uyğun insanlar yerinin apk və backend tərəfini
-- tam sıfırdan yarat … şəkil əlavə etmə sistemi olan hər şey user tərəfindən
-- şəkil seçilməsinə də icazə verilməlidir“.
--
-- D-202: (1) people_for_you() — SERVER tərəfli uyğunluq: əvvəlki APK-da
--   siyahı lokal data ilə idi (server yox idi). Yeni RPC: məsafə + ortaq
--   maraqlar + şəhər + profil doluluğu + aktivlik skorları; blok/keçilmiş
--   swipe/dost filtrləri; HƏR sahə coalesce/null-qorumalı (client crash
--   imkanı YOX — 22023 dərsi).
--   (2) add_profile_photo() — istifadəçi şəkil QALEREYASI (≤6, photo_count
--   sinxron); onboarding/profil redaktəsində şəkil seçmə açıq olur.
--   (3) set_event_image() — tədbir yaratdıqda İSTİFADƏÇİ şəkli (paketi yox);
--   events.image_url (D-177 venues.image_url patterni ilə eyni).
-- ══════════════════════════════════════════════════════════════════

-- ── 1. events.image_url — istifadəçi tədbir şəkli (D-177 venues patterni) ──
DO $$
BEGIN
  ALTER TABLE public.events ADD COLUMN image_url text;
EXCEPTION
  WHEN duplicate_column THEN NULL;
END $$;

COMMENT ON COLUMN public.events.image_url IS
  'D-202: istifadəçinin yüklədiyi tədbir şəkli (storage public URL); NULL = paket ikonu (image)';

-- ── 2. people_for_you — SERVER tərəfli uyğunluq siyahısı ──────────────
-- T2: DEFAULT arqument YOX (PostgREST overload qədası) — null daxildə idarə olunur
CREATE OR REPLACE FUNCTION public.people_for_you(p_limit integer)
RETURNS jsonb
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  my_city text;
  my_loc extensions.geography;
  my_interests text[];
  rec record;
  out_items jsonb := '[]'::jsonb;
  item jsonb;
  dist_m double precision;
  shared int;
  score int;
  n int := 0;
  lim int := coalesce(nullif(p_limit, 0), 20);
begin
  if me is null then
    return '[]'::jsonb;  -- anonim: BOŞ siyahı — crash/fire deyil
  end if;

  select city, last_location into my_city, my_loc
    from public.profiles where id = me;
  my_city := coalesce(my_city, '');
  my_loc := coalesce(my_loc, null);

  select coalesce(array_agg(category_slug), '{}') into my_interests
    from public.user_interests where profile_id = me;

  for rec in
    select p.id, p.username, p.first_name, p.last_name, p.birth_date,
           p.city, p.status, p.bio, p.photo_urls, p.map_visibility,
           p.show_distance, p.last_location, p.updated_at
      from public.profiles p
     where p.id <> me
       and p.onboarded
       -- bloklar (hər iki istiqamət)
       and not exists (select 1 from public.blocks b
                        where (b.blocker_id = me and b.blocked_id = p.id)
                           or (b.blocker_id = p.id and b.blocked_id = me))
       -- mövcud dostluqlar (hər iki istiqamət, PENDING daxil)
       and not exists (select 1 from public.friendships f
                        where (f.requester_id = me and f.addressee_id = p.id)
                           or (f.requester_id = p.id and f.addressee_id = me))
       -- artıq swipe edilənlər (LIKE və PASS hər ikisi — təkrar göstərmə)
       and not exists (select 1 from public.swipes s
                        where s.swiper_id = me and s.target_id = p.id)
     order by p.updated_at desc
     limit lim * 3
  loop
    -- məsafə: yalnız hər ikisi görünüş icazəsi verirsə (G.2 ROL D)
    dist_m := null;
    if my_loc is not null and rec.last_location is not null
       and rec.map_visibility <> 'OFF' then
      dist_m := round(st_distance(my_loc, rec.last_location)::numeric)::double precision;
    end if;

    -- ortaq maraqlar (slug üstündə kəsişmə)
    select count(*) into shared
      from public.user_interests ui
     where ui.profile_id = rec.id
       and ui.category_slug = any(my_interests);

    -- uyğunluq skoru (0-99): ortaq maraq ağırlıqlı (D-202 düsturu)
    score := least(20 * shared, 40)
           + (case when rec.city = my_city and my_city <> '' then 20 else 0 end)
           + (case when public.first_photo_url(rec.photo_urls) is not null then 12 else 0 end)
           + (case when coalesce(rec.status, '') <> '' or coalesce(rec.bio, '') <> ''
                   then 8 else 0 end)
           + (case when dist_m is not null and dist_m < 5000 then 12
                   when dist_m is not null and dist_m < 20000 then 6 else 0 end)
           + 12;  -- baza: yeni aktiv profillər
    score := greatest(5, least(score, 99));

    -- HƏR sahə null-qorumalı (22023 dərsi: jsonb-null/skalyar client-i öldürmür)
    item := jsonb_build_object(
      'id', rec.id,
      'username', coalesce(rec.username, ''),
      'first_name', coalesce(rec.first_name, ''),
      'last_name', coalesce(rec.last_name, ''),
      'age', case when rec.birth_date is null then null
                  else date_part('year', age(rec.birth_date))::int end,
      'city', coalesce(rec.city, ''),
      'status', coalesce(rec.status, ''),
      'bio', left(coalesce(rec.bio, ''), 120),
      'photo_url', public.first_photo_url(rec.photo_urls),
      'interests', coalesce((
        select coalesce(jsonb_agg(category_slug), '[]'::jsonb)
          from (select category_slug from public.user_interests
                 where profile_id = rec.id order by category_slug limit 6) t), '[]'::jsonb),
      'common_interests', coalesce((
        select coalesce(jsonb_agg(c.slug), '[]'::jsonb) from (
          select t.slug from (select unnest(my_interests) as slug) t
           where t.slug in (select category_slug from public.user_interests
                            where profile_id = rec.id)
           limit 3
        ) c), '[]'::jsonb),
      'distance_m', case when rec.show_distance then dist_m else null end,
      'match_percent', score
    );

    out_items := out_items || item;
    n := n + 1;
    exit when n >= lim;
  end loop;

  return out_items;
end $$;

-- köməkçi: photo_urls jsonb-dən İLK etibarlı URL (null/qeyri-massiv təhlükəsiz)
CREATE OR REPLACE FUNCTION public.first_photo_url(p_urls jsonb)
RETURNS text
    LANGUAGE sql STABLE
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
  select case
    when jsonb_typeof(coalesce(p_urls, '[]'::jsonb)) <> 'array' then null
    else coalesce((
      select v#>>'{}'
        from jsonb_array_elements(p_urls) v
       where jsonb_typeof(v) = 'string' and v#>>'{}' like 'http%'
       limit 1
    ), null)
  end
$$;

REVOKE ALL ON FUNCTION public.people_for_you(integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.people_for_you(integer) TO service_role;
GRANT EXECUTE ON FUNCTION public.people_for_you(integer) TO authenticated;
REVOKE ALL ON FUNCTION public.first_photo_url(jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.first_photo_url(jsonb) TO service_role;
GRANT EXECUTE ON FUNCTION public.first_photo_url(jsonb) TO authenticated;

-- ── 3. add_profile_photo — istifadəçi şəkil qalereyası (≤6) ────────────
CREATE OR REPLACE FUNCTION public.add_profile_photo(p_image_url text)
RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  p public.profiles;
begin
  if me is null then return false; end if;
  if coalesce(p_image_url, '') !~ '^https?://' then return false; end if;

  select * into p from public.profiles where id = me for update;

  -- D-202: typeof qoruma (0008 dərsi) — yalnız 'array' keçir
  if jsonb_typeof(coalesce(p.photo_urls, '[]'::jsonb)) <> 'array' then
    update public.profiles set photo_urls = jsonb_build_array(p_image_url),
        photo_count = 1, updated_at = now()
      where id = me;
    return true;
  end if;

  -- dublikat eyni URL — idempotent SUCCESS (client təkrar göndərsə problem yox)
  if exists (select 1 from jsonb_array_elements(p.photo_urls) e
              where jsonb_typeof(e) = 'string' and e#>>'{}' = p_image_url) then
    return true;
  end if;

  -- limit: 6 şəkil (profiles_photo_count_check 0-6)
  if jsonb_array_length(p.photo_urls) >= 6 then
    return false;
  end if;

  update public.profiles
     set photo_urls = p.photo_urls || to_jsonb(p_image_url),
         photo_count = least(jsonb_array_length(p.photo_urls) + 1, 6),
         updated_at = now()
   where id = me;
  return true;
end $$;

REVOKE ALL ON FUNCTION public.add_profile_photo(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.add_profile_photo(text) TO service_role;
GRANT EXECUTE ON FUNCTION public.add_profile_photo(text) TO authenticated;

-- ── 4. set_event_image — tədbirə istifadəçi şəkli (yalnız sahibi) ──────
CREATE OR REPLACE FUNCTION public.set_event_image(p_event_id text, p_image_url text)
RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid();
  ev public.events;
begin
  if me is null then return false; end if;
  if coalesce(p_image_url, '') !~ '^https?://' then return false; end if;

  select * into ev from public.events where id = p_event_id;
  if ev.id is null then return false; end if;
  if ev.host_profile_id <> me and not public.is_staff() then
    raise exception 'FORBIDDEN';
  end if;

  update public.events set image_url = p_image_url, updated_at = now()
    where id = p_event_id;
  return true;
end $$;

REVOKE ALL ON FUNCTION public.set_event_image(text, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.set_event_image(text, text) TO service_role;
GRANT EXECUTE ON FUNCTION public.set_event_image(text, text) TO authenticated;
