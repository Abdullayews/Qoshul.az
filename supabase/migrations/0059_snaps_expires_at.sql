-- ══════════════════════════════════════════════════════════════════════
-- 0059_snaps_expires_at.sql — snaps_send expires_at doldurulması (Loop 85)
--
-- Canlı xəttin ship_shak_snaps.expires_at NOT NULL, DEFAULTSUZdur;
-- snaps_send onu yazmırdı → 23502 → Şip-Şak paylaşımı app-də ÖLÜ.
-- Snap semantikası: 24 saat (Təcili/Snap modeli).
--
-- İDEMPOTENTDİR.
-- ══════════════════════════════════════════════════════════════════════

create or replace function public.snaps_send(p_media_url text, p_caption text, p_linked_event_id text, p_linked_venue_id text, p_allowed_viewer_ids uuid[])
returns text
language plpgsql
security definer
set search_path to 'public', 'api', 'extensions'
as $function$
declare me uuid := auth.uid(); v_id uuid; v_name text; v_avatar text;
begin
    if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
    if coalesce(p_media_url, '') !~ '^https?://' then
        raise exception 'INVALID_INPUT: media_url https olmalıdır';
    end if;
    if array_length(coalesce(p_allowed_viewer_ids, '{}'), 1) is null then
        raise exception 'INVALID_INPUT: auditoriya boş ola bilməz';
    end if;
    select (first_name || ' ' || last_name),
           coalesce(photo_urls, '[]'::jsonb) -> 0 ->> 0
      into v_name, v_avatar
      from public.profiles where id = me;
    insert into public.ship_shak_snaps
        (sender_id, sender_name, sender_avatar, media_url, caption,
         linked_event_id, linked_venue_id, allowed_viewer_ids, expires_at)
    values (me, coalesce(v_name, ''), coalesce(v_avatar, ''),
            p_media_url, left(btrim(coalesce(p_caption, '')), 80),
            p_linked_event_id, p_linked_venue_id, p_allowed_viewer_ids,
            now() + interval '24 hours')
    returning id into v_id;
    -- +15 Qoshul Coin (günün ilk paylaşımı; təkrar = ikinci mükafat YOX)
    perform public.award_xp(me,
        'ship-shak-' || to_char(now(), 'YYYY-MM-DD'), 15,
        'Şip-Şak paylaşımı (günün ilki)');
    return v_id::text;
end $function$;

insert into _qoshul_migrations (filename, applied_at)
select '0059_snaps_expires_at.sql', now()
where not exists (select 1 from _qoshul_migrations where filename = '0059_snaps_expires_at.sql');
