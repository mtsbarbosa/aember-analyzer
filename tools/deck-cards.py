#!/usr/bin/env python3
"""Print a deck's card list grouped by house, with type/power/amber from the catalog JSON.
Usage: tools/deck-cards.py "<name substring>"   (app must be running)"""
import json, sys, urllib.request, os

B = os.environ.get("BASE_URL", "http://localhost:8080")
PACKS = os.path.expanduser("~/work/keyteki/master-vault-data/packs")


def get(path):
    return json.load(urllib.request.urlopen(B + path))


def main():
    decks = [d for d in get("/api/decks") if sys.argv[1].lower() in d["name"].lower()]
    d = get("/api/decks/" + decks[0]["uuid"])
    pack = {}
    for _set in ("CotA", "AoA", "WC", "MM"):  # later sets last: a reprint shows its newest printing
        pack.update({c["id"]: c for c in json.load(open(os.path.join(PACKS, f"{_set}.json")))["cards"]})
    print(d["name"], d["houses"])
    for h in d["houses"]:
        print(f"\n{h}")
        for c in sorted((c for c in d["cards"] if c["house"] == h), key=lambda c: c["cardId"]):
            k = pack.get(c["cardId"], {})
            print(f"  {c['count']}x {c['cardId']:28} {k.get('type','?'):9} pow={k.get('power')} A={k.get('amber')}  {(k.get('text') or '')[:90]}")


if __name__ == "__main__":
    main()
