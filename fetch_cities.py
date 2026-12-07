#!/usr/bin/env python3
"""Download GeoNames cities15000 and write app/src/main/assets/cities.txt.

Line format: arabic|english|cc|lat|lon|timezone|population|elevation|other-arabic-names(;)
Soft-fails: if anything goes wrong no file is written and the app falls back to
its small built-in city list.  Data: GeoNames (CC-BY 4.0).

Usage: python3 tools/fetch_cities.py app/src/main/assets [local_cities15000.zip]
"""
import io
import os
import re
import sys
import urllib.request
import zipfile

URL = "https://download.geonames.org/export/dump/cities15000.zip"
ARABIC = re.compile(r"^[؀-ۿݐ-ݿ][؀-ۿݐ-ݿ \-‌]*$")


def load(src):
    if src:
        with open(src, "rb") as f:
            return f.read()
    req = urllib.request.Request(URL, headers={"User-Agent": "zakariya-build"})
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def main():
    out_dir = sys.argv[1]
    local = sys.argv[2] if len(sys.argv) > 2 else None
    try:
        raw = load(local)
        z = zipfile.ZipFile(io.BytesIO(raw))
        text = z.read("cities15000.txt").decode("utf-8")
    except Exception as e:  # noqa
        print("cities: download failed, using built-in list:", e)
        return 0
    lines = []
    for row in text.split("\n"):
        c = row.split("\t")
        if len(c) < 18:
            continue
        try:
            lat = float(c[4])
            lon = float(c[5])
            pop = int(c[14] or 0)
        except ValueError:
            continue
        tz = c[17].strip()
        if not tz:
            continue
        ar = [a.strip() for a in c[3].split(",") if ARABIC.match(a.strip())]
        elev = c[15] or c[16] or "0"
        try:
            e = int(float(elev))
        except ValueError:
            e = 0
        if e < 0:
            e = 0
        name = c[1].replace("|", " ")
        primary = ar[0] if ar else ""
        extra = ";".join(ar[1:4])
        lines.append("%s|%s|%s|%.4f|%.4f|%s|%d|%d|%s" % (primary, name, c[8], lat, lon, tz, pop, e, extra))
    if len(lines) < 5000:
        print("cities: too few rows (%d), skipping" % len(lines))
        return 0
    os.makedirs(out_dir, exist_ok=True)
    with open(os.path.join(out_dir, "cities.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print("cities: wrote %d rows" % len(lines))
    return 0


if __name__ == "__main__":
    sys.exit(main())
