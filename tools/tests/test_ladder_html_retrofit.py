import os
import shutil
import subprocess
import tempfile
import unittest

from support import ToolTestCase, load_tool, read, run_tool


class LadderHtmlRetrofitTest(ToolTestCase):
    def setUp(self):
        super().setUp()
        self.retrofit = load_tool("ladder-html-retrofit.py")
        self.page_path = os.path.join(self.fx.deck_pool, "cota-ladder.html")

    def old_style_page(self, payload='{"decks":[]}'):
        """A page in the pre-externalisation layout: the template with inline style/script."""
        template = read(load_tool("ladder-html.py").TEMPLATE)
        return template.replace("__TITLE__", "T").replace("__DATA__", payload)

    def write_page(self, text):
        with open(self.page_path, "w") as f:
            f.write(text)

    def test_moves_style_and_script_out(self):
        self.write_page(self.old_style_page())
        self.assertEqual(run_tool(self.retrofit, self.page_path), 0)
        self.assertEqual(run_tool(self.retrofit, self.page_path), 0)   # idempotent
        page = read(self.page_path)
        self.assertIn('<link rel="stylesheet" href="ladder.css">', page)
        self.assertIn('<script src="ladder.js"></script>', page)
        self.assertNotIn("<style>", page)
        self.assertIn('"decks":[]', page)      # the data payload stays inline
        self.assertIn(":root", read(os.path.join(self.fx.deck_pool, "ladder.css")))
        node = shutil.which("node")
        if node:
            with tempfile.NamedTemporaryFile("w", suffix=".js", delete=False) as f:
                f.write(read(os.path.join(self.fx.deck_pool, "ladder.js")))
            self.addCleanup(os.unlink, f.name)
            subprocess.run([node, "--check", f.name], check=True, capture_output=True)

    def test_skips_differing_page(self):
        self.write_page(self.old_style_page().replace(":root {", ":root,x {"))
        self.assertEqual(run_tool(self.retrofit, self.page_path), 1)
        self.assertIn("<style>", read(self.page_path))     # untouched on mismatch
        self.assertFalse(os.path.exists(os.path.join(self.fx.deck_pool, "ladder.css")))


if __name__ == "__main__":
    unittest.main()
