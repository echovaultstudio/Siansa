# Siansa

Personal Android music player for Navidrome (Kotlin, Jetpack Compose, Media3, Coil 3, Room).
Source: `app/src/main/java/app/siansa/`. Unit tests: `app/src/test/`. Emulator tests: `app/src/androidTest/`.

## Branches: `dev`, `beta` and `main`

- **Everything goes to `dev` first: features, bug fixes and security fixes**, so the owner can test it before a main
  release. Only a critical bug, or a serious one the owner chooses to send that way, may go straight to `main`
  ("How bad a bug is" below). Branch from
  `dev` and open the pull request against `dev`. Each push to `dev` builds Siansa Dev (`.github/workflows/dev-app.yml`;
  skipped when a push changes only `tv/`) and Siansa TV Dev (`tv-dev.yml`; skipped when a push changes only phone-only
  files). See each one's `paths-ignore`. These are test
  builds installed next to the real apps, for the owner to try before they reach everyone.
  A pull request against `dev` doesn't close its issue on merge (GitHub only does that on `main`): leave the issue
  open with a comment that it's in Siansa Dev; it closes when `dev` reaches `main`.
- **A pull request against `main` only when the owner asks for one** for that change, or says yes when asked about a
  critical or serious bug (below). The one standing exception is
  the screens update, started by the owner from siansa-dev (`.github/workflows/screens-update.yml` there): its pull
  request brings the README's pictures and `docs/` up to date on `main`, with no changelog note, so it makes no release.
- **What a dev build's notes list** (Siansa Dev and Siansa TV Dev, `scripts/release_notes.py dev`): every change since
  the last release, from the notes in `changelog.d/` that `main` hasn't released, in the order they were added, oldest
  first, the ones added since the previous dev build marked New. A release takes its notes out of `changelog.d/` on
  `main`, so the first dev build after it lists only what came since. A build of another branch (an experiment) lists
  what that branch adds first, apart from what it has from `dev`; the fixed text above the list names no feature. Keep
  it so: a change to these notes keeps this rule and its tests (`scripts/test_release_notes.py`).
- When the owner has tried `dev` and it's ready for everyone, `dev` goes to `main` in one pull request, which the owner
  merges. That merge is the release: every note in `changelog.d/` goes into it.
- **A bigger release goes through `beta` first**: `dev` → `beta` → `main`, each by its own pull request. A small one may
  go from `dev` straight to `main`, as above, when the owner chooses so and no beta is being tried.
  1. **Start:** a pull request from `dev` to `beta`, when the owner asks for a beta. It is reviewed, labelled and merged by
     the steps below for a pull request into `main` (Release gate and CodeRabbit included), **with a merge commit**, never
     squashed: a squash would make every later merge between the branches clash. It closes no issues.
  2. **Each push to `beta` that changes the app publishes the next beta** (`ci.yml`, job `beta`): 2.2.0-beta1, 2.2.0-beta2 …,
     once every check and the emulator tests pass. It is Siansa itself, with the release's app id and key, for the phone and
     the TV, and goes only to the F-Droid beta repo (`https://siansa.app/fdroid/beta/repo`): never to the normal one or Google
     Play. GitHub gets a pre-release with the notes, without the APK. The tag is the bare name, without the "v" releases have.
  3. **Only fixes go into `beta`**, as pull requests against `beta`, cut from `beta`. New features keep going to `dev`. A fix
     to something only the beta has gets no changelog note, as always.
  4. **Everything on `beta` comes back to `dev` by itself** (below), so never make the same fix twice. That holds for taking
     something out, too: what is reverted on `beta` is then reverted on `dev`, so put it back there by reverting the revert.
  5. **Finish:** when a beta has been quiet for about a week, a pull request from `beta` to `main`, by the steps below, with a
     merge commit. The release's build number is higher than its betas', so testers get it as a normal update.
- An urgent fix that went to `main` meanwhile comes into `beta` by itself and makes a new beta. The release itself isn't sent
  to the beta repo while a beta of a later version is out (`scripts/beta.py ahead`).
