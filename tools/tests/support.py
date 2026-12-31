"""Shared by the tool tests: loading a tool, fixture batches, and a base test case.

Run all of them from the repository root (standard library only; no app, no database):

    python3 -m unittest discover -s tools/tests        # or: ./gradlew toolTests; `./gradlew test` runs them too

Conventions: one test file per tool, `tools/ladder-report.py` -> `tools/tests/test_ladder_report.py` (underscores,
because a test file has to be importable). This file holds no tests, so its name does not start with `test_`.
A tool keeps its main() behind `if __name__ == "__main__":`, so that a test can import it. Fixtures live in a temp directory and the tools' ROOT is pointed there: the real `.simulations/` is never touched.
"""
import contextlib
import gzip
import importlib.util
import io
import json
import os
import shutil
import sys
import tempfile
import unittest
import urllib.parse
from unittest import mock

TOOLS = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, TOOLS)  # the tools import each other by module name

import ratings_io  # noqa: E402

DECKS = [
    ("u1", "Deck One"), ("u2", "Deck Two"), ("u3", "Deck Three"), ("u4", "Deck Four"),
]
UUIDS = [u for u, _ in DECKS]


def load_tool(filename):
    """A tool as a module. Most have a hyphen in their name, so a plain `import` cannot reach them."""
    name = filename[:-len(".py")].replace("-", "_")
    if name in sys.modules:
        return sys.modules[name]
    spec = importlib.util.spec_from_file_location(name, os.path.join(TOOLS, filename))
    module = importlib.util.module_from_spec(spec)
    sys.modules[name] = module
    spec.loader.exec_module(module)
    return module


def run_tool(module, *args):
    """The tool's main() as if started from the command line with [args]."""
    with mock.patch.object(sys, "argv", [os.path.basename(module.__file__), *args]):
        return module.main()


def output_of(function, *args):
    """What [function] printed."""
    with contextlib.redirect_stdout(io.StringIO()) as out:
        function(*args)
    return out.getvalue()


class FakeApi:
    """Stands in for the running app: the decks, their cards, the pools and a rule that decides each match."""

    def __init__(self, decks, pools=None, winner=lambda deck_a, deck_b, query: 0, result=None):
        self.decks = decks  # {uuid: (name, [card ids])}
        self.pools = pools or {"cota": list(decks), "all": list(decks)}
        self.winner = winner
        self.result = result or (lambda deck_a, deck_b, query: {})
        self.requests = []
        self.post_bodies = []

    def get(self, path, debug=False):
        self.requests.append(path)
        url = urllib.parse.urlsplit(path)
        parts = url.path.strip("/").split("/")[1:]  # without "api"
        query = {k: v[0] for k, v in urllib.parse.parse_qs(url.query).items()}
        if parts == ["decks"]:
            return [{"uuid": u, "name": n, "houses": ["DIS"]} for u, (n, _) in self.decks.items()]
        if parts[0] == "decks":
            name, cards = self.decks[parts[1]]
            return {"uuid": parts[1], "name": name, "houses": ["DIS"],
                    "cards": [{"cardId": c, "house": "DIS", "count": 1} for c in cards]}
        if parts[0] == "pools":
            return {"deckUuids": self.pools[parts[1]]}
        if parts[0] == "simulate":
            a, b = parts[1], parts[2]
            match = {"winnerIndex": self.winner(a, b, query), "rounds": 10, "statistics": [{}, {}]}
            match.update(self.result(a, b, query))
            return match
        raise AssertionError("unexpected request " + path)

    def post(self, path, body):
        """POST /api/simulate/batch: every match through the same winner rule as the GET path."""
        self.requests.append(path)
        self.post_bodies.append(body)
        parts = path.strip("/").split("/")[1:]
        if parts == ["simulate", "batch"]:
            results = []
            for spec in body["matches"]:
                match = {"winnerIndex": self.winner(spec["deckA"], spec["deckB"], spec),
                         "rounds": 10, "statistics": [{}, {}]}
                match.update(self.result(spec["deckA"], spec["deckB"], spec))
                results.append(match)
            return {"results": results}
        raise AssertionError("unexpected request " + path)


