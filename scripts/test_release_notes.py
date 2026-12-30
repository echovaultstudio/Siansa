"""Tests for release_notes.py (run in CI: python3 -m unittest discover -s scripts)."""
import os
import sys
import tempfile
import unittest

sys.path.insert(0, os.path.dirname(__file__))
import release_notes as rn  # noqa: E402


def notes(*texts):
    folder = tempfile.mkdtemp()
    files = []
    for i, text in enumerate(texts):
        path = os.path.join(folder, f"n{i}.md")
        open(path, "w", encoding="utf-8").write(text)
        files.append(path)
    return files


class Numbering(unittest.TestCase):
    def test_patch(self):
        self.assertEqual(rn.bump("0.1.3", "patch"), "0.1.4")

    def test_minor_resets_patch(self):
        self.assertEqual(rn.bump("0.1.3", "minor"), "0.2.0")

    def test_major_resets_both(self):
        self.assertEqual(rn.bump("0.9.4", "major"), "1.0.0")

    def test_suffix_kept(self):
        self.assertEqual(rn.bump("0.0.26beta", "minor"), "0.1.0beta")


class Size(unittest.TestCase):
    def test_fixes_are_patch(self):
        self.assertEqual(rn.level_of(notes("### Fixed\n- a\n", "### Changed\n- b\n")), "patch")

    def test_new_feature_is_minor(self):
        self.assertEqual(rn.level_of(notes("### Fixed\n- a\n", "### Added\n- b\n")), "minor")

    def test_note_can_ask_for_minor(self):
        self.assertEqual(rn.level_of(notes("<!-- release: minor -->\n### Changed\n- big rework\n")), "minor")

    def test_major_only_when_asked(self):
        self.assertEqual(rn.level_of(notes("### Added\n- a\n", "<!-- release: major -->\n### Changed\n- 1.0\n")), "major")

    def test_a_note_can_name_the_version(self):
        files = notes("<!-- release: 1.5.0 -->\n### Added\n- a\n", "### Fixed\n- b\n")
        self.assertEqual(rn.named(files, "1.1.0"), "1.5.0")
        self.assertEqual(rn.level_of(files), "minor")
        self.assertNotIn("release:", rn.combine(files))

    def test_a_named_version_below_the_current_one_is_left(self):
        self.assertIsNone(rn.named(notes("<!-- release: 1.0.0 -->\n### Fixed\n- a\n"), "1.1.0"))
        self.assertIsNone(rn.named(notes("### Fixed\n- a\n"), "1.1.0"))

    def test_mark_not_in_notes(self):
        text = rn.combine(notes("<!-- release: minor -->\n### Changed\n- big rework\n"))
        self.assertNotIn("release:", text)
        self.assertIn("- big rework", text)




class ReleaseWords(unittest.TestCase):
    def test_an_intro_opens_the_section_then_highlights_then_the_rest(self):
        text = rn.combine(notes(
            "### Added\n- a new page\n",
            "<!-- release: 2.0.0 -->\n### Intro\nThe biggest update yet.\n\n### Highlights\n- One look\n\n### Fixed\n- a crash\n",
        ))
        self.assertEqual(text, "The biggest update yet.\n\n### Highlights\n- One look\n\n### Fixed\n- a crash\n\n### Added\n- a new page\n")

    def test_without_them_a_section_is_as_before(self):
        self.assertEqual(rn.combine(notes("### Changed\n- b\n", "### Fixed\n- a\n")), "### Fixed\n- a\n\n### Changed\n- b\n")

