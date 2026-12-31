import unittest

from support import UUIDS, ToolTestCase, ratings_io


class RatingsIoTest(ToolTestCase):
    def test_legacy_scale_conversion(self):
        self.fx.batch("legacy", ratings=[(UUIDS[0], 60.0, 10)], scale=1)
        r = ratings_io.load_ratings("legacy")[0]
        expected = 50.0 + (60.0 - 50.0) * ratings_io.LEGACY_TO_CURRENT
        self.assertAlmostEqual(r["aemberScore"], expected, places=9)
        self.assertEqual(r["scaleVersion"], ratings_io.CURRENT_SCALE)

    def test_current_scale_untouched(self):
        self.fx.batch("modern", ratings=[(UUIDS[0], 61.5, 10)], scale=2)
        r = ratings_io.load_ratings("modern")[0]
        self.assertAlmostEqual(r["aemberScore"], 61.5)
        self.assertAlmostEqual(r["aemberScoreLow"], 59.5)


if __name__ == "__main__":
    unittest.main()
