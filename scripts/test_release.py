import tempfile
import unittest
from datetime import date
from pathlib import Path

import release

LOG = "# Changelog\n\n## Unreleased\n\n- New thing.\n\n## 1.0.0, 1 January 2026\n\n- First.\n"


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.root = Path(folder.name)
        self.put(release.APP, 'val appVersion = "1.0.0"\n')
        self.put(release.HELPER, '__version__ = "1.0.0"\n')
        self.put(release.CHANGELOG, LOG)

    def put(self, name, text):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")

    def test_a_new_version_reaches_every_place(self):
        release.prepare(self.root, "1.1.0", date(2026, 2, 3))
        self.assertEqual(release.current(self.root), "1.1.0")
        self.assertIn("## 1.1.0, 3 February 2026\n\n- New thing.", release.read(self.root, release.CHANGELOG))
        self.assertEqual(release.notes(self.root), "- New thing.")

    def test_it_refuses_an_old_or_odd_number_and_changes_nothing(self):
        for version in ("1.0.0", "0.9.0", "1.1", "v1.1.0", "1.100.0"):
            with self.subTest(version), self.assertRaises(release.Problem):
                release.prepare(self.root, version, date(2026, 2, 3))
        self.assertEqual(release.read(self.root, release.CHANGELOG), LOG)

    def test_it_refuses_a_release_without_changes(self):
        self.put(release.CHANGELOG, "# Changelog\n\n## Unreleased\n\n## 1.0.0\n\n- First.\n")
        with self.assertRaises(release.Problem):
            release.prepare(self.root, "1.1.0", date(2026, 2, 3))

    def test_versions_that_differ_are_a_problem(self):
        self.put(release.HELPER, '__version__ = "1.0.1"\n')
        with self.assertRaises(release.Problem):
            release.current(self.root)

    def test_one_version_is_not_taken_for_another(self):
        self.assertIsNone(release.section("## 1.0.10, 1 May 2026\n\n- Other.\n", "## 1.0.1"))


if __name__ == "__main__":
    unittest.main()
