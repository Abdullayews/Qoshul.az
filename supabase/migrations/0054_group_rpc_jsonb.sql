-- ══════════════════════════════════════════════════════════════════════
-- 0054_group_rpc_jsonb.sql — QRUPLARIN KÖK BƏRPASI (Loop 84)
--
-- SAHİB HESABATI: „qrup yaratma və digər xüsusiyyətlər hələ də işləmir“.
--
-- KÖK SƏBƏBLƏR (canlı VPS-də sübutla təsdiqləndi — İKİ səbəb birlikdə):
--   1) PostgREST route cədvəlinə bu funksiyalar DÜŞMÜRDÜ →
--      POST /rest/v1/rpc/create_group → PGRST125 „Invalid path“ →
--      APK-da qrup yaratma ölü. Səbəb: PostgREST DB-yə PGRST_DB_ANON_ROLE
--      (anon) İDARƏSİ ilə bağlanır və route-ları bu rolun İCRA EDƏ
--      BİLDİYİ obyektlər üzərində qurur. Funksiyalar „revoke from anon“
--      idi → gizli. load_home/feed_page isə anon-a açıq idi → görünürdü.
--   2) RETURNS TABLE(...) + OUT-argmode formasi — birləşdirilmiş şəkildə
--      də erqonomik deyil; kanonik jsonb modelinə keçirildi (aşağıda).
--
-- TƏHLÜKƏSİZLİK (vacib): „grant anon“ təhlükə yaratmır — anon (JWT-siz)
-- çağırışda auth.uid() = null → funksiyaların hamısı „Sessiya bitibdir —
-- yenidən daxil ol“ xətası ilə dərhal qayıdır; heç bir data oxunmur /
-- yazılmır. RLS daxili yoxlamalar (onboarded, blocked) qalır.
--
-- TELEGRAM ARAŞDIRMASI (sahib direktivi: DrKLO/TDLib məntiqi):
--   DrKLO MessagesController.createChat → TL_messages_createChat /
--   TL_channels_createChannel — BİR ATOMAR sorğu, cavabda TAM obyekt;
--   TDLib td_api.tl: createNewSupergroupChat(title, description) = Chat.
--   Yəni: bir RPC → {uğur: tam obyekt | xəta: mesaj}. Bizim sistemdə
--   kanonik ekvivalenti (load_home nümunəsi): RETURNS jsonb.
--
-- TƏTBİQ: bütün qrup RPC-ləri RETURNS jsonb + anon grant → PGRST
-- route-a düşür. Client parserləri (ChatEngine + SupabaseReader)
-- uyğunlaşdırıldı.
-- ══════════════════════════════════════════════════════════════════════

-- ── 0) köhnə TABLE-formalı funksiyaları at (RETURNS tipini dəyişmək
--      üçün PostgreSQL DROP tələb edir; CREATE OR REPLACE kifayət etmir;
--      qranlar aşağıda yenidən verilir) ──
do $$ begin
  drop function if exists public.create_group(text, text, text, text);
  drop function if exists public.join_group(text);
  drop function if exists public.leave_group(text);
  drop function if exists public.search_groups(text);
  drop function if exists public.search_users(text);
end $$;

-- ── 1) create_group — Telegram createNewSupergroupChat paraleli ──
create or replace function public.create_group(p_username text, p_name text, p_bio text, p_city text)
    returns jsonb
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
    return jsonb_build_object('ok', false, 'error', 'Sessiya bitibdir — yenidən daxil ol');
  end if;
  v_username := lower(btrim(coalesce(p_username, '')));
  if v_username !~ '^[a-z0-9][a-z0-9_]{2,29}$' then
    return jsonb_build_object('ok', false, 'error',
      'Qrup adı (username) 3-30 simvol, yalnız kiçik hərf/rəqəm/_ olmalıdır');
  end if;
  if char_length(v_name) < 3 or char_length(v_name) > 60 then
    return jsonb_build_object('ok', false, 'error', 'Qrupun görünən adı 3-60 simvol olmalıdır');
  end if;
  if char_length(coalesce(p_bio, '')) > 500 then
    return jsonb_build_object('ok', false, 'error', 'Qrup təsviri 500 simvoldan çox ola bilməz');
  end if;
  if exists (select 1 from public.groups where username = v_username) then
    return jsonb_build_object('ok', false, 'error', 'Bu qrup adı artıq məşğuldur');
  end if;
  if not exists (select 1 from public.profiles where id = v_uid and onboarded) then
    return jsonb_build_object('ok', false, 'error', 'Əvvəlcə profilini tamamla');
  end if;
  begin
    insert into public.groups (username, name, bio, city, created_by, member_count)
      values (v_username, v_name, coalesce(p_bio, ''), coalesce(p_city, ''), v_uid, 1)
      returning id into v_id;
  exception when others then
    return jsonb_build_object('ok', false, 'error',
      'Qrup yaradılmadı: ' || coalesce(sqlerrm, 'naməlum xəta'));
  end;
  insert into public.group_members (group_id, profile_id, group_role)
    values (v_id, v_uid, 'owner');
  -- Telegram-paraleli: cavabda TAM qrup obyekti (bir atomar RPC)
  return jsonb_build_object(
    'ok', true, 'error', '', 'group_id', v_id,
    'group', jsonb_build_object(
      'id', v_id, 'username', v_username, 'name', v_name,
      'bio', coalesce(p_bio, ''), 'city', coalesce(p_city, ''),
      'member_count', 1, 'role', 'owner'
    )
  );
