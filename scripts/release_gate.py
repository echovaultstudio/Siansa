#!/usr/bin/env python3
"""Whether a pull request into main may be released: every check green, and really reviewed by CodeRabbit.

  python3 scripts/release_gate.py pr 2100 --wait 170    a pull request's latest commit (release-gate.yml; with --post
                                                        the answer becomes the commit's "Release gate" status)
  python3 scripts/release_gate.py main <commit>         every pull request main got since the last release (ci.yml)

What must be true of the pull request's latest commit:
- every check on it has finished and none failed; the ones in REQUIRED ran and passed;
- CodeRabbit finished a review of that very commit. GitHub counts its check as passed when the review was skipped, rate
  limited or turned away for having too many files, so only the conclusion "success" counts here, or "No files to
  review" (nothing but pictures, docs and tests changed);
- no review comment is still open.

Uses the gh command with the workflow's own token (GH_TOKEN; actions, checks, statuses and pull requests: read,
and statuses: write for --post).
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time

REPO = os.environ.get("GITHUB_REPOSITORY", "echovaultstudio/siansa")
GATE = "Release gate"
JOB = "Look at every check and review"
CODERABBIT = "CodeRabbit"
CODERABBIT_APP = "coderabbitai"
REQUIRED = ("Quick checks", "Build, lint and unit tests", "Newest releases", "Oldest supported", "SonarCloud Code Analysis")
PASSED = ("success", "neutral", "skipped")
# How long a check that hasn't shown up yet is waited for, in minutes.
SHOWS_UP = 15
# What the release itself commits to main, without a pull request.
RELEASE_FILES = re.compile(r"^(CHANGELOG\.md|RELEASES\.md|version\.txt|changelog\.d/.*)$")
ASK = "comment \"@coderabbitai full review\" on the pull request, wait for the review, then re-run this check"


def newest(runs):
    """One run per check name and what started it: the newest that wasn't skipped, else the newest. (Adding a label
    starts runs that skip everything; they mustn't hide one that failed. A push to dev and the pull request into main
    each run checks of the same name on the same commit; one's pass mustn't hide the other's failure.)"""
    best = {}
    for run in runs:
        key = (run.get("conclusion") != "skipped", run.get("started_at") or "", run.get("id") or 0)
        check = (run["name"], run.get("event") or "")
        if check not in best or key > best[check][0]:
            best[check] = (key, run)
    return [run for _, (_, run) in sorted(best.items())]


def reviewed(run):
    """What's wrong with CodeRabbit's check, or None when it is a finished review."""
    title = ((run.get("output") or {}).get("title") or "").strip()
    if run.get("conclusion") == "success":
        return None
    if run.get("conclusion") == "skipped" and "no files to review" in title.lower():
        return None
    return f"CodeRabbit has not reviewed the latest commit ({title or run.get('conclusion')}): {ASK}"


def judge(runs, statuses, open_comments):
    """(problems, pending, missing) for one commit: its check runs, its commit statuses (newest first) and how many
    review comments are open. [missing] are the checks that must be there and aren't yet."""
    problems, pending, missing = [], [], []
    # CodeRabbit's check counts only from its own app: any workflow could name a job like it.
    rabbit = newest([r for r in runs if r["name"] == CODERABBIT and (r.get("app") or {}).get("slug") == CODERABBIT_APP])
    others = newest([r for r in runs if r["name"] not in (JOB, CODERABBIT)])
    for run in others:
        name = run["name"]
        if run.get("status") != "completed":
            pending.append(name)
        elif run.get("conclusion") not in PASSED:
            problems.append(f"{name}: {run.get('conclusion')}")
        elif name in REQUIRED and run.get("conclusion") != "success":
            problems.append(f"{name} must run and pass, but was {run.get('conclusion')}")
    missing += [name for name in REQUIRED if name not in [r["name"] for r in others]]
    if not rabbit:
        missing.append(CODERABBIT)
    elif rabbit[0].get("status") != "completed":
        pending.append(CODERABBIT)
    elif reviewed(rabbit[0]):
        problems.append(reviewed(rabbit[0]))
    seen = {GATE}
    for status in statuses:
        if status["context"] in seen:
            continue
        seen.add(status["context"])
        if status["state"] == "pending":
            pending.append(status["context"])
        elif status["state"] != "success":
            problems.append(f"{status['context']}: {status['state']}")
    if open_comments:
        problems.append(f"{open_comments} review comment(s) still open: fix or answer each one and resolve it")
    return problems, pending, missing


def gh(*args):
    # A passing network fault mustn't fail a release: three tries.
    for attempt in range(3):
        done = subprocess.run(["gh", "api", *args], capture_output=True, text=True)
        if done.returncode == 0:
            return json.loads(done.stdout)
        time.sleep(5 * attempt)
    raise SystemExit(f"::error::GitHub didn't answer {args[0]}: {done.stderr.strip()[:300]}")


def pages(path, key=None):
    found, page = [], 1
    while True:
        answer = gh(f"{path}{'&' if '?' in path else '?'}per_page=100&page={page}")
        part = answer[key] if key else answer
        found += part
        if len(part) < 100:
            return found
        page += 1


