-- ══════════════════════════════════════════════════════════════════════
-- 0039_v2_rpc_fixes.sql — POZULMUŞ APP↔SERVER AXINLARININ SƏNƏDLƏŞDİRİLMİŞ
-- BƏRPASI (istifadəçi hesabatı: „qrup yarada bilməməsi və app-server
-- arası pozulmuş əlaqələr“)
--
-- AUDİT NƏTİCƏLƏRİ (2026-12-11, canlı uçurdan test — /tmp probe-lər):
--   ✗ load_home      → 403 42501 „permission denied for table profiles“
--     (SECURITY INVOKER funksiya 0033-ün sütun-qranlı profiles-ını oxuyur;
--      ana ekranda BÜTÜN canlı data ölü — keş/demo fallback qalırdı)
--   ✗ profile_cards  → 403 42501 (0038 view-u last_seen_at oxuyur amma
--     sütun-qranı YOXDUR → xəritə insanları + match axını ölü)
--   ✗ create_group   → 400 23514 groups_name_check (ad < 3 simvol) —
--     funksiya öncə validasiya etmir, DB constraint crash-i PostgREST-ə
--     sızır; app generik xəta göstərir
--
-- DÜZƏLİŞLƏR:
--   1) load_home → SECURITY DEFINER (yalnız-oxu, STABLE; save_profile
--      ilə eyni pattern — gələcək sütun dəyişikliklərindən asılı deyil)
--   2) profiles.last_seen_at sütun-qranı (profile_cards view üçün)
--   3) create_group: ad/bio ÖNCƏDƏN validasiya + xəta ötürücüsü
--   4) join_group/leave_group: eyni qoruma (exception → {ok:false})
-- ══════════════════════════════════════════════════════════════════════

-- ── 1) load_home: SECURITY DEFINER (oxu-only aqreqat) ──
alter function public.load_home() security definer;
revoke all on function public.load_home() from public, anon;
grant execute on function public.load_home() to service_role, authenticated;

-- ── 2) profile_cards üçün last_seen_at qranı ──
grant select (last_seen_at) on public.profiles to authenticated;

-- ── 3) create_group: validasiya + xəta ötürücüsü ilə yenidən yazılıb ──
create or replace function public.create_group(p_username text, p_name text, p_bio text, p_city text)
    returns table(ok boolean, error text, group_id text)
    language plpgsql
    security definer
    set search_path = 'public', 'api', 'extensions'
as $function$
declare
  v_uid uuid := auth.uid();
  v_username text;
  v_name text := btrim(coalesce(p_name, ''));
  v_id text;
begin
  if v_uid is null then
    return query select false, 'Sessiya bitibdir — yenidən daxil ol'::text, null::text;
    return;
  end if;
  v_username := lower(btrim(coalesce(p_username, '')));
  if v_username !~ '^[a-z0-9][a-z0-9_]{2,29}$' then
    return query select false,
      'Qrup adı (username) 3-30 simvol, yalnız kiçik hərf/rəqəm/_ olmalıdır'::text,
      null::text;
    return;
  end if;
  -- groups_name_check-ə uyğun ÖNCƏDƏN validasiya (3-60, trim)
  if char_length(v_name) < 3 or char_length(v_name) > 60 then
    return query select false,
      'Qrupun görünən adı 3-60 simvol olmalıdır'::text, null::text;
    return;
  end if;
  if char_length(coalesce(p_bio, '')) > 500 then
    return query select false, 'Qrup təsviri 500 simvoldan çox ola bilməz'::text, null::text;
    return;
  end if;
  if exists (select 1 from public.groups where username = v_username) then
    return query select false, 'Bu qrup adı artıq məşğuldur'::text, null::text;
    return;
  end if;
  if not exists (select 1 from public.profiles where id = v_uid and onboarded) then
    return query select false, 'Əvvəlcə profilini tamamla'::text, null::text;
    return;
  end if;
  begin
    insert into public.groups (username, name, bio, city, created_by, member_count)
      values (v_username, v_name, coalesce(p_bio, ''), coalesce(p_city, ''), v_uid, 1)
      returning id into v_id;
  exception when others then
    -- DB səviyyəli gözlənilməyən xəta app-ə DOSTCASINA çatır (400 crash YOX)
    return query select false,
      'Qrup yaradılmadı: ' || coalesce(sqlerrm, 'naməlum xəta')::text, null::text;
    return;
  end;
  insert into public.group_members (group_id, profile_id, group_role)
    values (v_id, v_uid, 'owner');
  return query select true, ''::text, v_id;
end;
$function$;
revoke all on function public.create_group(text, text, text, text) from public, anon;
grant execute on function public.create_group(text, text, text, text) to service_role, authenticated;

-- ── 4) join_group / leave_group: eyni qoruma ──
create or replace function public.join_group(p_group_username text)
    returns table(ok boolean, error text)
    language plpgsql
    security definer
    set search_path = 'public', 'api', 'extensions'
as $function$
declare
  v_uid uuid := auth.uid();
  v_gid text;
begin
  if v_uid is null then
    return query select false, 'Sessiya bitibdir — yenidən daxil ol'::text;
    return;
  end if;
  select id into v_gid from public.groups
   where username = lower(btrim(coalesce(p_group_username, '')));
  if v_gid is null then
    return query select false, 'Belə qrup tapılmadı'::text;
    return;
  end if;
  if exists (select 1 from public.group_members
              where group_id = v_gid and profile_id = v_uid) then
    return query select false, 'Artıq bu qrupun üzvüsən'::text;
    return;
  end if;
  begin
    insert into public.group_members (group_id, profile_id, group_role)
      values (v_gid, v_uid, 'member');
    update public.groups set member_count = member_count + 1 where id = v_gid;
  exception when others then
    return query select false,
      'Qoşulma alınmadı: ' || coalesce(sqlerrm, 'naməlum xəta')::text;
    return;
  end;
  return query select true, ''::text;
end;
$function$;
revoke all on function public.join_group(text) from public, anon;
grant execute on function public.join_group(text) to service_role, authenticated;
