#!/usr/bin/env python3
"""Fetch the Quran text at build time and write app/src/main/assets/quran.txt.

Output format, one line per verse:  surah|ayah|text
The result is validated against the known verse count of every surah
(114 surahs, 6236 verses). The build fails if no source passes validation.

Usage: python3 tools/fetch_quran.py app/src/main/assets
"""
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import urllib.request

COUNTS = [7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
          112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85, 54, 53,
          89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13, 14, 11, 11, 18, 12,
          12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42, 29, 19, 36, 25, 22, 17, 19, 26,
          30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6]
assert len(COUNTS) == 114 and sum(COUNTS) == 6236

ARABIC = re.compile(r"[؀-ۿ]")
NUM_KEYS = ("verse", "verse_number", "verse_id", "ayah", "aya", "ayat", "number", "id", "index")
TEXT_KEYS = ("text", "arabic", "text_ar", "ar", "uthmani", "text_uthmani", "content")
VERSES_KEYS = ("verses", "ayahs", "ayat", "aya", "ayas")
SURAH_KEYS = ("chapter", "surah", "sura", "id", "number", "index")


def http_get(url, timeout=60):
    req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (zakariya-build)"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def validate(table):
    """table: {(s, a): text}. Returns error string or None."""
    for s in range(1, 115):
        for a in range(1, COUNTS[s - 1] + 1):
            t = table.get((s, a))
            if not t or not ARABIC.search(t):
                return "missing or non-Arabic verse %d:%d" % (s, a)
    if len(table) != 6236:
        return "unexpected verse count %d" % len(table)
    return None


def parse_pipe(data):
    table = {}
    for line in data.decode("utf-8", "replace").splitlines():
        line = line.strip().lstrip("﻿")
        if not line or line.startswith("#"):
            continue
        p = line.split("|", 2)
        if len(p) == 3 and p[0].isdigit() and p[1].isdigit():
            table[(int(p[0]), int(p[1]))] = p[2].strip()
    return table


def pick_int(d, keys):
    for k in keys:
        v = d.get(k)
        if isinstance(v, int) and not isinstance(v, bool):
            return v
        if isinstance(v, str) and v.isdigit():
            return int(v)
    return None


def pick_text(d):
    for k in TEXT_KEYS:
        v = d.get(k)
        if isinstance(v, str) and ARABIC.search(v):
            return v.strip()
    return None


def parse_json(obj):
    table = {}

    def add_verse(s, v, pos):
        if not isinstance(v, dict):
            return
        a = pick_int(v, NUM_KEYS) or pos
        t = pick_text(v)
        if t:
            table[(s, a)] = t

    # shape A: {"1": [ {verse, text}, ... ], "2": [...]}
    if isinstance(obj, dict) and obj and all(str(k).isdigit() for k in obj.keys()):
        for k, lst in obj.items():
            if isinstance(lst, list):
                for i, v in enumerate(lst, 1):
                    if isinstance(v, dict):
                        add_verse(int(k), v, i)
                    elif isinstance(v, str):
                        table[(int(k), i)] = v.strip()
        if table:
            return table
    # shape B: [ {id, verses: [ {id, text} ]}, ... ]  (optionally wrapped in a dict)
    lst = obj
    if isinstance(obj, dict):
        for k in ("surahs", "chapters", "data", "quran", "suras"):
            if isinstance(obj.get(k), list):
                lst = obj[k]
                break
    if isinstance(lst, list):
        for idx, ch in enumerate(lst, 1):
            if not isinstance(ch, dict):
                continue
            s = pick_int(ch, SURAH_KEYS) or idx
            for vk in VERSES_KEYS:
                vs = ch.get(vk)
                if isinstance(vs, list):
                    for i, v in enumerate(vs, 1):
                        add_verse(s, v, i)
                    break
    return table


def src_tanzil():
    url = ("https://tanzil.net/pub/download/index.php?marks=true&sajdah=true&rub=false"
           "&tatweel=true&quranType=uthmani&outType=txt-2&agree=true")
    return parse_pipe(http_get(url)), "مشروع Tanzil (tanzil.net)"


def src_json(url, credit):
    def f():
        return parse_json(json.loads(http_get(url).decode("utf-8"))), credit
    return f


def src_npm():
    tmp = tempfile.mkdtemp()
    try:
        subprocess.run(["npm", "pack", "quran-json@3.1.2"], cwd=tmp, check=True,
                       stdout=subprocess.PIPE, stderr=subprocess.PIPE, timeout=180)
        tgz = [x for x in os.listdir(tmp) if x.endswith(".tgz")][0]
        subprocess.run(["tar", "xzf", tgz], cwd=tmp, check=True, timeout=60)
        path = os.path.join(tmp, "package", "dist", "quran.json")
        with open(path, "rb") as fh:
            return parse_json(json.loads(fh.read().decode("utf-8"))), "quran-json (quranenc.com)"
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets"
    os.makedirs(out, exist_ok=True)
    target = os.path.join(out, "quran.txt")

    # a hand-placed file that passes validation wins
    if os.path.exists(target):
        with open(target, "rb") as fh:
            err = validate(parse_pipe(fh.read()))
        if err is None:
            print("Existing quran.txt is valid, keeping it.")
            return 0
        print("Existing quran.txt rejected: " + err)

    sources = [
        ("tanzil", src_tanzil),
        ("jsdelivr quran-json", src_json("https://cdn.jsdelivr.net/npm/quran-json@3.1.2/dist/quran.json",
                                          "quran-json (quranenc.com)")),
        ("unpkg quran-json", src_json("https://unpkg.com/quran-json@3.1.2/dist/quran.json",
                                       "quran-json (quranenc.com)")),
        ("npm quran-json", src_npm),
    ]
    for name, fn in sources:
        try:
            table, credit = fn()
            err = validate(table)
            if err:
                print("[%s] rejected: %s" % (name, err))
                continue
            with open(target, "w", encoding="utf-8", newline="\n") as fh:
                for s in range(1, 115):
                    for a in range(1, COUNTS[s - 1] + 1):
                        text = " ".join(table[(s, a)].replace("|", " ").split())
                        fh.write("%d|%d|%s\n" % (s, a, text))
            with open(os.path.join(out, "quran_source.txt"), "w", encoding="utf-8") as fh:
                fh.write(credit)
            print("[%s] OK: wrote 6236 verses" % name)
            return 0
        except Exception as e:  # noqa: BLE001
            print("[%s] failed: %r" % (name, e))
    print("ERROR: could not obtain a valid Quran text from any source.")
    return 1


if __name__ == "__main__":
    sys.exit(main())
