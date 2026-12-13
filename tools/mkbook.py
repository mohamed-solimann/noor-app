#!/usr/bin/env python3
"""Build a library PDF from Arabic Wikisource text.

The app's library reader renders whatever PDF it is given (PdfRenderer, page count read from the
file), so the free edition of a classical work can be typeset here instead of shipping somebody's
copyrighted scan. Every book gets a first page that states the work, the author, the Wikisource
page it came from, the licence and the date it was fetched, so the attribution travels with the
file.

Usage: python3 tools/mkbook.py --config tools/books.json --book nawawi
"""
import argparse
import base64
import html
import json
import re
import subprocess
import sys
import tempfile
import time
import urllib.parse
import urllib.request
from pathlib import Path

API = "https://ar.wikisource.org/w/api.php"
UA = "MasiraApp/1.0 (book typesetting; contact mohamed.solimann01@gmail.com)"


CACHE = Path(__file__).resolve().parent / ".bookcache"
CACHE.mkdir(exist_ok=True)
_last = [0.0]


def api(params):
    """Wikisource rate-limits hard: throttle, cache every response, and back off on 429."""
    params = dict(params, format="json")
    key = str(abs(hash(json.dumps(params, sort_keys=True, ensure_ascii=False))))
    cached = CACHE / (key + ".json")
    if cached.exists():
        return json.loads(cached.read_text())
    url = API + "?" + urllib.parse.urlencode(params)
    for attempt in range(5):
        wait = 0.4 - (time.time() - _last[0])
        if wait > 0:
            time.sleep(wait)
        _last[0] = time.time()
        req = urllib.request.Request(url, headers={"User-Agent": UA})
        try:
            with urllib.request.urlopen(req, timeout=40) as r:
                data = json.load(r)
            cached.write_text(json.dumps(data, ensure_ascii=False))
            return data
        except urllib.error.HTTPError as e:
            if e.code == 429 and attempt < 4:
                time.sleep(3 * (attempt + 1))
                continue
            raise
    raise SystemExit("wikisource kept returning 429")


def page_html(title):
    d = api({"action": "parse", "page": title, "prop": "text", "redirects": "1"})
    if "parse" not in d:
        raise SystemExit(f"cannot fetch {title}: {d.get('error')}")
    return d["parse"]["text"]["*"]


def subpages(prefix):
    out, cont = [], {}
    while True:
        d = api(dict({"action": "query", "list": "allpages", "apprefix": prefix,
                      "aplimit": "500"}, **cont))
        out += [p["title"] for p in d["query"]["allpages"]]
        if "continue" not in d:
            break
        cont = d["continue"]
    return out


def natural_key(t):
    return [int(x) if x.isdigit() else x for x in re.split(r"(\d+)", t)]


DROP = re.compile(r"<(script|style|sup|table)[^>]*>.*?</\1>", re.S)
BLOCK = re.compile(r"</(p|div|h1|h2|h3|h4|li|dd|dt|blockquote|tr)>", re.I)


def to_paragraphs(raw):
    body = DROP.sub(" ", raw)
    body = re.sub(r"<span class=\"pagenum[^>]*>.*?</span>", " ", body, flags=re.S)
    body = re.sub(r"<[^>]*class=\"[^\"]*(mw-editsection|reference|noprint|ws-noexport)[^\"]*\"[^>]*>.*?</[^>]+>",
                  " ", body, flags=re.S)
    body = BLOCK.sub("\n", body)
    body = re.sub(r"<br\s*/?>", "\n", body, flags=re.I)
    body = re.sub(r"<[^>]+>", "", body)
    body = html.unescape(body)
    lines = []
    for line in body.split("\n"):
        line = re.sub(r"[ \t\u00a0]+", " ", line).strip()
        if not line:
            continue
        if re.fullmatch(r"[0-9٠-٩\s\.\-]{1,6}", line):
            continue
        lines.append(line)
    return lines