def open_comments(number):
    owner, name = REPO.split("/")
    query = ("query($owner:String!,$name:String!,$number:Int!,$after:String){repository(owner:$owner,name:$name){"
             "pullRequest(number:$number){reviewThreads(first:100,after:$after){pageInfo{hasNextPage endCursor}"
             "nodes{isResolved}}}}}")
    count, after = 0, None
    while True:
        more = ["-f", f"after={after}"] if after else []
        threads = gh("graphql", "-f", f"query={query}", "-f", f"owner={owner}", "-f", f"name={name}",
                     "-F", f"number={number}", *more)["data"]["repository"]["pullRequest"]["reviewThreads"]
        count += sum(not t["isResolved"] for t in threads["nodes"])
        if not threads["pageInfo"]["hasNextPage"]:
            return count
        after = threads["pageInfo"]["endCursor"]


def check_runs(commit):
    """A commit's check runs, each with the event that started its workflow ("push", "pull_request")."""
    events = {r["check_suite_id"]: r["event"] for r in pages(f"repos/{REPO}/actions/runs?head_sha={commit}", "workflow_runs")}
    return [{**r, "event": events.get(r["check_suite"]["id"], "")}
            for r in pages(f"repos/{REPO}/commits/{commit}/check-runs", "check_runs")]


def post(commit, state, words):
    """The commit's "Release gate" status, which main's rules require."""
    run = os.environ.get("GITHUB_RUN_ID")
    link = ["-f", f"target_url=https://github.com/{REPO}/actions/runs/{run}"] if run else []
    gh(f"repos/{REPO}/statuses/{commit}", "-f", f"state={state}", "-f", f"context={GATE}",
       "-f", f"description={words[:140]}", *link)


def look(number, commit):
    return judge(check_runs(commit),
                 pages(f"repos/{REPO}/commits/{commit}/statuses"), open_comments(number))


def check(number, commit, wait, look=look, sleep=time.sleep, clock=time.monotonic):
    """What stands in the way of the pull request, after waiting up to [wait] minutes for the checks still running."""
    start, clean = clock(), 0
    while True:
        problems, pending, missing = look(number, commit)
        minutes = (clock() - start) / 60
        waiting = pending + (missing if minutes < min(SHOWS_UP, wait) else [])
        if not waiting:
            problems += [f"{name} is missing" + (f": {ASK}" if name == CODERABBIT else "") for name in missing]
            clean += 1
            # Twice in a row: a job that follows another one shows up a moment after the first has finished.
            if problems or clean == 2 or not wait:
                return problems
        else:
            clean = 0
            if minutes >= wait:
                return problems + [f"{name} hasn't finished" for name in waiting]
            print(f"{minutes:.0f} min: waiting for {', '.join(waiting)}", flush=True)
        sleep(30)


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, check=True).stdout.split("\n")


def merged_since_release(commit):
    """The commits main got since the last release, the release's own left out."""
    tag = git("describe", "--tags", "--abbrev=0", "--first-parent", "--match", "v*", commit)[0]
    found = []
    for sha in filter(None, git("rev-list", "--first-parent", f"{tag}..{commit}")):
        files = [f for f in git("diff", "--name-only", f"{sha}^", sha) if f]
        subject = git("log", "-1", "--format=%s", sha)[0]
        if subject.endswith("[skip ci]") and all(RELEASE_FILES.match(f) for f in files):
            continue
        found.append(sha)
    return found


def pull_request_of(pulls):
    """The pull request a commit on main came from: (number, its latest commit), or None for a direct push."""
    for pull in pulls:
        if pull.get("merged_at") and pull["base"]["ref"] == "main":
            return pull["number"], pull["head"]["sha"]
    return None


def main(argv):
    args = argparse.ArgumentParser()
    args.add_argument("what", choices=("pr", "main"))
    args.add_argument("which")
    args.add_argument("--wait", type=int, default=0, help="minutes to wait for checks still running")
    args.add_argument("--post", action="store_true", help="set the commit's status to the answer")
    args = args.parse_args(argv)
    problems = []
    if args.what == "pr":
        commit = gh(f"repos/{REPO}/pulls/{args.which}")["head"]["sha"]
        if args.post:
            post(commit, "pending", "Waiting for the checks and CodeRabbit's review")
        problems = check(int(args.which), commit, args.wait)
        if args.post:
            post(commit, "failure" if problems else "success",
                 problems[0] if problems else "Every check is green and CodeRabbit reviewed this commit")
    else:
        done = set()
        for sha in merged_since_release(args.which):
            pull = pull_request_of(gh(f"repos/{REPO}/commits/{sha}/pulls"))
            if pull is None:
                problems.append(f"{sha[:8]} reached main without a pull request, so nothing checked or reviewed it")
            elif pull not in done:
                done.add(pull)
                problems += [f"#{pull[0]}: {p}" for p in check(*pull, args.wait)]
    for problem in problems:
        print(f"::error::{problem}")
    if not problems:
        print("::notice::Every check is green and CodeRabbit reviewed the latest commit.")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
