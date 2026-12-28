#!/usr/bin/env python3
"""Lint Android string resources: every translated string must use the same
format conversions for the same positional arguments as the default locale.

Background: AAPT2 only checks that a string is a valid format string; it does
NOT compare translations against values/. A zh translation that re-orders
positional arguments for grammar but leaves the conversions on their original
slots (%1$s ... %2$d vs #%1$d ... %2$s) compiles fine and then throws
IllegalFormatConversionException at runtime on every device in that locale.

Usage: python3 scripts/lint_string_formats.py app/src/main/res
Exit code 1 on any mismatch.
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

# %<index>$<flags><width>.<precision><conversion>
SPEC = re.compile(r"%(\d+\$)?([-+ 0#,<]*)(\d+)?(?:\.(\d+))?([a-zA-Z])")
# Conversions that are valid in Android resources but never take an argument.
LITERAL = {"%", "n"}


def conversion_map(text):
    """{positional index or None: [conversion, ...]} for one string."""
    out = {}
    for m in SPEC.finditer(text):
        conv = m.group(5)
        if conv in LITERAL:
            continue
        idx_s = m.group(1)
        idx = int(idx_s[:-1]) if idx_s else None
        out.setdefault(idx, []).append(conv)
    return out


def load(strings_xml):
    return {el.get("name"): "".join(el.itertext()) for el in ET.parse(strings_xml).getroot().iter("string")}


def mismatches(default, translated, locale_name):
    """Yield (name, default_text, translated_text, reason) for real conflicts."""
    for name, text in translated.items():
        base = default.get(name)
        if base is None:
            continue
        b, t = conversion_map(base), conversion_map(text)
        # Only explicit positional formats can be compared slot by slot;
        # sequential ones are compared as a sorted multiset of conversions.
        b_pos = {k: v for k, v in b.items() if k is not None}
        t_pos = {k: v for k, v in t.items() if k is not None}
        if b_pos or t_pos:
            if b_pos != t_pos:
                yield name, base, text, f"positional conversions differ: {b_pos or 'sequential'} vs {t_pos or 'sequential'}"
        else:
            bs, ts = sorted(sum(b.values(), [])), sorted(sum(t.values(), []))
            if bs != ts:
                yield name, base, text, f"conversion multiset differs: {bs} vs {ts}"


def main(res_dir):
    res = Path(res_dir)
    default = load(res / "values" / "strings.xml")
    checked, bad = 0, 0
    for strings_xml in sorted(res.glob("values-*/strings.xml")):
        locale = strings_xml.parent.name
        for name, base, text, reason in mismatches(default, load(strings_xml), locale):
            bad += 1
            print(f"[string-format] {locale} :: {name}\n    default: {base!r}\n    {locale}: {text!r}\n    {reason}")
        checked += 1
    print(f"string-format lint: {len(default)} default strings x {checked} locales, {bad} mismatch(es)")
    return 1 if bad else 0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[1]))