def collect(cfg):
    """Text of the work, in reading order, following subpages when the work is split."""
    titles = []
    main = page_html(cfg["page"])
    main_lines = to_paragraphs(main)
    if cfg.get("pages"):
        titles = list(cfg["pages"])
    elif cfg.get("prefixes"):
        titles = []
        for pre in cfg["prefixes"]:
            titles += sorted(subpages(pre), key=natural_key)
        skip = cfg.get("skip")
        if skip:
            titles = [t for t in titles if not re.search(skip, t)]
    elif cfg.get("split"):
        prefix = cfg["page"].rstrip("/") + "/"
        subs = sorted(subpages(prefix), key=natural_key)
        skip = cfg.get("skip")
        if skip:
            subs = [t for t in subs if not re.search(skip, t)]
        if not subs:
            raise SystemExit(f"no subpages under {prefix}")
        titles = subs
    chunks = [("", main_lines)]
    for t in titles:
        try:
            chunks.append((t, to_paragraphs(page_html(t))))
        except SystemExit as e:
            print(f"  skip {t}: {e}", file=sys.stderr)
    return chunks


def html_doc(cfg, chunks, font_css):
    parts = [f"""<!DOCTYPE html><html lang="ar" dir="rtl"><head><meta charset="utf-8">
<style>
{font_css}
@page {{ size: A5; margin: 14mm 13mm 15mm 13mm;
  @bottom-center {{ content: counter(page); }} }}
body {{ font-family: 'Cairo', serif; font-size: 11.2pt; line-height: 1.95; color: #1b1b18; }}
h1 {{ font-size: 20pt; text-align: center; margin: 0 0 6pt; }}
h2 {{ font-size: 13.5pt; color: #0E4034; margin: 14pt 0 4pt; page-break-after: avoid; }}
p {{ margin: 0 0 5pt; text-align: justify; }}
.cover {{ page-break-after: always; text-align: center; padding-top: 18mm; }}
.cover .rule {{ border-top: 1px solid #B89D56; margin: 10pt 12mm; }}
.cover .small {{ font-size: 10pt; color: #4a4a44; line-height: 1.8; text-align: center; }}
.cover .lic {{ font-size: 9pt; color: #6b6b60; text-align: center; margin-top: 10pt; }}
</style></head><body>
<div class="cover">
  <h1>{html.escape(cfg['title'])}</h1>
  <p class="small">{html.escape(cfg['author'])}</p>
  <div class="rule"></div>
  <p class="small">{html.escape(cfg['note'])}</p>
  <div class="rule"></div>
  <p class="lic">المصدر: <span dir="ltr">{html.escape(cfg['source'])}</span><br>
  الرخصة: {html.escape(cfg['licence'])}<br>
  تاريخ النسخ: {cfg['fetched']}</p>
</div>
"""]
    for title, lines in chunks:
        if title and cfg.get("split"):
            heading = title.split("/")[-1]
            parts.append(f"<h2>{html.escape(heading)}</h2>")
        for line in lines:
            parts.append(f"<p>{html.escape(line)}</p>")
    parts.append("</body></html>")
    return "".join(parts)


def font_face(name, path):
    data = base64.b64encode(Path(path).read_bytes()).decode()
    return (f"@font-face {{ font-family: '{name}'; "
            f"src: url(data:font/ttf;base64,{data}) format('truetype'); }}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--config", required=True)
    ap.add_argument("--book", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--font", default=None)
    a = ap.parse_args()

    cfg = json.loads(Path(a.config).read_text())["books"][a.book]
    cfg = dict(cfg)
    cfg.setdefault("fetched", time.strftime("%Y-%m-%d"))
    print(f"collecting {cfg['title']} …")
    chunks = collect(cfg)
    total = sum(len(c[1]) for c in chunks)
    print(f"  {len(chunks)} pages/chunks, {total} paragraphs")

    font_css = ""
    if a.font:
        font_css = font_face("Cairo", a.font)
    doc = html_doc(cfg, chunks, font_css)
    with tempfile.TemporaryDirectory() as td:
        hp = Path(td) / "book.html"
        hp.write_text(doc, encoding="utf-8")
        subprocess.run([
            "google-chrome", "--headless", "--disable-gpu", "--no-sandbox",
            "--no-pdf-header-footer", "--virtual-time-budget=20000",
            f"--print-to-pdf={a.out}", f"file://{hp}"
        ], check=True, capture_output=True)
    size = Path(a.out).stat().st_size
    print(f"wrote {a.out} ({size/1024/1024:.1f} MB)")


if __name__ == "__main__":
    main()
