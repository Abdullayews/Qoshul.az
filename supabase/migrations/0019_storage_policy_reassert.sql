-- ════════════════════════════════════════════════════════════════════════
-- Qoshul.az — 0019: STORAGE SİYASƏTLƏRİNİN YENİDƏN TƏSDİQİ (idempotent)
-- (Loop 37, sahib direktivi 2026-12-05 — direktiv 2.2: „Cover şəkli
--  yüklənərken baş verən storage upload HTTP 403 (AccessDenied) xətası
--  düzəldilsin. Verilənlər bazasındakı RLS (Row-Level Security) siyasəti
--  və icazələr istifadəçinin öz şəklini yükləyə bilməsi üçün yenidən
--  tənzimlənsin“)
--
-- Məqsəd: avatars/covers bucket-ləri üzrə ÖZ-QOVLUQ RLS siyasətlərinin
-- (0006) MÖVCUD VƏ DÜZGÜN halını SERT və İDEMPOTENT şəkildə bərpa etmək.
-- Müşahidə olunan 403 hallarının server tərəfli səbəblərini (siyasətin
-- itması / əl ilə dəyişdirilməsi / miqrasiya zəncirində kənar qalıq)
-- bu fayl tam bağlayır:
--   * DROP POLICY IF EXISTS + CREATE POLICY — köhnə/kənar siyasət adı
--     qalıqlarının üstünə yazır (ON CONFLICT edilmir, dəqiq yenidən-qurur);
--   * bucket xüsusiyyətləri ON CONFLICT DO UPDATE ilə yenidən təsdiqlənir
--     (public oxunuş + ölçü/mime limitləri);
--   * covers üçün ÇATMAYAN select/delete öz-qovluq siyasətləri ƏLAVƏ
--     olunur (0006-da yalnız insert/update idi — silinən cover-ə ləğv
--     axınında ehtiyac yaranır).
--
-- Müştəri tərəfi zənciri onsuz da sağlamdır: upload yolu
-- avatars/{uid}/… və covers/{uid}/… (RLS foldername = auth.uid qapısı),
-- Bearer sessiya JWT + x-upsert — bu fayldan ƏVVƏL də dəyişməyib.
-- ════════════════════════════════════════════════════════════════════════
BEGIN;

-- — bucket parametrlərinin yenidən təsdiqi (public oxunuş + limitlər) —
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('avatars', 'avatars', true, 5242880,
        ARRAY['image/jpeg', 'image/png', 'image/webp'])
ON CONFLICT (id) DO UPDATE SET public = true, file_size_limit = 5242880;

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES ('covers', 'covers', true, 10485760,
        ARRAY['image/jpeg', 'image/png', 'image/webp'])
ON CONFLICT (id) DO UPDATE SET public = true, file_size_limit = 10485760;

-- — avatars: öz-qovluq siyasətləri (yenidən-quruluş) —
DROP POLICY IF EXISTS avatars_insert_own ON storage.objects;
CREATE POLICY avatars_insert_own ON storage.objects FOR INSERT TO authenticated
WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);

DROP POLICY IF EXISTS avatars_select_own ON storage.objects;
CREATE POLICY avatars_select_own ON storage.objects FOR SELECT TO authenticated
USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);

DROP POLICY IF EXISTS avatars_update_own ON storage.objects;
CREATE POLICY avatars_update_own ON storage.objects FOR UPDATE TO authenticated
USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text)
WITH CHECK (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);

DROP POLICY IF EXISTS avatars_delete_own ON storage.objects;
CREATE POLICY avatars_delete_own ON storage.objects FOR DELETE TO authenticated
USING (bucket_id = 'avatars' AND (storage.foldername(name))[1] = auth.uid()::text);

-- — covers: öz-qovluq siyasətləri (yenidən-quruluş + select/delete ƏLAVƏ) —
DROP POLICY IF EXISTS covers_insert_own ON storage.objects;
CREATE POLICY covers_insert_own ON storage.objects FOR INSERT TO authenticated
WITH CHECK (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text);

DROP POLICY IF EXISTS covers_select_own ON storage.objects;
CREATE POLICY covers_select_own ON storage.objects FOR SELECT TO authenticated
USING (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text);

DROP POLICY IF EXISTS covers_update_own ON storage.objects;
CREATE POLICY covers_update_own ON storage.objects FOR UPDATE TO authenticated
USING (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text)
WITH CHECK (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text);

DROP POLICY IF EXISTS covers_delete_own ON storage.objects;
CREATE POLICY covers_delete_own ON storage.objects FOR DELETE TO authenticated
USING (bucket_id = 'covers' AND (storage.foldername(name))[1] = auth.uid()::text);

COMMIT;
