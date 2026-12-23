-- ══════════════════════════════════════════════════════════════════
-- Qoshul.az — GÖRÜNÜŞLƏR — app-in birbaşa oxu kontraktı (2026-11-29, sıfırdan yenidənqurma)
-- Qaydalar: hər şey `public` sxemində; hər cədvəldə PK + RLS;
-- FK-lar auth.users (Supabase) + daxili cədvəllərə.
-- ══════════════════════════════════════════════════════════════════
CREATE VIEW public.profile_cards WITH (security_invoker='true') AS
 SELECT id,
    first_name,
    last_name,
    city,
    status,
    university,
    work_field,
    languages,
    goals,
    personality,
    availability,
    group_size,
    budget,
    bio,
    photo_count,
    map_visibility,
    show_distance,
    xp,
    role,
    onboarded,
    created_at,
    cover_image_key,
        CASE
            WHEN ((map_visibility = 'OFF'::text) OR (last_location IS NULL)) THEN NULL::numeric
            ELSE round((extensions.st_y((last_location)::extensions.geometry))::numeric, 2)
        END AS map_lat,
        CASE
            WHEN ((map_visibility = 'OFF'::text) OR (last_location IS NULL)) THEN NULL::numeric
            ELSE round((extensions.st_x((last_location)::extensions.geometry))::numeric, 2)
        END AS map_lng
   FROM public.profiles p;
CREATE VIEW public.venue_reviews_public WITH (security_invoker='true') AS
 SELECT vr.id,
    vr.venue_id,
    vr.stars,
    vr.status,
    vr.created_at,
    ((p.first_name || ' '::text) || COALESCE(p.last_name, ''::text)) AS author_name,
    vr.text AS body
   FROM (public.venue_reviews vr
     JOIN public.profiles p ON ((p.id = vr.author_id)))
  WHERE ((vr.status = 'APPROVED'::text) OR (vr.author_id = auth.uid()));
GRANT SELECT ON ALL TABLES IN SCHEMA public TO authenticated;
-- (görünüşlər daxil — security_invoker, RLS tabelərdən keçir)
