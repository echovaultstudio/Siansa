# Contributing to Siansa

Found a bug or missing something? Use **Settings › Help › Report or suggest** in the app, or open an
[issue](https://github.com/echovaultstudio/Siansa/issues). Pull requests are welcome: the short version of how is below,
and `CLAUDE.md` has every rule.

## Pull requests

- Branch from `dev` and open the pull request against `dev`, one issue per pull request (`Fixes #N`).
- Add a note in `changelog.d/` for anything a user notices (see [its README](changelog.d/README.md)). Don't edit
  `CHANGELOG.md` or `version.txt`: the release writes them.
- Add or update unit tests for any logic you change.
- Update the [docs](docs/MAINTAINING.md) for anything a user notices, in the same pull request.

## Branches and releases

1. Everything goes to `dev` first. Each push there builds **Siansa Dev** and **Siansa TV Dev**, test apps that install next
   to the real ones.
2. When `dev` is ready for everyone, it goes to `main` in one pull request. **Release gate** holds it back until every check
   is green, CodeRabbit has reviewed the latest commit and every review comment is closed.
3. The merge is the release. CI runs all the checks again with the emulator tests, raises the version (fixes 1.9.0 → 1.9.1,
   new features 1.9.1 → 1.10.0), and sends the app to F-Droid and Google Play. Each fixed issue gets a comment with the
   version that has the fix.

Siansa is never published as a file on GitHub. [CHANGELOG.md](CHANGELOG.md) and [RELEASES.md](RELEASES.md) list what each
release brought.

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
and an emulator, and press Run. It has to be a version of Android Studio that knows Android Gradle Plugin 9.5; update
it if the sync says the plugin is too new. If the sync says the Java version is incompatible, choose a JDK 21 (or download one there) under Settings › Build,
Execution, Deployment › Build Tools › Gradle › Gradle JDK.

The release signing key isn't in the repository: CI gets it from its secrets, and a local build is unsigned. To sign
one with a key of your own, set `SIANSA_KEYSTORE` (the file's path), `SIANSA_KEYSTORE_PASSWORD`, `SIANSA_KEY_ALIAS` and
`SIANSA_KEY_PASSWORD`. A build signed with your own key can't update a copy installed from Google Play or F-Droid, and
the other way round.
