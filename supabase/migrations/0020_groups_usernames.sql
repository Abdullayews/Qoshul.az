-- ═══════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0020: D-195 QRUPLAR + D-196 USERNAME SİSTEMİ
--
-- Sahib direktivi (2026-11-29):
--   „söhbətlər yerində user vəya qrup axtarış əlavə et, eventlərdən ayrı
--    qrup yaradılma sistemi də olsun. qruplar üçün ayrı, userlər üçün tam
--    ayrı formatda olan username sistemi olsun asan axtarış üçün“.
--
-- D-195 QRUPLAR (eventlərdən TAM AYRI):
--   * groups cədvəli + group_members; mesajlaşma messages.kind='GROUP'
--     (mövcud messages cədvəli genişləndirilir — ayrı cədvər YOX);
--   * RPC: fn_create_group / fn_join_group / fn_leave_group / fn_send_group;
--   * yazılar YALNIZ definer RPC ilə (server authority, D-151 qaydası).
--
-- D-196 USERNAME (İKİ TAM AYRI FORMAT):
--   * İSTİFADƏÇİ: `ad.soyad` — yalnız [a-z0-9] + NÖQTƏ ayırıcı (2-30).
--     Nümunə: aysel.memmedli — @ prefiksi tətbiqdə göstərilir.
--   * QRUP: `qrup_adı` — yalnız [a-z0-9] + ALT XƏTT ayırıcı (3-30).
--     Nümunə: padel_baki — nöqtə QADAĞANDIR → axtarış sahəsində format
--     görəndə dərhal user (nöqtə) yoxsa qrup (alt xətt) olduğu görünür.
--   * Unikallıq: iki ayrı cədvəldə ayrı unikal indexlər.
--   * Avto-generasiya: fn_save_profile p_username=NULL və istifadəçinin
--     username-i yoxdursa → ad.soyaddan AZƏRBAYCAN transliterasiyası ilə
--     (ə→e, ö→o, ü→u, ç→c, ş→s, ğ→g, ı→i) törədilir, məşğul olsa seriya.
-- ═══════════════════════════════════════════════════════════════════════════

-- ── D-196: istifadəçi username-i (profildə) ────────────────────────────────
alter table public.profiles add column if not exists username text;
alter table public.profiles drop constraint if exists profiles_username_format;
alter table public.profiles add constraint profiles_username_format
  check (username is null or username ~ '^[a-z0-9]([a-z0-9.]{0,28}[a-z0-9])?$');
-- Unikal (NULL-lar bir-birini qarşılamır — köhnə istifadəçilər üçün
-- boş qalır, avto-generasiya doldurur):
create unique index if not exists profiles_username_key
  on public.profiles (username) where username is not null;

-- ── D-195: qrup cədvəlləri ─────────────────────────────────────────────────
create table if not exists public.groups (
  id text primary key default public.ulid(),
  username text not null,
  name text not null check (char_length(btrim(name)) between 3 and 60),
  bio text not null default '' check (char_length(bio) <= 500),
  city text not null default '',
  created_by uuid not null references public.profiles(id) on delete cascade,
  member_count int not null default 1,
  created_at timestamptz not null default now(),
  constraint groups_username_format check (username ~ '^[a-z0-9][a-z0-9_]{2,29}$'),
  constraint groups_username_unique unique (username)
);
create index if not exists groups_username_idx on public.groups (username);

create table if not exists public.group_members (
  group_id text not null references public.groups(id) on delete cascade,
  profile_id uuid not null references public.profiles(id) on delete cascade,
  role text not null default 'member' check (role in ('owner', 'member')),
  joined_at timestamptz not null default now(),
  primary key (group_id, profile_id)
);
create index if not exists group_members_profile_idx on public.group_members (profile_id);

-- RLS: oxuma hər kəsə (authenticated), yazma YALNIZ definer RPC-lərlə.
alter table public.groups enable row level security;
drop policy if exists groups_select on public.groups;
create policy groups_select on public.groups
  for select to authenticated using (true);
alter table public.group_members enable row level security;
drop policy if exists group_members_select on public.group_members;
create policy group_members_select on public.group_members
  for select to authenticated using (true);
-- SELECT authenticated-a (RLS siyahı siyahə filtri ilə); yazma YALNIZ
-- definer RPC-lərlə (insert/update/delete grant-ları YOXDUR).
grant select on public.groups to authenticated;
grant select on public.group_members to authenticated;
revoke insert, update, delete, truncate on public.groups from anon, authenticated;
revoke insert, update, delete, truncate on public.group_members from anon, authenticated;