class DevBuilds(unittest.TestCase):
    """The changelog of a Siansa Dev build: notes main hasn't released, the newest since the last build first."""

    def setUp(self):
        import subprocess
        self.here = os.getcwd()
        self.repo = tempfile.mkdtemp()
        os.chdir(self.repo)
        self.addCleanup(os.chdir, self.here)
        self.run_git = lambda *a: subprocess.run(["git", *a], check=True, capture_output=True, text=True).stdout.strip()
        self.run_git("init", "-q", "-b", "main")
        self.run_git("config", "user.email", "t@example.com")
        self.run_git("config", "user.name", "T")
        os.makedirs("changelog.d")
        open("version.txt", "w").write("1.1.0\n")
        self.add("README.md", "notes\n", when=1_700_000_000)

    def add(self, name, text, when):
        open(os.path.join("changelog.d", name) if name.endswith(".md") and name != "version.txt" else name, "w").write(text)
        self.run_git("add", "-A")
        env = dict(os.environ, GIT_AUTHOR_DATE=f"@{when} +0000", GIT_COMMITTER_DATE=f"@{when} +0000")
        import subprocess
        subprocess.run(["git", "commit", "-q", "-m", name], check=True, env=env)
        return self.run_git("rev-parse", "HEAD")

    def test_every_change_since_the_release_in_the_order_added(self):
        self.add("fix-a.md", "### Fixed\n- **A fix.** Out on main.\n", when=1_762_800_000)  # 10 Nov 2025
        self.run_git("checkout", "-q", "-b", "dev")
        self.add("old.md", "### Added\n- **Old feature.** Text.\n", when=1_762_900_000)  # 11 Nov
        last_build = self.add("older.md", "### Changed\n- **Older change.**\n  more of it\n", when=1_762_950_000)  # 12 Nov
        self.add("new.md", "<!-- release: minor -->\n### Added\n- **New feature.** Text.\n", when=1_763_000_000)  # 13 Nov
        # main releases fix-a: its note is taken out there; dev still has it until main is merged into dev.
        self.run_git("checkout", "-q", "main")
        self.run_git("rm", "-q", "changelog.d/fix-a.md")
        self.run_git("commit", "-q", "-m", "release")
        self.run_git("checkout", "-q", "dev")

        # A build after another: still every change since the release, oldest first, the new one marked.
        out = rn.dev_notes(main="main", since=last_build, released="1.1.0")
        self.assertTrue(out.startswith("## Everything since Siansa 1.1.0\n"))
        self.assertIn("3 changes, in the order they were added. 1 is new in this build, marked New.", out)
        self.assertNotIn("A fix.", out)  # released
        self.assertNotIn("release: minor", out)
        old_at, older_at, new_at = out.index("Old feature"), out.index("Older change"), out.index("New feature")
        self.assertLess(old_at, older_at)
        self.assertLess(older_at, new_at)  # oldest first
        self.assertIn("- New · Added · **New feature.** Text.", out)
        self.assertIn("- Added · **Old feature.** Text.", out)  # not new: no mark
        self.assertIn("- Changed · **Older change.**\n  more of it", out)  # a note's further lines are kept
        self.assertIn("### 11 Nov 2025", out)
        self.assertLess(out.index("### 11 Nov 2025"), out.index("### 13 Nov 2025"))
        # The same commit built again: the whole list, nothing marked new.
        again = rn.dev_notes(main="main", since=self.run_git("rev-parse", "HEAD"), released="1.1.0")
        self.assertIn("Nothing new since the last build.", again)
        self.assertNotIn("- New ·", again)
        self.assertIn("Old feature", again)
        # A build without a last one: the whole list, nothing marked.
        first = rn.dev_notes(main="main", since=None, released="1.1.0")
        self.assertIn("3 changes, in the order they were added.", first)
        self.assertNotIn("New", first.replace("New feature", ""))

    def test_after_a_release_only_what_came_since(self):
        self.run_git("checkout", "-q", "-b", "dev")
        self.add("before.md", "### Fixed\n- **Before.**\n", when=1_762_900_000)
        # main releases it: the note goes from changelog.d/ on main.
        self.run_git("checkout", "-q", "main")
        self.run_git("merge", "-q", "--no-ff", "dev", "-m", "dev into main")
        self.run_git("rm", "-q", "changelog.d/before.md")
        self.run_git("commit", "-q", "-m", "release 1.2.0")
        self.run_git("checkout", "-q", "dev")
        last_build = self.run_git("rev-parse", "HEAD")
        self.add("after.md", "### Added\n- **After.**\n", when=1_763_000_000)
        out = rn.dev_notes(main="main", since=last_build, released="1.2.0")
        self.assertIn("## Everything since Siansa 1.2.0", out)
        self.assertNotIn("Before.", out)
        self.assertIn("- New · Added · **After.**", out)

    def test_a_release_that_reached_main_in_a_merge_counts(self):
        self.run_git("checkout", "-q", "-b", "dev")
        self.add("before.md", "### Fixed\n- **Before.**\n", when=1_762_900_000)
        self.run_git("checkout", "-q", "-b", "experiment/old")
        # The release's branch takes the note out itself, so main never holds it: git's short history shows no removal.
        self.run_git("checkout", "-q", "dev")
        self.run_git("rm", "-q", "changelog.d/before.md")
        self.run_git("commit", "-q", "-m", "release 1.2.0")
        self.run_git("checkout", "-q", "main")
        self.run_git("merge", "-q", "--no-ff", "dev", "-m", "dev into main")
        self.run_git("checkout", "-q", "experiment/old")
        self.assertEqual(self.run_git("log", "main", "--diff-filter=D", "--format=%H", "--", "changelog.d/before.md"), "")
        self.assertNotIn("Before.", rn.dev_notes(main="main", released="1.2.0", dev="dev"))

    def test_a_merge_that_takes_the_note_out_itself_counts(self):
        self.run_git("checkout", "-q", "-b", "dev")
        self.add("before.md", "### Fixed\n- **Before.**\n", when=1_762_900_000)
        # Only main's second parent holds the note, and no commit of its own removes it.
        self.run_git("checkout", "-q", "main")
        self.run_git("merge", "-q", "--no-ff", "--no-commit", "dev")
        self.run_git("rm", "-q", "-f", "changelog.d/before.md")
        self.run_git("commit", "-q", "-m", "release 1.2.0")
        self.run_git("checkout", "-q", "dev")
        self.assertNotIn("Before.", rn.dev_notes(main="main", released="1.2.0"))

    def test_a_released_notes_name_used_again_is_a_new_change(self):
        self.add("issue-42.md", "### Fixed\n- **Released.**\n", when=1_762_900_000)
        self.run_git("rm", "-q", "changelog.d/issue-42.md")
        self.run_git("commit", "-q", "-m", "release 1.2.0")
        self.run_git("checkout", "-q", "-b", "dev")
        self.add("issue-42.md", "### Fixed\n- **Follow-up.**\n", when=1_763_000_000)
        self.assertIn("**Follow-up.**", rn.dev_notes(main="main", released="1.2.0"))

    def test_a_released_note_stays_released_when_main_uses_its_name_again(self):
        self.add("issue-42.md", "### Fixed\n- **Released.**\n", when=1_762_900_000)
        self.run_git("branch", "dev")
        self.run_git("rm", "-q", "changelog.d/issue-42.md")
        self.run_git("commit", "-q", "-m", "release 1.2.0")
        self.add("issue-42.md", "### Fixed\n- **Next on main.**\n", when=1_763_000_000)
        self.run_git("checkout", "-q", "dev")
        self.assertNotIn("Released.", rn.dev_notes(main="main", released="1.2.0"))

    def test_a_note_main_only_reworded_is_not_released(self):
        self.add("issue-42.md", "### Fixed\n- **First words.**\n", when=1_762_900_000)
        self.run_git("branch", "dev")
        self.add("issue-42.md", "### Fixed\n- **Better words.**\n", when=1_763_000_000)
        self.run_git("checkout", "-q", "dev")
        self.assertIn("**First words.**", rn.dev_notes(main="main", released="1.2.0"))

    def test_without_notes_or_a_known_last_build(self):
        self.run_git("checkout", "-q", "-b", "dev")
        self.assertIn("Nothing yet", rn.dev_notes(main="main", since=None, released="1.1.0"))
        self.add("one.md", "### Fixed\n- **One.**\n", when=1_763_000_000)
        out = rn.dev_notes(main="main", since=None)
        self.assertIn("## Everything since the last release", out)
        self.assertIn("- Fixed · **One.**", out)
        # A last build git doesn't know (history too short): every note counts as new, none is lost.
        unknown = rn.dev_notes(main="main", since="0" * 40)
        self.assertIn("- New · Fixed · **One.**", unknown)

    def test_an_experiment_lists_its_own_changes_apart_from_devs(self):
        self.run_git("checkout", "-q", "-b", "dev")
        self.add("from-dev.md", "### Fixed\n- **From dev.**\n", when=1_762_900_000)
        self.add("reworded.md", "### Added\n- **First words.**\n", when=1_762_900_100)
        self.run_git("checkout", "-q", "-b", "experiment/x")
        last_build = self.add("own.md", "### Added\n- **Own.**\n", when=1_763_000_000)
        self.add("reworded.md", "### Added\n- **Better words.**\n", when=1_763_000_100)
        self.add("own-too.md", "### Changed\n- **Own too.**\n", when=1_763_000_200)
        # dev moves on: what the experiment doesn't have isn't listed.
        self.run_git("checkout", "-q", "dev")
        self.add("later.md", "### Fixed\n- **Later on dev.**\n", when=1_763_100_000)
        self.run_git("checkout", "-q", "experiment/x")

        out = rn.dev_notes(main="main", since=last_build, released="1.1.0", dev="dev")
        self.assertTrue(out.startswith("## Only in this experiment\n"))
        own, shared = out.split("## Also in it, from the dev branch since Siansa 1.1.0")
        self.assertIn("- Added · **Own.**", own)
        self.assertIn("- New · Changed · **Own too.**", own)
        self.assertIn("since the build before is marked New", own)
        self.assertIn("Better words.", own)
        self.assertNotIn("From dev.", own)
        self.assertIn("- Fixed · **From dev.**", shared)
        self.assertNotIn("Own", shared)
        self.assertNotIn("Later on dev.", out)

    def test_an_experiment_without_notes_lists_its_commits(self):
        self.run_git("checkout", "-q", "-b", "dev")
        self.add("dev-code.kt", "a", when=1_762_900_000)
        self.run_git("checkout", "-q", "-b", "experiment/x")
        nothing = rn.dev_notes(main="main", released="1.1.0", dev="dev")
        self.assertIn("all of it is on the dev branch already", nothing)
        self.add("try-out.kt", "a", when=1_763_000_000)
        out = rn.dev_notes(main="main", released="1.1.0", dev="dev")
        self.assertIn("\n- try-out.kt\n", out)
        self.assertNotIn("dev-code.kt", out)
        self.assertNotIn("Also in it", out)

    def test_an_experiment_merged_into_dev_has_nothing_of_its_own(self):
        self.run_git("checkout", "-q", "-b", "dev")
        self.run_git("checkout", "-q", "-b", "experiment/x")
        self.add("own.md", "### Added\n- **Own.**\n", when=1_763_000_000)
        self.run_git("checkout", "-q", "dev")
        self.run_git("merge", "-q", "--squash", "experiment/x")
        self.run_git("commit", "-q", "-m", "squashed")
        self.run_git("checkout", "-q", "experiment/x")
        # As merged, then with dev's note reworded: in both the experiment's own words are dev's work by now.
        for reword in (False, True):
            if reword:
                self.run_git("checkout", "-q", "dev")
                self.add("own.md", "### Added\n- **Reworded.**\n", when=1_763_000_200)
                self.run_git("checkout", "-q", "experiment/x")
            out = rn.dev_notes(main="main", released="1.1.0", dev="dev")
            own, shared = out.split("## Also in it, from the dev branch since Siansa 1.1.0")
            self.assertIn("Nothing: all of it is on the dev branch already.", own)
            self.assertIn("**Own.**", shared)

    def test_an_experiment_lists_no_more_than_its_newest_commits(self):
        self.run_git("checkout", "-q", "-b", "dev")
        self.run_git("checkout", "-q", "-b", "experiment/x")
        for i in range(rn.MAX_COMMITS + 2):
            self.add(f"try-{i}.kt", "a", when=1_763_000_000 + i)
        out = rn.dev_notes(main="main", released="1.1.0", dev="dev")
        self.assertIn("- … and 2 more", out)
        self.assertNotIn("- try-1.kt", out.splitlines())


if __name__ == "__main__":
    unittest.main()
