-- ═══════════════════════════════════════════════════════════════════
-- 0104_functions_profiles.sql — profil / hesab / mükafat funksiyaları.
--
-- XP dəyərləri: Green Campus §8.2 cədvəli (app XpRules güzgüsü ilə eyni):
--   foto 3, boy/çəki 5, email 5, günlük 3, 7-gün streak 10, join 10,
--   match 3 (gündə maks 3), review 3 (həftədə maks 3), check-in 5,
--   invite 30, rezerv istifadə 10, onboarding 50, şəxsiyyət testi 3,
--   profil tamam 3, cover 3, ilk dost 3, həftədə 2 tədbir 20.
-- Hamısı xp_events üzərində unikal (profile_id, key) — exactly-once.
-- ═══════════════════════════════════════════════════════════════════

-- ─────────────────────── Daxili köməkçilər ───────────────────────

-- XP/coin mükafatı — VAHİD idempotent yazma (yalnız service_role + daxili).
create or replace function public.award_xp(
  p_profile_id uuid, p_key text, p_amount int, p_note text default '')
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_old_rank int;
  v_new_rank int;
  v_level_name text;
begin
  if p_amount <= 0 then return false; end if;

  insert into public.xp_events (profile_id, key, amount, note)
  values (p_profile_id, p_key, p_amount, p_note)
  on conflict (profile_id, key) do nothing;

  if not found then return false; end if;

  select rank_index into v_old_rank from public.levels
    where rank_max >= (select xp from public.profiles where id = p_profile_id)
    order by rank_max limit 1;

  update public.profiles set xp = xp + p_amount where id = p_profile_id;

  select rank_index, name into v_new_rank, v_level_name from public.levels
    where rank_max >= (select xp from public.profiles where id = p_profile_id)
    order by rank_max limit 1;

  if v_new_rank > coalesce(v_old_rank, 0) then
    perform public.push_notification(
      p_profile_id, 'LEVEL_UP', 'Yeni səviyyə!',
      'Təbriklər! Artıq „' || v_level_name || '“ səviyyəsindəsən.');
  end if;
  return true;
end;
$$;

-- Bildiriş + növ tərcihatı + sakit saatlar (22:00–08:00 AZT — push yox).
-- M4 yalnız push_ok=true olanda FCM göndərir; app-içində bildiriş həmişə yazılır.
create or replace function public.push_notification(
  p_profile_id uuid, p_type text, p_title text, p_body text)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_enabled boolean := true;
  v_hour int := extract(hour from now() at time zone 'utc' + interval '4 hours')::int;
begin
  select coalesce((select enabled from public.notification_settings
                   where profile_id = p_profile_id and notif_type = p_type), true)
    into v_enabled;

  insert into public.notifications (profile_id, notif_type, title, body)
  values (p_profile_id, p_type, p_title, p_body);

  return v_enabled and not (v_hour >= 22 or v_hour < 8);
end;
$$;

-- İlk foto URL köməkçisi (string massiv formatı — kanonik).
create or replace function public.first_photo_url(p_urls jsonb) returns text
language sql stable as $$
  select case
    when jsonb_typeof(p_urls) = 'array' and jsonb_array_length(p_urls) > 0
         and jsonb_typeof(p_urls -> 0) = 'string'
    then p_urls ->> 0
    else null
  end;
$$;

-- ─────────────── Media köçürmə növbəsi (daxili) ──────────────────
--
-- Username dəyişəndə bütün ŞƏXSİ media qovluqları köçürmə növbəsinə
-- düşür: {bucket}/{uid}/ və {bucket}/{köhnə-username}/ → {bucket}/{yeni}/.
-- M4 servisi (jobs/media) obyektləri Storage API ilə daşıyır və
-- media_rewrite_refs ilə DB istinadlarını yeniləyir.

create or replace function public.media_queue_user_moves(
  p_profile_id uuid, p_old_username text, p_new_username text)
returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_count int := 0;
begin
  -- 1) köhnə username prefiksi → yeni
  if p_old_username is not null and p_old_username <> p_new_username then
    insert into public.media_moves (bucket, kind, old_path, new_path)
    select b.bucket, 'prefix', p_old_username || '/', p_new_username || '/'
    from (values ('avatars'), ('covers'), ('snaps'), ('posts'), ('event-media')) b(bucket)
    where not exists (
      select 1 from public.media_moves m
      where m.bucket = b.bucket and m.status in ('PENDING', 'RUNNING')
        and m.old_path = p_old_username || '/' and m.new_path = p_new_username || '/');
    v_count := v_count + 5;
  end if;
  -- 2) uid prefiksi → yeni username (onboarding zamanı uid qovluğuna
  --    yüklənən fayllar üçün birləşdirmə)
  insert into public.media_moves (bucket, kind, old_path, new_path)
  select b.bucket, 'prefix', p_profile_id::text || '/', p_new_username || '/'
  from (values ('avatars'), ('covers'), ('snaps'), ('posts'), ('event-media')) b(bucket)
  where not exists (
    select 1 from public.media_moves m
    where m.bucket = b.bucket and m.status in ('PENDING', 'RUNNING')
      and m.old_path = p_profile_id::text || '/' and m.new_path = p_new_username || '/');
  return v_count + 5;
end;
$$;

-- ─────────────────────── Auth triggerləri ─────────────────────────

-- auth.users → profil sətri + standart bildiriş tərcihatları.
-- D-180: INSERT və metadata/email UPDATE-da işləyir; ad boşdursa
-- raw_user_meta_data-dan doldurulur (klient qəbulu asılı deyil).
create or replace function public.ensure_profile() returns trigger
language plpgsql security definer set search_path to public, extensions as $$
begin
  insert into public.profiles (id, first_name)
  values (new.id, left(coalesce(new.raw_user_meta_data ->> 'full_name', ''), 80))
  on conflict (id) do nothing;

  update public.profiles
    set first_name = left(coalesce(new.raw_user_meta_data ->> 'full_name', ''), 80)
    where id = new.id
      and btrim(coalesce(first_name, '')) = '';

  insert into public.notification_settings (profile_id, notif_type)
  select new.id, t from unnest(array[
    'MATCH', 'MESSAGE', 'EVENT_JOIN', 'EVENT_APPROVAL', 'EVENT_REMINDER',
    'RESV_UPDATE', 'RESV_REMINDER', 'LEVEL_UP', 'COUPON_EXPIRING',
    'NEARBY_EVENT', 'MARKETING', 'REFERRAL', 'QR_CHECKIN', 'COUPON_USED',
    'ACCOUNT', 'SYSTEM', 'TOUR']) t
  on conflict do nothing;

  insert into public.notifications (profile_id, notif_type, title, body)
  values (new.id, 'SYSTEM', 'Qoshul.az-a xoş gəldin!',
          'Profilini tamamla, yaxınlığındakı insanlarla tanış ol.');
  return new;
end;
$$;

create trigger on_auth_user_sync after insert or update of raw_user_meta_data, email on auth.users
  for each row execute function public.ensure_profile();

-- Email təsdiqi → +5 coin (Green Campus §8.2; köhnə 0045-dəki
-- email_confident_at yazı xətası düzəldilib; XP profilə DƏ yazılır).
create or replace function public.on_email_verified_award() returns trigger
language plpgsql security definer set search_path to public, extensions as $$
begin
  if old.email_confirmed_at is null and new.email_confirmed_at is not null then
    perform public.award_xp(new.id, 'email_verify', 5, 'Email təsdiqi');
  end if;
  return new;
end;
$$;

create trigger trg_email_verified_award after update on auth.users
  for each row execute function public.on_email_verified_award();

-- Profili birbaşa UPDATE-yə qadağa (app yazmaları yalnız RPC ilə;
-- RPC-lər SECURITY DEFINER olduğundan owner kimi işləyir).
create or replace function public.guard_profile_columns() returns trigger
language plpgsql as $$
begin
  if current_user = 'authenticated' then
    raise exception 'PROFILE_DIRECT_WRITE'
      using hint = 'profil yalnız RPC funksiyaları ilə dəyişilir';
  end if;
  return new;
end;
$$;

create trigger trg_profiles_guard before update on public.profiles
  for each row execute function public.guard_profile_columns();