def write_json(path, data):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f)


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


class Fixture:
    """Builds a temp repo root with .simulations/<uuid>/ batches and a docs/deck-pool dir."""

    def __init__(self):
        self.root = tempfile.mkdtemp(prefix="ladder-tools-test-")
        self.sim = os.path.join(self.root, ".simulations")
        self.deck_pool = os.path.join(self.root, "docs", "deck-pool")
        os.makedirs(self.sim)
        os.makedirs(self.deck_pool)

    def close(self):
        shutil.rmtree(self.root, ignore_errors=True)

    def batch(self, uuid, *, ratings=None, matches=(), completed="2026-01-01T00:00:00Z",
              created="2026-01-01T00:00:00Z", failed=0, status="COMPLETED",
              config=(30, "tactical", True), pool=UUIDS, scale=2, draw=0,
              batch_type="MULTI_DECK", legacy=False, report=False):
        bdir = os.path.join(self.sim, uuid)
        os.makedirs(bdir, exist_ok=True)
        pool_entries = [{"uuid": u, "name": n} for u, n in zip(pool, [d for _, d in DECKS[:len(pool)]])]
        write_json(os.path.join(bdir, "batch.json"), {
            "uuid": uuid, "status": status, "batchType": batch_type, "ai": config[1],
            "matchesPerPairing": config[0], "seatAlternation": config[2],
            "completedCount": len(matches), "failedCount": failed, "draws": draw,
            "avgRounds": 10.0, "avgFidelity": 99.0, "completedAt": completed, "createdAt": created,
            "deckPool": pool_entries,
        })
        if ratings:
            out = []
            for u, aember, wins in ratings:
                r = {"deckUuid": u, "deckName": dict(DECKS)[u], "wins": wins, "losses": 0,
                     "draws": 0, "matches": wins, "winRate": 1.0, "sos": 0.5,
                     "bradleyTerry": 1.0, "aemberScore": aember,
                     "aemberScoreLow": aember - 2, "aemberScoreHigh": aember + 2,
                     "lowConfidence": False}
                if scale == 2:
                    r["scaleVersion"] = 2
                out.append(r)
            write_json(os.path.join(bdir, "ratings.json"), out)
        results = [{"deckUuidA": a, "deckUuidB": b, "winnerIndex": winner,
                    "endCause": "KEYS" if winner in (0, 1) else "TIMEOUT"} for a, b, winner in matches]
        if legacy:
            for i, result in enumerate(results, 1):
                msub = os.path.join(bdir, "matches", f"{i:04d}")
                os.makedirs(msub)
                write_json(os.path.join(msub, "result.json"), result)
        elif results:
            # The journal layout: one minified JSON line per match, compressed.
            with gzip.open(os.path.join(bdir, "matches.jsonl.gz"), "wt", encoding="utf-8") as f:
                f.writelines(json.dumps(r, separators=(",", ":")) + "\n" for r in results)
        if report:
            write_json(os.path.join(bdir, "fidelity-cards.json"), [])
        return bdir

    def pool(self, name, uuids):
        """A stored deck pool, as the cleaner reads them from pools/<name>.json."""
        os.makedirs(os.path.join(self.sim, "pools"), exist_ok=True)
        write_json(os.path.join(self.sim, "pools", name + ".json"), {"deckUuids": list(uuids)})


class ToolTestCase(unittest.TestCase):
    """A fresh fixture root per test, with the shared ratings reader already pointed at it."""

    def setUp(self):
        self.fx = Fixture()
        self.addCleanup(self.fx.close)
        self.patch_root(ratings_io)

    def patch_root(self, module):
        """Point [module]'s ROOT at the fixture until the test ends."""
        patcher = mock.patch.object(module, "ROOT", self.fx.root)
        patcher.start()
        self.addCleanup(patcher.stop)
        return module

    def tool(self, filename):
        """A tool that reads the repository through its ROOT."""
        return self.patch_root(load_tool(filename))
