import json
import os
import shutil
import subprocess
import tempfile
import unittest

from support import TOOLS, read

FAKE_CURL = """#!/usr/bin/env bash
printf '%s\\n' "$@" > "$CALLS/curl.args"
echo "$RESPONSE"
"""
FAKE_STATS = """import os, sys
with open(os.path.join(os.environ["CALLS"], "stats"), "w") as f:
    f.write(" ".join(sys.argv[1:]))
"""


FAKE_BASELINE = """import os, sys
with open(os.path.join(os.environ["CALLS"], "baseline"), "w") as f:
    f.write(" ".join(sys.argv[1:]))
"""


class RerunLadderTest(unittest.TestCase):
    """curl and sim_stats.py are stand-ins: no app is called and no statistics are written."""

    def setUp(self):
        scratch = tempfile.TemporaryDirectory()
        self.addCleanup(scratch.cleanup)
        self.dir = scratch.name
        shutil.copy(os.path.join(TOOLS, "rerun-ladder.sh"), self.dir)
        for name, text in (("curl", FAKE_CURL), ("sim_stats.py", FAKE_STATS),
                           ("ladder-baseline.py", FAKE_BASELINE)):
            path = os.path.join(self.dir, name)
            with open(path, "w") as f:
                f.write(text)
            os.chmod(path, 0o755)

    def rerun(self, response, **env):
        environment = {"PATH": self.dir + os.pathsep + os.environ["PATH"], "CALLS": self.dir,
                       "RESPONSE": response, **env}
        done = subprocess.run(["bash", os.path.join(self.dir, "rerun-ladder.sh")], env=environment,
                              capture_output=True, text=True, check=True)
        curl = read(os.path.join(self.dir, "curl.args")).splitlines()
        return done.stdout, curl, read(os.path.join(self.dir, "stats"))

    def test_sends_the_settings_and_counts_the_matches(self):
        response = '{"completedCount": 40, "failedCount": 2}'
        out, curl, stats = self.rerun(response, POOL="aoa", PAIRINGS="5", SEED="7")
        self.assertEqual(out.strip(), response)          # stdout stays clean JSON for jq
        self.assertIn("http://localhost:8080/api/ladder/rerun", curl)
        body = json.loads(curl[curl.index("-d") + 1])
        self.assertEqual(body, {"pool": "aoa", "matchesPerPairing": 5, "baseSeed": 7, "ai": "tactical",
                                "timeoutSeconds": 1800})
        self.assertEqual(stats, "add ladder 42")
        self.assertEqual(read(os.path.join(self.dir, "baseline")), "restore")

    def test_an_error_answer_counts_nothing_and_does_not_fail(self):
        _, _, stats = self.rerun('{"error": "busy"}')
        self.assertEqual(stats, "add ladder 0")


if __name__ == "__main__":
    unittest.main()