-- ─────────────────── save_profile (tək adsız jsonb) ──────────────
--
-- PostgREST „single unnamed json parameter“ kontraktı: body TAM
-- parametrə düşür — qismən və tam payload hər ikisi işləyir.
-- Null / boş string = „dəyişmə“ (height/weight istisna: '' = sil).

create or replace function public.save_profile(jsonb) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  p_payload jsonb := $1;
  me uuid := auth.uid();
  v_old_username text;
  v_new_username text;
  v_base text;
  v_fn text;
  v_ln text;
  v_serial int := 0;
  p_first_name text := nullif(p_payload ->> 'p_first_name', '');
  p_last_name text := nullif(p_payload ->> 'p_last_name', '');
  p_birth_date date := nullif(p_payload ->> 'p_birth_date', '')::date;
  p_gender text := nullif(p_payload ->> 'p_gender', '');
  p_bio text := nullif(p_payload ->> 'p_bio', '');
  p_photo_count int := nullif(p_payload ->> 'p_photo_count', '')::int;
  p_city text := nullif(p_payload ->> 'p_city', '');
  p_status text := nullif(p_payload ->> 'p_status', '');
  p_university text := nullif(p_payload ->> 'p_university', '');
  p_work_field text := nullif(p_payload ->> 'p_work_field', '');
  p_languages jsonb := case when jsonb_typeof(p_payload -> 'p_languages') = 'array'
                            then p_payload -> 'p_languages' end;
  p_goals jsonb := case when jsonb_typeof(p_payload -> 'p_goals') = 'array'
                         then p_payload -> 'p_goals' end;
  p_personality jsonb := case when jsonb_typeof(p_payload -> 'p_personality') = 'object'
                              then p_payload -> 'p_personality' end;
  p_availability jsonb := case when jsonb_typeof(p_payload -> 'p_availability') = 'array'
                               then p_payload -> 'p_availability' end;
  p_group_size text := nullif(p_payload ->> 'p_group_size', '');
  p_budget text := nullif(p_payload ->> 'p_budget', '');
  p_onboarded boolean := nullif(p_payload ->> 'p_onboarded', '')::boolean;
  p_profile_completed boolean := nullif(p_payload ->> 'p_profile_completed', '')::boolean;
  p_interests jsonb := case when jsonb_typeof(p_payload -> 'p_interests') = 'array'
                             then p_payload -> 'p_interests' end;
  p_cover_image_key text := nullif(p_payload ->> 'p_cover_image_key', '');
  p_username text := nullif(p_payload ->> 'p_username', '');
  p_height_raw text := p_payload ->> 'p_height_cm';
  p_weight_raw text := p_payload ->> 'p_weight_kg';
  p_height_cm int := case when p_height_raw ~ '^\d{1,3}$'
                          then least(greatest(p_height_raw::int, 120), 250) end;
  p_weight_kg int := case when p_weight_raw ~ '^\d{1,3}$'
                          then least(greatest(p_weight_raw::int, 30), 300) end;
  p_height_set boolean := p_height_raw ~ '^\d{1,3}$';
  p_weight_set boolean := p_weight_raw ~ '^\d{1,3}$';
  p_intent_raw text := p_payload ->> 'p_intent_badge';
  p_intent_badge text := case
    when p_intent_raw is null then null
    when p_intent_raw in ('Dostluq üçün buradayam', 'Tədbir axtarıram',
                          'Səyahət yoldaşı axtarıram') then p_intent_raw
    else null end;
  p_social jsonb := case when jsonb_typeof(p_payload -> 'p_social_links') = 'object'
                         then p_payload -> 'p_social_links' end;
  v_social jsonb;
  v_was_onboarded boolean;
  v_was_completed boolean;
  v_had_personality boolean;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  if p_username is not null then
    v_new_username := lower(btrim(p_username));
    if v_new_username !~ '^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$' then
      raise exception 'USERNAME_FORMAT';
    end if;
    if exists (select 1 from public.profiles
               where username = v_new_username and id <> me) then
      raise exception 'USERNAME_MESGUL';
    end if;
  end if;

  if p_social is not null then
    v_social := jsonb_strip_nulls(jsonb_build_object(
      'instagram', nullif(left(btrim(coalesce(p_social ->> 'instagram', '')), 120), ''),
      'tiktok',    nullif(left(btrim(coalesce(p_social ->> 'tiktok', '')), 120), ''),
      'telegram',  nullif(left(btrim(coalesce(p_social ->> 'telegram', '')), 120), '')));
  end if;

  insert into public.profiles (id) values (me) on conflict (id) do nothing;

  select username, onboarded, profile_completed,
         (personality is not null)
    into v_old_username, v_was_onboarded, v_was_completed, v_had_personality
    from public.profiles where id = me;

  update public.profiles set
    first_name = coalesce(p_first_name, first_name),
    last_name = coalesce(p_last_name, last_name),
    birth_date = coalesce(p_birth_date, birth_date),
    gender = left(coalesce(p_gender, gender), 40),
    bio = left(coalesce(p_bio, bio), 150),
    photo_count = least(coalesce(p_photo_count, photo_count), 6),
    city = coalesce(p_city, city),
    status = coalesce(p_status, status),
    university = coalesce(p_university, university),
    work_field = coalesce(p_work_field, work_field),
    languages = coalesce(p_languages, languages),
    goals = coalesce(p_goals, goals),
    personality = coalesce(p_personality, personality),
    availability = coalesce(p_availability, availability),
    group_size = case when p_group_size is null then group_size
                      when btrim(p_group_size) = '' then null
                      else p_group_size end,
    budget = case when p_budget is null then budget
                  when btrim(p_budget) = '' then null
                  else p_budget end,
    onboarded = onboarded or coalesce(p_onboarded, false),
    profile_completed = profile_completed or coalesce(p_profile_completed, false),
    cover_image_key = case when p_cover_image_key is null then cover_image_key
                           when btrim(p_cover_image_key) = '' then null
                           else btrim(p_cover_image_key) end,
    username = coalesce(v_new_username, username),
    height_cm = case when p_height_raw is null then height_cm else p_height_cm end,
    weight_kg = case when p_weight_raw is null then weight_kg else p_weight_kg end,
    intent_badge = case when p_intent_raw is null then intent_badge
                        else p_intent_badge end,
    social_links = coalesce(v_social, social_links)
  where id = me;

  -- ── Green Campus mükafatları (hamısı idempotent) ──
  if p_height_set and p_weight_set then
    perform public.award_xp(me, 'body_info', 5, 'Boy/çəki məlumatı');
  end if;
  if not v_had_personality and p_personality is not null then
    perform public.award_xp(me, 'mbti_test', 3, 'Şəxsiyyət testi');
  end if;
  if not v_was_onboarded and coalesce(p_onboarded, false) then
    perform public.award_xp(me, 'onboarding_complete', 50, 'Qeydiyyat tamamlandı');
  end if;
  if not v_was_completed and coalesce(p_profile_completed, false) then
    perform public.award_xp(me, 'profile_complete', 3, 'Profil tamamlandı');
  end if;

  -- ── Maraqlar (yalnız mövcud kateqoriyalar) ──
  if p_interests is not null then
    delete from public.user_interests where profile_id = me;
    insert into public.user_interests (profile_id, category_slug)
    select me, t.slug
    from jsonb_array_elements_text(p_interests) t(slug)
    where exists (select 1 from public.categories c where c.slug = t.slug)
    on conflict do nothing;
  end if;

  -- ── Avtomatik username (ad.soyad translit; unikal serial ilə) ──
  if v_new_username is null
     and not exists (select 1 from public.profiles where id = me and username is not null) then
    select public.az_slugify(coalesce(first_name, ''), 14),
           public.az_slugify(coalesce(last_name, ''), 14)
      into v_fn, v_ln from public.profiles where id = me;
    v_base := left(coalesce(v_fn || '.' || v_ln, v_fn, v_ln, 'istifadeci'), 30);
    loop
      begin
        update public.profiles
          set username = case when v_serial = 0 then v_base
                              else left(v_base, 29 - length(v_serial::text)) || v_serial::text end
          where id = me and username is null;
        exit;
      exception when unique_violation then
        v_serial := v_serial + 1;
        if v_serial > 50 then exit; end if;
      end;
    end loop;
    select username into v_new_username from public.profiles where id = me;
  end if;

  -- ── MEDIA KÖÇÜRMƏ NÖVBƏSİ: username dəyişdi / ilk dəfə təyin olundu ──
  if v_new_username is not null and v_new_username <> coalesce(v_old_username, '') then
    perform public.media_queue_user_moves(me, v_old_username, v_new_username);
  end if;

  return true;