- **`dev` (or `beta`) reaches `main` only through a pull request, every time**, however short the request for a release is: never a
  direct merge or push. All of it is reviewed once more there before it reaches everyone:
  1. Open the pull request from `dev` (or `beta`) to `main`.
  2. Label it `ui` and `tv`, and wait for CodeRabbit's review of its latest commit; read any other bot's too. If
     CodeRabbit hasn't started after some ten minutes, comment `@coderabbitai full review` once. If its limit is used up
     or it skipped the review, that is no review, and another bot's doesn't stand in for it here: leave the pull request
     open and tell the owner.
  3. Fix what it finds in a pull request against the branch it comes from; once that is merged, this one has the fix too. Then wait for
     the review of the new commit, as under "Pull requests" below.
  4. Tell the owner when no finding is open and the checks have passed, and stop there. Merge only when the owner says
     so after that; the request that started the release is not that go-ahead.
- **Release gate** (`scripts/release_gate.py`) holds that rule for every pull request into `main` or `beta`: every check green,
  CodeRabbit's finished review of the latest commit, every review comment closed. After a merge into `main` CI looks
  again, with the emulator tests, before it publishes anything. CodeRabbit's own check also passes when it was skipped, rate limited
  or had too many files, so read the gate, not that. For up to three hours after a push it notices
  within five minutes that the last comment was closed; after that, re-run it.
- **A release too large for one CodeRabbit review is reviewed in parts.** Open a draft pull request into `main` titled
  "[Do not merge] …", its branch cut from `main` with the changed code of `dev` in commits of at most about 85 files,
  pushed one at a time: ask `@coderabbitai review` for each and wait for it to finish before the next. (`[skip ci]` in
  the commit messages saves the checks, "@siansa-review ignore" in the description a review by Mira.) Write
  `Reviewed in parts: #N` on a line of its own in the release's description: the gate then goes by those reviews. Code
  changed later, fixes too, goes in one more commit there with a review of its own. Close it unmerged at the end.
- Whatever lands on `main` (the release's own commits, a change the owner asked for there) is merged into `beta` and `dev` by
  itself, and what lands on `beta` into `dev` (`.github/workflows/main-into-dev.yml`, `scripts/merge_down.sh`: after each CI
  run on `main` and each push to `beta`, nightly and by hand; pushed with the release's deploy key), so neither falls behind.
  When two don't merge cleanly it opens an issue labelled `claude`: then merge them by hand (a pull request "main into dev",
  "main into beta" or "beta into dev", merged with a merge commit).
- Siansa Dev's purple icon and name live only in `app/src/dev/` and never reach the normal app; anything shared by
  both builds (such as the Cast TV screen, `cast-receiver/`) uses main's black, frost and amber colours and icon.
- The release writes its own commits to `main` with the `RELEASE_DEPLOY_KEY` deploy key, the one thing `main`'s
  rules let past without a pull request.

## How bad a bug is, and how its fix gets out

Sort every bug first, and say which kind it is and why. When it could be either of two, say so and let the owner choose.

| Kind | What it is | What happens |
|---|---|---|
| **Critical** | The app won't start or keeps crashing, data is lost, a login leaks, or music doesn't play for many people. | Tell the owner right away and ask. After a yes: a small pull request to `main` with only the fix. |
| **Serious** | A crash or lost data in a rare case, or a feature that doesn't work. | Fix it in `dev` straight away, and suggest a release within a few days. |
| **Small** | Looks, wording, rare oddities. | Fix it in `dev`; it goes out with the next normal release. |

A release from `dev` brings everything in `dev`. When a serious fix is waiting and `dev` holds something that isn't
ready, say so and offer the critical way below instead; the owner decides.

**A critical fix, step by step:**

1. Ask before opening the pull request to `main`: what is broken, for whom, since which version, and what the fix
   changes. No yes, no pull request to `main`; meanwhile the fix can be prepared.
2. Branch from `main`, never from `dev`, so no unfinished work goes out with it. When `dev` already has the fix, bring
   over only its commits (`git cherry-pick -x`). Only the fix, its test and one `### Fixed` note in `changelog.d/`:
   nothing tidied on the way, no `### Added`, so the release is the next small number (2.1.0 → 2.1.1). When `dev` has
   the fix's note already, bring that very file, same name and words: `main-into-dev.yml` then takes it out of `dev`.
   Otherwise the next release lists the fix again.
3. For the owner's short test, push the same commit to `experiment/<name>` too: `dev-app.yml` builds a Siansa Dev from
   it, without `dev`'s other work (it replaces the Siansa Dev on the phone until the next one is installed). For a bug
   on the TV, push it to `claude/tv-<name>`, which `tv-dev.yml` builds. Check that the build started. Delete such a
   branch and its pre-release after the merge.
4. Label the pull request `ui` and `tv`. The release gate holds as for any release: every check green, CodeRabbit's
   finished review of the latest commit, every comment closed. Fix findings on this branch, not in `dev`,
   push each fix to the test branch too, and tell the owner when the build they tried is no longer the latest.
5. Merge only when the owner has tested it and says so after that; the yes to step 1 is not that go-ahead. The merge
   publishes the release.
6. When CI on `main` has finished, check that `main-into-dev.yml` brought the fix into `dev`. Where it opened an issue
   about a conflict, sort that out straight away: it blocks the next release.

## Every change

- **Never write the owner's words into either repository.** No quotes of what the owner said or asked, and no "the
  owner said / asked / wants" with a date, in code, comments, tests, commit messages, changelog notes, docs, issues
  or pull requests. Say what the code does and why, in your own words; point to an issue number
  when the reason needs a source. This holds for both repositories (this one and `echovaultstudio/siansa-beats`).
- Build and test before opening a pull request: `gradle :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:lintDebug :app:assembleRelease :app:bundleRelease`.
  Lint errors fail the build.
- Add or update unit tests in `app/src/test/` for any logic you change.
- Siansa plays from Navidrome, Emby and Jellyfin. Test anything that takes a server's addresses or answers (the
  player, downloads, the song cache, covers, scrobbling) on all three with `EveryServer.all`
  (`app/src/test/java/app/siansa/servers/`), and don't read a song from `?id=` alone: use `streamSongId` (issue #903).
  The Servers workflow (`.github/workflows/servers.yml`) runs `RealServersTest` against real Navidrome, Emby and
  Jellyfin with the test library in `scripts/servers/`: add a check there for anything new the app asks of a server.
