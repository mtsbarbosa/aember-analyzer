#!/usr/bin/env python3
"""Proves a TacticalAI refactor changes no decision: records verbose match logs, then compares them.

Needs the app running. Restart it between a code change and `compare`.

  tools/ai-trace.py record baseline       # play the fixed match set and store the logs
  tools/ai-trace.py compare baseline      # replay it and report every match whose log differs

The match set covers every deck of the `all` pool under the default profile, plus smaller sets under
the other profiles and with the AI switches flipped, so branches the ladder never reaches are played too.
`--ignore-note-order` compares the comma-separated segments of each AI decision line as a set.
"""
import argparse, gzip, json, os, sys, urllib.parse, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = os.environ.get("BASE_URL", "http://localhost:8080")
import sim_stats
DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".simulations", "ai-trace")

EXPERIMENTS = "conditionalHold=true,burstHold=true,bankRestraint=true,tmtpComboDeny=true"
OFF = [
    "situationalValuation", "wipeWasteAvoidance", "wipeByCount", "mostPowerfulWipe", "wipeChainAware",
    "houseSituational", "houseDenialSymbol", "houseStealAware", "fightForecast", "alphaOmegaOrder", "aoaWipes",
    "fightTiming",
]
ALL_OFF = OFF + [
    "shuffleSmart", "mimicryHold", "discardPickSmart", "seedTiming", "damagerCombo", "leaveStealGate",
    "upgradeTargeting", "purgeOwnCreatures", "captureAwareReap", "gangKill", "protectorPlacement", "bounceCaptured",
    "replayBounce", "grommidExit", "ariseSmartHouse", "ariseDiscardWhenDead", "archiveDeadArise", "grommidTiming",
    "chotaHoldAsKeyCheat", "abductionCountsReturned", "drawBeforeCheat", "halvingGate", "jammerTiming",
    "masterplanKeyCheat", "selfAmberCost", "mulligan", "creatureTriggerSequencing", "reapStealTiming",
    "ownRemovalGuard", "vezymaSelective", "useCountTiming", "creatureActionByEffect",
]


def off(names):
    return "tactical:" + ",".join(n + "=false" for n in names)


# label -> (ai spec, opponent offsets in the pool: one match per deck and offset)
PROFILES = {
    "default": ("tactical", (1, 2, 5, 11, 17, 23, 29, 37)),
    "aggressive": ("aggressive", (3, 13)),
    "economic": ("economic", (7, 31)),
    "experiments": ("tactical:" + EXPERIMENTS + ",leaveStealNeedsLead=true,purgeOwnDecks=*", (1, 9, 19, 41)),
    "combo-only": ("tactical:conditionalHold=true,tmtpComboDeny=true,tmtpHold=false,fogbankHold=false", (4, 21)),
    "off": (off(OFF), (1, 15, 27)),
    "all-off": (off(ALL_OFF), (6, 33)),
}


def get(path, debug=False):
    req = urllib.request.Request(BASE + path, headers={"X-Debug": "true"} if debug else {})
    return json.load(urllib.request.urlopen(req, timeout=300))


def matches():
    decks = sorted(get("/api/pools/all")["deckUuids"])
    for label, (ai, offsets) in PROFILES.items():
        for k in offsets:
            for i, a in enumerate(decks):
                yield f"{label} {i} {k}", a, decks[(i + k) % len(decks)], 1000 * k + i, ai


def play(match):
    key, a, b, seed, ai = match
    q = urllib.parse.urlencode({"seed": seed, "aiA": ai, "aiB": ai})
    log = get(f"/api/simulate/{a}/{b}?{q}", debug=True)["gameState"]["log"]
    return key, [f"{e.get('round')} {e['message']}" for e in log]


def unordered(line):
    if "tactical AI: " not in line:
        return line
    head, sep, tail = line.rpartition(" (score=")
    return (sorted(head.split(", ")), tail) if sep else sorted(line.split(", "))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("mode", choices=["record", "compare"])
    ap.add_argument("label")
    ap.add_argument("--ignore-note-order", action="store_true")
    ap.add_argument("--workers", type=int, default=12)
    a = ap.parse_args()
    path = os.path.join(DIR, a.label + ".json.gz")
    with ThreadPoolExecutor(a.workers) as pool:
        logs = dict(pool.map(play, matches()))
    lines = sum(map(len, logs.values()))
    if a.mode == "record":
        os.makedirs(DIR, exist_ok=True)
        with gzip.open(path, "wt") as f:
            json.dump(logs, f)
        print(f"recorded {len(logs)} matches, {lines} log lines -> {os.path.normpath(path)}")
        return
    with gzip.open(path, "rt") as f:
        old = json.load(f)
    norm = unordered if a.ignore_note_order else (lambda line: line)
    bad = []
    for key in sorted(set(old) | set(logs)):
        x, y = old.get(key, []), logs.get(key, [])
        n = next((i for i, (p, q) in enumerate(zip(x, y)) if norm(p) != norm(q)), None)
        if n is None and len(x) != len(y):
            n = min(len(x), len(y))
        if n is not None:
            bad.append((key, n, x[n] if n < len(x) else "<end>", y[n] if n < len(y) else "<end>"))
    print(f"{len(logs)} matches, {lines} log lines, {len(bad)} differ")
    for key, n, x, y in bad[:5]:
        print(f"-- [{key}] line {n}\n   was: {x}\n   now: {y}")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    sim_stats.track("trace")  # counted in docs/statistics.md
    main()
