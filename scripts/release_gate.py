#!/usr/bin/env python3
"""Whether a pull request into main may be released: every check green, and really reviewed by CodeRabbit.

  python3 scripts/release_gate.py pr 2100 --wait 170    a pull request's latest commit (release-gate.yml; with --post
                                                        the answer becomes the commit's "Release gate" status)
  python3 scripts/release_gate.py main <commit>         every pull request main got since the last release (ci.yml)

What must be true of the pull request's latest commit:
- every check on it has finished and none failed; the ones in REQUIRED ran and passed;
- CodeRabbit finished a review of that very commit. GitHub counts its check as passed when the review was skipped, rate
  limited or turned away for having too many files, so only the conclusion "success" counts here, or "No files to
  review" (nothing but pictures, docs and tests changed). "Path filters excluded 3 files from this review" says only
  that some were left out, so that one counts when the filters leave out every file the pull request changes;
- no review comment is still open.

A release too large for one review is reviewed in parts: another pull request into main, never merged, brings the same
code in several commits, each reviewed on its own, and the release's description says "Reviewed in parts: #<number>".
That counts when CodeRabbit finished its review of every commit there, no comment there is open, and each file it would
have read in the release is the same there, so a later change needs a commit and a review of its own.

Uses the gh command with the workflow's own token (GH_TOKEN; actions, checks, statuses and pull requests: read,
and statuses: write for --post).
"""
import argparse
import fnmatch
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
PARTS = re.compile(r"^Reviewed in parts: #(\d+)\s*$", re.M)
FILTERED = re.compile(r"^Path filters excluded \d+ files? from this review\.?$", re.I)
LEFT_OUT = re.compile(r"^\s*-\s*[\"']!(.+?)[\"']\s*$", re.M)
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


def skipped_by_filters(run):
    """Whether CodeRabbit's check was skipped saying that its path filters left files out."""
    title = ((run.get("output") or {}).get("title") or "").strip()
    return run.get("status") == "completed" and run.get("conclusion") == "skipped" and bool(FILTERED.match(title))


def nothing_to_read(changed, listed, filters):
    """Whether the filters leave out every one of the [changed] files, as GitHub lists them for a pull request that
    changes [listed] files. A list that is empty or cut off says no, and a file that moved counts under both its names."""
    paths = {p for f in changed for p in (f["filename"], f.get("previous_filename")) if p}
    return bool(paths) and len(changed) == listed and all(left_out(p, filters) for p in paths)


def rabbits(runs):
    """CodeRabbit's newest check, in a list. It counts only from its own app: any workflow could name a job like it."""
    return newest([r for r in runs if r["name"] == CODERABBIT and (r.get("app") or {}).get("slug") == CODERABBIT_APP])


def left_out(path, filters):
    """Whether CodeRabbit's path filters leave [path] out: "**/*.png" anywhere, "docs/**" everything below."""
    return any(fnmatch.fnmatchcase(path, f.replace("**", "*")) or f.startswith("**/") and fnmatch.fnmatchcase(path, f[3:])
               for f in filters)


def unread(before, release, parts, filters):
    """The files the release changes that the parts don't hold in the same state, of those CodeRabbit reads. Each
    argument but [filters] is a commit's files: path to content id."""
    changed = [p for p in sorted(before.keys() | release.keys()) if before.get(p) != release.get(p)]
    return [p for p in changed if not left_out(p, filters) and parts.get(p) != release.get(p)]


def judge_parts(number, commits, open_comments, unread_files):
    """What's wrong with a review in parts. [commits]: each commit of pull request [number] with its check runs."""
    problems = []
    for sha, runs in commits:
        rabbit = rabbits(runs)
        if not rabbit or rabbit[0].get("status") != "completed" or rabbit[0].get("conclusion") != "success":
            problems.append(f"CodeRabbit has not finished reviewing {sha[:8]} of #{number}")
    if not commits:
        problems.append(f"#{number} has no commits to review")
    if open_comments:
        problems.append(f"{open_comments} review comment(s) still open on #{number}")
    if unread_files:
        problems.append(f"{len(unread_files)} file(s) differ from what was reviewed in #{number}, such as {unread_files[0]}")
    return problems