-- ── messages: GROUP kind (EVENT/PERSONAL qolları QORUNUR) ──────────────────
alter table public.messages add column if not exists group_id text
  references public.groups(id) on delete cascade;
-- 0001-dəki ƏSL ad messages_check idi (messages_kind_check YOX — ikisi də
-- drop edilir, yeni vahid constraint qurulur):
alter table public.messages drop constraint if exists messages_check;
alter table public.messages drop constraint if exists messages_kind_check;
alter table public.messages add constraint messages_check check (
  (kind = 'EVENT' and event_id is not null) or
  (kind = 'PERSONAL' and recipient_id is not null) or
  (kind = 'GROUP' and group_id is not null)
);
create index if not exists messages_group_idx on public.messages (group_id, created_at);

-- RLS select policy-ni GROUP qolu ilə yenidən qur (0001-dəki köhnə policy).
drop policy if exists messages_select on public.messages;
create policy messages_select on public.messages for select to authenticated using (
  sender_id = auth.uid()
  or recipient_id = auth.uid()
  or (
    kind = 'EVENT' and event_id in (
      select event_id from public.event_participants
      where profile_id = auth.uid() and status = 'JOINED'
    )
  )
  or (
    kind = 'GROUP' and group_id in (
      select group_id from public.group_members where profile_id = auth.uid()
    )
  )
);

-- ── D-195: qrup RPC-ləri (api sxemi, definer, pin-li) ─────────────────────
create or replace function api.fn_create_group(
  p_username text, p_name text, p_bio text default '', p_city text default ''
) returns table(ok boolean, error text, group_id text)
language plpgsql security definer set search_path = public, api, extensions
as $$
declare
  v_uid uuid := auth.uid();
  v_username text;
  v_id text;
begin
  if v_uid is null then return; end if;
  v_username := lower(btrim(coalesce(p_username, '')));
  if v_username !~ '^[a-z0-9][a-z0-9_]{2,29}$' then
    return query select false,
      'Qrup adı 3-30 simvol, yalnız kiçik hərf/rəqəm/_ olmalıdır'::text, null::text;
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
  insert into public.groups (username, name, bio, city, created_by, member_count)
    values (v_username, btrim(p_name), coalesce(p_bio, ''), coalesce(p_city, ''), v_uid, 1)
    returning id into v_id;
  insert into public.group_members (group_id, profile_id, role)
    values (v_id, v_uid, 'owner');
  return query select true, ''::text, v_id;
end $$;

create or replace function api.fn_join_group(
  p_group_username text
) returns table(ok boolean, error text)
language plpgsql security definer set search_path = public, api, extensions
as $$
declare
  v_uid uuid := auth.uid();
  v_gid text;
begin
  if v_uid is null then return; end if;
  select id into v_gid from public.groups
    where username = lower(btrim(coalesce(p_group_username, '')));
  if v_gid is null then
    return query select false, 'Qrup tapılmadı'::text;
    return;
  end if;
  insert into public.group_members (group_id, profile_id)
    values (v_gid, v_uid)
    on conflict do nothing;
  if found then
    update public.groups set member_count = member_count + 1 where id = v_gid;
    return query select true, ''::text;
  else
    return query select true, 'Artıq üzvsən'::text;
  end if;
end $$;

create or replace function api.fn_leave_group(
  p_group_id text
) returns table(ok boolean, error text)
language plpgsql security definer set search_path = public, api, extensions
as $$
declare v_uid uuid := auth.uid();
begin
  if v_uid is null then return; end if;
  delete from public.group_members
    where group_id = p_group_id and profile_id = v_uid;
  if found then
    update public.groups set member_count = greatest(member_count - 1, 0)
      where id = p_group_id;
    return query select true, ''::text;
  else
    return query select false, 'Üzv deyilsən'::text;
  end if;
end $$;

-- fn_send_message: GROUP qolu əlavə olunmuş YENİ versiya. KÖHNƏ 4-parametrli
-- imza (0019-da api sxeminə köçürülüb) DROP edilir — yalnızca yeni imza
-- qalır (0017 overload qaydası). p_group_id default null → EVENT/PERSONAL
-- çağırışları (köhnə klientlər də) fasiləsiz işləyir.
drop function if exists api.fn_send_message(text, text, text, uuid);
drop function if exists api.fn_send_message(text, text, uuid, text);
create or replace function api.fn_send_message(
  p_kind text, p_body text,
  p_event_id text default null,
  p_recipient_id uuid default null,
  p_group_id text default null
) returns table(ok boolean, error text, message_id text)
language plpgsql security definer set search_path = public, api, extensions
as $$
declare
  v_uid uuid := auth.uid();
  v_msg text := btrim(coalesce(p_body, ''));
  v_id text;
