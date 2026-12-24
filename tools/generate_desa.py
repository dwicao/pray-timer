#!/usr/bin/env python3
"""Generate assets/desa.json.gz from the open-admin-data village dataset.

Downloads the per-province village files (34 files, ~101 MB raw nested
JSON), strips them to a compact index, and writes a plain JSON asset
(stored un-gzipped on purpose: AAPT strips `.gz` asset suffixes at
packaging time, which made the asset unopenable by name on device):

    {"districts": ["<kecamatan name>", ...],
     "regencies": [{"n": "<kabupaten name>", "r": <regionIdx|-1>, "tz": "..."}],
     "villages": [[name, districtIdx, regencyIdx, lat, lng], ...]}

Districts are keyed per-regency (names repeat across regencies, so the
list may contain duplicates; the index is what matters). `r` indexes
`app/src/main/assets/regions.json` (the 517 MyQuran/Kemenag regions)
matched by normalized regency name, or -1 when unmatched. Coordinates
are rounded to 3 decimals (~110 m), far below prayer-time sensitivity.

Re-running is incremental: downloaded province files are cached in
`.desa-cache/` next to the repo root.
"""

import json
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / ".desa-cache"
OUT = ROOT / "app" / "src" / "main" / "assets" / "desa.json"
REGIONS = ROOT / "app" / "src" / "main" / "assets" / "regions.json"
TREE_URL = (
    "https://api.github.com/repos/open-admin-data/"
    "indonesia-administrative-divisions/git/trees/HEAD?recursive=1"
)
RAW_BASE = (
    "https://raw.githubusercontent.com/open-admin-data/"
    "indonesia-administrative-divisions/HEAD/data/village-by-province/"
)
UA = {"User-Agent": "pray-timer-generate-desa"}
WITA = ("BALI", "NUSA TENGGARA", "SULAWESI", "KALIMANTAN TIMUR", "KALIMANTAN SELATAN", "KALIMANTAN UTARA")
WIT = ("MALUKU", "PAPUA")


def fetch(url: str) -> bytes:
    req = urllib.request.Request(url, headers=UA)
    return urllib.request.urlopen(req, timeout=120).read()


def norm_key(name: str) -> str:
    s = re.sub(r"[^A-Z0-9 ]", " ", name.upper())
    toks = [t for t in s.split() if t not in ("KAB", "KABUPATEN", "KOTA", "ADM")]
    return "".join(toks)


def tz_for(province: str, lng: float) -> str:
    p = (province or "").upper()
    if any(k in p for k in WIT):
        return "Asia/Jayapura"
    if any(k in p for k in WITA):
        return "Asia/Makassar"
    if p:
        return "Asia/Jakarta"
    if lng >= 127.5:
        return "Asia/Jayapura"
    if lng >= 113:
        return "Asia/Makassar"
    return "Asia/Jakarta"


def main() -> int:
    CACHE.mkdir(exist_ok=True)
    regions = json.loads(REGIONS.read_text(encoding="utf-8"))
    region_idx = {}
    for i, r in enumerate(regions):
        region_idx.setdefault(norm_key(r["name"]), i)

    tree_req = urllib.request.Request(TREE_URL, headers=UA)
    tree = json.loads(urllib.request.urlopen(tree_req, timeout=60).read())
    files = sorted(
        t["path"].rsplit("/", 1)[-1]
        for t in tree["tree"]
        if "village-by-province/" in t["path"] and t["path"].endswith(".json")
    )
    print(f"province files: {len(files)}")

    district_keys = {}  # (regency, district) -> index
    district_names = []
    regency_keys = {}  # regency name -> index
    regency_list = []
    villages = []
    no_geo = 0

    for fname in files:
        cache_path = CACHE / fname
        if cache_path.exists():
            raw = cache_path.read_bytes()
        else:
            raw = fetch(RAW_BASE + fname)
            cache_path.write_bytes(raw)
        rows = json.loads(raw)
        for row in rows:
            geo = row.get("geo") or {}
            try:
                lat = round(float(geo["lat"]), 3)
                lng = round(float(geo["lon"]), 3)
            except (KeyError, TypeError, ValueError):
                no_geo += 1
                continue
            name = (row.get("name") or {}).get("local") or ""
            district = (row.get("parent") or {}).get("name", {}).get("local") or ""
            ancestors = row.get("ancestors") or []
            province_name = ""
            regency_name = ""
            if len(ancestors) >= 1:
                province_name = (ancestors[0].get("name") or {}).get("local") or ""
            if len(ancestors) >= 2:
                regency_name = (ancestors[1].get("name") or {}).get("local") or ""

            regency_name = regency_name or "(tidak diketahui)"
            if regency_name not in regency_keys:
                ridx = region_idx.get(norm_key(regency_name), -1)
                regency_keys[regency_name] = len(regency_list)
                regency_list.append(
                    {"n": regency_name, "r": ridx, "tz": tz_for(province_name, lng)}
                )
            reg_idx = regency_keys[regency_name]

            dkey = (regency_name, district)
            if dkey not in district_keys:
                district_keys[dkey] = len(district_names)
                district_names.append(district)
            villages.append([name, district_keys[dkey], reg_idx, lat, lng])
        print(f"{fname}: cumulative villages={len(villages)}")

    payload = json.dumps(
        {"districts": district_names, "regencies": regency_list, "villages": villages},
        ensure_ascii=False,
        separators=(",", ":"),
    ).encode("utf-8")
    OUT.write_bytes(payload)

    total = len(villages)
    matched = sum(1 for r in regency_list if r["r"] >= 0)
    matched_v = sum(1 for v in villages if regency_list[v[2]]["r"] >= 0)
    print(f"villages: {total} (no geo skipped: {no_geo})")
    print(f"districts (per-regency): {len(district_names)}")
    print(f"regencies: {len(regency_list)} matched {matched}; villages in matched: {matched_v}/{total}")
    print(f"raw json: {len(payload) / 1e6:.2f} MB")
    print(f"json asset: {OUT.stat().st_size / 1e6:.2f} MB -> {OUT}")
    print("sample:", villages[:2])
    return 0


if __name__ == "__main__":
    sys.exit(main())
