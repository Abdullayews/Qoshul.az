-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0023: D-198 köçürmədən SONRAKI İSTİNAD DÜZƏLİŞLƏRİ
--
-- 0019 funksiyaları api sxeminə köçürdü. Bəzi body-lərdə KÖHNƏ sxemlə
-- qualified istinadlar vardı (0002-0009 dövründən): `public.fn_award_xp`,
-- `public.is_staff` — köçürmədən sonra icra zamanı qırılır
-- (42883 function does not exist). Bu migration:
--   1. BÜTÜN api sxemi funksiyalarının body-sində `public.fn_` → `api.fn_`,
--      `public.is_staff` → `api.is_staff` avtomatik əvəzlənməsi
--      (pg_get_functiondef → regexp → CREATE OR REPLACE);
--   2. fn_send_message-in köhnə overload-unun (0002 sifarişi
--      text,text,uuid,text) drop — yeni 5-parametrli tək imza qalır
--      (PGRST203 ambiguous həlli);
--   3. fn_save_profile-in düzəldilmiş versiyası (0020-un avto-generasiya
--      bloğunda bare `first_name` sütun səhvi — adlar SELECT INTO ilə).
--
-- QEYD: cədvəllər public-da QALIR → body-lərdəki `public.profiles` kimi
-- istinadlar DÜZGÜNDÜR və toxunulmur. `public.ulid` də public-da qalır ✓.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── 1. Qualified istinadların avtomatik əvəzlənməsi ───────────────────────
do $$
declare
  r record;
  v_def text;
begin
  for r in
    select p.oid
    from pg_proc p join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'api'
      and (prosrc ilike '%public.fn\_%' escape '\' or prosrc ilike '%public.is_staff%')
  loop
    select pg_get_functiondef(r.oid) into v_def;
    if v_def is not null then
      v_def := replace(v_def, 'public.fn_', 'api.fn_');
      v_def := replace(v_def, 'public.is_staff', 'api.is_staff');
      execute v_def;
    end if;
  end loop;
end $$;

-- ── 2. fn_send_message köhnə overload-ları (0002 + 0020 arası sifarişlər) ──
-- Yalnız yeni 5-parametrli imza (text,text,text,uuid,text) qalmalıdır.
do $$
declare
  r record;
begin
  for r in
    select p.oid, pg_get_function_identity_arguments(p.oid) as args
    from pg_proc p join pg_namespace n on n.oid = p.pronamespace
    where n.nspname = 'api' and p.proname = 'fn_send_message'
      and pg_get_function_identity_arguments(p.oid) <>
          'p_kind text, p_body text, p_event_id text, p_recipient_id uuid, p_group_id text'
  loop
    execute format('drop function api.fn_send_message(%s)', r.args);
  end loop;
end $$;

-- ── 3. fn_save_profile — düzəldilmiş avto-generasiya (0020 faylı ilə eyni) ─
create or replace function api.fn_save_profile(
  p_first_name text default null, p_last_name text default null,
  p_birth_date date default null, p_gender text default null,
  p_bio text default null, p_photo_count int default null,
  p_city text default null, p_status text default null,
  p_university text default null, p_work_field text default null,
  p_languages jsonb default null, p_goals jsonb default null,
  p_personality jsonb default null, p_availability jsonb default null,
  p_group_size text default null, p_budget text default null,
  p_onboarded boolean default null, p_profile_completed boolean default null,
  p_interests jsonb default null, p_cover_image_key text default null,
  p_username text default null
) returns boolean
language plpgsql security definer set search_path = public, api, extensions
as $$
declare
    me uuid := auth.uid();
    v_username text;
    v_base text;
    v_fn text;
    v_ln text;
    v_serial int := 0;
begin
    if me is null then
        raise exception 'NOT_AUTHENTICATED';
    end if;

    -- D-196: username təyini (nöqtə formatı: ad.soyad; unikallıq yoxlanılır)
    if p_username is not null then
        v_username := lower(btrim(p_username));
        if v_username !~ '^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$' then
            raise exception 'USERNAME_FORMAT';
        end if;
        if exists (
            select 1 from public.profiles
            where username = v_username and id <> me
        ) then
            raise exception 'USERNAME_MESGUL';
        end if;
    end if;

    insert into public.profiles (id) values (me) on conflict (id) do nothing;

    update public.profiles set
        first_name    = coalesce(p_first_name, first_name),
        last_name     = coalesce(p_last_name, last_name),
        birth_date    = coalesce(p_birth_date, birth_date),
        gender        = coalesce(p_gender, gender),
        bio           = coalesce(p_bio, bio),
        photo_count   = coalesce(p_photo_count, photo_count),
        city          = coalesce(p_city, city),
        status        = coalesce(p_status, status),
        university    = coalesce(p_university, university),
        work_field    = coalesce(p_work_field, work_field),
        languages     = coalesce(p_languages, languages),
        goals         = coalesce(p_goals, goals),
        personality   = coalesce(p_personality, personality),
        availability  = coalesce(p_availability, availability),
        group_size    = case
                            when p_group_size is null then group_size
                            when btrim(p_group_size) = '' then null
                            else p_group_size
                        end,
        budget        = case
                            when p_budget is null then budget
                            when btrim(p_budget) = '' then null
                            else p_budget
                        end,
        onboarded     = onboarded or coalesce(p_onboarded, false),
        profile_completed = profile_completed or coalesce(p_profile_completed, false),
        cover_image_key = case
                            when p_cover_image_key is null then cover_image_key
                            when btrim(p_cover_image_key) = '' then null
                            else btrim(p_cover_image_key)
                        end,
        username      = coalesce(v_username, username),
        updated_at    = now()
    where id = me;

    if p_interests is not null then
        delete from public.user_interests where profile_id = me;
        insert into public.user_interests (profile_id, category_slug)
        select me, slug
        from jsonb_array_elements_text(p_interests) as t(slug)
        on conflict do nothing;
    end if;

    -- D-196: AVTO-GENERASİYA — username hələ yoxdursa ad.soyaddan törət
    -- (adlar CƏDVƏLDƏN oxunur; Azərbaycan transliterasiyası; məşğul olsa
    -- seriya artır).
    if not exists (select 1 from public.profiles where id = me and username is not null) then
        select first_name, last_name into v_fn, v_ln
          from public.profiles where id = me;
        v_base := btrim(lower(regexp_replace(translate(
            coalesce(v_fn, '') || '.' || coalesce(v_ln, ''),
            'ƏəÖöÜüÇçŞşĞğ', 'eeoouuccssgg'), '[^a-z0-9.]', '', 'g')), '.');
        if char_length(v_base) >= 3 and char_length(v_base) <= 30 then
            loop
                begin
                    update public.profiles
                      set username = case
                          when v_serial = 0 then v_base
                          else left(v_base, 29 - length(v_serial::text)) || v_serial::text
                      end
                      where id = me and username is null;
                    exit;
                exception when unique_violation then
                    v_serial := v_serial + 1;
                    if v_serial > 50 then exit; end if;
                end;
            end loop;
        end if;
    end if;

    return true;
end $$;

grant execute on function api.fn_save_profile(text, text, date, text, text, int, text, text, text, text, jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text, text) to authenticated;
revoke execute on function api.fn_save_profile(text, text, date, text, text, int, text, text, text, text, jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text, text) from anon, public;
