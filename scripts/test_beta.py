"""Tests for beta.py, and for the beta's side of release_notes.py."""
import os
import subprocess
import sys
import tempfile
import unittest
from types import SimpleNamespace
from unittest import mock

sys.path.insert(0, os.path.dirname(__file__))
import beta  # noqa: E402
import release_notes as rn  # noqa: E402


class Betas(unittest.TestCase):
    def test_counted_for_each_version_apart(self):
        betas = [("2.2.0", 1), ("2.2.0", 10), ("2.2.0", 9), ("2.1.1", 3)]
        self.assertEqual("2.2.0-beta11", beta.next_name("2.2.0", betas))
        self.assertEqual("2.3.0-beta1", beta.next_name("2.3.0", betas))

    def test_a_release_below_a_beta_is_behind_it(self):
        betas = [("2.10.0", 1)]
        self.assertTrue(beta.ahead("2.9.1", betas))
        self.assertFalse(beta.ahead("2.10.0", betas))
        self.assertFalse(beta.ahead("2.11.0", betas))
        self.assertFalse(beta.ahead("2.1.0", []))

    def test_only_betas_tags_are_read(self):
        out = "a\trefs/tags/2.2.0-beta2\nb\trefs/tags/v0.9.0-beta1\nc\trefs/tags/x-beta\n"
        self.assertEqual([("2.2.0", 2)], beta.published(lambda *a, **k: SimpleNamespace(stdout=out)))


class Prepare(unittest.TestCase):
    def prepare(self, *notes):
        here = os.getcwd()
        with tempfile.TemporaryDirectory() as folder:
            os.chdir(folder)
            try:
                os.mkdir("changelog.d")
                open("version.txt", "w").write("2.1.0\n")
                open("CHANGELOG.md", "w").write("# Changelog\n\n## 2.1.0 — 2026-12-29\n\n### Fixed\n- old\n")
                for i, note in enumerate(notes):
                    open(f"changelog.d/{i}.md", "w").write(note)
                with mock.patch.object(beta, "published", lambda: [("2.2.0", 1)]):
                    rn.prepare(beta=True)
                return open("version.txt").read().strip(), open("CHANGELOG.md").read(), open("notes/version.txt").read().strip()
            finally:
                os.chdir(here)

    def test_a_beta_is_named_after_the_release_it_leads_to(self):
        version, changelog, noted = self.prepare("### Added\n- **New.** It is.\n")
        self.assertEqual(("2.2.0-beta2", "2.2.0-beta2"), (version, noted))
        self.assertIn("## 2.2.0-beta2 — ", changelog)
        self.assertIn("- **New.** It is.", changelog)

    def test_with_nothing_new_it_is_the_release_itself(self):
        version, _, noted = self.prepare()
        self.assertEqual(("2.1.0", "2.1.0"), (version, noted))


