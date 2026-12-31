#!/usr/bin/env python3
"""Builds the World State engine's list of common English words.

The engine treats a capitalised word as a possible named entity only when it is in neither list
(EntityExtractor in worldstate-engine/.../Normalize.kt):

  common-words.txt        the 5,000 most frequent lowercase alphabetic words;
  never-proper-words.txt  every other lowercase word the list holds that never appears capitalised
                          in it, so is never used as a name ("floods", "wildfire", "evacuations").

The second list is what keeps a headline's first word, or any word of a Title Case headline, from
counting as a name: "Senate" survives because the list also holds "Senate", "Floods" does not.

Both come from the keyboard's word list, app/src/main/assets/keyboard/en_US.tsv, which is derived
from AOSP LatinIME (Apache-2.0; see that directory's NOTICE.txt).

Usage:
  python3 tools/worldstate/build_common_words.py          # write the resource
  python3 tools/worldstate/build_common_words.py --check  # fail if the committed file differs
"""
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SOURCE = ROOT / "app/src/main/assets/keyboard/en_US.tsv"
TARGET = ROOT / "worldstate-engine/src/main/resources/worldstate/common-words.txt"
NEVER_PROPER = ROOT / "worldstate-engine/src/main/resources/worldstate/never-proper-words.txt"
COUNT = 5000

HEADER = (
    "# The 5,000 most frequent lowercase English words, most frequent first.\n"
    "# Built by tools/worldstate/build_common_words.py from app/src/main/assets/keyboard/en_US.tsv,\n"
    "# which is derived from AOSP LatinIME (Apache License 2.0; see app/src/main/assets/keyboard/NOTICE.txt).\n"
)


NEVER_PROPER_HEADER = (
    "# Lowercase English words outside common-words.txt that never appear capitalised in the source\n"
    "# list, so are never names. Most frequent first. Built by tools/worldstate/build_common_words.py from\n"
    "# app/src/main/assets/keyboard/en_US.tsv (AOSP LatinIME, Apache License 2.0; see that directory's NOTICE.txt).\n"
)


def build() -> tuple:
    rows = []
    capitalised = set()
    for line in SOURCE.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) < 2:
            continue
        word, freq = parts[0], parts[1]
        if word[:1].isupper():
            capitalised.add(word.lower())
        if word.isalpha() and word == word.lower() and word.isascii():
            rows.append((int(freq), word))
    # Most frequent first; ties alphabetically, so the output never depends on the source's order.
    rows.sort(key=lambda r: (-r[0], r[1]))
    words = [w for _, w in rows]
    common = words[:COUNT]
    assert len(common) == COUNT, f"only {len(common)} words"
    never = [w for w in words[COUNT:] if w not in capitalised]
    return HEADER + "\n".join(common) + "\n", NEVER_PROPER_HEADER + "\n".join(never) + "\n"


def main() -> int:
    outputs = dict(zip((TARGET, NEVER_PROPER), build()))
    if "--check" in sys.argv[1:]:
        stale = [p for p, text in outputs.items() if not p.exists() or p.read_text(encoding="utf-8") != text]
        for p in stale:
            print(f"{p.relative_to(ROOT)} is out of date: run tools/worldstate/build_common_words.py")
        if stale:
            return 1
        print("common-words.txt and never-proper-words.txt match the keyboard word list.")
        return 0
    for p, text in outputs.items():
        p.parent.mkdir(parents=True, exist_ok=True)
        p.write_text(text, encoding="utf-8")
        print(f"Wrote {p.relative_to(ROOT)} ({text.count(chr(10)) - 3} words).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