end;
$$;

-- ─────────────────────── Profil RPC-ləri ─────────────────────────

create or replace function public.set_avatar(p_image_key text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_had_photo boolean;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_image_key is null then raise exception 'BAD_INPUT'; end if;

  select coalesce(jsonb_array_length(photo_urls), 0) > 0 into v_had_photo
    from public.profiles where id = me;

  update public.profiles
    set photo_urls = case when btrim(p_image_key) = '' then '[]'::jsonb
                          else jsonb_build_array(btrim(p_image_key)) end
    where id = me;

  if not v_had_photo and btrim(p_image_key) <> '' then
    perform public.award_xp(me, 'first_photo', 3, 'Profil şəkli');
  end if;
  return true;
end;
$$;

create or replace function public.add_profile_photo(p_image_url text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_urls jsonb;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_image_url is null or p_image_url !~ '^https://' then raise exception 'BAD_INPUT'; end if;

  select photo_urls into v_urls from public.profiles where id = me;
  v_urls := case when jsonb_typeof(v_urls) = 'array' then v_urls else '[]'::jsonb end;

  if not v_urls ? p_image_url and jsonb_array_length(v_urls) < 6 then
    update public.profiles
      set photo_urls = v_urls || jsonb_build_array(p_image_url),
          photo_count = jsonb_array_length(v_urls) + 1
      where id = me;
  end if;
  return true;
end;
$$;

create or replace function public.set_cover(p_image_key text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_had_cover boolean;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  select cover_image_key is not null into v_had_cover
    from public.profiles where id = me;

  update public.profiles
    set cover_image_key = nullif(btrim(coalesce(p_image_key, '')), '')
    where id = me;

  if not v_had_cover and btrim(coalesce(p_image_key, '')) <> '' then
    perform public.award_xp(me, 'cover_set', 3, 'Cover şəkli');
  end if;
  return true;
end;
$$;

create or replace function public.set_photo_count() returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_count int;
  v_user text;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select username into v_user from public.profiles where id = me;

  select count(*) into v_count from storage.objects
  where bucket_id = 'avatars'
    and (name like me::text || '/%' or (v_user is not null and name like v_user || '/%'));

  update public.profiles set photo_count = least(v_count, 6) where id = me;
  return v_count;
end;
$$;

create or replace function public.update_location(
  p_lat double precision, p_lng double precision) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_lat is null or p_lng is null
     or p_lat < -90 or p_lat > 90 or p_lng < -180 or p_lng > 180 then
    raise exception 'BAD_LOCATION';
  end if;
  update public.profiles
    set last_location = st_setsrid(st_makepoint(p_lng, p_lat), 4326)::extensions.geography,
        location_updated_at = now(),
        last_seen_at = now()
    where id = me;
  return true;
end;
$$;

create or replace function public.touch_presence() returns boolean
language plpgsql security definer set search_path to public, extensions as $$
begin
  if auth.uid() is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.profiles set last_seen_at = now() where id = auth.uid();
  return true;
end;
$$;

create or replace function public.save_prefs(
  p_map_visibility text, p_show_distance boolean, p_ui_lang text) returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  if p_map_visibility is not null and p_map_visibility not in ('EVERYONE', 'FRIENDS', 'OFF') then
    raise exception 'BAD_INPUT';
  end if;
  if p_ui_lang is not null and p_ui_lang not in ('az', 'ru', 'en') then
    raise exception 'BAD_INPUT';
  end if;
  update public.profiles set
    map_visibility = coalesce(p_map_visibility, map_visibility),
    show_distance = coalesce(p_show_distance, show_distance),
    ui_lang = coalesce(p_ui_lang, ui_lang)
  where id = me;
  return true;
end;
$$;

create or replace function public.set_notif_pref(p_notif_type text, p_enabled boolean)
returns boolean
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  insert into public.notification_settings (profile_id, notif_type, enabled)
  values (me, p_notif_type, coalesce(p_enabled, true))
  on conflict (profile_id, notif_type)
  do update set enabled = excluded.enabled;
  return true;
end;
$$;

-- ─────────────────── Hesabın silinməsi (14 gün) ──────────────────

create or replace function public.delete_account() returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.profiles set
    restricted_until = now(),
    restriction_reason = 'delete-request',
    deletion_scheduled_at = now()
  where id = me;
  return jsonb_build_object('ok', true);
end;
$$;

create or replace function public.cancel_account_deletion() returns jsonb
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  update public.profiles set
    restricted_until = null,
    restriction_reason = '',
    deletion_scheduled_at = null
  where id = me;
  return jsonb_build_object('ok', true);
end;
$$;

-- Sərt silmə (yalnız service_role): DB cascade + media faylları
-- növbə ilə (M4 purge işi faylları da diskdən silir). Təşkil etdiyi
-- tədbirlərin media qovluqları (event-media/e/{slug}/) da silinir.
create or replace function public.purge_scheduled_accounts() returns int
language plpgsql security definer set search_path to public, extensions as $$
declare
  v_row record;
  v_purged int := 0;
begin
  for v_row in
    select id, username from public.profiles
    where deletion_scheduled_at is not null
      and deletion_scheduled_at + interval '14 days' < now()
    order by deletion_scheduled_at
    limit 200
  loop
    -- şəxsi media qovluqları (uid + username prefiksləri)
    insert into public.media_moves (bucket, kind, old_path, new_path)
    select b.bucket, 'purge', pfx.prefix, ''
    from (values ('avatars'), ('covers'), ('snaps'), ('posts'), ('event-media')) b(bucket)
    cross join (values (v_row.id::text || '/'),
                       (nullif(v_row.username, '') || '/')) pfx(prefix)
    where pfx.prefix <> '/'
      and not exists (
        select 1 from public.media_moves m
        where m.bucket = b.bucket and m.kind = 'purge'
          and m.status in ('PENDING', 'RUNNING') and m.old_path = pfx.prefix);
    -- təşkil etdiyi tədbirlərin media qovluqları
    insert into public.media_moves (bucket, kind, old_path, new_path)
    select 'event-media', 'purge', 'e/' || e.slug || '/', ''
    from public.events e
    where e.host_profile_id = v_row.id
      and not exists (
        select 1 from public.media_moves m
        where m.kind = 'purge' and m.status in ('PENDING', 'RUNNING')
          and m.old_path = 'e/' || e.slug || '/');

    delete from auth.users where id = v_row.id;
    v_purged := v_purged + 1;
  end loop;
  return v_purged;
end;
$$;

-- ──────────────────────── daily_login ────────────────────────────

create or replace function public.daily_login()
returns table (ok boolean, streak int, awarded_login_xp int, awarded_bonus_xp int)
language plpgsql security definer set search_path to public, extensions as $$
declare
  me uuid := auth.uid();
  v_today bigint := (public.az_today() - date '1970-01-01');
  v_last bigint;
  v_streak int;
  v_gap bigint;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  select login_streak, last_login_day into v_streak, v_last
    from public.profiles where id = me;
  v_last := coalesce(v_last, 0);
  v_gap := v_today - v_last;

  if v_gap = 0 then
    return query select true, v_streak, 0, 0;
    return;
  elsif v_gap = 1 then
    v_streak := v_streak + 1;
  elsif v_gap in (2, 3) then
    v_streak := v_streak;  -- 1-2 gün boşluq: DONDURULUR
  else
    v_streak := 1;         -- 3+ gün boşluq: sıfırlanır
  end if;

  update public.profiles
    set login_streak = v_streak, last_login_day = v_today
    where id = me;

  perform public.award_xp(me, 'daily_login_' || to_char(public.az_today(), 'YYYYMMDD'),
                         3, 'Gündəlik giriş');
  if v_streak > 0 and v_streak % 7 = 0 then
    perform public.award_xp(me, 'streak_' || to_char(public.az_today(), 'YYYYMMDD'),
                           10, '7 günlük seriya');
    return query select true, v_streak, 3, 10;
  else
    return query select true, v_streak, 3, 0;
  end if;
end;
$$;
