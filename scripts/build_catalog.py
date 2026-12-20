#!/usr/bin/env python3
"""Builds catalog/catalog.json + catalog/catalog.tsv from PUBLIC meirkids.co.il pages.

No login, no cookies, no credentials: only the public home page, the public
/ktantanim page, the public /hagim/* pages and the public series pages are read.
Video streams are NOT touched here; the app resolves them at play time for logged-in
subscribers.

TSV format (one record per line, tab separated, UTF-8):
  T  <topCount>
  S  <setId> <slug> <title> <posterUrl> <episodeCount> <tags,comma,separated> [<totalViews>]
  N  <seasonNumber>              (0 = no season / "ללא עונה")
  E  <idxNumber> <episodeNumber> <title> [<views>]
  X  <idxNumber> <title> <thumbUrl> [<views>]     (standalone holiday/extra videos)
  H  <slug> <title> <posterUrl> <idx1,idx2,...>   (holiday collections)
Trailing columns and X/H records are backward-compatible (older apps ignore them).

View counts: series pages render an empty <span class="series-lesson-views"
data-series-lesson-view-id="<idx>"> badge per episode and fill it in with the page's own
anonymous XHR POST /asp/ContentViews.asp (action=states&entityType=2&entityIds=...), in
batches of 75. We call the same public endpoint (no login, no cookies).
"""
import concurrent.futures as cf
import html
import json
import os
import re
import sys
import time
import urllib.parse

import requests

BASE = "https://meirkids.co.il"
UA = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124 Safari/537.36"
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "catalog")
ASSET = os.path.join(ROOT, "app", "src", "main", "assets", "catalog.tsv")

# Flagship order for the "top series" row (by title); everything else by episode count.
FLAGSHIP = ["אסי טוביה וחברים", "ניידת החלומות", "עלילות ארץ גושן", "מה המצב", "לילה טוב",
            "הרפתקאות אסי ויהונתן", "מעמול", "אבא ליום אחד", "המסע לבר המצווה", "הכל בחסד"]
# The site's /parasha page holds PDFs and games, not videos, so the weekly-parasha row is a
# curated list of Torah / parasha video series.
PARASHA = ["פרשיהו", "לקראת שבת", "תנך חי", "חוג תנך עם המורה אביגדור", "אבות לילדים"]
# Category names on the home page -> stable tag keys used by the app.
CATEGORY_TAGS = {"קטנטנים": "ktantanim", "הכי נצפים": "popular", "פעולה": "action", "לימודי": "learning",
                 "טבע": "nature", "תיעודי": "documentary", "שעשועון": "quiz", "לוח השנה": "calendar"}
# Dedicated public holiday pages (/hagim/<slug>) in Jewish calendar order.
HOLIDAYS = [
    ("NewYear", "ראש השנה"),
    ("Tishrey", "סוכות"),
    ("hanukkah", "חנוכה"),
    ("Tubishvat", "ט״ו בשבט"),
    ("Purim", "פורים"),
    ("Pesach", "פסח"),
    ("Atzmaut", "יום העצמאות"),
    ("yomJerusalem", "יום ירושלים"),
]

S = requests.Session()
S.headers["User-Agent"] = UA


def get(path):
    r = S.get(BASE + urllib.parse.quote(path, safe="/?=&"), timeout=90)
    r.raise_for_status()
    return r.text


def strip(x):
    return html.unescape(re.sub(r"<[^>]+>|\s+", " ", x)).strip()


def fetch_views(ids):
    """{episodeIdx: views} via the site's public batch endpoint; missing/failed -> 0."""
    ids = list(dict.fromkeys(ids))
    out = {}
    for i in range(0, len(ids), 75):
        batch = ids[i:i + 75]
        for attempt in range(4):
            try:
                r = S.post(BASE + "/asp/ContentViews.asp", timeout=60,
                           data={"action": "states", "entityType": 2, "entityIds": ",".join(str(b) for b in batch)})
                j = r.json()
                if r.ok and j.get("success"):
                    for k, v in (j.get("items") or {}).items():
                        out[int(k)] = max(0, int(v or 0))
                    break
            except Exception as e:
                if attempt == 3:
                    print("warn: views batch failed:", e, file=sys.stderr)
            time.sleep(0.4 * (attempt + 1))
    return out


