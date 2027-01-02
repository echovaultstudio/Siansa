#!/usr/bin/env bash
# Sends a version's What's new and its APKs, the phone's and the TV's, to an F-Droid repo on our server (ci.yml).
#   fdroid_send.sh release 2.1.1          the normal repo, https://siansa.app/fdroid/repo
#   fdroid_send.sh beta 2.2.0-beta1       the beta repo, https://siansa.app/fdroid/beta/repo
# Run where siansa-<version>.apk, siansa-tv-<version>.apk and notes/ are, with FDROID_HOST, FDROID_SSH_KEY and
# FDROID_KNOWN_HOSTS set. They go over SSH to a key that can only publish (siansa-publish there; the server kit is in the
# private siansa-dev repo, #634). Exit code 3: the server has no beta repo yet, and nothing was sent.
#
# The TV app goes under the same name as the phone's (app.siansa, issue #988): it needs Android TV
# (android.software.leanback), so F-Droid on a phone passes it by and offers the phone's, and a TV gets the TV's.
set -euo pipefail
channel="$1"
v="$2"
here=$(cd "$(dirname "$0")" && pwd)
# "beta" in front of what's asked for picks the beta repo there.
beta=""
name="F-Droid repo"
if [ "$channel" = beta ]; then
  beta=beta
  name="F-Droid beta repo"
fi

if [ -z "${FDROID_HOST:-}" ] || [ -z "${FDROID_SSH_KEY:-}" ] || [ -z "${FDROID_KNOWN_HOSTS:-}" ]; then
  echo "::notice::$name: no server set up (FDROID_HOST, FDROID_SSH_KEY, FDROID_KNOWN_HOSTS); skipped."
  [ -z "$beta" ] || exit 3
  exit 0
fi
install -m 700 -d ~/.ssh
trap 'rm -f ~/.ssh/fdroid' EXIT
(umask 077; printf '%s\n' "$FDROID_SSH_KEY" > ~/.ssh/fdroid)
printf '%s\n' "$FDROID_KNOWN_HOSTS" > ~/.ssh/known_hosts
server() {
  # shellcheck disable=SC2086 # no word at all when nothing is asked for
  ssh -i ~/.ssh/fdroid -o BatchMode=yes -o StrictHostKeyChecking=yes "siansa-deploy@$FDROID_HOST" ${1:+"$1"}
}

# Asked first: a server kit from before the beta repo must never take a beta for a release.
if [ -n "$beta" ]; then
  code=0
  server "beta ready" < /dev/null || code=$?
  if [ "$code" = 255 ]; then echo "::error::$name: the server can't be reached"; exit 1; fi
  if [ "$code" != 0 ]; then echo "::notice::$name: not set up on the server yet (deploy/scripts/setup-beta.sh in siansa-dev)"; exit 3; fi
fi

# The version's What's new first, for the phone and the TV build (each by its version code), so their APKs' index has
# it: the same text as Google Play's (scripts/fdroid_notes.py, issue #1811). Turned away is a warning, and the APKs go
# up all the same.
python3 "$here/fdroid_notes.py" "$v" > fdroid-notes.txt || : > fdroid-notes.txt
AAPT2=$(ls "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/nonexistent}}"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -1) || AAPT2=""
if [ -s fdroid-notes.txt ] && [ -n "$AAPT2" ]; then
  for apk in "siansa-$v.apk" "siansa-tv-$v.apk"; do
    [ -f "$apk" ] || continue
    code=$("$AAPT2" dump badging "$apk" | sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" | head -1) || code=""
    [ -n "$code" ] || continue
    server "${beta:+beta }notes app.siansa $code" < fdroid-notes.txt \
      && echo "::notice::$name: What's new for $apk ($code)" \
      || echo "::warning::$name: What's new for $apk not taken (is siansa-publish up to date on the server?)"
  done
fi
server "$beta" < "siansa-$v.apk"
echo "::notice::$name: Siansa $v"
if [ -f "siansa-tv-$v.apk" ]; then
  server "$beta" < "siansa-tv-$v.apk" || { echo "::error::$name: Siansa TV $v wasn't taken"; exit 1; }
  echo "::notice::$name: Siansa TV $v"
fi
