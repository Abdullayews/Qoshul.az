-- ══════════════════════════════════════════════════════════════════
-- Qoshul.az — STORAGE — bucket-lər + siyasətlər + fn_set_photo_count (2026-11-29, sıfırdan yenidənqurma)
-- Qaydalar: hər şey `public` sxemində; hər cədvəldə PK + RLS;
-- FK-lar auth.users (Supabase) + daxili cədvəllərə.
-- ══════════════════════════════════════════════════════════════════
-- QAYDA: bu fayl storage-api konteyneri işə düşüb storage sxemini
-- yaratdıqdan SONRA tətbiq olunur (serverdə deploy skripti baxır).

-- Bucket-lər: avatars (şəxsi qovluq, public oxunuş) + covers
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('avatars', 'avatars', true, 5242880,
        ARRAY['image/jpeg', 'image/png', 'image/webp'])
ON CONFLICT (id) DO UPDATE SET public = true, file_size_limit = 5242880;

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('covers', 'covers', true, 10485760,
        ARRAY['image/jpeg', 'image/png', 'image/webp'])
ON CONFLICT (id) DO UPDATE SET public = true, file_size_limit = 10485760;

-- Yükləmə: yalnız ÖZ qovluğuna ({uid}/...), yalnız authenticated
CREATE POLICY avatars_insert_own ON storage.objects FOR INSERT TO authenticated
WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY avatars_select_own ON storage.objects FOR SELECT TO authenticated
USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY avatars_update_own ON storage.objects FOR UPDATE TO authenticated
USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text)
WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY avatars_delete_own ON storage.objects FOR DELETE TO authenticated
USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY covers_insert_own ON storage.objects FOR INSERT TO authenticated
WITH CHECK (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY covers_update_own ON storage.objects FOR UPDATE TO authenticated
USING (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text)
WITH CHECK (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE OR REPLACE FUNCTION public.fn_set_photo_count() RETURNS integer
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public', 'api', 'extensions'
    AS $$
declare
  me uuid := auth.uid(); n integer;
begin
  if me is null then raise exception 'NOT_AUTHENTICATED'; end if;
  select count(*) into n
    from storage.objects
   where bucket_id = 'avatars'
     and (storage.foldername(name))[1] = me::text;
  update public.profiles set photo_count = least(n, 6) where id = me;
  return least(n, 6);
end;
$$;
REVOKE ALL ON FUNCTION public.fn_set_photo_count() FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.fn_set_photo_count() TO service_role;
GRANT EXECUTE ON FUNCTION public.fn_set_photo_count() TO authenticated;
