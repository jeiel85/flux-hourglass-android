#!/usr/bin/env bash
# App-launch smoke test, run by reactivecircus/android-emulator-runner in
# .github/workflows/android-ci.yml once the emulator has booted.
#
# Why a script: the runner action executes each line of its `script:` input as
# a separate `sh -c`, so retries and diagnostics can't be written inline.
#
# Why every adb call is bounded: in the runs that hung (#4), the emulator's adb
# transport closed ~30 s after the app started (`adb shell pidof` → "error:
# closed"), and the old failure branch's `adb logcat` then sat in "waiting for
# device" until GitHub's 6 h job limit. adb never gives up on its own.

set -u

# 시험판은 배포판 옆에 깔리도록 패키지 이름에 .debug가 붙는다. 액티비티의 클래스 이름은 그대로다.
PKG=com.flux.hourglass.debug
ACTIVITY=com.flux.hourglass.MainActivity
APK=app/build/outputs/apk/debug/app-debug.apk

# Input: seconds, then adb arguments. Output: adb's output and exit status, or
# 124 when it ran out of time.
adbt() {
  local secs=$1
  shift
  timeout "$secs" adb "$@"
}

# Why: a failed run should say whether the app crashed or the emulator itself
# went away — those need different fixes, and the old job printed neither.
diagnose() {
  echo "::group::Diagnostics"
  adbt 10 devices -l || true
  pgrep -af qemu-system || echo "emulator process is not running"
  adbt 30 logcat -d -t 300 '*:E' || echo "logcat unavailable (device unreachable)"
  # "isn't responding" says nothing about why. The reason and the stacks of the
  # app's threads are in the trace that Android wrote, readable only by root.
  adbt 30 logcat -d -v time -s Glass:V Hourglass:V ActivityManager:E | tail -n 60 || true
  adbt 30 shell dumpsys activity lastanr | head -n 30 || true
  adbt 30 root > /dev/null 2>&1 && adbt 30 wait-for-device
  local trace
  trace=$(adbt 30 shell 'ls -t /data/anr 2>/dev/null' | tr -d '\r' | head -n 1)
  if [ -n "$trace" ]; then
    adbt 60 shell cat "/data/anr/$trace" > anr.txt
    echo "--- $trace: $(grep -m 1 '^Subject' anr.txt)"
    awk '/^"/ { on = /^"(main|RenderThread|GLThread|pool-|DefaultDisp)/; n = 0 } on && n++ < 28' anr.txt | head -n 190
  else
    echo "No ANR trace."
  fi
  # The emulator has died without a word on stdout; the kernel log shows an
  # OOM kill or a KVM fault if that was the cause.
  sudo -n dmesg 2>/dev/null | tail -n 40 || true
  echo "::endgroup::"
}

fail() {
  echo "::error::$1"
  diagnose
  exit 1
}

# Output: a screenshot in smoke/, uploaded as an artifact.
shot() { mkdir -p smoke; adbt 30 exec-out screencap -p > "smoke/$1.png" || true; }

