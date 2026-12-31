#!/usr/bin/env python3
"""Extract the World State default configuration (spec Appendix B.3) into the engine's resources.

G-05 puts every model ID, weight, threshold, schedule and cap in configuration, and Appendix B.3 is the
specification's statement of the defaults. This copies it out of `docs/world-state/spec.txt` rather
than having it retyped, so the engine's defaults cannot drift from the document they come from.

The values are copied exactly. The layout is not: B.3 crosses two page breaks, so the PDF's running
header and footer sit in the middle of it, and pdftotext indents each page differently. Both are
removed, and the result is written with one consistent layout (objects one key per line, arrays of
plain values on one line). `0.20` in the specification is therefore written `0.2`; it is the same
number, and JSON has no way to tell them apart.

    python3 tools/worldstate/extract_default_config.py           # write the file
    python3 tools/worldstate/extract_default_config.py --check   # exit 1 if the file differs
"""
import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
SPEC = ROOT / "docs/world-state/spec.txt"
OUT = ROOT / "worldstate-engine/src/main/resources/worldstate/config/default.json"

HEADING = re.compile(r"^\s*B\.3 Default configuration\s*$")
# The two lines pdftotext leaves at every page break. Matched in full so that a JSON line can never be
# mistaken for one: neither pattern can occur inside the configuration.
FOOTER = re.compile(r"^Version 1\.0 · November 28, 2026\s+Page \d+ of \d+\s*$")
HEADER = re.compile(r"^WORLD STATE · FEATURE SPECIFICATION\s+\S.*$")

# The top-level keys B.3 defines, in its order. Asserted so that a change to the specification, or a
# page break moving, shows up as a failure here rather than as a quietly shorter configuration.
EXPECTED_KEYS = [
    "engine.version", "models", "ticker", "pipeline", "limits", "engine", "fog", "reaction",
    "hindsight", "resolution", "futures", "community", "calls", "notifications", "budget",
]


def extract(text: str) -> dict:
    lines = text.splitlines()
    start = next(i for i, line in enumerate(lines) if HEADING.match(line))
    body, depth, started, in_string, escaped = [], 0, False, False, False
    for line in lines[start + 1:]:
        if FOOTER.match(line) or HEADER.match(line):
            continue
        if not started:
            if line.strip() == "{":
                started = True
            else:
                continue
        body.append(line)
        # Depth is counted outside string literals, so a brace inside a value could not end the copy early.
        for ch in line:
            if in_string:
                if escaped:
                    escaped = False
                elif ch == "\\":
                    escaped = True
                elif ch == '"':
                    in_string = False
            elif ch == '"':
                in_string = True
            elif ch == "{":
                depth += 1
            elif ch == "}":
                depth -= 1
        if started and depth == 0:
            break
    else:
        raise SystemExit("B.3 never closed: the configuration's braces do not balance in spec.txt")
    config = json.loads("\n".join(body))
    keys = list(config.keys())
    if keys != EXPECTED_KEYS:
        raise SystemExit(f"B.3's top-level keys changed.\n  expected {EXPECTED_KEYS}\n  found    {keys}")
    return config


def render(value, indent: int = 0) -> str:
    pad = "  " * indent
    if isinstance(value, dict):
        if not value:
            return "{}"
        items = [f'{pad}  {json.dumps(k, ensure_ascii=False)}: {render(v, indent + 1)}' for k, v in value.items()]
        return "{\n" + ",\n".join(items) + f"\n{pad}}}"
    if isinstance(value, list):
        if all(not isinstance(v, (dict, list)) for v in value):
            return "[" + ", ".join(json.dumps(v, ensure_ascii=False) for v in value) + "]"
        items = [f"{pad}  {render(v, indent + 1)}" for v in value]
        return "[\n" + ",\n".join(items) + f"\n{pad}]"
    return json.dumps(value, ensure_ascii=False)


def main() -> int:
    config = extract(SPEC.read_text(encoding="utf-8"))
    rendered = render(config) + "\n"
    # The rendering must read back as exactly what was extracted, or the layout step changed a value.
    assert json.loads(rendered) == config, "rendering changed a value"
    if "--check" in sys.argv[1:]:
        current = OUT.read_text(encoding="utf-8") if OUT.exists() else None
        if current != rendered:
            print(f"{OUT.relative_to(ROOT)} is not what Appendix B.3 says. Run without --check to rewrite it.")
            return 1
        print(f"{OUT.relative_to(ROOT)} matches Appendix B.3 ({len(config)} top-level keys).")
        return 0
    OUT.write_text(rendered, encoding="utf-8")
    print(f"wrote {OUT.relative_to(ROOT)} ({len(config)} top-level keys, {len(rendered)} bytes)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