begin
  if v_uid is null then
    return query select false, 'Giriş tələb olunur'::text, null::text;
    return;
  end if;
  if char_length(v_msg) not between 1 and 2000 then
    return query select false, 'Mesaj 1-2000 simvol olmalıdır'::text, null::text;
    return;
  end if;
  -- rate limit (0002 ilə eyni: saatda 20 mesaj, hamısı üçün vahid)
  if exists (
    select 1 from public.rate_limit_buckets
    where bucket_key = 'msg:' || v_uid::text
      and window_end > now()
      and hit_count >= 20
  ) then
    return query select false, 'Çox tez yazırsan — bir az gözlə'::text, null::text;
    return;
  end if;
  insert into public.rate_limit_buckets (bucket_key, window_start, window_end, hit_count)
    values ('msg:' || v_uid::text, now(), now() + interval '1 hour', 0)
    on conflict (bucket_key) do update
      set hit_count = case
        when public.rate_limit_buckets.window_end < now() then 0
        else public.rate_limit_buckets.hit_count end,
        window_start = case
        when public.rate_limit_buckets.window_end < now() then now()
        else public.rate_limit_buckets.window_start end,
        window_end = case
        when public.rate_limit_buckets.window_end < now() then now() + interval '1 hour'
        else public.rate_limit_buckets.window_end end;
  update public.rate_limit_buckets set hit_count = hit_count + 1,
    updated_at = now()
    where bucket_key = 'msg:' || v_uid::text;
  -- 60 s spam yoxlaması (eyni mətn)
  if exists (
    select 1 from public.messages
    where sender_id = v_uid and body = v_msg and created_at > now() - interval '60 seconds'
  ) then
    return query select false, 'Eyni mesajı təkrar göndərmə'::text, null::text;
    return;
  end if;

  if p_kind = 'EVENT' then
    if not exists (
      select 1 from public.event_participants ep
      where ep.event_id = p_event_id and ep.profile_id = v_uid and ep.status = 'JOINED'
    ) then
      return query select false, 'Bu tədbirin iştirakçısı deyilsən'::text, null::text;
      return;
    end if;
  elsif p_kind = 'PERSONAL' then
    if p_recipient_id is null or p_recipient_id = v_uid then
      return query select false, 'Alıcı yanlışdır'::text, null::text;
      return;
    end if;
    if exists (
      select 1 from public.blocks
      where (blocker_id = p_recipient_id and blocked_id = v_uid)
         or (blocker_id = v_uid and blocked_id = p_recipient_id)
    ) then
      return query select false, 'Bu istifadəçiyə mesaj yazıla bilməz'::text, null::text;
      return;
    end if;
    insert into public.messages (id, kind, event_id, recipient_id, sender_id, body)
      values (public.ulid(), 'PERSONAL', null, p_recipient_id, v_uid, v_msg)
      returning id into v_id;
    insert into public.notifications (id, notif_type, profile_id, title, body)
      values (public.ulid(), 'MESSAGE', p_recipient_id, 'Yeni mesaj',
        left(v_msg, 120));
    return query select true, ''::text, v_id;
  elsif p_kind = 'GROUP' then
    if not exists (
      select 1 from public.group_members gm
      where gm.group_id = p_group_id and gm.profile_id = v_uid
    ) then
      return query select false, 'Bu qrupun üzvü deyilsən'::text, null::text;
      return;
    end if;
    insert into public.messages (id, kind, group_id, sender_id, body)
      values (public.ulid(), 'GROUP', p_group_id, v_uid, v_msg)
      returning id into v_id;
    return query select true, ''::text, v_id;
  else
    return query select false, 'Naməlum mesaj növü'::text, null::text;
    return;
  end if;

  -- EVENT qolu (0002-dəki məntiq): iştirakçi yoxlaması yuxarıda keçildi
  if p_kind = 'EVENT' then
    insert into public.messages (id, kind, event_id, sender_id, body)
      values (public.ulid(), 'EVENT', p_event_id, v_uid, v_msg)
      returning id into v_id;
    return query select true, ''::text, v_id;
  end if;
end $$;

-- ── D-196: axtarış RPC-ləri ───────────────────────────────────────────────
-- İstifadəçi axtarışı: username prefiks + ad/soyad ilike; özünü və blokları
-- xaric edir (məxfilik: map_visibility=OFF olanlar yalnız adla tapılmır).
create or replace function api.fn_search_users(
  p_query text
) returns table(person_id uuid, username text, display_name text, city text, photo_count int)
language sql stable security definer set search_path = public, api, extensions
as $$
  select p.id, coalesce(p.username, ''), (p.first_name || ' ' || coalesce(p.last_name, ''))::text,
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
  limit 15;
