-- 0049 — taxonomy() RLS düzəlişi (v0.108 deploy tapıntısı)
--
-- PROBLEM (2026-12-12, canlı istehsalat): 0048 taxonomy() funksiyasını
-- LANGUAGE sql STABLE yaratdı, amma SECURITY DEFINER DEYİL. Funksiya
-- çağıran rolun (authenticated) icazəsi ilə işləyir; ref_* cədvəllərdə
-- isə RLS ENABLE-dır və POLICY YOXDUR → authenticated üçün 0 sətir →
-- taxonomy() hər zaman {"cities":[],...} qaytarırdı.
--
-- NİYƏ lokal testlər keçdi: lokal psql superuser (postgres) kimi işləyir,
-- superuser RLS-i bypass edir — klasik RLS test tələsi.
--
-- DÜZƏLİŞ: taxonomy() read-only (yalnız ref_* SELECT) və arqumentsizdir —
-- SECURITY DEFINER etmək təhlükəsizdir: funksiya postgres sahibliyində
-- icra olunur, RLS-i bypass edir, yalnız ictimai sorğu siyahılarını
-- qaytarır. EXECUTE yalnız authenticated + service_role üçündür (0048-də).
--
-- İDEMPOTENTDİR — təkrar tətbiq xətasız keçir.

ALTER FUNCTION public.taxonomy() SECURITY DEFINER;

-- Təsdiq (psql-də): SELECT jsonb_array_length((public.taxonomy() -> 'cities')) AS cities;
-- gözlənilən: 79
