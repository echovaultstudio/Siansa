"""Tests for release_gate.py: what may be merged into main and released."""
import os
import sys
import unittest
from unittest import mock

sys.path.insert(0, os.path.dirname(__file__))
import release_gate as rg  # noqa: E402


def run(name, conclusion="success", title="", app="github-actions", at="2026-12-29T09:00:00Z", status="completed",
        event="pull_request"):
    return {"name": name, "status": status, "conclusion": conclusion, "started_at": at, "id": 1,
            "event": event, "app": {"slug": app}, "output": {"title": title}}


def rabbit(conclusion="success", title="Finished", **more):
    return run("CodeRabbit", conclusion, title, app="coderabbitai", **more)


GREEN = [run(name) for name in rg.REQUIRED]


class Judge(unittest.TestCase):
    def test_all_green_and_reviewed_passes(self):
        self.assertEqual(rg.judge(GREEN + [rabbit(), run("Emulator tests", "skipped")], [], 0), ([], [], []))

    def test_a_review_that_never_happened_is_no_review(self):
        for conclusion, title in (("skipped", "Review skipped: reviews are disabled for this base branch"),
                                  ("skipped", "Too many files to review"), ("skipped", "Review paused"),
                                  ("neutral", "Review rate limited"), ("neutral", "Review failed"),
                                  ("failure", "Review failed"), ("cancelled", "Review cancelled")):
            problems, _, _ = rg.judge(GREEN + [rabbit(conclusion, title)], [], 0)
            self.assertEqual(len(problems), 1, title)
            self.assertIn(title, problems[0])

    def test_only_pictures_and_docs_need_no_review(self):
        self.assertEqual(rg.judge(GREEN + [rabbit("skipped", "No files to review")], [], 0)[0], [])

    def test_only_coderabbits_own_check_counts(self):
        self.assertEqual(rg.judge(GREEN + [run("CodeRabbit")], [], 0)[2], ["CodeRabbit"])

    def test_a_failed_check_an_open_comment_and_a_failed_status_block(self):
        problems, _, _ = rg.judge(GREEN + [rabbit(), run("Emulator tests / x", "failure")],
                                  [{"context": "ci", "state": "failure"}, {"context": "ci", "state": "success"}], 2)
        self.assertEqual(len(problems), 3)

    def test_a_required_check_must_run(self):
        runs = [run(rg.REQUIRED[0], "skipped")] + GREEN[2:] + [rabbit()]
        problems, _, missing = rg.judge(runs, [], 0)
        self.assertEqual(len(problems), 1)
        self.assertEqual(missing, [rg.REQUIRED[1]])

    def test_the_newest_run_counts_and_a_skipped_one_hides_nothing(self):
        late = "2026-12-29T10:00:00Z"
        self.assertEqual(rg.judge(GREEN + [rabbit(), run("UI", "cancelled"), run("UI", at=late)], [], 0)[0], [])
        self.assertEqual(rg.judge(GREEN + [rabbit(), run("UI", "failure"), run("UI", "skipped", at=late)], [], 0)[0],
                         ["UI: failure"])

    def test_a_pass_on_the_pull_request_does_not_hide_a_failure_on_the_push(self):
        runs = GREEN + [rabbit(), run("Newest releases", "failure", at="2026-12-29T08:00:00Z", event="push")]
        self.assertEqual(rg.judge(runs, [], 0)[0], ["Newest releases: failure"])

    def test_the_gate_does_not_wait_for_itself(self):
        statuses = [{"context": rg.GATE, "state": "pending"}]
        self.assertEqual(rg.judge(GREEN + [rabbit(), run(rg.JOB, None, status="in_progress")], statuses, 0), ([], [], []))