$$;

-- Qrup axtarışı: username prefiks + ad ilike; üzv olma statusu birlikdə.
create or replace function api.fn_search_groups(
  p_query text
) returns table(group_id text, username text, name text, member_count int, is_member boolean)
language sql stable security definer set search_path = public, api, extensions
as $$
  select g.id, g.username, g.name, g.member_count,
         exists (
           select 1 from public.group_members gm
           where gm.group_id = g.id and gm.profile_id = auth.uid()
         )
  from public.groups g
  where lower(btrim(coalesce(p_query, ''))) = ''
    or g.username like lower(btrim(p_query)) || '%'
    or g.name ilike '%' || btrim(p_query) || '%'
  order by
    (case when g.username like lower(btrim(p_query)) || '%' then 0 else 1 end),
    g.member_count desc
  limit 15;
$$;

grant execute on function api.fn_create_group(text, text, text, text) to authenticated;
grant execute on function api.fn_join_group(text) to authenticated;
grant execute on function api.fn_leave_group(text) to authenticated;
grant execute on function api.fn_send_message(text, text, text, uuid, text) to authenticated;
grant execute on function api.fn_search_users(text) to authenticated;
grant execute on function api.fn_search_groups(text) to authenticated;
revoke execute on function api.fn_create_group(text, text, text, text) from anon, public;
revoke execute on function api.fn_join_group(text) from anon, public;
revoke execute on function api.fn_leave_group(text) from anon, public;
revoke execute on function api.fn_send_message(text, text, text, uuid, text) from anon, public;
revoke execute on function api.fn_search_users(text) from anon, public;
revoke execute on function api.fn_search_groups(text) from anon, public;

-- ── D-196: fn_save_profile + p_username (CARI BODY DƏQİQ NÜSXƏLƏNİR —
-- 0015-in coalesce + D-184 üçvəziyyətli clearing + D-187 cover semantikası;
-- ƏLAVƏ: yalnız p_username parametri və avto-generasiya. Parametrlər
-- GƏLMƏDİKDƏ default NULL → köhnə klientlər fasiləsiz işləyir) ─────────────
-- KÖHNƏ imza (0019-da api-ya köçürülüb) DROP — overload yaranmasın:
drop function if exists api.fn_save_profile(text, text, date, text, text, int, text, text, text, text, jsonb, jsonb, jsonb, jsonb, text, text, boolean, boolean, jsonb, text);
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
        -- D-184: üçvəziyyətli clearing — '' → NULL yaz (seçim geri alınıb);
        -- NULL → toxunma. trim: yalnız boşluq göndərilsə də təmizlə.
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
        -- onboarded yalnız İRƏLİYİR (true) — heç vaxt geri düşmür
        onboarded     = onboarded or coalesce(p_onboarded, false),
        profile_completed = profile_completed or coalesce(p_profile_completed, false),
        -- D-187: cover — eyni üçvəziyyətli clearing (boş → NULL)
        cover_image_key = case
                            when p_cover_image_key is null then cover_image_key
                            when btrim(p_cover_image_key) = '' then null
                            else btrim(p_cover_image_key)
                        end,
        -- D-196: username — yalnız istifadəçi açıq TƏYİN edəndə yazılır
        username      = coalesce(v_username, username),
        updated_at    = now()
    where id = me;

    -- Maraqlar — atomik əvəzetmə (p_interests null-dursa toxunmur)
    if p_interests is not null then
        delete from public.user_interests where profile_id = me;
        insert into public.user_interests (profile_id, category_slug)
        select me, slug
        from jsonb_array_elements_text(p_interests) as t(slug)
        on conflict do nothing;
    end if;

    -- D-196: AVTO-GENERASİYA — username hələ yoxdursa ad.soyaddan törət
    -- (Azərbaycan transliterasiyası: ə→e, ö→o, ü→u, ç→c, ş→s, ğ→g, ı→i);
    -- məşğul olsa seriya nömrəsi artır (ali.mammadli2, ...3).
    -- ADLAR CƏDVƏLDƏN oxunur (p_first_name NULL ola bilər — bare `first_name`
    -- plpgsql-də sütun istinadına düşüb "column does not exist" verirdi).
    if not exists (select 1 from public.profiles where id = me and username is not null) then
        select first_name, last_name into v_fn, v_ln
          from public.profiles where id = me;
        v_base := coalesce(v_fn, '') || '.' || coalesce(v_ln, '');
        v_base := btrim(lower(regexp_replace(translate(
            v_base,
            'ƏəÖöÜüÇçŞşĞğ',
            'eeoouuccssgg'), '[^a-z0-9.]', '', 'g')), '.');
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