- Add a note file in `changelog.d/` (e.g. `changelog.d/issue-42.md`, see its README) with `### Fixed` /
  `### Added` / `### Changed`, written for the app's user in plain words. Don't edit `CHANGELOG.md` or
  `version.txt`: the release does that, so pull requests never conflict over them. Use `### Added` only for
  something new to the user: it makes the release a new feature version (0.1.x → 0.2.0).
- **A note says the finished result, not the steps on the way.** The changelog lists what a release brings, so
  something no release has yet has one note: a later pull request that reshapes it (a height, a name, a place, one
  more choice) edits that note instead of adding its own, a fix to it adds none, and taking it out again deletes its
  note. A change nobody would notice gets no note.
- Update the user docs for anything a user would notice (every `### Added` or `### Changed` note, a new or renamed
  setting, a changed default, a new requirement or a new service the app talks to). They live in
  `docs/` of this repository (see `docs/MAINTAINING.md` for which page). Change them in the same pull request, and say
  which pages in it. The forum shows them from `main` (siansa.app/docs): list a new page in `docs/forum.json`.
- A new or dropped call to Siansa Beats goes into `docs/api.md`'s Siansa Beats section in the same pull request
  (`BeatsApiListTest` fails until it does), and what it sends and reads must be in Siansa Beats' `beats/openapi.json`.
