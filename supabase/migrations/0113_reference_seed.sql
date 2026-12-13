set search_path to public, extensions;

-- ═══════════════════════════════════════════════════════════════════
-- 0113_reference_seed.sql — istinad datası (dəyişməz məhsul datası).
-- ═══════════════════════════════════════════════════════════════════

COPY public.categories (slug, title, group_title, sort) FROM stdin;
futbol	Futbol	İdman	1
basketbol	Basketbol	İdman	2
voleybol	Voleybol	İdman	3
padel	Padel	İdman	4
tennis	Tennis	İdman	5
stolustu-tennis	Stolüstü tennis	İdman	6
uzguculuk	Üzgüçülük	İdman	7
qacis	Qaçış	İdman	8
velosiped	Velosiped	İdman	9
yoga	Yoga	İdman	10
fitnes	Fitnes	İdman	11
doyus-idmani	Döyüş idmanı	İdman	12
gules	Güləş	İdman	13
sahmat	Şahmat	İdman	14
boulinq	Boulinq	İdman	15
yurus	Yürüş	Təbiət	1
kemping	Kemping	Təbiət	2
alpinizm	Alpinizm	Təbiət	3
baliqciliq	Balıqçılıq	Təbiət	4
piknik	Piknik	Təbiət	5
at-surme	At sürmə	Təbiət	6
qus-musahidesi	Quş müşahidəsi	Təbiət	7
muzey	Muzey	Mədəniyyət	1
teatr	Teatr	Mədəniyyət	2
kino	Kino	Mədəniyyət	3
sergi	Sərgi	Mədəniyyət	4
kitab-klubu	Kitab klubu	Mədəniyyət	5
poeziya-gecəsi	Poeziya gecəsi	Mədəniyyət	6
tarix-turu	Tarix turu	Mədəniyyət	7
konsert	Konsert	Musiqi	1
cem-sessiya	Cem-sessiya	Musiqi	2
karaoke	Karaoke	Musiqi	3
mugam	Muğam	Musiqi	4
caz	Caz	Musiqi	5
dj-gecəsi	DJ gecəsi	Musiqi	6
musiqi-aləti-dərsi	Musiqi aləti dərsi	Musiqi	7
qehve	Qəhvə	Yemək və içki	1
cay-sohbeti	Çay söhbəti	Yemək və içki	2
sam-yemeyi	Şam yeməyi	Yemək və içki	3
seher-yemeyi	Səhər yeməyi	Yemək və içki	4
kulinariya-dərsi	Kulinariya dərsi	Yemək və içki	5
dequstasiya	Dequstasiya	Yemək və içki	6
kuçə-yeməkləri	Küçə yeməkləri	Yemək və içki	7
dil-mübadiləsi	Dil mübadiləsi	Təhsil	1
seminar	Seminar	Təhsil	2
mühazirə	Mühazirə	Təhsil	3
imtahana-hazirliq	İmtahana hazırlıq	Təhsil	4
birlikdə-dərs	Birlikdə dərs	Təhsil	5
elm-sohbeti	Elm söhbəti	Təhsil	6
hakaton	Hakaton	Texnologiya	1
proqramlaşdırma	Proqramlaşdırma	Texnologiya	2
süni-intellekt	Süni intellekt	Texnologiya	3
startap	Startap	Texnologiya	4
oyun-hazırlama	Oyun hazırlama	Texnologiya	5
dizayn	Dizayn	Texnologiya	6
robototexnika	Robototexnika	Texnologiya	7
networking	Networking	Biznes və karyera	1
karyera	Karyera	Biznes və karyera	2
sahibkarlıq	Sahibkarlıq	Biznes və karyera	3
marketinq	Marketinq	Biznes və karyera	4
maliyyə-savadlılığı	Maliyyə savadlılığı	Biznes və karyera	5
müsahibəyə-hazırlıq	Müsahibəyə hazırlıq	Biznes və karyera	6
stolüstü-oyunlar	Stolüstü oyunlar	Oyunlar	1
kibersport	Kibersport	Oyunlar	2
kviz	Kviz	Oyunlar	3
mafiya	Mafiya	Oyunlar	4
nerd	Nərd	Oyunlar	5
video-oyunlar	Video oyunlar	Oyunlar	6
escape-room	Escape room	Oyunlar	7
rəsm	Rəsm	İncəsənət	1
foto-gezinti	Foto-gəzinti	İncəsənət	2
əl-işləri	Əl işləri	İncəsənət	3
rəqs	Rəqs	İncəsənət	4
xalçaçılıq	Xalçaçılıq	İncəsənət	5
keramika	Keramika	İncəsənət	6
yazı-emalatxanası	Yazı emalatxanası	İncəsənət	7
təmizlik-aksiyası	Təmizlik aksiyası	Könüllülük	1
xeyriyyə	Xeyriyyə	Könüllülük	2
heyvanlara-yardım	Heyvanlara yardım	Könüllülük	3
ağac-əkmə	Ağac əkmə	Könüllülük	4
qan-donorluğu	Qan donorluğu	Könüllülük	5
şəhər-turu	Şəhər turu	Səyahət və digər	1
səfər	Səfər	Səyahət və digər	2
ailə	Ailə	Səyahət və digər	3
sağlamlıq	Sağlamlıq	Səyahət və digər	4
mənəvi-inkişaf	Mənəvi inkişaf	Səyahət və digər	5
valideynlər	Valideynlər	Səyahət və digər	6
tələbələr	Tələbələr	Səyahət və digər	7
digər	Digər	Səyahət və digər	8
\.
-- levels
COPY public.levels (rank_index, name, rank_max, badge) FROM stdin;
0	Yeni	99	
1	Kəşfiyyatçı	299	
2	Aktiv	699	
3	Sosial	1499	
4	Lider	2999	
5	Əfsanə	9999999	
\.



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
