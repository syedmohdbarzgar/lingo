#!/usr/bin/env bash
#
# Release-readiness check ON A PHONE (Phase 4). The unit suite can prove the
# content gate, the migrations and every engine, but three things only hardware
# can answer: does the app still work with no network, how long does a first
# launch take on this device, and does a cold start stay under a second once the
# bundle is seeded.
#
# Like install_debug.sh it is a NO-OP when nothing is attached — the everyday
# loop is tests.
#
# What it does, in order:
#   1. installs the chosen flavour's debug APK,
#   2. CLEARS the app's data (fresh install: no content, no learner state),
#   3. turns airplane mode ON, cold-starts the app and measures it — that is the
#      first launch, which also seeds the 2888-exercise bundle into Room. The app
#      must reach its first screen without a crash and without asking for the
#      network, because nothing in the learning path touches it. What that screen
#      *is* depends on the install — a cleared one opens the onboarding intro — so
#      the run reports the shell's own gate decision (`LingoGate`, logged by
#      `LockGate`) instead of calling the launcher's activity "Home". That activity
#      was called Home once and the screen was neither Home nor the paywall.
#   4. cold-starts a second time (content already seeded) for the steady-state
#      launch time,
#   5. restores airplane mode to whatever it was, and prints both times plus the
#      seeder's own log line ("seeded v64 in … ms").
#
# Usage:
#   scripts/verify_device.sh [bazaar|myket|googlePlay]   # default: bazaar
#   scripts/verify_device.sh --list-devices
#   scripts/verify_device.sh bazaar --require-device      # CI: no device is a failure
#   ANDROID_SERIAL=emulator-5554 scripts/verify_device.sh  # pick one of several attached devices
#     (adb's own variable: the label, every adb call and AGP's install task follow it, and a
#      serial that is not attached is a failure rather than the first device being used)
#
# Exit codes: 0 = checked (or nothing attached), 1 = the check failed.
#
# `--require-device` (or `EXPECT_DEVICE=1`) exists for the `device` CI job: the
# no-op-on-a-laptop behaviour is right for a human, and a false green in CI when
# the emulator never booted is exactly the "suite that proves nothing" this
# project refuses to keep.
set -uo pipefail

root_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$root_dir"

package="org.token.english"
launcher="$package/.SplashActivity"

# Windows/Git Bash ships a 0-byte `adb` placeholder next to the real `adb.exe`.
exe_suffix=""
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*) exe_suffix=".exe" ;;
esac

find_adb() {
  local dirs=()
  local sdk_dir=""
  if [ -f local.properties ]; then
    sdk_dir="$(grep -m1 '^sdk\.dir=' local.properties | cut -d= -f2- | tr -d '\r')"
  fi
  [ -n "${ANDROID_HOME:-}" ]     && dirs+=("$ANDROID_HOME")
  [ -n "${ANDROID_SDK_ROOT:-}" ] && dirs+=("$ANDROID_SDK_ROOT")
  [ -n "$sdk_dir" ]              && dirs+=("$sdk_dir")
  dirs+=("$LOCALAPPDATA/Android/Sdk" "/e/AndroidSDK" "$HOME/Android/Sdk")

  local dir posix
  for dir in "${dirs[@]}"; do
    [ -n "$dir" ] || continue
    posix="${dir//\\//}"
    if [ ! -d "$posix" ] && command -v cygpath >/dev/null 2>&1; then
      posix="$(cygpath -u "$dir" 2>/dev/null || echo "$posix")"
    fi
    if [ -s "$posix/platform-tools/adb$exe_suffix" ]; then
      echo "$posix/platform-tools/adb$exe_suffix"; return 0
    fi
  done

  local on_path
  on_path="$(command -v "adb$exe_suffix" 2>/dev/null || true)"
  [ -n "$on_path" ] && { echo "$on_path"; return 0; }
  return 1
}

if [ "${1:-}" = "--list-devices" ]; then
  if adb_path="$(find_adb)"; then "$adb_path" devices; else echo "adb not found."; exit 0; fi
  exit 0
fi

FLAVOR=""
REQUIRE_DEVICE="${EXPECT_DEVICE:-0}"
for arg in "$@"; do
  case "$arg" in
    --require-device) REQUIRE_DEVICE=1 ;;
    bazaar|myket|googlePlay) FLAVOR="$arg" ;;
    *) echo "unknown argument: '$arg' (expected a flavour, --require-device or --list-devices)" >&2; exit 2 ;;
  esac
done
FLAVOR="${FLAVOR:-bazaar}"

if ! ADB="$(find_adb)"; then
  echo "Android platform-tools not found — nothing to verify on hardware."
  [ "$REQUIRE_DEVICE" = "1" ] && { echo "FAILED: --require-device was set."; exit 1; }
  exit 0
fi

connected="$("$ADB" devices | awk 'NR > 1 && $2 == "device" { print $1 }')"
unauthorized="$("$ADB" devices | awk 'NR > 1 && $2 == "unauthorized" { print $1 }')"