class InParts(unittest.TestCase):
    FILTERS = ["**/*.png", "**/*.md", "docs/**", "app/src/test/**"]

    def test_a_review_in_parts_stands_for_the_skipped_one(self):
        skipped = rabbit("skipped", "Review skipped: manual review required")
        self.assertEqual(rg.judge(GREEN + [skipped], [], 0, []), ([], [], []))
        self.assertEqual(rg.judge(GREEN, [], 0, []), ([], [], []))
        self.assertEqual(rg.judge(GREEN + [skipped], [], 0, ["part 2 is missing"])[0], ["part 2 is missing"])

    def test_every_part_must_be_reviewed_and_answered(self):
        good = [("a" * 40, [rabbit()]), ("b" * 40, [rabbit()])]
        self.assertEqual(rg.judge_parts(7, good, 0, []), [])
        for bad in ([], [rabbit("skipped", "Review limit reached")], [rabbit(None, status="in_progress")],
                    [rabbit("skipped", "No files to review")], [run("CodeRabbit")]):
            self.assertEqual(len(rg.judge_parts(7, good + [("c" * 40, bad)], 0, [])), 1)
        self.assertEqual(len(rg.judge_parts(7, good, 1, ["x.kt"])), 2)
        self.assertEqual(len(rg.judge_parts(7, [], 0, [])), 1)

    def test_what_changed_after_the_parts_is_unread(self):
        before = {"same.kt": "1", "a.kt": "1", "gone.kt": "1", "docs/x/y.html": "1", "README.md": "1"}
        release = {"same.kt": "1", "a.kt": "2", "new.kt": "3", "docs/x/y.html": "2", "README.md": "2", "p/q.png": "1",
                   "app/src/test/a/B.kt": "1"}
        parts = {"same.kt": "1", "a.kt": "2", "new.kt": "3"}
        self.assertEqual(rg.unread(before, release, parts, self.FILTERS), [])
        self.assertEqual(rg.unread(before, {**release, "a.kt": "4"}, parts, self.FILTERS), ["a.kt"])
        self.assertEqual(rg.unread(before, release, {**parts, "gone.kt": "1"}, self.FILTERS), ["gone.kt"])

    def test_the_filters_are_read_from_coderabbits_settings(self):
        with open(os.path.join(os.path.dirname(__file__), "..", ".coderabbit.yaml")) as settings:
            filters = rg.LEFT_OUT.findall(settings.read())
        for path in ("a.png", "a/b.png", "README.md", "docs/a/b.html", "app/src/test/java/A.kt"):
            self.assertTrue(rg.left_out(path, filters), path)
        for path in ("app/src/main/java/A.kt", "scripts/release_gate.py", ".github/workflows/ci.yml"):
            self.assertFalse(rg.left_out(path, filters), path)

    def test_a_list_of_commits_that_is_cut_off_is_no_review(self):
        """GitHub lists at most 250 commits of a pull request."""
        repo = {"id": 1}
        pulls = {5: {"body": "Reviewed in parts: #7", "base": {"repo": repo, "sha": "base"}},
                 7: {"base": {"ref": "main"}, "head": {"repo": repo, "sha": "head"}, "commits": 3}}
        with mock.patch.object(rg, "gh", lambda path: pulls[int(path.rsplit("/", 1)[1])]), \
                mock.patch.object(rg, "pages", lambda path: [{"sha": "a" * 40}, {"sha": "b" * 40}]), \
                mock.patch.object(rg, "check_runs", lambda sha: [rabbit()]), \
                mock.patch.object(rg, "open_comments", lambda number: 0), \
                mock.patch.object(rg, "files", lambda commit: {}):
            self.assertIn("2 of the 3 commits", rg.in_parts(5, "c" * 40)[0])
            pulls[7]["commits"] = 2
            self.assertEqual(rg.in_parts(5, "c" * 40), [])

    def test_the_line_in_the_description(self):
        self.assertEqual(rg.PARTS.search("Notes\nReviewed in parts: #2087\nmore").group(1), "2087")
        self.assertIsNone(rg.PARTS.search("It was Reviewed in parts: #2087 or so"))