end;
$function$;
revoke all on function public.create_group(text, text, text, text) from public;
grant execute on function public.create_group(text, text, text, text) to service_role, authenticated, anon;

-- ── 2) join_group ──
create or replace function public.join_group(p_group_username text)
    returns jsonb
    language plpgsql
    security definer
    set search_path = 'public', 'api', 'extensions'
as $function$
declare
  v_uid uuid := auth.uid();
  v_gid text;
  v_g record;
begin
  if v_uid is null then
    return jsonb_build_object('ok', false, 'error', 'Sessiya bitibdir — yenidən daxil ol');
  end if;
  select * into v_g from public.groups
   where username = lower(btrim(coalesce(p_group_username, '')));
  if v_g.id is null then
    return jsonb_build_object('ok', false, 'error', 'Belə qrup tapılmadı');
  end if;
  if exists (select 1 from public.group_members
              where group_id = v_g.id and profile_id = v_uid) then
    return jsonb_build_object('ok', false, 'error', 'Artıq bu qrupun üzvüsən');
  end if;
  begin
    insert into public.group_members (group_id, profile_id, group_role)
      values (v_g.id, v_uid, 'member');
    update public.groups set member_count = member_count + 1 where id = v_g.id;
  exception when others then
    return jsonb_build_object('ok', false, 'error',
      'Qoşulma alınmadı: ' || coalesce(sqlerrm, 'naməlum xəta'));
  end;
  return jsonb_build_object(
    'ok', true, 'error', '', 'group_id', v_g.id,
    'group', jsonb_build_object(
      'id', v_g.id, 'username', v_g.username, 'name', v_g.name,
      'bio', v_g.bio, 'city', v_g.city, 'member_count', v_g.member_count + 1,
      'role', 'member'
    )
  );
end;
$function$;
revoke all on function public.join_group(text) from public;
grant execute on function public.join_group(text) to service_role, authenticated, anon;

-- ── 3) leave_group ──
create or replace function public.leave_group(p_group_id text)
    returns jsonb
    language plpgsql
    security definer
    set search_path = 'public', 'api', 'extensions'
as $function$
declare v_uid uuid := auth.uid();
begin
  if v_uid is null then
    return jsonb_build_object('ok', false, 'error', 'Sessiya bitibdir — yenidən daxil ol');
  end if;
  delete from public.group_members
    where group_id = p_group_id and profile_id = v_uid;
  if found then
    update public.groups set member_count = greatest(member_count - 1, 0)
      where id = p_group_id;
    return jsonb_build_object('ok', true, 'error', '', 'group_id', p_group_id);
  else
    return jsonb_build_object('ok', false, 'error', 'Üzv deyilsən');
  end if;
end;
$function$;
revoke all on function public.leave_group(text) from public;
grant execute on function public.leave_group(text) to service_role, authenticated, anon;

-- ── 4) search_groups — Telegram-variety: {ok, groups:[…]} ──
create or replace function public.search_groups(p_query text)
    returns jsonb
    language sql
    stable security definer
    set search_path to 'public', 'api', 'extensions'
as $function$
  select jsonb_build_object(
    'ok', true,
    'groups', coalesce(jsonb_agg(t), '[]'::jsonb)
  ) from (
    select g.id as group_id, g.username, g.name, g.member_count,
           exists (
             select 1 from public.group_members gm
             where gm.group_id = g.id and gm.profile_id = auth.uid()
           ) as is_member
    from public.groups g
    where lower(btrim(coalesce(p_query, ''))) = ''
      or g.username like lower(btrim(p_query)) || '%'
      or g.name ilike '%' || btrim(p_query) || '%'
    order by
      (case when g.username like lower(btrim(p_query)) || '%' then 0 else 1 end),
      g.member_count desc
    limit 15
  ) t;
$function$;
revoke all on function public.search_groups(text) from public;
grant execute on function public.search_groups(text) to service_role, authenticated, anon;

-- ── 5) search_users — eyni model: {ok, users:[…]} ──
create or replace function public.search_users(p_query text)
    returns jsonb
    language sql
    stable security definer
    set search_path to 'public', 'api', 'extensions'
as $function$
  select jsonb_build_object(
    'ok', true,
    'users', coalesce(jsonb_agg(t), '[]'::jsonb)
  ) from (
    select p.id as person_id, coalesce(p.username, '') as username,
           (p.first_name || ' ' || coalesce(p.last_name, ''))::text as display_name,
           p.city, p.photo_count
    from public.profiles p
    where p.id <> auth.uid()
      and p.onboarded
      and p.map_visibility <> 'OFF'
      and not exists (
        select 1 from public.blocks b
        where (b.blocker_id = p.id and b.blocked_id = auth.uid())
           or (b.blocked_id = p.id and b.blocker_id = auth.uid()))
      and (
        lower(btrim(coalesce(p_query, ''))) = ''
        or p.username like lower(btrim(p_query)) || '%'
        or (p.first_name || ' ' || coalesce(p.last_name, '')) ilike '%' || btrim(p_query) || '%'
      )
    order by
      (case when p.username like lower(btrim(p_query)) || '%' then 0 else 1 end),
      p.username nulls last
    limit 15
  ) t;
$function$;
revoke all on function public.search_users(text) from public;
grant execute on function public.search_users(text) to service_role, authenticated, anon;
