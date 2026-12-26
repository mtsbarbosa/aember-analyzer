#!/usr/bin/env python3
"""Convert published ladder pages to the external-asset layout.

One-off migration for pages generated before tools/ladder-html.py moved the
stylesheet and app script into shared ladder.css / ladder.js files next to the
page. Every page's inline blocks are checked against the template's (they are
byte-identical in all published pages; a mismatch exits 1 with the file list)
and replaced with <link>/<script src> references. Safe to re-run: pages that
already reference the assets are skipped, and the asset files are only written
when their content differs.

Usage:
  python3 tools/ladder-html-retrofit.py [paths...]   # default: docs/deck-pool/*-ladder.html
"""
import glob
import os
import re
import sys

TOOLS = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(TOOLS)
TEMPLATE = os.path.join(TOOLS, "ladder-html.template.html")
CSS_BLOCK = re.compile(r"<style>(.*?)</style>", re.S)
JS_BLOCK = re.compile(r"<script>(.*?)</script>", re.S)


def template_blocks():
    t = open(TEMPLATE, encoding="utf-8").read()
    return CSS_BLOCK.search(t).group(1).strip("\n") + "\n", JS_BLOCK.findall(t)[-1]


def main():
    paths = sys.argv[1:] or sorted(glob.glob(os.path.join(ROOT, "docs", "deck-pool", "*-ladder.html")))
    css, js = template_blocks()
    converted = skipped = 0
    mismatches, written = [], []
    asset_dirs = set()
    for path in paths:
        page = open(path, encoding="utf-8").read()
        if 'href="ladder.css"' in page:
            skipped += 1
            continue
        m, blocks = CSS_BLOCK.search(page), JS_BLOCK.findall(page)
        if not m or not blocks or m.group(1).strip("\n") + "\n" != css or blocks[-1] != js:
            mismatches.append(path)
            continue
        asset_dirs.add(os.path.dirname(path) or ".")
        html = CSS_BLOCK.sub('<link rel="stylesheet" href="ladder.css">', page, count=1)
        open(path, "w", encoding="utf-8").write(JS_BLOCK.sub('<script src="ladder.js"></script>', html, count=1))
        converted += 1
    if mismatches:
        print("inline blocks differ from the template; not converted:")
        for p in mismatches:
            print(" ", p)
        return 1
    if not paths:
        print("no pages found")
        return 1
    for dirn in asset_dirs:
        for name, text in (("ladder.css", css), ("ladder.js", js)):
            target = os.path.join(dirn, name)
            try:
                if open(target, encoding="utf-8").read() == text:
                    continue
            except FileNotFoundError:
                pass
            written.append(target)
            open(target, "w", encoding="utf-8").write(text)
    print(f"converted {converted}, already external {skipped}"
          + (f"; wrote assets {', '.join(sorted(written))}" if written else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())
