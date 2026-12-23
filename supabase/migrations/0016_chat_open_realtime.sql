-- ════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0016: ÇAT AÇILIŞI (chat_open) + REALTIME mesaj axını
-- (Loop 33, sahib direktivi 2026-12-04: „istifadəçi hər hansı bir şəxsin
--  profilinə və ya mesaj qutusuna daxil olmaq istədikdə tətbiqin çökməsi
--  xətasını dərhal aradan qaldır; mesajlaşma ekranının stabil açılmasını
--  və real-time işləməsini təmin et“)
--
-- 1) chat_open(p_kind, p_event_id, p_group_id, p_recipient_id):
--    giriş qapıları chat_send ilə EYNİDİR (DM: blok/alıcı; EVENT: iştirakçı
--    və ya təşkilatçı; GROUP: üzv), söhbəti tapır və ya YARADIR
--    (chat_ensure_conversation məntiqi) və REAL UUID qaytarır.
--    Köhnə axında klient „dm-{id}“ PLACEHOLDER-ını uuid gözləyən
--    chat_mark_read / chat_history-ə ötürürdü → PostgREST cast xətası →
--    „Hələ mesaj yoxdur“ + statik siyahıya atılma. Artıq açılış bir RPC
--    çağırışı ilə real conversation_id alır (Loop 31 çöküm diaqnozunun
--    əsas şübhəlisi bağlanır).
-- 2) supabase_realtime publikasiyasına chat_messages əlavə olunur →
--    klient postgres_changes(INSERT) abunəliyi ilə yeni mesajları
--    real-time qəbul edir (RLS: yalnız iştirakçı oxuya bilir).
-- ════════════════════════════════════════════════════════════════════════
BEGIN;

CREATE OR REPLACE FUNCTION public.chat_open(p_kind text, p_event_id text, p_group_id text, p_recipient_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_conv uuid;
  v_title text;
  v_other text := '';
begin
  if me is null then
    return jsonb_build_object('ok', false, 'error', 'Giriş tələb olunur');
  end if;

  if p_kind = 'PERSONAL' or p_kind = 'DM' then
    if p_recipient_id is null or p_recipient_id = me then
      return jsonb_build_object('ok', false, 'error', 'Alıcı yanlışdır');
    end if;
    if not exists (select 1 from public.profiles where id = p_recipient_id) then
      return jsonb_build_object('ok', false, 'error', 'İstifadəçi tapılmadı');
    end if;
    if exists (
      select 1 from public.blocks b
      where (b.blocker_id = me and b.blocked_id = p_recipient_id)
         or (b.blocker_id = p_recipient_id and b.blocked_id = me)
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu söhbət bağlanıb');
    end if;
    v_conv := public.chat_ensure_conversation('DM', null, null, p_recipient_id);
    select coalesce(nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''), 'İstifadəçi')
      into v_title from public.profiles p where p.id = p_recipient_id;
    v_other := p_recipient_id::text;
  elsif p_kind = 'EVENT' then
    if not exists (select 1 from public.events where id = p_event_id) then
      return jsonb_build_object('ok', false, 'error', 'Tədbir tapılmadı');
    end if;
    if not exists (
      select 1 from public.event_participants ep
      where ep.event_id = p_event_id and ep.profile_id = me and ep.status = 'JOINED'
    ) and not exists (
      select 1 from public.events e where e.id = p_event_id and e.host_profile_id = me
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu tədbirin iştirakçısı deyilsən');
    end if;
    v_conv := public.chat_ensure_conversation('EVENT', p_event_id, null, null);
    select coalesce(e.title, 'Tədbir söhbəti') into v_title
      from public.events e where e.id = p_event_id;
  elsif p_kind = 'GROUP' then
    if not exists (select 1 from public.groups where id = p_group_id) then
      return jsonb_build_object('ok', false, 'error', 'Qrup tapılmadı');
    end if;
    if not exists (
      select 1 from public.group_members gm
      where gm.group_id = p_group_id and gm.profile_id = me
    ) then
      return jsonb_build_object('ok', false, 'error', 'Bu qrupun üzvü deyilsən');
    end if;
    v_conv := public.chat_ensure_conversation('GROUP', null, p_group_id, null);
    select coalesce(g.name, 'Qrup söhbəti') into v_title
      from public.groups g where g.id = p_group_id;
  else
    return jsonb_build_object('ok', false, 'error', 'Söhbət növü yanlışdır');
  end if;

  return jsonb_build_object(
    'ok', true,
    'error', '',
    'conversation_id', coalesce(v_conv::text, ''),
    'title', coalesce(v_title, 'Söhbət'),
    'other_id', v_other
  );
end;
$function$;
REVOKE ALL ON FUNCTION public.chat_open(text, text, text, uuid) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_open(text, text, text, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_open(text, text, text, uuid) TO service_role;

-- ── REALTIME: chat_messages → supabase_realtime publikasiyası ──
-- (yalnız bir dəfə əlavə olunur; publikasiya yoxdursa səssiz keçilir)
DO $$
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM pg_publication_tables
    WHERE pubname = 'supabase_realtime'
      AND schemaname = 'public'
      AND tablename = 'chat_messages'
  ) THEN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.chat_messages;
  END IF;
EXCEPTION WHEN OTHERS THEN
  RAISE NOTICE 'supabase_realtime publikasiyası hazır deyil: %', SQLERRM;
END $$;

COMMIT;

NOTIFY pgrst, 'reload schema';
