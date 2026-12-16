import unittest

from emulator_needed import needed, ui_needed


class EmulatorNeededTest(unittest.TestCase):
    """Issue #241: the emulator tests run for app changes, screens included, and not for notes or the plugin."""

    def test_app_code_and_screens_need_it(self):
        self.assertTrue(needed(["app/src/main/java/app/siansa/ui/CollectionPage.kt"]))
        self.assertTrue(needed(["app/src/main/res/values/strings.xml"]))
        self.assertTrue(needed(["app/build.gradle.kts"]))
        self.assertTrue(needed(["gradle/libs.versions.toml"]))
        self.assertTrue(needed(["scripts/test-server.sh"]))
        self.assertTrue(needed([".github/workflows/ci.yml"]))
        self.assertTrue(needed(["changelog.d/issue-1.md", "app/src/test/java/app/siansa/X.kt"]))

    def test_notes_docs_and_plugin_dont(self):
        self.assertFalse(needed(["changelog.d/issue-1.md", "README.md", "CHANGELOG.md", "version.txt"]))
        self.assertFalse(needed(["audiomuse-plugin/siansa_analysis/jobs.py", "RELEASES.md"]))
        self.assertFalse(needed([".github/workflows/branch-cleanup.yml", "scripts/release_notes.py"]))
        self.assertFalse(needed(["", "  "]))


class UiNeededTest(unittest.TestCase):
    """A pull request that changes the screens runs the emulator tests before merging, labelled "ui" or not."""

    def test_screens_resources_and_emulator_tests_need_it(self):
        self.assertTrue(ui_needed(["app/src/main/java/app/siansa/ui/HomeMenu.kt"]))
        self.assertTrue(ui_needed(["app/src/main/java/app/siansa/ui/settings/Backup.kt"]))
        self.assertTrue(ui_needed(["app/src/main/res/drawable/ic_radio.xml"]))
        self.assertTrue(ui_needed(["app/src/dev/res/values/strings.xml"]))
        self.assertTrue(ui_needed(["app/src/androidTest/java/app/siansa/SpacingHomeTest.kt"]))
        self.assertTrue(ui_needed([".github/workflows/ui-tests.yml"]))
        self.assertTrue(ui_needed(["changelog.d/x.md", "app/src/main/java/app/siansa/ui/Motion.kt"]))

    def test_code_away_from_the_screens_doesnt(self):
        self.assertFalse(ui_needed(["app/src/main/java/app/siansa/data/Library.kt"]))
        self.assertFalse(ui_needed(["app/src/test/java/app/siansa/ui/HomeMenuLogicTest.kt"]))
        self.assertFalse(ui_needed(["docs/home-and-mixes.md", "changelog.d/x.md", "CLAUDE.md"]))
        self.assertFalse(ui_needed(["tv/src/main/java/app/siansa/tv/Home.kt", ".github/workflows/ci.yml"]))
        self.assertFalse(ui_needed(["", "  "]))


if __name__ == "__main__":
    unittest.main()
