# Contributing to Siansa

Bug reports and feature requests go in [issues](https://github.com/echovaultstudio/Siansa/issues), or
**Settings › Help › Report or suggest** in the app: a bug (the log goes along), a feature request or feedback. Pull requests are welcome. `CLAUDE.md`
has the full conventions; the short version is below.

## Pull requests

- Branch from `dev` and open the pull request against `dev`, one issue per pull request (`Fixes #N`).
- Add a note in `changelog.d/` for anything a user notices (see [its README](changelog.d/README.md)): the finished
  result, not each step, so a change to something not yet released edits that thing's note. Don't edit
  `CHANGELOG.md` or `version.txt`: the release writes them.
- Add or update unit tests for any logic you change, and update the [docs](docs/README.md) for anything a user notices,
  in the same pull request.

## Branches and releases

Everything goes to `dev` first. Each push to `dev` builds **Siansa Dev** and **Siansa TV Dev**, test builds installed
next to the real apps (`.github/workflows/dev-app.yml`, `tv-dev.yml`). When `dev` is ready for everyone, it goes to
`main` in one pull request, and that merge is the release. It can merge only when **Release gate** is green: every check passed, CodeRabbit finished a
review of the latest commit (or, for a large release, of all its code in parts), and no review comment is open (`scripts/release_gate.py`). After the merge the same is
checked again with the emulator tests, and only when all of it is green does CI publish: it raises the version by the size of
the change (fixes 1.9.0 → 1.9.1, new features 1.9.1 → 1.10.0), tags `v<version>` with the notes, records them in
`CHANGELOG.md` and the version in `version.txt`, sends the APK to the F-Droid repository and the app bundle to Google
Play's testing tracks, and comments on each fixed issue with the version that has the fix. `RELEASES.md` lists every
release with the pull requests in it.

The app is never published as a file on GitHub: it reaches people only through F-Droid and Google Play.

## Checks

| Check | What it catches |
|---|---|
| **Build** (`assembleRelease`, `bundleRelease`) | Syntax and type errors; the release must compile and shrink with R8. |
| **Unit tests** (`app/src/test`) | Mistakes in the app's own logic. Anything that reads a server's answers is tested against Navidrome, Emby and Jellyfin (`EveryServer.all`). |
| **Screenshot tests** (`app/src/test/java/app/siansa/screenshots`) | Parts of the app drawn in light and dark, at normal and large font size, compared pixel by pixel with the approved pictures. When a new look is meant, label the pull request `record screenshots`: CI draws the pictures again, commits them and comments with each one that differs, before and after. |
| **Android Lint** | Likely crashes, wrong Android API use and security issues. Errors fail the build. |
| **Secret scan** (gitleaks) | Passwords, tokens or API keys anywhere in the history. |
| **Real servers** (`.github/workflows/servers.yml`) | What the app asks of Navidrome, Emby and Jellyfin, against real ones with a test library. |
| **Emulator tests** (`app/src/androidTest`) | The app on an Android emulator against a real Navidrome: spacing, scrolling, gestures and playback. They run nightly, after merges to `main`, and on a pull request labelled `ui`. |
| **TV remote sweep** (`tv/src/androidTest`) | Every TV page walked with the remote, checking each control can be reached and works. On a pull request labelled `tv`. |
| **Coverage** (`.github/workflows/coverage.yml`) | Not a check that fails: once a week it says which share of the app's lines the unit tests reach, and the least tested packages, in the run's summary. |
| **Dependabot** | Pull requests for outdated libraries and alerts for known vulnerabilities. |

## Building it yourself

`./gradlew :app:assembleRelease` (`gradlew.bat` on Windows) with JDK 17 or 21 and the Android SDK (platform 36). It
downloads the right Gradle by itself, the same version CI uses. Before a pull request, run
`./gradlew :app:testDebugUnitTest :app:compileDebugAndroidTestKotlin :app:lintDebug :app:assembleRelease :app:bundleRelease`.

In **Android Studio**, open the repository's folder and let it sync, then choose `app` (the phone) or `tv` (Android TV)
and an emulator, and press Run. Newer versions of Android Studio come with Java 25, which this Gradle can't run on: if
the sync says the Java version is incompatible, choose a JDK 21 (or download one there) under Settings › Build,
Execution, Deployment › Build Tools › Gradle › Gradle JDK.

The release signing key isn't in the repository: CI gets it from its secrets, and a local build is unsigned. To sign
one with a key of your own, set `SIANSA_KEYSTORE` (the file's path), `SIANSA_KEYSTORE_PASSWORD`, `SIANSA_KEY_ALIAS` and
`SIANSA_KEY_PASSWORD`. A build signed with your own key can't update a copy installed from Google Play or F-Droid, and
the other way round.
