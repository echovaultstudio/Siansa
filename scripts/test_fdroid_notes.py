"""fdroid_notes: the F-Droid repo's What's new is the text Google Play gets (issue #1811)."""
import os
import tempfile
import unittest

import fdroid_notes


class FdroidNotesTest(unittest.TestCase):
    def setUp(self):
        self.dir = tempfile.TemporaryDirectory()
        self.root = self.dir.name

    def tearDown(self):
        self.dir.cleanup()

    def write(self, path, text):
        full = os.path.join(self.root, path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "w", encoding="utf-8") as f:
            f.write(text)

    def test_the_note_written_for_play_comes_first(self):
        self.write("notes/1.11.0.md", "### Added\n- **Backups** to Siansa Beats\n")
        self.write("play-notes/1.11.0.md", "Scheduled backups to your Siansa Beats server. Plus many fixes.\n")
        self.assertEqual("Scheduled backups to your Siansa Beats server. Plus many fixes.", fdroid_notes.notes("1.11.0", self.root))

    def test_else_the_releases_own_notes_as_plain_text(self):
        self.write("notes/1.12.0.md", "### Fixed\n- **Go to artist** opens the artist again\n- `Play` works\n")
        self.assertEqual("• Go to artist opens the artist again\n• Play works", fdroid_notes.notes("1.12.0", self.root))

    def test_never_over_500_characters_which_the_repo_refuses(self):
        self.write("notes/2.0.0.md", "### Added\n" + "".join(f"- A long change number {i} for the app\n" for i in range(60)))
        text = fdroid_notes.notes("2.0.0", self.root)
        self.assertLessEqual(len(text), 500)
        self.assertTrue(text.endswith("…"))

    def test_no_note_no_text(self):
        self.assertEqual("", fdroid_notes.notes("9.9.9", self.root))


if __name__ == "__main__":
    unittest.main()