- Log what matters for tracing problems with `AppLog` (`i`, `w`, `e`; `d` for detail). Never log passwords,
  tokens or API keys (`AppLog.redact` removes them from addresses). Server addresses and IPs are logged: the log
  is a debugging tool. A request is one short line, and pictures are counted (`RequestTally`); every request is written
  in full only with Full requests on (issue #180).
- UI text: short, plain English, no jargon. Follow the existing Siansa theme (`ui/Theme.kt`); test light and dark.
- Spacing: every gap and padding is a step of the scale in `ui/Spacing.kt` (`Space.Tight` 4, `Small` 8,
  `Medium` 12, `Page` 16, `Section` 24, `Large` 32 dp), picked by what the space is for (see its comment).
  No raw dp numbers in `padding`, `spacedBy`, `PaddingValues` or `Spacer`: `SpacingPolicyTest` fails on them.
  Pixel-exact drawing that isn't spacing (a ring, a hairline, an offset) may say `// spacing: exact` on its line.
  Pages use `Space.Page` at their left and right edges and `Space.Section` between sections.
- Visual changes: keep spacing even (the same gap above and below a row of chips, buttons or a badge) and add
  a check for it to the spacing tests of that area in `app/src/androidTest/java/app/siansa/` (`SpacingHomeTest`,
  `SpacingPlayerTest`, `SpacingSettingsTest`, `SpacingLibraryTest`, `SpacingListeningTest`; shared setup in
  `SpacingCheck`).
- Screenshot tests (`app/src/test/java/app/siansa/screenshots/ScreenshotTest.kt`, issue #710): draw a changed or new
  part of a page in a scene there, with long words where text can be cut off. When the look is meant to change, label
  the pull request `record screenshots` (CI records the pictures on GitHub's runner and commits them; pictures made on
  another machine can differ by a pixel), then check the pictures in the comment it posts (each one that differs from main, before and after) in light and dark
  before asking for review. The owner approves them by merging.
- Motion kit (`ui/Motion.kt`, docs/motion.md): every animation takes its length, curve or spring from `Motion`
  (`fast` 150 ms, `medium` 300, `slow` 500; `enter`, `exit`; the springs `drag`, `sheet`, `snappy`, `gentle`) and every
  buzz is `rememberBuzz()`'s `tick`, `hold` or `confirm`. Never a `tween(…)`, a `spring(…)`, an easing or an animation
  with no spec of the kit's: `MotionPolicyTest` fails on them. What the kit lacks is added to it first, in a pull
  request of its own.
- Controls kit (docs/controls.md): a pill is `SiansaPill` or `SiansaChip`; on or off is `SiansaSwitch` (the knob
  stretches as it slides, then lands round); pick one is `PickBar` (`GlassPickBar` on glass, `MoodSegment` in Flow), or
  a list with `PickMark`; a checkbox only ticks
  rows in a list. Never Material's chips, switch, radio or segmented buttons: `ControlsPolicyTest` and
  `DesignSetPolicyTest` fail on them.
- **A new toggle, choice bar, checkbox or pick list is added only with a review.** Each is counted in the lists in
  `ControlsPolicyTest`: say in the pull request what it is for and why none there does that job, bring the list up
  to date in the same pull request, and never merge it yourself. The kit's files have an owner (`.github/CODEOWNERS`).
- Navigate and change screen state only on the main thread.

## Automatic issues

Issues labelled `claude` are picked up by an hourly scheduled task in the owner's Claude workspace, which
implements them and opens a pull request. Labels show where each one is: `claude: working`, `claude: done`
(pull request open), `claude: needs info` (a question is in the issue's comments).

## Pull requests

- One issue per pull request; reference it with `Fixes #N`.
- **Changes to recent work go where that work is.** While its pull request is open, push the change to it (a new
  commit on its branch): don't open a second one. A merged pull request can't be reopened, so a change to work merged
  recently goes in one follow-up pull request: its title ends "(follow-up to #N)", its description starts with
  "Follow-up to #N" and names the original issue, and it holds only the change, so Sonar and the review bot review just that,
  and both are read and dealt with as above.
  Everything that comes up for the same work at once goes in that one follow-up, not one per point.
- **The emulator tests must run on every pull request that adds or changes anything the user sees or touches**: a
  page's look, layout, spacing, icons, text, motion, scrolling, gestures or touch areas. Label it `ui` when you open
  it, always, whatever the size of the change. `.github/workflows/ui-tests.yml` also runs them by itself when the
  pull request changes the screens, their resources or the emulator tests (`scripts/emulator_needed.py --ui`), but
  the label is still required: it covers a change elsewhere that shows on a page. Never merge (or call ready) a
  pull request whose emulator tests were skipped or failed: fix the failures on the branch, or, when they were
  already failing on `dev`, fix them in their own pull request first. A check that never ran is not a pass.
- Reports from the app (Settings › Help › Report or suggest) are issues in this repository, labelled `report` and by kind
  (`bug`, `enhancement` or `feedback`); a bug's log is kept in the private logs repository. GitHub closes a fixed issue on merge, and the release comments on it with the version that
  has the fix (`scripts/notify_fixed.py`, issue #433).
- Describe before and after, and how it was tested.
- **Read every AI review in full before merging, every time, whichever bot wrote it.** The review bots change from time
  to time; this rule doesn't. Look at the pull request itself for who reviewed it (its reviews, inline comments,
  conversation comments and checks), not at a name in this file, and when several bots are installed, read them all.
  Read each summary and every inline comment, each one opened, not only the headline, nitpicks and suggestions
  included. A green check or a high score doesn't mean it approved. Fix each finding on the branch, or answer it on the
  pull request saying why not; never resolve or dismiss a finding without a fix or an answer.
- **Only the latest commit counts.** A fix can bring a new problem, so after each push of fixes, wait for the review
  of that new commit and deal with it the same way. A bot that reviews each push by itself needs no asking: Mira
  rewrites its one walkthrough comment for the new commit within a few minutes, and that is its review. Don't ask by
  command after a push as a matter of course: it spends the bot's quota on a second review of the same commit. Only
  when a bot's review still hasn't caught up with the latest commit some ten minutes after the push, ask an installed
  one, once per commit, with the command its own comment or its documentation gives (Mira `@siansa-review review`,
  Cubic `@cubic-dev-ai review`, CodeRabbit `@coderabbitai review`). A review that was skipped, failed or stopped at
  the bot's limit is no review: ask another installed bot, else leave the pull request open and tell the owner. A
  merge of `dev` into the branch that needed no change by hand needs no new review. A pull request is ready to merge
  (by the owner, or by you where this file lets you) only when the latest commit's reviews have no open findings: each
  one fixed or answered. Findings dealt with on an older commit don't make a newer one clean. A finding in code
  already merged gets fixed in a new pull request.
- **At most three review rounds for small findings.** When, after three rounds of fixes, the bots still find only
  nitpicks (wording, style, naming, small refactors), stop: list what's left in the pull request comment and leave
  the call to the owner. Bugs, security findings and failed checks are never left this way: they always get fixed.
- **Sonar's quality gate must pass too, every time.** SonarCloud checks each pull request ("SonarCloud Code Analysis"):
  read its result on the latest commit before merging (or calling a pull request ready), and fix what fails it on the
  branch (duplication, coverage of new code, bugs, code smells, security hotspots), the same as a review bot finding. A
  failed or missing quality gate blocks the merge; when a finding is wrong, say why on the pull request.
- **Say on the pull request what you did about each finding, where it can be seen.** Replies under an inline comment
  fold away once it's closed, so after each round of fixes post one comment in the pull request's conversation:
  each review bot and Sonar finding (and a failed check), what changed for it with the commit, or why it was left. Update
  that comment, or add another, after the next round.
- Don't merge: the owner reviews, and CI (`.github/workflows/ci.yml`) must pass. Pull requests run the build,
  Lint, unit tests and secret scan, and compile the emulator tests; the emulator tests run on the pull request
  itself for anything a user sees (above), and again after merging to main.

## Don'ts

- Don't upgrade Compose, androidx.core, navigation, Coil or Media3 past what builds against
  Android SDK 36 (see issue #23 and `.github/dependabot.yml`). Compose is at the last release that does (BOM
  2026.06.01, Compose 1.11): 1.12 needs SDK 37, and the move to that comes first, in a pull request of its own. The
  Android Gradle Plugin is at 9.5, which can build against SDK 37; it, Gradle (the wrapper and every workflow's
  `gradle-version`) and R8 move together. Material 3 is the Compose BOM's own (1.4), no longer held back. Within the SDK 36 line a
  library is updated by hand, one per pull request.
- The siansa.app server kit (Caddy, the sign-up and report service, emails, F-Droid repo scripts, website pages) and the
  owner's own runbooks are in the private `echovaultstudio/siansa-dev` repository, not here (#634, #636). The licences page stays here as
  `docs/licenses.html`; copy it to siansa-dev's `deploy/site/` when it changes.
- Don't publish the app as a file on GitHub: a release of Siansa carries its notes only, never an APK or app bundle
  (#584). Siansa reaches users only through its F-Droid repo and Google Play. The
  APK and bundle stay workflow artifacts, for the F-Droid and Google Play steps.
- Don't commit secrets: the repository is public. The signing key lives only in CI's secrets (`SIGNING_KEYSTORE_BASE64`); a local build is unsigned unless `SIANSA_KEYSTORE` points at a key of your own.
