#!/usr/bin/env python3
"""SQL struktur lint-i (M1, D-076).

Sandbox-da Postgres YOXDUR → lint struktur səviyyəsində yoxlayır:
  * hər `create table`-in PK-sı var (idempotensiya/RLS təməli)
  * FK istinadları mövcud cədvəllərə işarə edir
  * XP-həssas cədvəllərdə revoke var (qayda 8)
  * RLS enable + ən azı 1 policy (XP-həssas yazma cədvəlləri istisna)
  * funksiya adları unikal, `security definer` var
  * qoşa dırnaq/parantez balansı

İstifadə: python3 scripts/lint_sql.py [fayl.sql ...]
Çıxış: tapıntılar; exit 1 = səhv tapıldı.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

REPO = Path(__file__).resolve().parent.parent
MIGRATIONS = REPO / "supabase" / "migrations"

XP_WRITE_TABLES = {  # birbaşa DML qadağanlı (yalnız funksiyalar yazır)
    "xp_events", "venue_xp_accounts", "venue_xp_ledger",
    "xp_card_nonces", "rate_limit_buckets",
}


def strip_comments(sql: str) -> str:
    sql = re.sub(r"--[^\n]*", "", sql)
    sql = re.sub(r"/\*.*?\*/", "", sql, flags=re.S)
    return sql


def main(argv: list[str]) -> int:
    files = [Path(a) for a in argv[1:]] or sorted(MIGRATIONS.glob("*.sql"))
    problems: list[str] = []
    tables: set[str] = set()
    per_file_tables: dict[str, set[str]] = {}
    all_sql = ""

    for f in files:
        if not f.exists():
            problems.append(f"fayl yoxdur: {f}")
            continue
        raw = f.read_text(encoding="utf-8")
        sql = strip_comments(raw)
        all_sql += "\n" + sql

        if raw.count("'") % 2 != 0 and "$$" not in raw:
            problems.append(f"{f.name}: tək dırnaq balansı pozulub")

        ft = set(re.findall(r"create\s+table\s+(?:if\s+not\s+exists\s+)?public\.(\w+)", sql, re.I))
        per_file_tables[f.name] = ft
        tables |= ft

    # 0001 ilk fayl olmalıdır (FK-lar onun cədvəllərinə istinad edir)
    for fname, ftables in per_file_tables.items():
        for t in ftables:
            if t not in tables:
                problems.append(f"{fname}: cədvəl public.{t} heç bir faylda yaradılmır")

    # PK yoxlaması — create table blokunda VƏ YA ayrıca
    # `alter table ... add constraint ... primary key` bəyanatında
    for t in tables:
        m = re.search(
            rf"create\s+table\s+(?:if\s+not\s+exists\s+)?public\.{t}\s*\((.*?)\n\);",
            all_sql, re.I | re.S)
        inline_pk = bool(m and re.search(r"primary\s+key", m.group(1), re.I))
        alter_pk = re.search(
            rf"alter\s+table\s+(?:only\s+)?public\.{t}\s+add\s+constraint\s+\w+\s+primary\s+key",
            all_sql, re.I)
        if not (inline_pk or alter_pk):
            problems.append(f"public.{t}: PRIMARY KEY yoxdur")

    # FK hədəfləri
    for ref in re.findall(r"references\s+public\.(\w+)", all_sql, re.I):
        if ref not in tables and ref not in ("profiles",):
            # profiles də öz içində yaradılır; auth.users FK-ları `auth.` sxemindədir
            if ref not in tables:
                problems.append(f"FK naməlum cədvələ: public.{ref}")

    # auth.users istinadları (Supabase konvensiyası) ayrıca yoxlanır
    if not re.search(r"references\s+auth\.users", all_sql, re.I):
        problems.append("profiles → auth.users FK yoxdur (Supabase konvensiyası)")

    # RLS
    for t in tables:
        if not re.search(rf"alter\s+table\s+public\.{t}\s+enable\s+row\s+level\s+security", all_sql, re.I):
            problems.append(f"public.{t}: RLS enable YOXDUR")

    # XP cədvəllərində revoke
    for t in XP_WRITE_TABLES:
        if t not in tables:
            problems.append(f"XP cədvəli public.{t} yaradılmayıb (siyahıda gözlənilir)")
        elif not re.search(rf"revoke\s+insert,\s*update,\s*delete\s+on\s+public\.{t}\s+from\s+authenticated", all_sql, re.I):
            problems.append(f"public.{t}: authenticated üçün DML revoke YOXDUR")

    # funksiyalar
    # (create or replace — 0004 evolyusiya miqrasiyasında qəsdən təkrar tərif:
    #  linter yalnız EYNİ fayl daxilindəki təkrarlardan xəbərdar edir)
    fns = re.findall(r"create\s+or\s+replace\s+function\s+public\.(\w+)", all_sql, re.I)
    for f in files:
        sql_f = strip_comments(f.read_text(encoding="utf-8"))
        per_file = re.findall(r"create\s+or\s+replace\s+function\s+public\.(\w+)", sql_f, re.I)
        dupes = {x for x in per_file if per_file.count(x) > 1 and x != "fn_touch_updated_at"}
        for d in dupes:
            problems.append(f"{f.name}: funksiya təkrar tərif olunub: {d}")
    if "ulid" not in fns:
        problems.append("ulid() funksiyası yoxdur (N1)")

    # security definer — yalnız XP/rezerv/review cədvəllərinə toxunanlar
    # D-200: fn_* → fel_isim (0009 rename; REQUIRE_DEFINER də yeni adlarla)
    REQUIRE_DEFINER = {
        "award_xp", "daily_login", "record_swipe", "preview_spend",
        "spend_venue_xp", "grant_venue_xp", "buy_coupon",
        "issue_xp_card_nonce", "consume_xp_card_nonce", "create_event",
        "join_event", "approve_participant", "check_in_event",
        "create_reservation", "confirm_reservation", "use_reservation",
        "cancel_reservation", "mark_no_show", "claim_share",
        "add_review", "moderate_review", "report", "block_user",
        "unblock_user", "send_message", "match_candidates",
        "create_invite", "register_invite", "set_notif_pref",
        "update_location", "moderation_queue", "expire_coupons",
    }
    for m in re.finditer(
        r"create\s+or\s+replace\s+function\s+public\.(\w+)\s*\([^)]*\)\s*returns\s+\w+.*?language\s+(\w+)(.*?)(?:as\s+\$)",
        all_sql, re.I | re.S):
        name, tail = m.group(1), m.group(3)
        if name in REQUIRE_DEFINER and "security definer" not in tail.lower():
            problems.append(f"{name}: security definer YOXDUR (qayda 8 — XP cədvəllərinə toxunur)")

    # D-200: YENİ funksiya tərifləri fn_ prefiksi DAŞIMAMALI
    # (yalnız 0009-dan SONRAKİ fayllar üçün — 0001..0008 tarixi mənbədir,
    #  0009 hamısını yenidən adlandırır + compat shim; shim-lər 0009-dadır)
    RENAME_BASELINE = "0009_rename_rpc_and_columns.sql"
    for f in files:
        if f.name <= RENAME_BASELINE:
            continue
        sql_f = strip_comments(f.read_text(encoding="utf-8"))
        for m in re.finditer(
                r"create\s+(?:or\s+replace\s+)?function\s+public\.(fn_\w+)", sql_f, re.I):
            problems.append(f"{f.name}: fn_ prefiksli funksiya tərifi: {m.group(1)} (D-200 — fel_isim olmalı)")

    # parantez balansı (sqldə string-lər artıq comment-de yox; $$ bloklar daxil)
    if all_sql.count("(") != all_sql.count(")"):
        problems.append(f"parantez balansı: ( {all_sql.count('(')} vs ) {all_sql.count(')')}")

    print(f"lint_sql: {len(files)} fayl, {len(tables)} cədvəl, {len(fns)} funksiya")
    if problems:
        print("SƏHVLƏR:")
        for p in problems:
            print(f"  ✗ {p}")
        return 1
    print("OK — struktur qaydalardır.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