def judge(runs, statuses, open_comments, parts=None):
    """(problems, pending, missing) for one commit: its check runs, its commit statuses (newest first) and how many
    review comments are open. [missing] are the checks that must be there and aren't yet. [parts] is what's wrong with
    its review in parts, which then stands for CodeRabbit's own check here (an empty list too, when there is nothing to
    read); None when it has none."""
    problems, pending, missing = [], [], []
    rabbit = rabbits(runs)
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
    if parts is not None:
        problems += parts
    elif not rabbit:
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


def files(commit):
    tree = gh(f"repos/{REPO}/git/trees/{commit}?recursive=1")
    if tree.get("truncated"):
        raise SystemExit(f"::error::GitHub didn't list every file of {commit}")
    return {f["path"]: f["sha"] for f in tree["tree"] if f["type"] == "blob"}


def path_filters():
    """What CodeRabbit's settings leave out of every review."""
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".coderabbit.yaml")) as settings:
        return LEFT_OUT.findall(settings.read())


def in_parts(number, commit):
    """What's wrong with the review in parts of pull request [number], or None when its description names none."""
    pull = gh(f"repos/{REPO}/pulls/{number}")
    named = PARTS.search((pull.get("body") or "").replace("\r", ""))
    if not named:
        return None
    other = int(named.group(1))
    helper = gh(f"repos/{REPO}/pulls/{other}")
    if other == number or helper["base"]["ref"] != "main" or (helper["head"]["repo"] or {}).get("id") != pull["base"]["repo"]["id"]:
        return [f"#{other} is no pull request of this repository into main, so it can't stand for the review"]
    commits = [(c["sha"], check_runs(c["sha"])) for c in pages(f"repos/{REPO}/pulls/{other}/commits")]
    if len(commits) != helper["commits"]:
        return [f"GitHub listed {len(commits)} of the {helper['commits']} commits of #{other}, so they can't all be checked"]
    return judge_parts(other, commits, open_comments(other),
                       unread(files(pull["base"]["sha"]), files(commit), files(helper["head"]["sha"]), path_filters()))


def look(number, commit):
    runs = check_runs(commit)
    # A finished review of the commit itself is always enough.
    rabbit = rabbits(runs)
    whole = rabbit and rabbit[0].get("status") == "completed" and not reviewed(rabbit[0])
    # So is a review with nothing to read, when the filters really leave out every file.
    if rabbit and skipped_by_filters(rabbit[0]):
        pull = gh(f"repos/{REPO}/pulls/{number}")
        if pull["head"]["sha"] == commit and nothing_to_read(
                pages(f"repos/{REPO}/pulls/{number}/files"), pull["changed_files"], path_filters()):
            return judge(runs, pages(f"repos/{REPO}/commits/{commit}/statuses"), open_comments(number), [])
    return judge(runs, pages(f"repos/{REPO}/commits/{commit}/statuses"), open_comments(number),
                 None if whole else in_parts(number, commit))


def check(number, commit, wait, look=look, sleep=time.sleep, clock=time.monotonic, found=None):
    """What stands in the way of the pull request, after waiting up to [wait] minutes for the checks still running. With
    [found] it is told of a problem as soon as nothing runs any more, and the wait goes on: closing the last comment or
    a check's second run, which start no workflow, then clear it by themselves."""
    start, clean = clock(), 0
    while True:
        problems, pending, missing = look(number, commit)
        minutes = (clock() - start) / 60
        waiting = pending + (missing if minutes < min(SHOWS_UP, wait) else [])
        if not waiting:
            problems += [f"{name} is missing" + (f": {ASK}" if name == CODERABBIT else "") for name in missing]
            clean += 1
            if problems and found and minutes < wait:
                found(problems)
                clean = 0
                sleep(300)
                continue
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
        def found(now):
            print("Not yet: " + "; ".join(now), flush=True)
            post(commit, "failure", now[0])

        problems = check(int(args.which), commit, args.wait, found=found if args.post else None)
        if args.post:
            post(commit, "failure" if problems else "success",
                 problems[0] if problems else "Every check is green and CodeRabbit reviewed this code")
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
        print("::notice::Every check is green and CodeRabbit reviewed the code.")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