class MergeDown(unittest.TestCase):
    """merge_down.sh: what is on main reaches beta and dev, and what is on beta reaches dev."""

    SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "merge_down.sh")

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.env = dict(os.environ, GIT_CONFIG_GLOBAL="/dev/null", GIT_AUTHOR_NAME="t", GIT_AUTHOR_EMAIL="t@t",
                        GIT_COMMITTER_NAME="t", GIT_COMMITTER_EMAIL="t@t", GITHUB_OUTPUT=os.path.join(folder.name, "out"))
        self.work = os.path.join(folder.name, "work")
        origin = os.path.join(folder.name, "origin.git")
        subprocess.run(["git", "init", "-q", "--bare", "-b", "main", origin], check=True, env=self.env)
        subprocess.run(["git", "clone", "-q", origin, self.work], check=True, env=self.env, capture_output=True)
        self.git("checkout", "-q", "-B", "main")
        self.commit("main", "a.txt", "one\n", "Start")

    def git(self, *args):
        return subprocess.run(["git", *args], cwd=self.work, env=self.env, check=True, capture_output=True, text=True).stdout.strip()

    def branch(self, name, start):
        self.git("push", "-q", "origin", f"origin/{start}:refs/heads/{name}")
        self.git("fetch", "-q", "origin")

    def commit(self, branch, path, text, subject):
        if branch != "main" or self.git("branch", "-r"):
            self.git("fetch", "-q", "origin")
            self.git("checkout", "-q", "-B", branch, f"origin/{branch}")
        full = os.path.join(self.work, path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        if text is None:
            os.remove(full)
        else:
            with open(full, "w") as f:
                f.write(text)
        self.git("add", "-A")
        self.git("commit", "-q", "-m", subject)
        self.git("push", "-q", "origin", f"HEAD:{branch}")
        self.git("fetch", "-q", "origin")

    def down(self, source, target):
        open(self.env["GITHUB_OUTPUT"], "w").close()
        subprocess.run(["bash", self.SCRIPT, source, target], cwd=self.work, env=self.env, check=True, capture_output=True)
        self.git("fetch", "-q", "origin")
        with open(self.env["GITHUB_OUTPUT"]) as f:
            return f.read()

    def show(self, branch, path):
        return self.git("show", f"origin/{branch}:{path}")

    def test_a_fix_on_beta_reaches_dev(self):
        self.branch("beta", "main")
        self.branch("dev", "main")
        self.commit("dev", "new.txt", "new\n", "New feature")
        self.commit("beta", "a.txt", "fixed\n", "Fix a")
        self.assertIn("state=merged", self.down("beta", "dev"))
        self.assertEqual(("fixed", "new"), (self.show("dev", "a.txt"), self.show("dev", "new.txt")))
        self.assertEqual("beta into dev: Fix a", self.git("log", "-1", "--format=%s", "origin/dev"))
        self.assertIn("state=same", self.down("beta", "dev"))

    def test_without_a_beta_branch_nothing_happens(self):
        self.branch("dev", "main")
        self.assertIn("state=none", self.down("main", "beta"))
        self.assertIn("state=none", self.down("beta", "dev"))

    def test_beta_simply_moves_up_when_it_has_nothing_of_its_own(self):
        self.branch("beta", "main")
        self.commit("main", "a.txt", "two\n", "Release 2.2.0 [skip ci]")
        self.assertIn("state=merged", self.down("main", "beta"))
        self.assertEqual(self.git("rev-parse", "origin/main"), self.git("rev-parse", "origin/beta"))

    def test_a_clash_pushes_nothing_and_names_the_files(self):
        self.branch("beta", "main")
        self.branch("dev", "main")
        self.commit("dev", "a.txt", "dev's\n", "On dev")
        self.commit("beta", "a.txt", "beta's\n", "On beta")
        said = self.down("beta", "dev")
        self.assertIn("state=conflict", said)
        self.assertIn("files<<EOF\na.txt\nEOF", said)
        self.assertEqual("dev's", self.show("dev", "a.txt"))

    def test_a_note_main_released_leaves_dev_though_both_added_it(self):
        self.branch("dev", "main")
        for branch in ("main", "dev"):
            self.commit(branch, "changelog.d/x.md", "### Fixed\n- x\n", f"Fix x on {branch}")
        self.commit("main", "changelog.d/x.md", None, "Release 2.1.1 [skip ci]")
        self.assertIn("state=merged", self.down("main", "dev"))
        self.assertEqual("a.txt", self.git("ls-tree", "-r", "--name-only", "origin/dev"))

    def test_a_note_main_released_leaves_dev_on_the_way_through_beta_too(self):
        self.branch("beta", "main")
        self.branch("dev", "main")
        self.commit("beta", "b.txt", "beta's\n", "Fix b")
        for branch in ("main", "dev"):
            self.commit(branch, "changelog.d/x.md", "### Fixed\n- x\n", f"Fix x on {branch}")
        self.commit("main", "changelog.d/x.md", None, "Release 2.1.1 [skip ci]")
        self.assertIn("state=merged", self.down("main", "beta"))
        self.assertIn("state=merged", self.down("beta", "dev"))
        self.assertIn("state=same", self.down("main", "dev"))
        self.assertEqual("a.txt\nb.txt", self.git("ls-tree", "-r", "--name-only", "origin/dev"))


class Send(unittest.TestCase):
    """fdroid_send.sh, with an ssh that writes down what it was asked and with what."""

    SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "fdroid_send.sh")

    def send(self, channel, version, ready="0", refuse="-", tv=True, host="server"):
        with tempfile.TemporaryDirectory() as folder:
            tools = os.path.join(folder, "bin")
            os.makedirs(os.path.join(folder, "sdk/build-tools/36.0.0"))
            os.mkdir(tools)
            log = os.path.join(folder, "log")
            # What is asked for is ssh's last word; the address when nothing is.
            self.tool(os.path.join(tools, "ssh"), 'for last; do :; done; case "$last" in *@*) last=apk;; esac\n'
                      f'case "$last" in *ready) exit {ready};; esac\n'
                      f'echo "$last < $(cat)" >> {log}\ncase "$last" in {refuse}) exit 2;; esac\n')
            self.tool(os.path.join(folder, "sdk/build-tools/36.0.0/aapt2"),
                      'case "$3" in *tv*) c=1000000050;; *) c=50;; esac\necho "package: name=\'app.siansa\' versionCode=\'$c\' x"\n')
            names = [f"siansa-{version}.apk"] + ([f"siansa-tv-{version}.apk"] if tv else [])
            for name in names:
                open(os.path.join(folder, name), "w").write(name)
            os.mkdir(os.path.join(folder, "notes"))
            open(os.path.join(folder, "notes", f"{version}.md"), "w").write("### Fixed\n- **A.** b\n")
            env = dict(os.environ, PATH=f"{tools}:{os.environ['PATH']}", HOME=folder, ANDROID_HOME=os.path.join(folder, "sdk"),
                       FDROID_HOST=host, FDROID_SSH_KEY="key", FDROID_KNOWN_HOSTS="known")
            done = subprocess.run(["bash", self.SCRIPT, channel, version], cwd=folder, env=env, capture_output=True, text=True)
            self.assertFalse(os.path.exists(os.path.join(folder, ".ssh/fdroid")), "the key stays behind")
            return done, open(log).read().splitlines() if os.path.exists(log) else []

    def tool(self, path, body):
        with open(path, "w") as f:
            f.write("#!/bin/bash\n" + body)
        os.chmod(path, 0o755)

    def test_a_release_goes_as_it_always_has(self):
        done, log = self.send("release", "2.1.1")
        self.assertEqual(0, done.returncode, done.stderr)
        self.assertEqual(["notes app.siansa 50 < • A. b", "notes app.siansa 1000000050 < • A. b",
                          "apk < siansa-2.1.1.apk", "apk < siansa-tv-2.1.1.apk"], log)

    def test_a_beta_is_sent_to_the_beta_repo_alone(self):
        done, log = self.send("beta", "2.2.0-beta1")
        self.assertEqual(0, done.returncode, done.stderr)
        self.assertEqual(["beta notes app.siansa 50 < • A. b", "beta notes app.siansa 1000000050 < • A. b",
                          "beta < siansa-2.2.0-beta1.apk", "beta < siansa-tv-2.2.0-beta1.apk"], log)

    def test_nothing_is_sent_without_a_beta_repo(self):
        for ready, code in (("2", 3), ("3", 3), ("255", 1)):
            done, log = self.send("beta", "2.2.0-beta1", ready=ready)
            self.assertEqual((code, []), (done.returncode, log))

    def test_refused_notes_only_warn_and_a_refused_app_fails(self):
        done, log = self.send("release", "2.1.1", refuse="notes*")
        self.assertEqual((0, 4), (done.returncode, len(log)))
        self.assertIn("::warning::", done.stdout)
        self.assertNotEqual(0, self.send("beta", "2.2.0-beta1", refuse="beta")[0].returncode)

    def test_no_server_set_up_skips_a_release_and_fails_a_beta(self):
        self.assertEqual(0, self.send("release", "2.1.1", host="")[0].returncode)
        self.assertEqual(3, self.send("beta", "2.2.0-beta1", host="")[0].returncode)


if __name__ == "__main__":
    unittest.main()
