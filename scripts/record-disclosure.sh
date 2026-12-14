#!/usr/bin/env bash
# Remote Switch 1.1.10 — Google Play 접근성 소명(명시적 동의) 흐름 자동 녹화
#
# 호출: .github/workflows/record-disclosure.yml (workflow_dispatch)
#       reactivecircus/android-emulator-runner 가 에뮬레이터를 띄운 뒤 이 파일을 한 줄로 실행합니다.
#       (그 액션은 script 입력을 줄 단위로 쪼개 sh -c 로 실행하므로, 흐름 전체를 이 파일에 둡니다.)
#
# 남기는 것 (artifacts/):
#   disclosure.mp4  녹화 영상
#   NN-*.png        단계별 화면 (실패 원인 확인용)
#   summary.txt     단계 성공/실패 요약
#
# 화면 조작은 고정 대기 대신 "그 글자가 보일 때까지 기다렸다 누르기"로 합니다.
# (KVM 없이 소프트웨어 에뮬레이션으로 도는 러너처럼 느린 환경에서도 같은 스크립트가 돌도록)
set -uo pipefail

PKG="com.jdene.riderremote"
ACTIVITY="$PKG/.MainActivity"
ART="${GITHUB_WORKSPACE:-$PWD}/artifacts"
mkdir -p "$ART"
SUMMARY="$ART/summary.txt"
: > "$SUMMARY"

FAILED=0
log() { echo "[record] $*"; echo "$*" >> "$SUMMARY"; }
mark_fail() { log "FAIL: $*"; FAILED=1; }

shot() {
  adb exec-out screencap -p > "$ART/$1.png" 2>/dev/null || true
  log "shot $1"
}

# ---------------------------------------------------------------- UI 자동조작 도우미
cat > /tmp/ui.py <<'PY'
import re, subprocess, sys, time
import xml.etree.ElementTree as ET


def raw_dump():
    for _ in range(3):
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"],
                       capture_output=True, text=True)
        out = subprocess.run(["adb", "shell", "cat", "/sdcard/ui.xml"],
                             capture_output=True, text=True).stdout
        if "<hierarchy" in out:
            return out
        time.sleep(0.5)
    return ""


def nodes():
    xml = raw_dump()
    i = xml.find("<hierarchy")
    if i < 0:
        return []
    try:
        root = ET.fromstring(xml[i:])
    except Exception:
        return []
    return list(root.iter("node"))


def center(n):
    m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", n.attrib.get("bounds", ""))
    if not m:
        return None
    x1, y1, x2, y2 = (int(v) for v in m.groups())
    if x2 - x1 < 6 or y2 - y1 < 6:
        return None
    return (x1 + x2) // 2, (y1 + y2) // 2


def label(n):
    return ((n.attrib.get("text") or "") + " " + (n.attrib.get("content-desc") or "")).strip().lower()


cmd = sys.argv[1]
ns = nodes()

if cmd == "list":
    for n in ns:
        t = (n.attrib.get("text") or n.attrib.get("content-desc") or "").strip()
        if t:
            print("%s | %s | %s" % (n.attrib.get("class", ""), t, n.attrib.get("bounds", "")))
elif cmd == "find":
    target = sys.argv[2].lower()
    button_only = len(sys.argv) > 3 and sys.argv[3] == "button"
    for n in ns:
        if target in label(n):
            if button_only and "button" not in n.attrib.get("class", "").lower():
                continue
            c = center(n)
            if c:
                print("%d %d" % c)
                sys.exit(0)
    sys.exit(1)
elif cmd == "findclass":
    cls = sys.argv[2].lower()
    for n in ns:
        if cls in n.attrib.get("class", "").lower():
            c = center(n)
            if c:
                print("%d %d" % c)
                sys.exit(0)
    sys.exit(1)
elif cmd == "findcheckable":
    for n in ns:
        if n.attrib.get("checkable") == "true":
            c = center(n)
            if c:
                print("%d %d" % c)
                sys.exit(0)
    sys.exit(1)
PY

ui() { python3 /tmp/ui.py "$@"; }

tap_xy() { adb shell input tap "$1" "$2" >/dev/null 2>&1; log "tap $1,$2"; }

# has_any "영문" "한글" — 지금 화면에 그 글자가 있는지
has_any() {
  local t
  for t in "$@"; do
    if ui find "$t" >/dev/null 2>&1; then return 0; fi
  done
  return 1
}

