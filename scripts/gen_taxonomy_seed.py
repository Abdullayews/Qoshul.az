#!/usr/bin/env python3
"""gen_taxonomy_seed.py — Taxonomy.kt-dən 0046 miqrasiyasının taxonomy seed
hissəsini generasiya edir (şəhərlər, kateqoriyalar, universitetlər, siyahılar).

Çıxış: supabase/migrations/_gen_taxonomy_seed.sql (0046-a daxil edilir)
"""
import re
from pathlib import Path

# Repo kökünün önü — CI/lokal/SSH eyni işləsin (repo kökündən
# `python scripts/gen_taxonomy_seed.py`).
ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "android-app/shared/src/commonMain/kotlin/az/qoshul/app/core/data/Taxonomy.kt"
OUT = ROOT / "supabase/migrations/_gen_taxonomy_seed.sql"

t = SRC.read_text()


def parse_strlist(body: str):
    return re.findall(r'"([^"]+)"', body)


def esc(s: str) -> str:
    return s.replace("'", "''")


# ── 1) şəhərlər ───────────────────────────────────────────────────────────
m = re.search(r"val cities: List<City> = listOf\((.*?)\n    \)", t, re.S)
cities = []
for line in m.group(1).splitlines():
    cm = re.match(r'\s*City\("([^"]+)",\s*"([^"]+)",\s*([-\d.]+),\s*([-\d.]+)\)', line)
    if cm:
        cities.append((cm.group(1), cm.group(2), float(cm.group(3)), float(cm.group(4))))

# ── 2) kateqoriya qrupları ────────────────────────────────────────────────
groups = []
for gm in re.finditer(r'CategoryGroupData\("([^"]+)",\s*listOf\((.*?)\)\)', t, re.S):
    groups.append((gm.group(1), parse_strlist(gm.group(2))))

# ── 3) universitetlər ─────────────────────────────────────────────────────
m = re.search(r"val universities.*?= listOf\((.*?)\n    \)", t, re.S)
universities = parse_strlist(m.group(1))

# ── 4) statuslar ──────────────────────────────────────────────────────────
m = re.search(r"val statusLabels.*?mapOf\((.*?)\n    \)", t, re.S)
statuses = re.findall(r'"([^"]+)"\s*to\s*"([^"]+)"', m.group(1))

# ── 5) digər siyahılar ────────────────────────────────────────────────────
def simple_list(name: str):
    mm = re.search(rf"val {name}[^=]*?= listOf\((.*?)\)\n", t, re.S)
    if not mm:
        raise SystemExit(f"TAPILMADI: {name}")
    return parse_strlist(mm.group(1))


lists = {
    "language_options": simple_list("languageOptions"),
    "language_levels": simple_list("languageLevels"),
    "goals": simple_list("goals"),
    "availability_options": [f"{d} — {s2}" for d in simple_list("availabilityDays") for s2 in simple_list("availabilitySlots")],
    "group_sizes": simple_list("groupSizes"),
    "budgets": simple_list("budgets"),
    "schools": simple_list("schools"),
    "work_fields": simple_list("workFields"),
    "rol_categories": simple_list("rolCategories"),
}

m = re.search(r"val rolCategoryHints.*?mapOf\((.*?)\n    \)", t, re.S)
rol_hints = re.findall(r'"([^"]+)"\s*to\s*"([^"]+)"', m.group(1))
m = re.search(r"val traitLabels.*?mapOf\((.*?)\n    \)", t, re.S)
traits = re.findall(r'"([^"]+)"\s*to\s*"([^"]+)"', m.group(1))

# ── SQL ───────────────────────────────────────────────────────────────────
sql = []
w = sql.append

w("-- ═══ AUTO-GENERATED: taxonomy seed (mənbə: Taxonomy.kt; gen_taxonomy_seed.py) ═══")
w("")
w("-- şəhərlər")
for name, region, lat, lng in cities:
    w(
        f"INSERT INTO public.taxonomy_cities (name, region, lat, lng, is_active) "
        f"VALUES ('{esc(name)}', '{esc(region)}', {lat}, {lng}, true) "
        f"ON CONFLICT (name) DO UPDATE SET region = EXCLUDED.region, "
        f"lat = EXCLUDED.lat, lng = EXCLUDED.lng;"
    )
w("")
w("-- kateqoriya qrupları + kateqoriyalar")
for gi, (gname, items) in enumerate(groups):
    w(
        f"INSERT INTO public.taxonomy_groups (key, title, sort) "
        f"VALUES ('{esc(gname)}', '{esc(gname)}', {gi + 1}) "
        f"ON CONFLICT (key) DO UPDATE SET title = EXCLUDED.title, sort = EXCLUDED.sort;"
    )
    for ii, item in enumerate(items):
        w(
            f"INSERT INTO public.taxonomy_categories (group_key, title, sort) "
            f"VALUES ('{esc(gname)}', '{esc(item)}', {ii + 1}) "
            f"ON CONFLICT (group_key, title) DO UPDATE SET sort = EXCLUDED.sort;"
        )
w("")
w("-- universitetlər")
for i, u in enumerate(universities):
    w(
        f"INSERT INTO public.taxonomy_list (list_key, value, sort) "
        f"VALUES ('universities', '{esc(u)}', {i + 1}) "
        f"ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;"
    )
w("")
w("-- statuslar")
for i, (sid, label) in enumerate(statuses):
    w(
        f"INSERT INTO public.taxonomy_list (list_key, value, label, sort) "
        f"VALUES ('statuses', '{esc(sid)}', '{esc(label)}', {i + 1}) "
        f"ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label, sort = EXCLUDED.sort;"
    )
w("")
for key, items in lists.items():
    w(f"-- {key}")
    for i, v in enumerate(items):
        w(
            f"INSERT INTO public.taxonomy_list (list_key, value, sort) "
            f"VALUES ('{key}', '{esc(v)}', {i + 1}) "
            f"ON CONFLICT (list_key, value) DO UPDATE SET sort = EXCLUDED.sort;"
        )
    w("")
w("-- rolCategoryHints / traitLabels")
for i, (k, v) in enumerate(rol_hints):
    w(
        f"INSERT INTO public.taxonomy_list (list_key, value, label, sort) "
        f"VALUES ('rol_category_hints', '{esc(k)}', '{esc(v)}', {i + 1}) "
        f"ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;"
    )
for i, (k, v) in enumerate(traits):
    w(
        f"INSERT INTO public.taxonomy_list (list_key, value, label, sort) "
        f"VALUES ('trait_labels', '{esc(k)}', '{esc(v)}', {i + 1}) "
        f"ON CONFLICT (list_key, value) DO UPDATE SET label = EXCLUDED.label;"
    )

OUT.write_text("\n".join(sql) + "\n")
print(
    f"OK: {len(cities)} şəhər, {len(groups)} qrup / "
    f"{sum(len(i) for _, i in groups)} kateqoriya, {len(universities)} universitet, "
    f"{len(statuses)} status"
)
print("siyahılar:", ", ".join(f"{k}={len(v)}" for k, v in lists.items()))