class NothingToRead(unittest.TestCase):
    """CodeRabbit says "Path filters excluded 1 file from this review" both when it had nothing else to read and when
    it read nothing for another reason, so the gate looks at the files itself."""
    TITLE = "Path filters excluded 1 file from this review"

    def look(self, changed, listed=None, head="c", check=None):
        pull = {"head": {"sha": head}, "changed_files": len(changed) if listed is None else listed, "body": "",
                "base": {"sha": "base", "repo": {"id": 1}}}
        with mock.patch.object(rg, "gh", lambda path: pull), \
                mock.patch.object(rg, "check_runs", lambda sha: GREEN + [check or rabbit("skipped", self.TITLE)]), \
                mock.patch.object(rg, "open_comments", lambda number: 0), \
                mock.patch.object(rg, "pages", lambda path: changed if path.endswith("/files") else []):
            return rg.look(5, "c")[0]

    def test_a_change_the_filters_leave_out_whole_needs_no_review(self):
        self.assertEqual(self.look([{"filename": "README.md"}, {"filename": "docs/a.html"}]), [])

    def test_one_file_of_code_needs_a_review(self):
        for path in ("app/src/main/java/A.kt", "scripts/release_gate.py", ".coderabbit.yaml"):
            self.assertIn(self.TITLE, self.look([{"filename": "README.md"}, {"filename": path}])[0], path)

    def test_code_moved_into_the_docs_needs_a_review(self):
        self.assertEqual(len(self.look([{"filename": "docs/a.py", "previous_filename": "scripts/a.py"}])), 1)

    def test_a_list_that_is_empty_cut_off_or_of_another_commit_says_no(self):
        self.assertEqual(len(self.look([])), 1)
        self.assertEqual(len(self.look([{"filename": "README.md"}], listed=2)), 1)
        self.assertEqual(len(self.look([{"filename": "README.md"}], head="d")), 1)

    def test_any_other_reason_to_skip_is_no_review(self):
        for conclusion, title in (("skipped", "Review paused"), ("neutral", self.TITLE), ("failure", self.TITLE)):
            self.assertEqual(len(self.look([{"filename": "README.md"}], check=rabbit(conclusion, title))), 1, title)


class Check(unittest.TestCase):
    def go(self, answers, wait, found=None):
        now = [0]
        answers = list(answers)

        def look(_number, _commit):
            problems, pending, missing = answers.pop(0) if len(answers) > 1 else answers[0]
            return list(problems), list(pending), list(missing)

        return rg.check(1, "abc", wait, look, lambda s: now.__setitem__(0, now[0] + s), lambda: now[0], found)

    def test_it_waits_for_what_runs_and_for_the_job_after_it(self):
        self.assertEqual(self.go([([], ["Build"], []), ([], [], []), ([], ["Emulator"], []), ([], [], [])], 60), [])
        self.assertEqual(self.go([([], [], []), (["Emulator: failure"], [], [])], 60), ["Emulator: failure"])

    def test_it_gives_up(self):
        self.assertEqual(self.go([([], ["Build"], [])], 20), ["Build hasn't finished"])
        self.assertIn("CodeRabbit is missing", self.go([([], [], ["CodeRabbit"])], 60)[0])

    def test_a_problem_is_told_at_once_and_clears_by_itself(self):
        told = []
        comment = (["1 review comment(s) still open"], [], [])
        self.assertEqual(self.go([comment, comment, ([], [], []), ([], [], [])], 60, told.append), [])
        self.assertEqual(told, [comment[0], comment[0]])
        self.assertEqual(self.go([comment], 60, told.append), comment[0])

    def test_without_waiting_one_look_decides(self):
        self.assertEqual(self.go([([], [], [])], 0), [])
        self.assertEqual(self.go([([], ["Build"], [])], 0), ["Build hasn't finished"])


class PullRequestOf(unittest.TestCase):
    def test_the_merged_one_into_main(self):
        def pull(number, base, merged="2026-12-29"):
            return {"number": number, "merged_at": merged, "base": {"ref": base}, "head": {"sha": f"s{number}"}}
        self.assertEqual(rg.pull_request_of([pull(1, "dev"), pull(2, "main", None), pull(3, "main")]), (3, "s3"))
        self.assertIsNone(rg.pull_request_of([pull(1, "dev")]))


if __name__ == "__main__":
    unittest.main()