def clean(x):
    return re.sub(r"[\t\r\n]+", " ", x).strip()


def parse_holiday_page(slug, page_html, series_by_slug, ep_thumbs):
    """Extract ordered episode IDs and any unlisted standalone videos from a /hagim/<slug> page."""
    ep_ids = []
    seen = set()
    extras = {}
    card_re = re.compile(r'<a\b[^>]*class="[^"]*media-card[^"]*"[^>]*>(.*?)</a>', re.S)
    href_re = re.compile(r'href="([^"]+)"')
    img_re = re.compile(r'<img[^>]+src="([^"]+)"')
    strong_re = re.compile(r'<strong>(.*?)</strong>', re.S)

    for m in card_re.finditer(page_html):
        tag = m.group(0)
        body = m.group(1)
        hm = href_re.search(tag)
        if not hm:
            continue
        href = html.unescape(hm.group(1)).strip()
        im = img_re.search(body)
        thumb = html.unescape(im.group(1)).split("?")[0].strip() if im else ""
        sm = strong_re.search(body)
        title = clean(strip(sm.group(1))) if sm else ""

        # 1. Direct episode link: .../<idx>/v
        ep_m = re.search(r"/(\d+)/v/?$", href)
        if ep_m:
            idx = int(ep_m.group(1))
            if idx not in seen:
                seen.add(idx)
                ep_ids.append(idx)
            if idx not in ep_thumbs and idx not in extras:
                extras[idx] = {"idx": idx, "t": title or f"סרטון {idx}", "img": thumb}
            continue

        # 2. Direct MP4 link with IDX number (e.g. Purim page's 055627_IDX.mp4 / Idx 55803.mp4)
        mp4_m = re.search(r"(?:idx[\s_]*(\d+)|(\d+)_idx)\.mp4$", href, re.I)
        if mp4_m:
            idx = int(mp4_m.group(1) or mp4_m.group(2))
            if idx not in seen:
                seen.add(idx)
                ep_ids.append(idx)
            if idx not in ep_thumbs and idx not in extras:
                extras[idx] = {"idx": idx, "t": title or f"סרטון {idx}", "img": thumb}
            continue

        # 3. Whole-series link: https://meirkids.co.il/<slug>/v
        ser_m = re.match(r"^(?:https?://meirkids\.co\.il)?/([^/]+)/v/?$", href)
        if ser_m:
            s_slug = clean(urllib.parse.unquote(ser_m.group(1)))
            sr = series_by_slug.get(s_slug)
            if sr:
                for _, eps in sr["s"]:
                    for e in eps:
                        idx = e[0]
                        if idx not in seen:
                            seen.add(idx)
                            ep_ids.append(idx)
    return ep_ids, extras


