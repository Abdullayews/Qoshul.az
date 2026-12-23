-- ════════════════════════════════════════════════════════════════════════
-- 0043_chat_history_keyset_restore.sql — ÇAT MÜQAVİLƏ BƏRPASI
--
-- CANLI SÜRÜŞMƏ BUG-I (V3 Faza 2 auditində tapıldı, 2026-12-11):
--   App (ChatBackend.history) `chat_history` çağırır p_before + p_limit
--   ilə (könə səhifələmə — keyset, `m.id < p_before`); canlı DB-də isə
--   YALNIZ 1-arqumentli `chat_history(p_conversation_id uuid)` var idi
--   → PostgREST PGRST202 (uyğun overload yoxdur) → `runCatching` boş
--   siyahı qaytarırdı → KÖHNƏ MESAJLAR HEÇ VAXT YÜKLƏNMİRDİ („funksiya
--   işləmir“ sinfi — səssiz uğursuzluq).
--
--   Miqrasiyalar 0015/0020/0030 həmişə 3-arqumentli təyin edib; canlı
--   serverdə köhnə 1-arqumentli versiya qalmışdı. BU MİQRASİYA kanonik
--   0030 kontraktını bərpa edir (app = mənbə; docs/V3_DOMAIN_SPEC.md §8).
--
--   Domen: keyset cursor (id DESC), „mənim üçün təmizlənmiş“ watermark
--   (cleared_before) hörmət olunur, silinmiş mesajlar gizlidir.
-- ════════════════════════════════════════════════════════════════════════

-- sürüşmüş 1-arqumentli overload-u təmizlə (müqavilə qeyri-müəyyənliyi YOX)
DROP FUNCTION IF EXISTS public.chat_history(uuid);

CREATE OR REPLACE FUNCTION public.chat_history(
  p_conversation_id uuid,
  p_before bigint,
  p_limit integer
)
RETURNS jsonb
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path TO 'public', 'api', 'extensions'
AS $function$
declare
  me uuid := auth.uid();
  v_limit int := least(greatest(coalesce(p_limit, 50), 1), 100);
  v_cleared bigint;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;

  select cleared_before into v_cleared
    from public.conversation_participants
    where conversation_id = p_conversation_id and profile_id = me;

  -- İştirakçı deyilsəm bu söhbəti GÖRƏ BİLMƏM (RLS pariteti)
  if v_cleared is null then raise exception 'FORBIDDEN'; end if;

  return coalesce((
    select jsonb_agg(t)
    from (
      select
        m.id,
        m.sender_id::text as sender_id,
        coalesce(
          nullif(trim(concat_ws(' ', p.first_name, p.last_name)), ''),
          'İstifadəçi'
        ) as sender_name,
        m.body,
        (m.sender_id = me) as mine,
        m.created_at
      from public.chat_messages m
      left join public.profiles p on p.id = m.sender_id
      where m.conversation_id = p_conversation_id
        and m.deleted_at is null
        and m.id > v_cleared
        and (p_before is null or m.id < p_before)
      order by m.id desc
      limit v_limit
    ) t
  ), '[]'::jsonb);
end;
$function$;

REVOKE ALL ON FUNCTION public.chat_history(uuid, bigint, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.chat_history(uuid, bigint, integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.chat_history(uuid, bigint, integer) TO service_role;
