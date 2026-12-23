#!/usr/bin/env python3
"""§9.5 (Green Campus spec): köhnə subset qliflərinin yeni subset-ə transplantı.

Yeni OpenSans (googlefonts/opensans) Kiril DƏSTƏKLİYİR, amma Azərbaycan
qlifləri (Ə U+018F, ₼ U+20BC) və → (U+2192) DAŞIMIR. Köhnə committed
subset-lərdə bu qliflər VAR (lakin Kiril YOX). Bu skript:
  yeni subset (Kiril ilə, baza) + köhnə subsetdəki ÇATIŞMAYAN qliflər
→ nəticə: hər ikisi də tam (audit keçir).

İstifadə: python3 scripts/merge_legacy_glyphs.py <old_dir> <new_dir>
"""
import sys
from pathlib import Path
from fontTools.ttLib import TTFont

WEIGHTS = ["regular", "medium", "semibold", "bold", "extrabold"]

def transplant(old_path: Path, new_path: Path):
    old, new = TTFont(str(old_path)), TTFont(str(new_path))
    old_cmap = old.getBestCmap()
    new_cmap = new.getBestCmap()
    copied = []
    for cp in sorted(old_cmap):
        if cp in new_cmap:
            continue  # yeni fontda var (eyni codepoint) — toxunma
        gname_old = old_cmap[cp]
        # ad toqquşması?
        gname = gname_old if gname_old not in new.getGlyphOrder() else f"gc{cp:04X}"
        added_names = []

        def copy_glyph(name_o, name_n):
            """Composite komponentləri də rekursiv kopyala (glyphOrder daxil)."""
            if name_n in new.getGlyphOrder() or name_n in added_names:
                return
            g = old["glyf"][name_o]
            # komponentlər — yeni fontda mövcud olanda ONU işlət (kopyalama)
            if g.isComposite():
                for comp in g.components:
                    c_name_o = comp.glyphName
                    if c_name_o in new.getGlyphOrder():
                        comp.glyphName = c_name_o
                    else:
                        copy_glyph(c_name_o, c_name_o)
                        comp.glyphName = c_name_o
            new["glyf"].glyphs[name_n] = g
            new["hmtx"].metrics[name_n] = old["hmtx"].metrics[name_o]
            added_names.append(name_n)

        copy_glyph(gname_old, gname)
        # komponentlər də daxil — hamısı glyphOrder-a (duplikatsız!)
        order = new.getGlyphOrder()
        seen = set(order)
        extra = []
        for n in added_names + [gname]:
            if n not in seen:
                seen.add(n)
                extra.append(n)
        if extra:
            new.setGlyphOrder(order + extra)
        assert len(new.getGlyphOrder()) == len(new["glyf"].glyphs), (
            f"order={len(new.getGlyphOrder())} glyphs={len(new['glyf'].glyphs)}")
        for table in new["cmap"].tables:
            if table.isUnicode():
                table.cmap[cp] = gname
        copied.append((cp, gname))
    new.save(str(new_path))
    return copied

old_dir, new_dir = Path(sys.argv[1]), Path(sys.argv[2])
total = 0
for w in WEIGHTS:
    n = transplant(old_dir / f"opensans_{w}.ttf", new_dir / f"opensans_{w}.ttf")
    total += len(n)
    if w == "regular":
        for cp, g in n:
            print(f"  opensans_regular: U+{cp:04X} ← {g}")
    print(f"  opensans_{w}.ttf: +{len(n)} qlif transplant edildi")
print(f"YEKUN: {total} qlif transplantu tamamlandı")