if [ -z "$connected" ]; then
  if [ -n "$unauthorized" ]; then
    echo "Device connected but not authorised: $(echo "$unauthorized" | tr '\n' ' ')"
    echo "Accept the 'Allow USB debugging?' prompt on the phone, then re-run."
  elif [ "$REQUIRE_DEVICE" = "1" ]; then
    # CI reached here with --require-device, so the emulator that should have
    # booted did not: report that, instead of the laptop's "nothing to do".
    echo "FAILED: --require-device was set but no device is attached (the emulator never came up)."
    exit 1
  else
    echo "No device attached — the hardware check did not run (this is not a failure)."
    echo "Plug in a phone with USB debugging enabled, then run: scripts/verify_device.sh $FLAVOR"
  fi
  exit 0
fi

# Which device this run targets. `ANDROID_SERIAL` is adb's own way of choosing (it is what
# `adb shell` and AGP's install task read), so honouring it here keeps the printed label and the
# commands on the same phone — with a phone and an emulator both attached the label used to name
# the first one while every command ran against whichever adb defaulted to. CI has one device and
# sets nothing, so its behaviour is unchanged.
device="${ANDROID_SERIAL:-$(echo "$connected" | head -n1)}"
if ! echo "$connected" | grep -qx "$device"; then
  echo "FAILED: ANDROID_SERIAL='$device' is not one of the attached devices ($(echo "$connected" | tr '\n' ' '))."
  exit 1
fi
echo "Device: $device"
echo "Model:  $("$ADB" shell getprop ro.product.model | tr -d '\r')"
echo "SDK:    $("$ADB" shell getprop ro.build.version.sdk | tr -d '\r')"

# --- 0. install ---------------------------------------------------------------

echo
echo "Installing ${FLAVOR}Debug..."
if ! ./gradlew ":app:install${FLAVOR^}Debug" >/tmp/verify_device_install.log 2>&1; then
  echo "install failed — see /tmp/verify_device_install.log"
  tail -5 /tmp/verify_device_install.log
  exit 1
fi
echo "Installed."

# --- 1. airplane mode ---------------------------------------------------------

previous_airplane="$("$ADB" shell settings get global airplane_mode_on | tr -d '\r')"
[ -n "$previous_airplane" ] || previous_airplane=0

set_airplane() {
  local want="$1" # 1 = on, 0 = off
  if [ "$want" = "1" ]; then
    "$ADB" shell cmd connectivity airplane-mode enable >/dev/null 2>&1 ||
      "$ADB" shell settings put global airplane_mode_on 1 >/dev/null 2>&1
  else
    "$ADB" shell cmd connectivity airplane-mode disable >/dev/null 2>&1 ||
      "$ADB" shell settings put global airplane_mode_on 0 >/dev/null 2>&1
  fi
}

restore_airplane() { set_airplane "$previous_airplane"; }
trap restore_airplane EXIT

set_airplane 1
sleep 3
echo "Airplane mode: on (state before this run: $previous_airplane)"

failures=0
fail() { failures=$((failures + 1)); echo "  [FAIL] $*"; }
ok()   { echo "  [ OK ] $*"; }

# --- 2. first launch: fresh install, no network -------------------------------

echo
echo "Clearing app data (this is a fresh install: content and learner state go away)..."
# A clear that silently fails turns this whole check into a warm start of the
# learner's own data — and MIUI does refuse it (Redmi Note 7, 2026-12-04: the old
# database survived with its 13:25 timestamp while the script reported a fresh
# install, so "no seeder line" was the truth and the check was wrong).
cleared="$("$ADB" shell pm clear "$package" 2>&1 | tr -d '\r')"
if ! echo "$cleared" | grep -q "Success"; then
  # MIUI refuses `pm clear` from the shell (`SecurityException: … does not have
  # permission CLEAR_APP_USER_DATA`, Redmi Note 7, API 29). Uninstalling is the same
  # fact by another route: the package and its data both go, and the reinstall below
  # is what the fresh-install check needs. A refusal here must not become a warm start
  # reported as a cold one — that is exactly what this run found.
  echo "  pm clear refused; uninstalling to get a real fresh install"
  "$ADB" uninstall "$package" >/dev/null 2>&1 || true
  if ! ./gradlew ":app:install${FLAVOR^}Debug" >>/tmp/verify_device_install.log 2>&1; then
    echo "  [FAIL] re-install after the uninstall failed — see /tmp/verify_device_install.log"
    tail -5 /tmp/verify_device_install.log
    exit 1
  fi
  if ! "$ADB" shell pm list packages | tr -d '\r' | grep -qx "package:$package"; then
    echo "  [FAIL] the app is not installed after the uninstall"
    exit 1
  fi
  echo "  reinstalled: content and learner state are gone"
fi

"$ADB" logcat -c >/dev/null 2>&1
started="$("$ADB" shell am start -W -S -n "$launcher" 2>&1 | tr -d '\r')"
first_total="$(echo "$started" | sed -n 's/^TotalTime: //p' | head -n1)"
if [ -n "$first_total" ]; then
  echo "First launch (cold, seeding): ${first_total}ms"
