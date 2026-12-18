"""Searches Wikimedia Commons for real everyday photos for official stages.
Reads docs/gen/photo_queries.json: {"world": {"s1": "query", ...}}.
For every query: the best wide (>=1.3 aspect, >=1600 px) photos with a free license,
downloaded at 2048 px, one contact sheet per query (numbered), and candidates.json
with title, author, license and source page (credits for the game)."""
import json, os, re, sys, time, urllib.parse, urllib.request
from PIL import Image, ImageDraw

UA = {"User-Agent": "SnapBooStagePhotos/1.0 (github actions; game stage research)"}
API = "https://commons.wikimedia.org/w/api.php"
OK_LIC = re.compile(r"(cc0|cc[- ]by|public domain|pd)", re.I)


def get(url):
    req = urllib.request.Request(url, headers=UA)
    with urllib.request.urlopen(req, timeout=60) as r:
        return r.read()


def search(q, n=24):
    p = {"action": "query", "format": "json", "generator": "search", "gsrsearch": f"{q} filetype:bitmap",
         "gsrnamespace": 6, "gsrlimit": n, "prop": "imageinfo", "iiprop": "url|size|extmetadata", "iiurlwidth": 2048}
    d = json.loads(get(API + "?" + urllib.parse.urlencode(p)))
    out = []
    for pg in (d.get("query", {}).get("pages", {}) or {}).values():
        ii = (pg.get("imageinfo") or [{}])[0]
        w, h = ii.get("width", 0), ii.get("height", 1)
        meta = ii.get("extmetadata", {})
        lic = meta.get("LicenseShortName", {}).get("value", "")
        if w < 1600 or w / h < 1.3 or not OK_LIC.search(lic):
            continue
        artist = re.sub("<[^>]+>", "", meta.get("Artist", {}).get("value", "")).strip()
        out.append({"title": pg["title"], "w": w, "h": h, "license": lic, "author": artist,
                    "page": ii.get("descriptionurl"), "thumb": ii.get("thumburl")})
    return out


def main():
    queries = json.load(open("docs/gen/photo_queries.json"))
    os.makedirs("out", exist_ok=True)
    allc = {}
    for world, stages in queries.items():
        for stage, q in stages.items():
            key = f"{world}_{stage}"
            cands = search(q)[:8]
            ims = []
            for i, c in enumerate(cands):
                try:
                    b = get(c["thumb"])
                    fn = f"out/{key}_{i}.jpg"
                    open(fn, "wb").write(b)
                    c["file"] = fn
                    ims.append((i, Image.open(fn).convert("RGB")))
                except Exception as e:
                    print("skip", c["title"], e)
                time.sleep(0.5)
            allc[key] = {"query": q, "candidates": cands}
            if ims:
                tw, th = 480, 270
                sheet = Image.new("RGB", (tw * 4, th * 2), (20, 20, 20))
                d = ImageDraw.Draw(sheet)
                for k, (i, im) in enumerate(ims[:8]):
                    im.thumbnail((tw, th))
                    x, y = (k % 4) * tw, (k // 4) * th
                    sheet.paste(im, (x, y))
                    d.rectangle((x, y, x + 34, y + 30), fill=(0, 0, 0))
                    d.text((x + 8, y + 6), str(i), fill=(255, 255, 0))
                sheet.save(f"out/sheet_{key}.jpg", quality=80)
            print(key, len(cands))
    json.dump(allc, open("out/candidates.json", "w"), indent=1, ensure_ascii=False)


main()
