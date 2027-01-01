#!/usr/bin/env python3
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / "app/src/main/java/com/royalplus/launcher"
MUSLIM = JAVA / "MuslimScreen.kt"
DRAWABLES = ROOT / "app/src/main/res/drawable-nodpi"

assert MUSLIM.is_file(), "MuslimScreen.kt is missing"
muslim = MUSLIM.read_text(encoding="utf-8")

for name in ("royal_muslim_brand_base.png", "royal_muslim_brand_word.png"):
    assert (DRAWABLES / name).is_file(), f"Missing Muslim logo layer: {name}"

# Logo is the write-in animation, bottom corner, with no news-style ticker on this screen.
assert "RoyalWriteLogo(R.drawable.royal_muslim_brand_base, R.drawable.royal_muslim_brand_word" in muslim
assert "RoyalStripTicker(" not in muslim, "Muslim screen must not have a ticker"
assert "Alignment.BottomStart else Alignment.BottomEnd" in muslim
assert "royalBrandLogoHeight(LocalConfiguration.current.screenHeightDp) + 16.dp" in muslim
print("Muslim logo checks passed")
