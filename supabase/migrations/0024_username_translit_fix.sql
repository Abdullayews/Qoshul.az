-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0024: D-196 username avto-generasiya transliterasiya düzəlişi
--
-- Bug: 0020/0023-də translate() to-string-i BÖYÜK hərflə başlayırdı
-- ('EeOoUuCcSsGg') — Ş→'S' kimi böyük hərfə çevrilən simvollar
-- regexp_replace('[^a-z0-9.]') tərəfindən (lower()-dan ƏVVƏL işlədiyindən)
-- SİLİNİRDİ: „Şəbnəm Quliyeva“ → „ebnem.uliyeva“ (S və Q itirdi).
-- DÜZƏLİŞ: to-string tam kiçik hərf ('eeoouuccssgg') — nəticə artıq
-- lower() gözləmədən a-z aralığındadır. Artıq: Şəbnəm→sebnem ✓
-- ═══════════════════════════════════════════════════════════════════════════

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

    -- D-196: avto-generasiya (transliterasiya tam KİÇİK hərflə — 0024 düzəlişi)
    if not exists (select 1 from public.profiles where id = me and username is not null) then
        select first_name, last_name into v_fn, v_ln
          from public.profiles where id = me;
        v_base := btrim(regexp_replace(translate(
            lower(coalesce(v_fn, '') || '.' || coalesce(v_ln, '')),
            'ƏəÖöÜüÇçŞşĞğ', 'eeoouuccssgg'), '[^a-z0-9.]', '', 'g'), '.');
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