# wait_any <초> "영문" "한글" — 그 글자가 화면에 나타날 때까지 기다립니다 (느린 에뮬레이터 대응)
wait_any() {
  local limit=$1; shift
  local start=$SECONDS t
  while [ $((SECONDS - start)) -lt "$limit" ]; do
    for t in "$@"; do
      if ui find "$t" >/dev/null 2>&1; then
        log "보임 [$t] (+$((SECONDS - start))s)"
        return 0
      fi
    done
    sleep 1
  done
  log "대기 초과 [${*}] (${limit}s)"
  return 1
}

# tap_any "영문" "한글" — 나타날 때까지 최대 60초 기다렸다 누릅니다
tap_any() {
  local limit=${TAP_WAIT:-60} t out start=$SECONDS
  while [ $((SECONDS - start)) -lt "$limit" ]; do
    for t in "$@"; do
      if out=$(ui find "$t" 2>/dev/null) && [ -n "$out" ]; then
        tap_xy $out
        log "tapped [$t]"
        sleep 0.8
        return 0
      fi
    done
    sleep 1
  done
  log "miss [$*]"
  return 1
}

# 버튼(class에 Button)만 대상으로 누릅니다 — 제목·본문 오탭 방지
tap_btn() {
  local limit=${TAP_WAIT:-30} t out start=$SECONDS
  while [ $((SECONDS - start)) -lt "$limit" ]; do
    for t in "$@"; do
      if out=$(ui find "$t" button 2>/dev/null) && [ -n "$out" ]; then
        tap_xy $out
        log "tapped button [$t]"
        sleep 0.8
        return 0
      fi
    done
    sleep 1
  done
  return 1
}

scroll_down() { adb shell input swipe 540 1700 540 900 300 >/dev/null 2>&1; sleep 1.5; }

