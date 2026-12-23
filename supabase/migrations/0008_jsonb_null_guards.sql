-- ══════════════════════════════════════════════════════════════════
-- 0008: jsonb-null qoruma + data təmiri (2026-11-29)
--
-- 0007-nin yan təsiri: `p_payload -> 'p_x'` JSON-null üzərində SQL NULL
-- yox, jsonb 'null' dəyəri qaytarır → (1) jsonb_array_elements_text
-- jsonb-null üzrə 22023 „cannot extract elements from a scalar“ verirdi
-- (yeni APK tam açar dəsti göndərir → finishOnboarding 400 alırdı);
-- (2) coalesce(jsonb-null, mövcud) mövcud dəyəri jsonb-null-a əzirdi.
--
-- HƏLL: typeof qoruma — massiv sahələri yalnız 'array', personality
-- yalnız 'object'; digər hər şey SQL NULL = „dəyişmə“. Köhnə APK-nın
-- qismən payload-ları da, yeni APK-nın JsonNull tam dəsti də işləyir.
-- ══════════════════════════════════════════════════════════════════

-- ── 1. fn_save_profile: typeof-qoruma declare ──
DROP FUNCTION IF EXISTS public.fn_save_profile(jsonb);

CREATE OR REPLACE FUNCTION public.fn_save_profile(jsonb) RETURNS boolean
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $_$
declare
    p_payload jsonb := $1;
    me uuid := auth.uid();
    v_username text;
    v_base text;
    v_fn text;
    v_ln text;
    v_serial int := 0;
    -- PostgREST „single unnamed json parameter“ kontraktı (0007):
    -- gələn body TAM bu parametrə düşür. Açar YOXDURSA NULL — yəni
    -- „dəyişmə“ semantikası (coalesce ilə mövcud saxlanılır). NƏticə:
    -- köhnə APK (qismən açar) və yeni APK (tam açar) HƏR İKİSİ işləyir.
    p_first_name text := nullif(p_payload ->> 'p_first_name', '')::text;
    p_last_name text := nullif(p_payload ->> 'p_last_name', '')::text;
    p_birth_date date := nullif(p_payload ->> 'p_birth_date', '')::date;
    p_gender text := nullif(p_payload ->> 'p_gender', '')::text;
    p_bio text := nullif(p_payload ->> 'p_bio', '')::text;
    p_photo_count integer := nullif(p_payload ->> 'p_photo_count', '')::integer;
    p_city text := nullif(p_payload ->> 'p_city', '')::text;
    p_status text := nullif(p_payload ->> 'p_status', '')::text;
    p_university text := nullif(p_payload ->> 'p_university', '')::text;
    p_work_field text := nullif(p_payload ->> 'p_work_field', '')::text;
    -- 0008: typeof qoruma — yalnız 'array' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_languages jsonb := case when jsonb_typeof(p_payload -> 'p_languages') = 'array'
                     then p_payload -> 'p_languages' end;
    -- 0008: typeof qoruma — yalnız 'array' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_goals jsonb := case when jsonb_typeof(p_payload -> 'p_goals') = 'array'
                     then p_payload -> 'p_goals' end;
    -- 0008: typeof qoruma — yalnız 'object' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_personality jsonb := case when jsonb_typeof(p_payload -> 'p_personality') = 'object'
                     then p_payload -> 'p_personality' end;
    -- 0008: typeof qoruma — yalnız 'array' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_availability jsonb := case when jsonb_typeof(p_payload -> 'p_availability') = 'array'
                     then p_payload -> 'p_availability' end;
    p_group_size text := nullif(p_payload ->> 'p_group_size', '')::text;
    p_budget text := nullif(p_payload ->> 'p_budget', '')::text;
    p_onboarded boolean := nullif(p_payload ->> 'p_onboarded', '')::boolean;
    p_profile_completed boolean := nullif(p_payload ->> 'p_profile_completed', '')::boolean;
    -- 0008: typeof qoruma — yalnız 'array' keçir; jsonb-null/skalyar
    -- (JSON null = „dəyişmə“, köhnə klient qəribəliyi = təhlükəsiz keç)
    -- SQL NULL → coalesce saxlayır, jsonb_array_elements_text təhlükəsizdir
    p_interests jsonb := case when jsonb_typeof(p_payload -> 'p_interests') = 'array'
                     then p_payload -> 'p_interests' end;
    p_cover_image_key text := nullif(p_payload ->> 'p_cover_image_key', '')::text;
    p_username text := nullif(p_payload ->> 'p_username', '')::text;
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
end $_$;

REVOKE ALL ON FUNCTION public.fn_save_profile(jsonb) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_save_profile(jsonb) TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_save_profile(jsonb) TO authenticated;

-- ── 2. Data təmiri: jsonb-'null' yazılmış dəyərləri sxema normalına qaytar ──
-- languages/goals/availability NOT NULL-dur (default '[]'/'["Azərbaycan dili"]'),
-- personality nullable — ona görə boş hal: massivlər '[]', personality SQL NULL.
-- (0007 dövründə jsonb-null yazılmış dəyərlər — Reader-in jsonArray
-- parse-ı üçün profilin normal vəziyyətə qayıtması lazımdır)
UPDATE public.profiles SET languages    = '[]'::jsonb WHERE jsonb_typeof(languages) = 'null';
UPDATE public.profiles SET goals        = '[]'::jsonb WHERE jsonb_typeof(goals) = 'null';
UPDATE public.profiles SET availability = '[]'::jsonb WHERE jsonb_typeof(availability) = 'null';
UPDATE public.profiles SET personality  = NULL WHERE jsonb_typeof(personality) = 'null';

NOTIFY pgrst, 'reload schema';