def main():
    home = get("/")
    series = {}
    for m in re.finditer(r'<a href="(/[^"/]+/v)"[^>]*>\s*<div class="item" style="background: url\(([^)]+)\)[^>]*>\s*</div>\s*'
                         r'<div class="chap-desc[^"]*">\s*<div>(.*?)</div>', home, re.S):
        href, img, title = m.groups()
        series.setdefault(href, {"href": href, "title": html.unescape(title).strip(), "img": img, "tags": set()})
    for href in re.findall(r'href="(/[^"/]+/v)"', home):
        series.setdefault(href, {"href": href, "title": None, "img": None, "tags": set()})
    for href, cat in re.findall(r'<a href="(/[^"/]+/v)"[^>]*item="([^"]+)-Item"', home):
        if cat in CATEGORY_TAGS and href in series:
            series[href]["tags"].add(CATEGORY_TAGS[cat])
    # Series featured on the public /ktantanim page (ignoring the site-wide menu links on every page).
    try:
        kt = get("/ktantanim")
        menu = set(re.findall(r'href="(/[^"/]+/v)"', get("/parasha")))
        for href in set(re.findall(r'href="(/[^"/]+/v)"', kt)) - menu:
            if href in series:
                series[href]["tags"].add("ktantanim")
    except Exception as e:  # optional enrichment
        print("warn: ktantanim page:", e, file=sys.stderr)

    def fetch(sr):
        t = get(sr["href"])
        eps = []
        for m in re.finditer(r'<a href="([^"]*/(\d+)/v)">\s*<div class="all-series-my-videos-wrapper">(.*?)</a>', t, re.S):
            _, idx, body = m.groups()
            img = re.search(r"url\(([^)]+)\)", body)
            divs = re.findall(r'<div style="font-size:(\d+)px[^"]*">(.*?)</div>', body, re.S)
            eps.append((int(idx), strip(divs[0][1]) if divs else "", strip(divs[1][1]) if len(divs) > 1 else "",
                        img.group(1) if img else ""))
        tt = re.search(r"<title>(.*?)\|", t, re.S)
        views = fetch_views([e[0] for e in eps])
        return sr, eps, views, (strip(tt.group(1)) if tt else None)

    with cf.ThreadPoolExecutor(6) as ex:
        pages = list(ex.map(fetch, series.values()))

    out = []
    for sr, eps, views, page_title in pages:
        if not eps:
            continue
        title = sr["title"] or page_title or urllib.parse.unquote(sr["href"]).strip("/")[:-2].replace("-", " ")
        sid_m = next((re.search(r"uploadimages/(\d+)/", e[3]) for e in eps if re.search(r"uploadimages/(\d+)/", e[3])), None)
        if not sid_m:
            continue
        sid = int(sid_m.group(1))
        poster = (sr["img"] or f"{BASE}/Content/Sets/{sid}/set_img_{sid}_a.png").split("?")[0]
        if sid == 40:  # the set image for "English" is a generic channel logo
            poster = f"{BASE}/uploadimages/{sid}/vod_kids_{eps[-1][0]}_nvb.jpg"
        n = len(eps)
        age = {}  # higher = older (pages list newest first)
        seasons = {}
        for pos, (idx, t, crumb, _) in enumerate(eps):
            if idx in age:
                continue
            age[idx] = pos
            m = re.search(r"עונה (\d+) › פרק (\d+)$", crumb)
            sn, en = (int(m.group(1)), int(m.group(2))) if m else (0, 0)
            seasons.setdefault(sn, []).append((en, idx, clean(t), views.get(idx, 0)))
        S_ = []
        for sn in sorted(seasons, key=lambda x: (x == 0, x)):
            L = seasons[sn]
            nums = [e[0] for e in L]
            oldest_first = lambda e: -age[e[1]]
            if sn and (len(nums) - len(set(nums))) / len(L) < 0.3:
                L.sort(key=lambda e: (e[0], oldest_first(e)))
            else:  # the site labels many episodes "פרק 1": fall back to publication order
                L.sort(key=oldest_first)
            S_.append([sn, [[e[1], i + 1, e[2], e[3]] for i, e in enumerate(L)]])
        tags = set(sr["tags"])
        if title in PARASHA:
            tags.add("parasha")
        slug = urllib.parse.unquote(sr["href"]).strip("/").rsplit("/v", 1)[0]
        out.append({"id": sid, "slug": clean(slug), "t": clean(title), "p": poster, "n": len(age),
                    "tags": sorted(tags), "s": S_,
                    "v": sum(e[3] for _, es in S_ for e in es)})

    out.sort(key=lambda s: (FLAGSHIP.index(s["t"]) if s["t"] in FLAGSHIP else 99, -s["n"]))
    total = sum(s["n"] for s in out)
    if len(out) < 40 or total < 2000:
        sys.exit(f"sanity check failed: {len(out)} series / {total} episodes - not writing")

    # Scrape the 8 public holiday pages (/hagim/*)
    series_by_slug = {s["slug"]: s for s in out}
    ep_thumbs = {}
    for s in out:
        for _, eps in s["s"]:
            for e in eps:
                ep_thumbs[e[0]] = f"{BASE}/uploadimages/{s['id']}/vod_kids_{e[0]}_nvb.jpg"

    def fetch_holiday(item):
        slug, title = item
        try:
            return slug, title, get(f"/hagim/{slug}")
        except Exception as e:
            print(f"warn: holiday {slug}: {e}", file=sys.stderr)
            return slug, title, ""

    with cf.ThreadPoolExecutor(4) as ex:
        holiday_pages = list(ex.map(fetch_holiday, HOLIDAYS))

    all_extras = {}
    holidays_out = []
    for slug, title, page_html in holiday_pages:
        if not page_html:
            continue
        ep_ids, extras = parse_holiday_page(slug, page_html, series_by_slug, ep_thumbs)
        for idx, info in extras.items():
            all_extras.setdefault(idx, info)
        if not ep_ids:
            continue
        poster = ""
        for idx in ep_ids:
            poster = ep_thumbs.get(idx) or (all_extras.get(idx) or {}).get("img", "")
            if poster:
                break
        holidays_out.append({"slug": slug, "t": title, "p": poster, "eps": ep_ids})

    extra_views = fetch_views(list(all_extras.keys())) if all_extras else {}
    extras_out = []
    for idx, info in all_extras.items():
        extras_out.append({"idx": idx, "t": info["t"], "img": info["img"], "v": extra_views.get(idx, 0)})

    # Verify every holiday episode resolves to either a series episode or a standalone extra
    valid_ids = set(ep_thumbs.keys()) | set(all_extras.keys())
    for h in holidays_out:
        missing = [i for i in h["eps"] if i not in valid_ids]
        if missing:
            sys.exit(f"holiday {h['slug']} has unresolved episode IDs: {missing}")

    cat = {"v": 3, "top": 10, "series": out, "extras": extras_out, "holidays": holidays_out}
    os.makedirs(OUT_DIR, exist_ok=True)
    with open(os.path.join(OUT_DIR, "catalog.json"), "w", encoding="utf-8") as f:
        json.dump(cat, f, ensure_ascii=False, separators=(",", ":"))
    lines = [f"T\t{cat['top']}"]
    for s in out:
        lines.append("\t".join(["S", str(s["id"]), s["slug"], s["t"], s["p"], str(s["n"]), ",".join(s["tags"]), str(s["v"])]))
        for sn, eps in s["s"]:
            lines.append(f"N\t{sn}")
            lines.extend(f"E\t{idx}\t{num}\t{t}\t{v}" for idx, num, t, v in eps)
    for ex in extras_out:
        lines.append("\t".join(["X", str(ex["idx"]), ex["t"], ex["img"], str(ex["v"])]))
    for h in holidays_out:
        lines.append("\t".join(["H", h["slug"], h["t"], h["p"], ",".join(str(i) for i in h["eps"])]))
    tsv = "\n".join(lines) + "\n"
    for path in (os.path.join(OUT_DIR, "catalog.tsv"), ASSET):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            f.write(tsv)
    kt = [s["t"] for s in out if "ktantanim" in s["tags"]]
    pa = [s["t"] for s in out if "parasha" in s["tags"]]
    nz = sum(1 for s in out for _, es in s["s"] for e in es if e[3] > 0)
    print(f"series with views={sum(1 for s in out if s['v'] > 0)} episodes with views={nz}")
    print(f"series={len(out)} episodes={total} extras={len(extras_out)} holidays={len(holidays_out)} ktantanim={len(kt)} parasha={len(pa)} tsv_bytes={len(tsv.encode())}")
    for h in holidays_out:
        print(f"  holiday {h['slug']} ({h['t']}): {len(h['eps'])} eps, poster={h['p']}")
    print("ktantanim:", ", ".join(kt))
    print("parasha:", ", ".join(pa))


if __name__ == "__main__":
    main()
