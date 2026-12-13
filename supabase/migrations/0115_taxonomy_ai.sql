-- ═══════════════════════════════════════════════════════════════════
-- 0115_taxonomy_ai.sql — v0.111: taksonomiya serverdə (0048+0049 port)
-- + Qoşa AI söhbət yaddaşı (0047 port).
--
-- v0.108-v0.110 xəttindən v0.111 birləşdirməsinə daşındı; vahid
-- zəncirə uyğunlaşdırıldı: RLS aktiv, taxonomy() SECURITY DEFINER
-- (0049 canlı dərs), seed idempotent.
-- ═══════════════════════════════════════════════════════════════════

create table if not exists public.ref_cities (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE,
    district text NOT NULL DEFAULT '',
    lat double precision NOT NULL,
    lng double precision NOT NULL);

alter table public.ref_cities enable row level security;

create table if not exists public.ref_universities (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_universities enable row level security;

create table if not exists public.ref_schools (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_schools enable row level security;

create table if not exists public.ref_work_fields (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_work_fields enable row level security;

create table if not exists public.ref_languages (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_languages enable row level security;

create table if not exists public.ref_language_levels (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_language_levels enable row level security;

create table if not exists public.ref_goals (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_goals enable row level security;

create table if not exists public.ref_group_sizes (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_group_sizes enable row level security;

create table if not exists public.ref_budgets (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_budgets enable row level security;

create table if not exists public.ref_statuses (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL UNIQUE);

alter table public.ref_statuses enable row level security;

create table if not exists public.ref_availability (id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    day text NOT NULL,
    slot text NOT NULL,
    label text NOT NULL UNIQUE,
    UNIQUE (day, slot));

alter table public.ref_availability enable row level security;

revoke all on public.ref_cities, public.ref_universities, public.ref_schools,
  public.ref_work_fields, public.ref_languages, public.ref_language_levels,
  public.ref_goals, public.ref_group_sizes, public.ref_budgets,
  public.ref_statuses, public.ref_availability
from anon;
grant select on public.ref_cities, public.ref_universities, public.ref_schools,
  public.ref_work_fields, public.ref_languages, public.ref_language_levels,
  public.ref_goals, public.ref_group_sizes, public.ref_budgets,
  public.ref_statuses, public.ref_availability
to authenticated;

-- ── Taksonomiya seed (mənbə: 0048; Taxonomy.kt = offline fallback) ──

INSERT INTO public.ref_cities (name, district, lat, lng) VALUES
    ('Ağcabədi', 'Qarabağ', 40.0528, 47.4589),
    ('Ağdam', 'Qarabağ', 39.9906, 46.9231),
    ('Ağdaş', 'Mərkəzi Aran', 40.6333, 47.4656),
    ('Ağdərə', 'Qarabağ', 40.2131, 46.9722),
    ('Ağstafa', 'Qazax-Tovuz', 41.1167, 45.4486),
    ('Ağsu', 'Dağlıq Şirvan', 40.5667, 48.4000),
    ('Astara', 'Lənkəran-Astara', 38.4558, 48.8725),
    ('Babək', 'Naxçıvan MR', 39.1278, 45.4247),
    ('Bakı', 'Bakı', 40.4093, 49.8671),
    ('Balakən', 'Şəki-Zaqatala', 41.7342, 46.4008),
    ('Beyləqan', 'Mil-Muğan', 39.7692, 47.6311),
    ('Bərdə', 'Qarabağ', 40.3775, 47.1272),
    ('Biləsuvar', 'Şirvan-Salyan', 39.4533, 48.5489),
    ('Cəbrayıl', 'Şərqi Zəngəzur', 39.3988, 47.0273),
    ('Cəlilabad', 'Lənkəran-Astara', 39.2158, 48.4983),
    ('Culfa', 'Naxçıvan MR', 38.9533, 45.6308),
    ('Daşkəsən', 'Gəncə-Daşkəsən', 40.5867, 46.0869),
    ('Dəliməmmədli', 'Gəncə-Daşkəsən', 40.6372, 46.7433),
    ('Füzuli', 'Qarabağ', 39.6008, 47.1450),
    ('Gədəbəy', 'Qazax-Tovuz', 40.5656, 45.8019),
    ('Gəncə', 'Gəncə-Daşkəsən', 40.6828, 46.3606),
    ('Goranboy', 'Gəncə-Daşkəsən', 40.6011, 46.7944),
    ('Göyçay', 'Mərkəzi Aran', 40.6531, 47.7406),
    ('Göygöl', 'Gəncə-Daşkəsən', 40.5856, 46.3189),
    ('Göytəpə', 'Lənkəran-Astara', 39.2075, 48.5683),
    ('Hacıqabul', 'Şirvan-Salyan', 40.0333, 48.9331),
    ('Horadiz', 'Qarabağ', 39.4486, 47.3417),
    ('Xaçmaz', 'Quba-Xaçmaz', 41.4606, 48.8022),
    ('Xankəndi', 'Qarabağ', 39.8181, 46.7529),
    ('Xırdalan', 'Abşeron-Xızı', 40.4481, 49.7553),
    ('Xızı', 'Abşeron-Xızı', 40.9492, 49.0847),
    ('Xocalı', 'Qarabağ', 39.9156, 46.8361),
    ('Xocavənd', 'Qarabağ', 39.7039, 47.0042),
    ('Xudat', 'Quba-Xaçmaz', 41.6306, 48.6689),
    ('İmişli', 'Mil-Muğan', 39.8717, 48.3544),
    ('İsmayıllı', 'Dağlıq Şirvan', 40.7358, 48.1817),
    ('Kəlbəcər', 'Şərqi Zəngəzur', 40.1031, 46.0331),
    ('Kürdəmir', 'Mərkəzi Aran', 40.3353, 47.9772),
    ('Qax', 'Şəki-Zaqatala', 41.4228, 46.9242),
    ('Qazax', 'Qazax-Tovuz', 41.0819, 45.3652),
    ('Qəbələ', 'Şəki-Zaqatala', 40.9875, 47.8439),
    ('Qobustan', 'Dağlıq Şirvan', 40.5364, 48.9444),
    ('Qovlar', 'Qazax-Tovuz', 40.9569, 46.5169),
    ('Quba', 'Quba-Xaçmaz', 41.3625, 48.5122),
    ('Qubadlı', 'Şərqi Zəngəzur', 39.3186, 46.6064),
    ('Qusar', 'Quba-Xaçmaz', 41.4281, 48.4358),
    ('Laçın', 'Şərqi Zəngəzur', 39.6653, 46.5400),
    ('Lerik', 'Lənkəran-Astara', 38.7772, 48.4856),
    ('Lənkəran', 'Lənkəran-Astara', 38.7529, 48.8475),
    ('Liman', 'Lənkəran-Astara', 39.0447, 49.0061),
    ('Masallı', 'Lənkəran-Astara', 38.9486, 48.6647),
    ('Mingəçevir', 'Mərkəzi Aran', 40.7703, 47.0489),
    ('Naftalan', 'Gəncə-Daşkəsən', 40.5044, 46.8397),
    ('Naxçıvan', 'Naxçıvan MR', 39.2093, 45.4109),
    ('Neftçala', 'Şirvan-Salyan', 39.3586, 49.2469),
    ('Oğuz', 'Şəki-Zaqatala', 41.0675, 47.4608),
    ('Ordubad', 'Naxçıvan MR', 38.9047, 46.0145),
    ('Saatlı', 'Mil-Muğan', 39.9322, 48.3847),
    ('Sabirabad', 'Mil-Muğan', 40.0131, 48.4864),
    ('Salyan', 'Şirvan-Salyan', 39.5961, 48.9847),
    ('Samux', 'Gəncə-Daşkəsən', 40.8492, 46.3542),
    ('Siyəzən', 'Quba-Xaçmaz', 41.0683, 49.1072),
    ('Sumqayıt', 'Abşeron-Xızı', 40.5897, 49.6686),
    ('Şabran', 'Quba-Xaçmaz', 41.2844, 48.9256),
    ('Şahbuz', 'Naxçıvan MR', 39.4056, 45.5836),
    ('Şamaxı', 'Dağlıq Şirvan', 40.6314, 48.6406),
    ('Şəki', 'Şəki-Zaqatala', 41.1919, 47.1706),
    ('Şəmkir', 'Qazax-Tovuz', 40.8347, 46.0183),
    ('Şərur', 'Naxçıvan MR', 39.5558, 44.9758),
    ('Şirvan', 'Şirvan-Salyan', 39.9319, 48.9203),
    ('Şuşa', 'Qarabağ', 39.8222, 46.7489),
    ('Tərtər', 'Qarabağ', 40.3428, 46.9331),
    ('Tovuz', 'Qazax-Tovuz', 40.9842, 45.6180),
    ('Ucar', 'Mərkəzi Aran', 40.5181, 47.6492),
    ('Yardımlı', 'Lənkəran-Astara', 38.9622, 48.2403),
    ('Yevlax', 'Mərkəzi Aran', 40.6172, 47.1500),
    ('Zaqatala', 'Şəki-Zaqatala', 41.6336, 46.6433),
    ('Zəngilan', 'Şərqi Zəngəzur', 39.0869, 46.6483),
    ('Zərdab', 'Mərkəzi Aran', 40.2167, 47.6986)
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_universities (name) VALUES
    ('Azərbaycan Dillər Universiteti'),
    ('Azərbaycan Dövlət İqtisad Universiteti (UNEC)'),
    ('Azərbaycan Dövlət Mədəniyyət və İncəsənət Universiteti'),
    ('Azərbaycan Dövlət Neft və Sənaye Universiteti'),
    ('Azərbaycan Dövlət Pedaqoji Universiteti'),
    ('Azərbaycan Dövlət Rəssamlıq Akademiyası'),
    ('Azərbaycan Memarlıq və İnşaat Universiteti'),
    ('Azərbaycan Milli Konservatoriyası'),
    ('Azərbaycan Texniki Universiteti'),
    ('Azərbaycan Texnologiya Universiteti'),
    ('Bakı Dövlət Universiteti'),
    ('Bakı Mühəndislik Universiteti'),
    ('Bakı Slavyan Universiteti'),
    ('Gəncə Dövlət Universiteti'),
    ('Lənkəran Dövlət Universiteti'),
    ('Mingəçevir Dövlət Universiteti'),
    ('Naxçıvan Dövlət Universiteti'),
    ('Qarabağ Universiteti'),
    ('Sumqayıt Dövlət Universiteti'),
    ('Türkiyə-Azərbaycan Universiteti'),
    ('Üzeyir Hacıbəyli adına Bakı Musiqi Akademiyası'),
    ('ADA Universiteti'),
    ('Azərbaycan Dövlət Aqrar Universiteti'),
    ('Azərbaycan Dövlət Bədən Tərbiyəsi və İdman Akademiyası'),
    ('Azərbaycan Dövlət Dəniz Akademiyası'),
    ('Azərbaycan İlahiyyat İnstitutu'),
    ('Azərbaycan Respublikasının Prezidenti yanında Dövlət İdarəçilik Akademiyası'),
    ('Azərbaycan Tibb Universiteti'),
    ('Azərbaycan Turizm və Menecment Universiteti'),
    ('Azərbaycan-Fransız Universiteti (UFAZ)'),
    ('Bakı Ali Neft Məktəbi'),
    ('Bakı Xoreoqrafiya Akademiyası'),
    ('İ.M.Seçenov adına Birinci Moskva Dövlət Tibb Universitetinin Bakı filialı'),
    ('M.V.Lomonosov adına Moskva Dövlət Universitetinin Bakı filialı'),
    ('Milli Aviasiya Akademiyası'),
    ('Daxili İşlər Nazirliyinin Polis Akademiyası'),
    ('Dövlət Gömrük Komitəsinin Akademiyası'),
    ('Dövlət Təhlükəsizliyi Xidmətinin Heydər Əliyev adına Akademiyası'),
    ('Ədliyyə Akademiyası'),
    ('Fövqəladə Hallar Nazirliyinin Akademiyası'),
    ('Milli Müdafiə Universiteti'),
    ('Azərbaycan Əmək və Sosial Münasibətlər Akademiyası'),
    ('Azərbaycan Kooperasiya Universiteti'),
    ('Azərbaycan Universiteti'),
    ('Bakı Avrasiya Universiteti'),
    ('Bakı Biznes Universiteti'),
    ('Odlar Yurdu Universiteti'),
    ('Qərbi Kaspi Universiteti'),
    ('Xəzər Universiteti'),
    ('Digər')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_schools (name) VALUES
    ('Fizika, riyaziyyat və informatika təmayüllü Respublika liseyi (Bakı)'),
    ('S.C.Pişəvəri adına humanitar fənlər gimnaziyası (Bakı)'),
    ('A.S.Makarenko adına humanitar fənlər təmayüllü gimnaziya (Bakı)'),
    ('Səttar Bəhlulzadə adına xarici dillər təmayüllü gimnaziya (Bakı)'),
    ('2 nömrəli texniki-humanitar lisey (Bakı)'),
    ('16 nömrəli texniki-humanitar lisey (Bakı)'),
    ('147 nömrəli texniki-humanitar lisey (Bakı)'),
    ('20 saylı məktəb-lisey (Bakı)'),
    ('53 saylı tam orta məktəb (Bakı)'),
    ('245 saylı tam orta məktəb (Bakı)'),
    ('Heydər Əliyev adına lisey (Bakı)'),
    ('Beynəlxalq məktəb (Bakı)'),
    ('Texniki, humanitar və təbiət təmayüllü lisey (Şamaxı)'),
    ('Fizika-riyaziyyat və humanitar təmayüllü lisey (Şirvan)'),
    ('Digər')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_work_fields (name) VALUES
    ('IT və Proqramlaşdırma'),
    ('Maliyyə və Uçot'),
    ('Marketinq və PR'),
    ('Satış'),
    ('İnsan Resursları'),
    ('Təhsil'),
    ('Səhiyyə'),
    ('Hüquq'),
    ('Memarlıq və İnşaat'),
    ('Mühəndislik'),
    ('Logistika və Nəqliyyat'),
    ('İstehsalat'),
    ('Pərakəndə Satış (Retail)'),
    ('Turizm və Qonaqpərvərlik'),
    ('Media və Dizayn'),
    ('Kənd Təsərrüfatı'),
    ('Dövlət Qulluğu'),
    ('Elmi Tədqiqat'),
    ('İdman və Fitness'),
    ('Gözəllik və Kosmetologiya'),
    ('Avtomobil Xidməti'),
    ('Mədəniyyət və İncəsənət'),
    ('Digər')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_languages (name) VALUES
    ('Azərbaycan dili'),
    ('İngilis dili'),
    ('Rus dili'),
    ('Türk dili'),
    ('Alman dili'),
    ('Fransız dili'),
    ('Ərəb dili'),
    ('Fars dili'),
    ('Çin dili'),
    ('İspan dili'),
    ('Gürcü dili'),
    ('Koreya dili'),
    ('Yapon dili'),
    ('İtalyan dili')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_language_levels (name) VALUES
    ('Başlanğıc'),
    ('Orta'),
    ('Yaxşı'),
    ('Ana dili')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_goals (name) VALUES
    ('Yeni dostlar tapmaq'),
    ('İdman yoldaşı'),
    ('Networking və karyera'),
    ('Dil mübadiləsi'),
    ('Hobbi qrupu'),
    ('Birlikdə öyrənmək'),
    ('Səyahət yoldaşı'),
    ('Könüllülük'),
    ('Şəhəri kəşf etmək'),
    ('Startap komandası')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_group_sizes (name) VALUES
    ('Təkbətək'),
    ('2–3 nəfər'),
    ('Kiçik qrup (3–6)'),
    ('Orta qrup (7–15)'),
    ('Böyük qrup (15+)'),
    ('Nə qədər çox, o qədər yaxşı (30+)')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_budgets (name) VALUES
    ('Yalnız pulsuz'),
    ('5 AZN-ə qədər'),
    ('10 AZN-ə qədər'),
    ('20 AZN-ə qədər'),
    ('30 AZN-ə qədər'),
    ('50 AZN-ə qədər'),
    ('100 AZN-ə qədər'),
    ('150 AZN-ə qədər'),
    ('Fərq etmir')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_statuses (name) VALUES
    ('school'),
    ('student'),
    ('working'),
    ('job_seeking'),
    ('entrepreneur'),
    ('freelancer'),
    ('other')
ON CONFLICT (name) DO NOTHING;

INSERT INTO public.ref_availability (day, slot, label) VALUES
    ('Bazar ertəsi', 'səhər (08:00–12:00)', 'Bazar ertəsi — səhər (08:00–12:00)'),
    ('Bazar ertəsi', 'gündüz (12:00–17:00)', 'Bazar ertəsi — gündüz (12:00–17:00)'),
    ('Bazar ertəsi', 'axşam (17:00–22:00)', 'Bazar ertəsi — axşam (17:00–22:00)'),
    ('Bazar ertəsi', 'gecə (22:00-dən sonra)', 'Bazar ertəsi — gecə (22:00-dən sonra)'),
    ('Çərşənbə axşamı', 'səhər (08:00–12:00)', 'Çərşənbə axşamı — səhər (08:00–12:00)'),
    ('Çərşənbə axşamı', 'gündüz (12:00–17:00)', 'Çərşənbə axşamı — gündüz (12:00–17:00)'),
    ('Çərşənbə axşamı', 'axşam (17:00–22:00)', 'Çərşənbə axşamı — axşam (17:00–22:00)'),
    ('Çərşənbə axşamı', 'gecə (22:00-dən sonra)', 'Çərşənbə axşamı — gecə (22:00-dən sonra)'),
    ('Çərşənbə', 'səhər (08:00–12:00)', 'Çərşənbə — səhər (08:00–12:00)'),
    ('Çərşənbə', 'gündüz (12:00–17:00)', 'Çərşənbə — gündüz (12:00–17:00)'),
    ('Çərşənbə', 'axşam (17:00–22:00)', 'Çərşənbə — axşam (17:00–22:00)'),
    ('Çərşənbə', 'gecə (22:00-dən sonra)', 'Çərşənbə — gecə (22:00-dən sonra)'),
    ('Cümə axşamı', 'səhər (08:00–12:00)', 'Cümə axşamı — səhər (08:00–12:00)'),
    ('Cümə axşamı', 'gündüz (12:00–17:00)', 'Cümə axşamı — gündüz (12:00–17:00)'),
    ('Cümə axşamı', 'axşam (17:00–22:00)', 'Cümə axşamı — axşam (17:00–22:00)'),
    ('Cümə axşamı', 'gecə (22:00-dən sonra)', 'Cümə axşamı — gecə (22:00-dən sonra)'),
    ('Cümə', 'səhər (08:00–12:00)', 'Cümə — səhər (08:00–12:00)'),
    ('Cümə', 'gündüz (12:00–17:00)', 'Cümə — gündüz (12:00–17:00)'),
    ('Cümə', 'axşam (17:00–22:00)', 'Cümə — axşam (17:00–22:00)'),
    ('Cümə', 'gecə (22:00-dən sonra)', 'Cümə — gecə (22:00-dən sonra)'),
    ('Şənbə', 'səhər (08:00–12:00)', 'Şənbə — səhər (08:00–12:00)'),
    ('Şənbə', 'gündüz (12:00–17:00)', 'Şənbə — gündüz (12:00–17:00)'),
    ('Şənbə', 'axşam (17:00–22:00)', 'Şənbə — axşam (17:00–22:00)'),
    ('Şənbə', 'gecə (22:00-dən sonra)', 'Şənbə — gecə (22:00-dən sonra)'),
    ('Bazar', 'səhər (08:00–12:00)', 'Bazar — səhər (08:00–12:00)'),
    ('Bazar', 'gündüz (12:00–17:00)', 'Bazar — gündüz (12:00–17:00)'),
    ('Bazar', 'axşam (17:00–22:00)', 'Bazar — axşam (17:00–22:00)'),
    ('Bazar', 'gecə (22:00-dən sonra)', 'Bazar — gecə (22:00-dən sonra)')
ON CONFLICT (label) DO NOTHING;

-- ── taxonomy() RPC — bütün siyahılar bir JSON-da ──

-- ── taxonomy(): bütün siyahılar bir JSON-da (yalnız ref_* SELECT) ──

create or replace function public.taxonomy()
 RETURNS jsonb
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO 'public', 'api', 'extensions'
AS $function$
  select jsonb_build_object(
    'cities', (select coalesce(jsonb_agg(t order by t->>'name'), '[]'::jsonb)
               from (select jsonb_build_object('name', name, 'district', district,
                        'lat', lat, 'lng', lng) as t from public.ref_cities) s),
    'universities', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
                     from public.ref_universities),
    'schools', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
                from public.ref_schools),
    'work_fields', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
                    from public.ref_work_fields),
    'languages', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
                  from public.ref_languages),
    'language_levels', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
                        from public.ref_language_levels),
    'goals', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
              from public.ref_goals),
    'availability', (select coalesce(jsonb_agg(label order by label), '[]'::jsonb)
                     from public.ref_availability),
    'group_sizes', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
                    from public.ref_group_sizes),
    'budgets', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
                from public.ref_budgets),
    'statuses', (select coalesce(jsonb_agg(name order by name), '[]'::jsonb)
                 from public.ref_statuses)
  );
$function$;
grant execute on function public.taxonomy() to authenticated, service_role;

-- ── Qoşa AI söhbət yaddaşı (0047 port) ──
-- M4 hər sual+cavabı yazır (service_role); istifadəçi YALNIZ özünü oxuyur.

create table if not exists public.ai_chat_messages (
    id         bigint generated always as identity primary key,
    profile_id uuid not null references public.profiles (id) on delete cascade,
    role       text not null check (role in ('user', 'model')),
    content    text not null,
    created_at timestamptz not null default now()
);

create index if not exists ai_chat_messages_profile_idx
    on public.ai_chat_messages (profile_id, created_at desc);

alter table public.ai_chat_messages enable row level security;

drop policy if exists ai_chat_select_own on public.ai_chat_messages;
create policy ai_chat_select_own on public.ai_chat_messages
    for select to authenticated
    using (profile_id = auth.uid());

revoke all on public.ai_chat_messages from anon;
grant select on public.ai_chat_messages to authenticated;
grant select, insert on public.ai_chat_messages to service_role;