else
  fail "am start -W printed no TotalTime: $(echo "$started" | head -n2 | tr '\n' ' ')"
fi

# The splash waits for seeding, then hands off to MainActivity (exported=false, so
# this dumpsys check is the only way to confirm it arrived).
#
# Polled, not slept: a fixed 12 s window called a weak phone a failure while the app
# was still seeding (see README of the 2026-12-04 run). The bound is 30 s — the
# splash's own ceiling is 8 s (`MAX_WAIT_MS`), plus the seed, plus this device's
# cold start — and the wait is reported, so "slow" and "stuck" stop looking alike.
wait_for_home() {
  local limit="$1" elapsed=0
  while [ "$elapsed" -lt "$limit" ]; do
    local resumed
    resumed="$("$ADB" shell dumpsys activity activities 2>/dev/null \
      | grep -m1 -E 'mResumedActivity|topResumedActivity' | tr -d '\r')"
    if echo "$resumed" | grep -q MainActivity; then
      echo "$elapsed"
      return 0
    fi
    sleep 1
    elapsed=$((elapsed + 1))
  done
  echo "$limit"
  return 1
}

if ready_after="$(wait_for_home 30)"; then
  ok "reached MainActivity with no network (${ready_after}s after the launch)"
  # Which screen the shell settled on, read from the app's own gate decision (`LockGate`):
  # "MainActivity resumed" is the activity behind every screen, so on its own it said nothing about
  # what the learner sees — and the earlier run called a locked install's paywall "Home". A fresh
  # install is LOCKED (`EntitlementPolicy`: SUBSCRIPTION → COMPANION → LOCKED), so "paywall" is the
  # expected answer here and "content" would mean the data was not cleared.
  # Polled, not read once: the gate logs when the entitlement flow first answers, which lands
  # *after* the splash hands off (the first read of this line found nothing and called a good
  # launch a failure). Bounded, because a run that waits forever is the other useless answer.
  gate_line=""
  gate_waited=0
  while [ "$gate_waited" -lt 12 ]; do
    gate_line="$("$ADB" logcat -d -s "${LockGate_TAG:-LingoGate}:I" 2>/dev/null \
      | tr -d '\r' | grep -v '^-' | tail -n1)"
    [ -n "$gate_line" ] && break
    sleep 1
    gate_waited=$((gate_waited + 1))
  done
  if [ -n "$gate_line" ]; then
    # "exempt" is a route the gate does not govern — the onboarding intro a cleared install opens
    # on, the placement, Settings; "paywall"/"home"/"content" are what the gate itself decided.
    # Reported rather than asserted, because which one is correct depends on the install: a cleared
    # install on a device with no purchase and no companion app is locked, and its intro is the
    # expected answer — and an install holding the companion grant still shows that intro.
    ok "the shell settled on: ${gate_line##*LingoGate: } (its own gate decision, ${gate_waited}s of polling)"
  else
    fail "the app logged no gate decision after 12s — 'adb logcat -d -s LingoGate:I' is empty, so the launch proved less than it looks"
  fi
else
  fail "did not reach MainActivity offline in 30s — see: adb shell dumpsys activity activities"
fi

seed_line="$("$ADB" logcat -d -s ContentSeeder:I 2>/dev/null | tr -d '\r' | grep 'seeded v' | tail -n1)"
if [ -n "$seed_line" ]; then
  ok "seed: $seed_line"
else
  fail "the seeder logged no completion line (a seed that never finished leaves Home empty)"
fi

crashes="$("$ADB" logcat -d -s AndroidRuntime:E 2>/dev/null | tr -d '\r' | grep -A3 "$package" || true)"
if [ -z "$crashes" ]; then
  ok "no crash in logcat"
else
  fail "crash in logcat:"
  echo "$crashes" | head -20
fi

# --- 3. second launch: content already seeded --------------------------------

echo
started="$("$ADB" shell am start -W -S -n "$launcher" 2>&1 | tr -d '\r')"
second_total="$(echo "$started" | sed -n 's/^TotalTime: //p' | head -n1)"
[ -n "$second_total" ] || second_total="?"
echo "Second launch (cold, seeded): ${second_total}ms"

# --- 4. summary ---------------------------------------------------------------

echo
echo "Summary — ${FLAVOR}Debug on $device (airplane mode on for both launches)"
echo "  first launch  : ${first_total}ms  (includes the one-time content seed)"
echo "  later launch  : ${second_total}ms  (room already seeded)"
[ -n "${seed_line:-}" ] && echo "  seeder        : ${seed_line#*ContentSeeder: }"
echo
echo "A weak phone is the interesting case: the splash holds for at most 8s while"
echo "seeding (SplashActivity.MAX_WAIT_MS). A seed line above ~6s on the target"
echo "device means the bundle is close to that ceiling and the splash is hiding it."

if [ "$failures" -gt 0 ]; then
  echo "FAILED: $failures check(s) above."
  exit 1
fi
echo "Passed."
