#!/usr/bin/env python3
"""Fetch Quran page boundaries and the Tafsir al-Muyassar text at build time.

Writes (only when validation passes; each part fails softly on its own):
  <assets>/pages.txt            page|surah|ayah   (first verse of each of the 604 Madani pages)
  <assets>/tafsir_muyassar.txt  surah|ayah|text   (one line per verse that has tafsir text)

Usage: python3 tools/fetch_mushaf_data.py app/src/main/assets
"""
import json
import os
import re
import sys
import time
import urllib.request

COUNTS = [7, 286, 200, 176, 120, 165, 206, 75, 129, 109, 123, 111, 43, 52, 99, 128, 111, 110, 98, 135,
          112, 78, 118, 64, 77, 227, 93, 88, 69, 60, 34, 30, 73, 54, 45, 83, 182, 88, 75, 85, 54, 53,
          89, 59, 37, 35, 38, 29, 18, 45, 60, 49, 62, 55, 78, 96, 29, 22, 24, 13, 14, 11, 11, 18, 12,
          12, 30, 52, 52, 44, 28, 28, 20, 56, 40, 31, 50, 40, 46, 42, 29, 19, 36, 25, 22, 17, 19, 26,
          30, 20, 15, 21, 11, 8, 8, 19, 5, 8, 8, 11, 11, 8, 3, 9, 5, 4, 7, 3, 6, 3, 5, 4, 5, 6]
assert len(COUNTS) == 114 and sum(COUNTS) == 6236
ARABIC = re.compile(r"[؀-ۿ]")


def get(url, timeout=40, tries=3):
    last = None
    for i in range(tries):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (zakariya-build)"})
            with urllib.request.urlopen(req, timeout=timeout) as r:
                return r.read()
        except Exception as e:  # noqa: BLE001
            last = e
            time.sleep(1.5 * (i + 1))
    raise last


# ---------------------------------------------------------------- pages

def check_pages(pages):
    if len(pages) != 604:
        return "page count %d" % len(pages)
    if pages[0] != (1, 1):
        return "first page does not start at 1:1"
    prev = (0, 0)
    for s, a in pages:
        if not (1 <= s <= 114 and 1 <= a <= COUNTS[s - 1]):
            return "bad position %d:%d" % (s, a)
        if (s, a) <= prev:
            return "pages not increasing at %d:%d" % (s, a)
        prev = (s, a)
    return None


def pages_from_tanzil():
    data = get("https://tanzil.net/res/text/metadata/quran-data.xml").decode("utf-8", "replace")
    out = {}
    for m in re.finditer(r"<page\b([^>]*)/?>", data):
        attrs = dict(re.findall(r'(\w+)="([^"]*)"', m.group(1)))
        if {"index", "sura", "aya"} <= attrs.keys():
            out[int(attrs["index"])] = (int(attrs["sura"]), int(attrs["aya"]))
    return [out[i] for i in sorted(out)]


def pages_from_quran_com():
    out = []
    for p in range(1, 605):
        j = json.loads(get("https://api.quran.com/api/v4/verses/by_page/%d?per_page=300&fields=verse_key" % p))
        key = j["verses"][0]["verse_key"]
        s, a = key.split(":")
        out.append((int(s), int(a)))
    return out


def do_pages(assets):
    for name, fn in (("tanzil", pages_from_tanzil), ("quran.com", pages_from_quran_com)):
        try:
            pages = fn()
            err = check_pages(pages)
            if err:
                print("pages source %s rejected: %s" % (name, err))
                continue
            with open(os.path.join(assets, "pages.txt"), "w", encoding="utf-8") as f:
                for i, (s, a) in enumerate(pages, 1):
                    f.write("%d|%d|%d\n" % (i, s, a))
            with open(os.path.join(assets, "pages_source.txt"), "w", encoding="utf-8") as f:
                f.write(name)
            print("pages OK from", name)
            return True
        except Exception as e:  # noqa: BLE001
            print("pages source %s failed: %s" % (name, e))
    return False


# ---------------------------------------------------------------- tafsir

def clean(t):
    return re.sub(r"\s+", " ", (t or "").replace("|", "،")).strip()


def tafsir_alquran_cloud():
    table = {}
    for s in range(1, 115):
        j = json.loads(get("https://api.alquran.cloud/v1/surah/%d/ar.muyassar" % s))
        for ay in j["data"]["ayahs"]:
            t = clean(ay.get("text"))
            if t:
                table[(s, int(ay["numberInSurah"]))] = t
    return table


def _find_list(obj):
    if isinstance(obj, list):
        return obj
    if isinstance(obj, dict):
        for k in ("ayahs", "verses", "tafsir", "data", "result"):
            if k in obj:
                r = _find_list(obj[k])
                if r:
                    return r
        for v in obj.values():
            if isinstance(v, list) and v and isinstance(v[0], dict):
                return v
    return []


def tafsir_spa5k():
    table = {}
    for s in range(1, 115):
        raw = get("https://cdn.jsdelivr.net/gh/spa5k/tafsir_api@main/tafsir/ar-tafsir-muyassar/%d.json" % s)
        for item in _find_list(json.loads(raw)):
            if not isinstance(item, dict):
                continue
            a = None
            for k in ("ayah", "ayah_number", "verse", "number", "aya"):
                if isinstance(item.get(k), int):
                    a = item[k]
                    break
            t = ""
            for k in ("text", "content", "tafsir"):
                if isinstance(item.get(k), str):
                    t = clean(item[k])
                    break
            if a and t:
                table[(s, a)] = t
    return table


def check_tafsir(table):
    good = sum(1 for (s, a), t in table.items()
               if 1 <= s <= 114 and 1 <= a <= COUNTS[s - 1] and ARABIC.search(t))
    if good < 0.9 * 6236:
        return "only %d verses with tafsir" % good
    return None


def do_tafsir(assets):
    for name, fn in (("alquran.cloud", tafsir_alquran_cloud), ("spa5k", tafsir_spa5k)):
        try:
            table = fn()
            err = check_tafsir(table)
            if err:
                print("tafsir source %s rejected: %s" % (name, err))
                continue
            with open(os.path.join(assets, "tafsir_muyassar.txt"), "w", encoding="utf-8") as f:
                for (s, a) in sorted(table):
                    f.write("%d|%d|%s\n" % (s, a, table[(s, a)]))
            with open(os.path.join(assets, "tafsir_source.txt"), "w", encoding="utf-8") as f:
                f.write(name)
            print("tafsir OK from", name, len(table), "verses")
            return True
        except Exception as e:  # noqa: BLE001
            print("tafsir source %s failed: %s" % (name, e))
    return False


if __name__ == "__main__":
    assets = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets"
    os.makedirs(assets, exist_ok=True)
    p = do_pages(assets)
    t = do_tafsir(assets)
    print("pages:", p, "tafsir:", t)
    sys.exit(0)
