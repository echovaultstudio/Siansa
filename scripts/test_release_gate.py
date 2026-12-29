"""Tests for release_gate.py: what may be merged into main and released."""
import os
import sys
import unittest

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


class Check(unittest.TestCase):
    def go(self, answers, wait):
        now = [0]
        answers = list(answers)

        def look(_number, _commit):
            problems, pending, missing = answers.pop(0) if len(answers) > 1 else answers[0]
            return list(problems), list(pending), list(missing)

        return rg.check(1, "abc", wait, look, lambda s: now.__setitem__(0, now[0] + s), lambda: now[0])

    def test_it_waits_for_what_runs_and_for_the_job_after_it(self):
        self.assertEqual(self.go([([], ["Build"], []), ([], [], []), ([], ["Emulator"], []), ([], [], [])], 60), [])
        self.assertEqual(self.go([([], [], []), (["Emulator: failure"], [], [])], 60), ["Emulator: failure"])

    def test_it_gives_up(self):
        self.assertEqual(self.go([([], ["Build"], [])], 20), ["Build hasn't finished"])
        self.assertIn("CodeRabbit is missing", self.go([([], [], ["CodeRabbit"])], 60)[0])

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
