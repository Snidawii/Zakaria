#!/usr/bin/env python3
"""Build assets/reciters.txt (folder|arabic name) from everyayah.com.

Each candidate reciter is verified by requesting its first verse file
(https://everyayah.com/data/<folder>/001001.mp3); only reachable ones are kept.
If everyayah.com/data/recitations.js can be read, folder names are matched against
it first (case/format tolerant) so small naming differences do not drop a reciter.
Fails softly: the app has a small built-in list when the file is missing.

Usage: python3 tools/fetch_reciters.py app/src/main/assets
"""
import json
import os
import re
import sys
import urllib.request

BASE = "https://everyayah.com/data/"

# (folder name as known, Arabic display name). Alafasy is intentionally not included.
CANDIDATES = [
    ("Husary_128kbps", "محمود خليل الحصري (مرتّل)"),
    ("Husary_Mujawwad_128kbps", "محمود خليل الحصري (مجوّد)"),
    ("Husary_Muallim_128kbps", "محمود خليل الحصري (المعلّم)"),
    ("Abdul_Basit_Murattal_192kbps", "عبد الباسط عبد الصمد (مرتّل)"),
    ("Abdul_Basit_Mujawwad_128kbps", "عبد الباسط عبد الصمد (مجوّد)"),
    ("Minshawy_Murattal_128kbps", "محمد صديق المنشاوي (مرتّل)"),
    ("Minshawy_Mujawwad_192kbps", "محمد صديق المنشاوي (مجوّد)"),
    ("Abdurrahmaan_As-Sudais_192kbps", "عبد الرحمن السديس"),
    ("Saood_ash-Shuraym_128kbps", "سعود الشريم"),
    ("Maher_AlMuaiqly_64kbps", "ماهر المعيقلي"),
    ("Ghamadi_40kbps", "سعد الغامدي"),
    ("Hudhaify_128kbps", "علي الحذيفي"),
    ("Yasser_Ad-Dussary_128kbps", "ياسر الدوسري"),
    ("Salah_Al_Budair_128kbps", "صلاح البدير"),
    ("Salaah_AbdulRahman_Bukhatir_128kbps", "صلاح بو خاطر"),
    ("Abu_Bakr_Ash-Shaatree_128kbps", "أبو بكر الشاطري"),
    ("Ahmed_ibn_Ali_al-Ajamy_128kbps_ketaballah.net", "أحمد بن علي العجمي"),
    ("Ahmed_Neana_128kbps", "أحمد نعينع"),
    ("Hani_Rifai_192kbps", "هاني الرفاعي"),
    ("Khaalid_Abdullaah_al-Qahtaanee_192kbps", "خالد القحطاني"),
    ("Muhsin_Al_Qasim_192kbps", "محسن القاسم"),
    ("Nasser_Alqatami_128kbps", "ناصر القطامي"),
    ("Abdullah_Basfar_192kbps", "عبد الله بصفر"),
    ("Abdullah_Matroud_128kbps", "عبد الله مطرود"),
    ("Mohammad_al_Tablaway_128kbps", "محمد الطبلاوي"),
    ("Muhammad_Ayyoub_128kbps", "محمد أيوب"),
    ("Muhammad_Jibreel_128kbps", "محمد جبريل"),
    ("Ali_Hajjaj_AlSuesy_128kbps", "علي حجاج السويسي"),
    ("Ali_Jaber_64kbps", "علي جابر"),
    ("Ayman_Sowaid_64kbps", "أيمن سويد"),
    ("Fares_Abbad_64kbps", "فارس عباد"),
    ("Akram_AlAlaqimy_128kbps", "أكرم العلاقمي"),
    ("Sahl_Yassin_128kbps", "سهل ياسين"),
    ("Yaser_Salamah_128kbps", "ياسر سلامة"),
    ("Khalefa_Al_Tunaiji_64kbps", "خليفة الطنيجي"),
    ("Karim_Mansoori_40kbps", "كريم منصوري"),
    ("Mustafa_Ismail_48kbps", "مصطفى إسماعيل"),
    ("Ibrahim_Akhdar_32kbps", "إبراهيم الأخضر"),
]


def get(url, timeout=30, method="GET"):
    req = urllib.request.Request(url, method=method, headers={"User-Agent": "Mozilla/5.0 (zakariya-build)"})
    return urllib.request.urlopen(req, timeout=timeout)


def norm(s):
    s = re.sub(r"\d+kbps.*$", "", s.lower())
    return re.sub(r"[^a-z]", "", s)


def known_folders():
    try:
        raw = get(BASE + "recitations.js").read().decode("utf-8", "replace")
        data = json.loads(raw)
    except Exception as e:  # noqa: BLE001
        print("recitations.js unavailable:", e)
        return set()
    out = set()
    if isinstance(data, dict):
        for v in data.values():
            if isinstance(v, dict) and isinstance(v.get("subfolder"), str):
                out.add(v["subfolder"])
    return out


def reachable(folder):
    try:
        with get(BASE + folder + "/001001.mp3", timeout=25) as r:
            ok = r.status == 200
            head = r.read(4096)
            return ok and len(head) > 500
    except Exception:  # noqa: BLE001
        return False


def main(assets):
    os.makedirs(assets, exist_ok=True)
    known = known_folders()
    by_norm = {}
    for k in sorted(known):
        by_norm.setdefault(norm(k), []).append(k)
    kept = []
    for folder, ar in CANDIDATES:
        names = [folder]
        if folder not in known and known:
            names += by_norm.get(norm(folder), [])
        for n in names:
            if reachable(n):
                kept.append((n, ar))
                break
        else:
            print("skipped (not reachable):", folder)
    if len(kept) < 5:
        print("too few reciters verified (%d); not writing reciters.txt" % len(kept))
        return
    with open(os.path.join(assets, "reciters.txt"), "w", encoding="utf-8") as f:
        for n, ar in kept:
            f.write("%s|%s\n" % (n, ar))
    print("reciters OK:", len(kept))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets")
    sys.exit(0)