# ---------------------------------------------------------------- 0. 설치·환경 준비
APK=$(ls app/build/outputs/apk/debug/*.apk 2>/dev/null | head -n1)
if [ -z "$APK" ]; then
  mark_fail "debug APK not found under app/build/outputs/apk/debug/"
  exit 1
fi
log "apk: $APK ($(stat -c%s "$APK") bytes)"

adb wait-for-device >/dev/null 2>&1 || true
log "sdk=$(adb shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r') size=$(adb shell wm size 2>/dev/null | tr -d '\r')"
log "storage=$(adb shell df -h /data 2>/dev/null | tr -d '\r' | tail -1)"

# 소프트웨어 에뮬레이션에서는 부팅 직후 패키지 관리자가 아직 준비되지 않을 수 있어,
# 준비될 때까지 기다린 뒤 push + pm install 로 설치합니다 (진행·결과를 로그에 남깁니다).
READY=0
for _ in $(seq 1 40); do
  if adb shell service check package 2>/dev/null | grep -q "found"; then
    READY=$((READY + 1))
    if [ "$READY" -ge 3 ]; then break; fi
  else
    READY=0
  fi
  sleep 5
done
log "package service ready=$READY (3회 연속 확인)"
sleep 20

adb push "$APK" /data/local/tmp/rider.apk 2>&1 | tail -2 >> "$SUMMARY"
INSTALLED=0
for attempt in 1 2 3; do
  OUT=$(adb shell pm install -r -t /data/local/tmp/rider.apk 2>&1 | tr -d '\r')
  log "pm install #$attempt: $(echo "$OUT" | tail -3 | tr '\n' ' ')"
  if echo "$OUT" | grep -qi "success"; then INSTALLED=1; break; fi
  sleep 15
done
if [ "$INSTALLED" != "1" ]; then
  adb shell pm list packages -3 2>&1 | tr -d '\r' | head -20 >> "$SUMMARY"
  adb logcat -d -b crash -t 80 2>&1 | tr -d '\r' | tail -30 >> "$SUMMARY"
  adb logcat -d -t 120 2>&1 | tr -d '\r' | grep -i "watchdog\|system_server\|lowmemory\|fatal" | tail -20 >> "$SUMMARY"
  mark_fail "install failed"
  exit 1
fi
if ! adb shell pm list packages 2>/dev/null | grep -q "$PKG"; then
  mark_fail "package not listed after install"
  exit 1
fi
log "installed"

# 권한 배너에서 '접근성'만 남기도록 오버레이 권한은 미리 허용 (영상에는 접근성 동의 흐름만 보이게)
adb shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow >/dev/null 2>&1
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1
adb shell settings put system screen_off_timeout 1800000 >/dev/null 2>&1
adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
adb shell wm dismiss-keyguard >/dev/null 2>&1

# 앱을 먼저 띄워 첫 화면이 뜬 다음에 녹화를 시작합니다 (녹화 시간을 흐름에만 씁니다).
adb shell am start -W -n "$ACTIVITY" >/dev/null 2>&1
if wait_any 180 "remote switch" "블루투스 리모콘 스위치"; then
  log "app home visible"
else
  shot 00-home-timeout
  mark_fail "app home not recognized"
fi
shot 01-app-home

# ---------------------------------------------------------------- 1. 녹화 시작
# 화면 크기의 2/3 로 녹화합니다 (예: 1080x2400 → 720x1600). 기기마다 화면이 달라도 맞도록 계산합니다.
WM=$(adb shell wm size 2>/dev/null | tr -d '\r')
WM=${WM##* }
RECW=$(( ${WM%x*} / 3 * 2 ))
RECH=$(( ${WM##*x} / 3 * 2 ))
log "record size ${RECW}x${RECH} (device $WM)"
# screenrecord 한 번은 최대 180초입니다. 느린 에뮬레이터에서는 흐름이 더 길어질 수 있으므로
# 180초 조각을 끊임없이 이어 녹화한 뒤 한 파일로 합칩니다.
adb shell rm -f /sdcard/seg_*.mp4 >/dev/null 2>&1
REC_STOP=/tmp/rec_stop; rm -f "$REC_STOP"
(
  while [ ! -f "$REC_STOP" ]; do
    SEG="/sdcard/seg_$(date +%s%N).mp4"
    adb shell screenrecord --time-limit 180 --bit-rate 4000000 --size "${RECW}x${RECH}" "$SEG" >/dev/null 2>&1
    sleep 0.3
  done
) &
REC_LOOP_PID=$!
sleep 4

# ---------------------------------------------------------------- 2. '켜기' → 동의 안내 전체 문구
tap_any "turn on" "켜기" || mark_fail "'Turn On' button not found on home"
if wait_any 60 "agree and open settings" "동의하고 설정 열기"; then
  log "disclosure dialog shown"
else
  mark_fail "disclosure dialog not shown"
fi
shot 02-disclosure
# 문구를 읽을 시간을 두고, 아래쪽 문구가 잘려 있으면 한 번 내려 확인합니다.
sleep 6
adb shell input swipe 540 1400 540 1000 400 >/dev/null 2>&1
sleep 4
shot 03-disclosure-scrolled

# ---------------------------------------------------------------- 3. '거부'
tap_any "decline" "거부" || mark_fail "'Decline' not found"
sleep 2
shot 04-declined
if wait_any 60 "turn on" "켜기"; then
  log "declined — back to home (service not turned on)"
else
  mark_fail "did not return to home after decline"
fi
sleep 3

# ---------------------------------------------------------------- 4. 다시 열어 '동의하고 설정 열기'
tap_any "turn on" "켜기" || mark_fail "'Turn On' not found on second visit"
wait_any 60 "agree and open settings" "동의하고 설정 열기" || mark_fail "disclosure not shown second time"
shot 05-disclosure-again
tap_any "agree and open settings" "동의하고 설정 열기" || mark_fail "'Agree and open settings' not found"
sleep 3
shot 06-settings-accessibility
wait_any 90 "accessibility" "접근성" || mark_fail "accessibility settings not opened"

# ---------------------------------------------------------------- 5. 설정에서 이 앱의 접근성 서비스 찾기
FOUND=0
for _ in 1 2 3 4 5 6 7 8; do
  if out=$(ui find "remote switch" 2>/dev/null) && [ -n "$out" ]; then
    FOUND=1; tap_xy $out; log "tapped service row"; break
  fi
  if out=$(ui find "블루투스 리모콘 스위치" 2>/dev/null) && [ -n "$out" ]; then
    FOUND=1; tap_xy $out; log "tapped service row (ko)"; break
  fi
  scroll_down
done
sleep 3
shot 07-service-detail
if [ "$FOUND" = "1" ]; then
  log "service detail page opened"
else
  mark_fail "service row not found in Settings > Accessibility"
fi

# ---------------------------------------------------------------- 6. 스위치 켜기 + 확인 대화상자
out=$(ui findcheckable 2>/dev/null) || out=""
if [ -z "$out" ]; then out=$(ui findclass "android.widget.Switch" 2>/dev/null) || out=""; fi
if [ -n "$out" ]; then
  tap_xy $out
  log "tapped enable switch"
else
  mark_fail "enable switch not found"
fi
sleep 2
shot 08-allow-dialog
if has_any "allow" "허용" "full control" "완전히 제어"; then
  log "확인 대화상자 감지 — 화면 요소 기록:"
  ui list 2>/dev/null | head -40 >> "$SUMMARY" || true
fi
tap_btn "allow" "허용" "ok" "확인" || log "확인 버튼 없음 (이미 켜졌을 수 있음)"
sleep 3
shot 09-service-enabled

SVC=$(adb shell settings get secure enabled_accessibility_services 2>/dev/null | tr -d '\r')
log "enabled_accessibility_services: $SVC"
if echo "$SVC" | grep -q "riderremote"; then
  log "accessibility service enabled via Settings UI"
  UI_ENABLED=1
else
  UI_ENABLED=0
  log "WARN: 화면 조작으로 켜지 못했습니다 — 앱 활성 상태 확인용으로 adb 로 켭니다 (영상에는 설정 화면 그대로 남음)"
  adb shell settings put secure enabled_accessibility_services \
    "$PKG/$PKG.service.RiderAccessibilityService" >/dev/null 2>&1
  adb shell settings put secure accessibility_enabled 1 >/dev/null 2>&1
  sleep 2
fi

# ---------------------------------------------------------------- 7. 앱으로 복귀 → 활성 상태
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
adb shell am start -n "$ACTIVITY" >/dev/null 2>&1
wait_any 90 "remote switch" "블루투스 리모콘 스위치" || log "앱 화면 확인 실패"
sleep 3
shot 10-app-active

# ---------------------------------------------------------------- 8. 리모콘 키 입력 시연 (진단 카드)
scroll_down
scroll_down
sleep 1
shot 11-app-diagnostics
# 리모콘 버튼과 같은 하드웨어 키를 에뮬레이터 콘솔로 커널 레벨에 주입합니다.
# (adb shell input keyevent 는 미디어 세션 등에 먼저 소비되어 접근성 onKeyEvent 까지 오지 않을 수 있습니다)
adb emu event send EV_KEY:KEY_PLAYPAUSE:1 >/dev/null 2>&1 || true
sleep 1
adb emu event send EV_KEY:KEY_PLAYPAUSE:0 >/dev/null 2>&1 || true
sleep 3
shot 12-key-received
adb emu event send EV_KEY:KEY_MEDIA_NEXT:1 >/dev/null 2>&1 || true
sleep 1
adb emu event send EV_KEY:KEY_MEDIA_NEXT:0 >/dev/null 2>&1 || true
sleep 3
shot 13-key-received-2
adb shell input keyevent 87 >/dev/null 2>&1   # MEDIA_NEXT
sleep 2
adb shell input keyevent 85 >/dev/null 2>&1   # MEDIA_PLAY_PAUSE
sleep 3
shot 14-key-received-3
ui list 2>/dev/null | grep -i -A1 "recent key\|key received\|device" | head -12 >> "$SUMMARY" || true

# ---------------------------------------------------------------- 9. 녹화 종료·회수
touch "$REC_STOP"
adb shell 'pidof screenrecord >/dev/null 2>&1 && kill -2 $(pidof screenrecord)' >/dev/null 2>&1 || true
wait $REC_LOOP_PID 2>/dev/null || true
sleep 3

mkdir -p "$ART/seg"
SEGMENTS=$(adb shell 'ls /sdcard/seg_*.mp4 2>/dev/null' | tr -d '\r' | sort)
log "segments: $(echo "$SEGMENTS" | tr '\n' ' ')"
for s in $SEGMENTS; do
  adb pull "$s" "$ART/seg/" >/dev/null 2>&1 || true
done

if [ -n "$SEGMENTS" ]; then
  : > "$ART/seg/list.txt"
  for f in $(ls "$ART/seg" | grep '\.mp4$' | sort); do
    echo "file '$ART/seg/$f'" >> "$ART/seg/list.txt"
  done
  if ffmpeg -y -v error -f concat -safe 0 -i "$ART/seg/list.txt" -c copy "$ART/disclosure.mp4" >/dev/null 2>&1 && [ -s "$ART/disclosure.mp4" ]; then
    log "video (concat): $ART/disclosure.mp4 ($(stat -c%s "$ART/disclosure.mp4") bytes)"
  else
    log "concat 실패 — 첫 조각을 그대로 씱니다"
    cp "$ART/seg/$(ls "$ART/seg" | grep '\.mp4$' | sort | head -n1)" "$ART/disclosure.mp4" 2>/dev/null || true
  fi
fi

if [ -s "$ART/disclosure.mp4" ]; then
  log "video: $ART/disclosure.mp4 ($(stat -c%s "$ART/disclosure.mp4") bytes)"
else
  mark_fail "video file missing or empty"
fi

log "ui_enabled_via_settings=$UI_ENABLED"
if [ "$FAILED" = "0" ]; then log "RESULT: OK"; else log "RESULT: FAILED (see lines above)"; fi
exit "$FAILED"