# Input: text shown on a button. Taps its centre. uiautomator now and then sees
# no window at all on a slow emulator, so look again for a while.
tap() {
  local at said try
  for try in 1 2 3 4 5 6 7 8; do
    said=$(adbt 60 shell uiautomator dump /sdcard/ui.xml 2>&1)
    adbt 30 shell cat /sdcard/ui.xml 2>/dev/null | tr '>' '\n' > ui.txt
    at=$(grep -F "text=\"$1\"" ui.txt | head -n 1 \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')
    [ -n "$at" ] && break
    echo "Try $try: '$1' not on screen. uiautomator: $said"
    sleep 3
  done
  if [ -z "$at" ]; then
    grep -oE '(text|content-desc|package)="[^"]+"' ui.txt | sort | uniq -c
    fail "button '$1' not found"
  fi
  # shellcheck disable=SC2086
  set -- $at
  adbt 30 shell input tap $((($1 + $3) / 2)) $((($2 + $4) / 2))
}

# Input: notification channel, seconds to wait. The emulator draws in software,
# so leaving the app alone can take several seconds.
notified() {
  local until=$((SECONDS + $2))
  while [ "$SECONDS" -lt "$until" ]; do
    adbt 30 shell dumpsys notification --noredact > notifications.txt 2>/dev/null
    grep -q "pkg=$PKG.*channel=$1 " notifications.txt && return 0
    sleep 1
  done
  grep -E "pkg=$PKG|userId=.*$PKG" notifications.txt | head -n 20
  adbt 30 logcat -d -v time -s Hourglass:I Glass:I
  adbt 30 shell dumpsys activity activities | grep -E "topResumed|$PKG.*(state|visible)" | head -n 8
  return 1
}

# Input: seconds to wait. The glass is prepared bit by bit behind a blank wall;
# an app that never gets past the wall would otherwise pass every other check.
glass_ready() {
  local until=$((SECONDS + $1))
  while [ "$SECONDS" -lt "$until" ]; do
    adbt 30 logcat -d -v time -s Glass:I | grep "그릴 준비를 마침" && return 0
    sleep 2
  done
  return 1
}

# Why: the timer's promise is that the end is announced even when the app is
# gone and the device is asleep. Only a real system can show that, so start the
# default one-minute timer, kill the process, turn the screen off, force Doze,
# and look for the notification.
check_timer() {
  adbt 30 logcat -d -s Glass:E AndroidRuntime:E | grep -E "Glass|FATAL" && fail "the glass could not be drawn"
  shot 1-setup
  tap "Flip"
  sleep 6
  shot 2-running
  glass_ready 60 || fail "the glass was still a blank wall a minute after starting"
  adbt 30 shell input keyevent KEYCODE_HOME
  notified going 25 || fail "no time-left notification after leaving the app"
  adbt 30 shell am kill "$PKG"
  sleep 1
  [ -z "$(adbt 30 shell pidof "$PKG" | tr -d '\r')" ] && echo "Process is gone." || echo "::warning::the process survived am kill"
  adbt 30 shell input keyevent KEYCODE_SLEEP
  # Doze is off on this emulator image until it is enabled, and a charging device
  # never enters it.
  adbt 30 shell dumpsys battery unplug
  adbt 30 shell dumpsys deviceidle enable deep
  adbt 30 shell dumpsys deviceidle force-idle deep
  [ "$(adbt 30 shell dumpsys deviceidle get deep | tr -d '\r')" = IDLE ] || fail "could not force Doze"
  notified end_sound 90 || fail "the end was not announced within 90 s of a one-minute timer"
  echo "The end was announced. Doze was $(adbt 30 shell dumpsys deviceidle get deep | tr -d '\r')."
  adbt 30 logcat -d -v time -s Hourglass:I Glass:I | tee app.txt
  local late
  late=$(sed -n 's/.*어긋남=\(-\{0,1\}[0-9]*\)ms.*/\1/p' app.txt | tail -n 1)
  [ -n "$late" ] && [ "$late" -ge 0 ] && [ "$late" -le 2000 ] || fail "the alarm was late by ${late:-?} ms"
  adbt 30 shell dumpsys deviceidle unforce > /dev/null
  adbt 30 shell dumpsys battery reset
  adbt 30 shell input keyevent KEYCODE_WAKEUP
  adbt 30 shell wm dismiss-keyguard
  adbt 60 shell am start -W -n "$PKG/$ACTIVITY" > /dev/null
  sleep 5
  shot 3-done
}

adbt 120 wait-for-device || fail "emulator not reachable over adb"
adbt 300 install --no-streaming -r "$APK" || fail "install failed"
# The timer asks for this on the first start; the dialog would cover the glass.
adbt 30 shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || fail "could not grant notifications"
# Android explains full screen once per device, in a panel over the app.
adbt 30 shell settings put secure immersive_mode_confirmations confirmed
adbt 60 shell am start -W -n "$PKG/$ACTIVITY" || fail "am start failed"
sleep 8

# Two tries: if the adb transport dropped but the emulator is still up, a fresh
# adb server rediscovers it (emulators are found by port scan) and the second
# check tells a transport glitch apart from a dead app or a dead emulator.
for attempt in 1 2; do
  pid=$(adbt 30 shell pidof "$PKG" | tr -d '\r')
  if [ -n "$pid" ]; then
    echo "App is running (pid $pid)."
    check_timer
    exit 0
  fi
  [ "$attempt" = 2 ] && break
  echo "::warning::pidof found no app process (attempt $attempt); restarting the adb server and checking again"
  adb kill-server >/dev/null 2>&1 || true
  adbt 30 start-server >/dev/null 2>&1 || true
  adbt 60 wait-for-device || fail "emulator did not come back after restarting the adb server"
done

fail "$PKG is not running 5 s after launch"
