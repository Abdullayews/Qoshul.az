#!/usr/bin/env python3
"""§9.5 (Green Campus spec): OpenSans subset generatoru — Kiril dəstəyi ilə.

Mənbə: OpenSans tam TTF-lər (Google Fonts). Çıxış: android-app/app/src/main/res/font/
5 subset (Rust qoshul-fonts auditinin RANGES/EXTRA siyahısı ilə PARİTET).

İstifadə: python3 scripts/subset_fonts.py /yol/mənbə_fontlar_qovluğu
(mənbə faylları: OpenSans-{Regular,Medium,SemiBold,Bold,ExtraBold}.ttf)
"""
import sys
from pathlib import Path
from fontTools.subset import Subsetter, Options
from fontTools.ttLib import TTFont

# qoshul-fonts/src/main.rs RANGES + EXTRA ilə eyni (paritet!)
UNICODES = ",".join([
    "U+0020-007E", "U+00A0-00FF", "U+0100-017F", "U+0180-024F",
    "U+0250-02AF", "U+0410-044F",  # Cyrillic — Русский
    "U+2000-206F", "U+2070-209F", "U+20A0-20CF", "U+2100-214F",
    "U+2190-21FF", "U+2212-2213", "U+2605-2606",
    "U+00D7", "U+00F7", "U+2022", "U+00B7", "U+25CF", "U+2026",
    "U+00AD", "U+2219", "U+2713",
    "U+0401", "U+0451",  # Ё ё
])

FONTS = {
    "OpenSans-Regular.ttf": "opensans_regular.ttf",
    "OpenSans-Medium.ttf": "opensans_medium.ttf",
    "OpenSans-SemiBold.ttf": "opensans_semibold.ttf",
    "OpenSans-Bold.ttf": "opensans_bold.ttf",
    "OpenSans-ExtraBold.ttf": "opensans_extrabold.ttf",
}

src_dir = Path(sys.argv[1] if len(sys.argv) > 1 else "/tmp/gc/srcfonts")
out_dir = Path(__file__).resolve().parent.parent / "android-app/app/src/main/res/font"

for src_name, out_name in FONTS.items():
    font = TTFont(src_dir / src_name)
    opts = Options()
    opts.name_IDs = ["*"]
    opts.name_languages = ["*"]
    opts.layout_features = ["*"]
    opts.notdef_outline = True
    # diapazonları aç: "U+0020-007E" → hər codepoint
    cps = []
    for u in UNICODES.split(","):
        u = u.replace("U+", "")
        if "-" in u:
            lo, hi = u.split("-")
            cps.extend(range(int(lo, 16), int(hi, 16) + 1))
        else:
            cps.append(int(u, 16))
    ss = Subsetter(opts)
    ss.populate(unicodes=cps)
    ss.subset(font)
    out = out_dir / out_name
    font.save(str(out))
    kb = out.stat().st_size // 1024
    print(f"  {out_name}: {kb} KB")
print("YEKUN: 5 subset font yenidən generasiya olundu (Kiril daxil)")
