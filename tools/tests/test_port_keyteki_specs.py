import os
import shutil
import subprocess
import tempfile
import unittest

from support import TOOLS, read

SPEC = """describe('Punch', function () {
    integration();
    beforeEach(function () {
        this.setupTest({
            player1: {
                house: 'brobnar',
                amber: 2,
                hand: ['punch']
            },
            player2: {
                inPlay: ['troll']
            }
        });
    });

    it('should deal damage', function () {
        this.player1.play(this.punch);
        this.player1.clickCard(this.troll);
    });
});
"""


@unittest.skipUnless(shutil.which("node"), "node is not installed")
class PortKeytekiSpecsTest(unittest.TestCase):
    """port-keyteki-specs.mjs, run on a small spec."""

    def test_skeleton_keeps_the_setup_and_fails_until_finished(self):
        with tempfile.TemporaryDirectory() as root:
            spec = os.path.join(root, "Punch.spec.js")
            with open(spec, "w") as f:
                f.write(SPEC)
            out = os.path.join(root, "out")
            subprocess.run(["node", os.path.join(TOOLS, "port-keyteki-specs.mjs"), spec, "--out-dir", out],
                           capture_output=True, check=True)
            kotlin = read(os.path.join(out, "PunchParityTest.kt"))
        self.assertIn("fun `should deal damage`()", kotlin)
        self.assertIn("house(House.BROBNAR)", kotlin)
        self.assertIn('hand("punch")', kotlin)
        self.assertIn('player1.play("punch")', kotlin)
        self.assertIn("// TODO player1: this.player1.clickCard(this.troll);", kotlin)
        self.assertIn('error("TODO', kotlin)


if __name__ == "__main__":
    unittest.main()
