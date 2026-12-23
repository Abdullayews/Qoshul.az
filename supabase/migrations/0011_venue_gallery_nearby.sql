-- 0011_venue_gallery_nearby.sql — D-205/D-206 (Loop 16, sahib direktivi 2026-12-01)
--
-- Sahib direktivi:
--   1) „Tərəfdaş məkanların profillərində xüsusi qalereya yaradın —
--      atmosferi və keçirdikləri tədbirlərin şəkillərini nümayiş etdirmək üçün"
--      → venues.photo_urls jsonb (Storage URL-ləri və ya brend asset açarları).
--   2) „Tədbir yaratma → Məkan və ünvan sahəsi: istifadəçinin cari mövqeyinə
--      ən yaxın və tədbirin kateqoriyasına uyğun tərəfdaş məkanların siyahısı"
--      → venues_nearby RPC (PostGIS ST_Distance + categories.group_title genişlənməsi:
--      „Futbol" → qrup „İdman" → venue kateqoriyası „İdman").
--
-- Model: 0010_people_media.sql (SECURITY DEFINER + hostile-input qoruması).

BEGIN;

-- ── 1) Məkan qalereyası ─────────────────────────────────────────────
ALTER TABLE public.venues
    ADD COLUMN IF NOT EXISTS photo_urls jsonb NOT NULL DEFAULT '[]'::jsonb;

COMMENT ON COLUMN public.venues.photo_urls IS
    'Məkan qalereyası (atmosfer/tədbir fotoları): Storage URL-ləri və ya brend asset açarları; APK VenueDetailScreen göstərir';

-- Mövcud məkanlar üçün ilkin doldurma: öz brend şəkli (asset açarı).
-- Real fotolar venue idarəçiliyi tərəfindən Storage URL kimi əlavə olunacaq.
UPDATE public.venues
SET photo_urls = jsonb_build_array(image)
WHERE photo_urls = '[]'::jsonb;

-- ── 2) venue_category_groups — venue kateqoriyası → tədbir kateqoriya qrupu ──
-- Venue kateqoriyaları (Restoran/Kafe/Piknik...) categories cədvəlinin
-- titulları DEYİL — ayrıca əlaqə xəritəsi. Sahib yeni venue kateqoriyası
-- əlavə edəndə burada bir sütun yazır (free-text, FK yoxdur).
CREATE TABLE IF NOT EXISTS public.venue_category_groups (
    venue_category text PRIMARY KEY,
    group_title text NOT NULL
);

-- RLS (0002_rls.sql patterni): oxu authenticated, yazı yalnız service_role.
ALTER TABLE public.venue_category_groups ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS venue_category_groups_select ON public.venue_category_groups;
CREATE POLICY venue_category_groups_select ON public.venue_category_groups
    FOR SELECT TO authenticated USING (true);

INSERT INTO public.venue_category_groups (venue_category, group_title) VALUES
    ('Qəhvə', 'Yemək və içki'),
    ('Kafe', 'Yemək və içki'),
    ('Restoran', 'Yemək və içki'),
    ('Bar', 'Yemək və içki'),
    ('Şirniyyat', 'Yemək və içki'),
    ('İdman', 'İdman'),
    ('Fitnes', 'İdman'),
    ('Piknik', 'Təbiət'),
    ('Texnologiya', 'Texnologiya'),
    ('Mədəniyyət', 'Mədəniyyət'),
    ('Musiqi', 'Musiqi'),
    ('Oyunlar', 'Oyunlar'),
    ('İncəsənət', 'İncəsənət'),
    ('Təhsil', 'Təhsil'),
    ('Könüllülük', 'Könüllülük'),
    ('Səyahət', 'Səyahət və digər')
ON CONFLICT (venue_category) DO NOTHING;

-- ── 3) venues_nearby — ən yaxın məkanlar (+ məsafə + kateqoriya genişlənməsi) ──
CREATE OR REPLACE FUNCTION public.venues_nearby(
    p_lat double precision DEFAULT NULL,
    p_lng double precision DEFAULT NULL,
    p_category text DEFAULT NULL,
    p_limit integer DEFAULT 20
) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER
SET search_path TO 'public', 'api', 'extensions'
AS $$
DECLARE
    res jsonb;
BEGIN
    SELECT coalesce(jsonb_agg(to_jsonb(t) ORDER BY t.ord NULLS LAST, t.rating DESC), '[]'::jsonb)
    INTO res
    FROM (
        SELECT v.id, v.name, v.category, v.address, v.city, v.deal, v.image,
               v.image_url, v.price_range, v.rating, v.reviews_count,
               v.open_from, v.open_to, v.discount_percent, v.photo_urls,
               CASE WHEN p_lat IS NOT NULL AND p_lng IS NOT NULL
                    THEN round(st_distance(v.location,
                        st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography))::bigint
               END AS distance_m,
               CASE WHEN p_lat IS NOT NULL AND p_lng IS NOT NULL
                    THEN st_y(v.location::geometry)
               END AS lat,
               CASE WHEN p_lat IS NOT NULL AND p_lng IS NOT NULL
                    THEN st_x(v.location::geometry)
               END AS lng,
               CASE WHEN p_lat IS NOT NULL AND p_lng IS NOT NULL
                    THEN st_distance(v.location,
                        st_setsrid(st_makepoint(p_lng, p_lat), 4326)::geography)
               END AS ord
        FROM public.venues v
        WHERE (p_category IS NULL
               OR p_category = ''
               OR v.category = p_category
               OR v.category IN (
                   SELECT t.group_title
                   FROM public.venue_category_groups t
                   WHERE t.venue_category = p_category
                   UNION
                   SELECT t.venue_category
                   FROM public.venue_category_groups t
                   WHERE t.group_title = coalesce(
                       (SELECT g.group_title FROM public.categories g
                        WHERE g.title = p_category LIMIT 1),
                       (SELECT vg.group_title FROM public.venue_category_groups vg
                        WHERE vg.venue_category = p_category LIMIT 1))
               ))
        ORDER BY ord NULLS LAST, v.rating DESC
        LIMIT least(greatest(coalesce(p_limit, 20), 1), 50)
    ) t;
    RETURN res;
END;
$$;

REVOKE ALL ON FUNCTION public.venues_nearby(double precision, double precision, text, integer)
    FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.venues_nearby(double precision, double precision, text, integer)
    TO authenticated;

COMMIT;

NOTIFY pgrst, 'reload schema';
