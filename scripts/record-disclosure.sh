#!/usr/bin/env bash
# Remote Switch 1.1.10 — Google Play 접근성 소명(명시적 동의) 흐름 자동 녹화
#
# 호출: .github/workflows/record-disclosure.yml (workflow_dispatch)
#       reactivecircus/android-emulator-runner 가 에뮬레이터를 띄운 뒤 이 파일을 한 줄로 실행합니다.
#       (그 액션은 script 입력을 줄 단위로 쪼개 sh -c 로 실행하므로, 흐름 전체를 이 파일에 둡니다.)
#
# 남기는 것 (artifacts/):
#   disclosure.mp4  녹화 영상 (720x1600, 최대 150초)
#   NN-*.png        단계별 화면 (실패 원인 확인용)
#   summary.txt     단계 성공/실패 요약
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
    for _ in range(5):
        subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"],
                       capture_output=True, text=True)
        out = subprocess.run(["adb", "shell", "cat", "/sdcard/ui.xml"],
                             capture_output=True, text=True).stdout
        if "<hierarchy" in out:
            return out
        time.sleep(0.8)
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

# tap_any "영문문구" "한글문구" ... — 화면에서 처음 찾은 글자의 요소를 누릅니다.
tap_any() {
  local t out
  for t in "$@"; do
    if out=$(ui find "$t" 2>/dev/null) && [ -n "$out" ]; then
      tap_xy $out
      log "tapped [$t]"
      sleep 0.7
      return 0
    fi
  done
  log "miss [$*]"
  return 1
}

# 버튼(class에 Button)만 대상으로 누릅니다 — 제목·본문 오탭 방지
tap_btn() {
  local t out
  for t in "$@"; do
    if out=$(ui find "$t" button 2>/dev/null) && [ -n "$out" ]; then
      tap_xy $out
      log "tapped button [$t]"
      sleep 0.7
      return 0
    fi
  done
  return 1
}

has_any() {
  local t
  for t in "$@"; do
    if ui find "$t" >/dev/null 2>&1; then return 0; fi
  done
  return 1
}

scroll_down() { adb shell input swipe 540 1900 540 1000 300 >/dev/null 2>&1; sleep 1.2; }

# ---------------------------------------------------------------- 0. 설치·환경 준비
APK=$(ls app/build/outputs/apk/debug/*.apk 2>/dev/null | head -n1)
if [ -z "$APK" ]; then
  mark_fail "debug APK not found under app/build/outputs/apk/debug/"
  exit 1
fi
log "apk: $APK ($(stat -c%s "$APK") bytes)"

adb install -r "$APK" >/dev/null 2>&1 || adb install "$APK" >/dev/null 2>&1
if ! adb shell pm list packages | grep -q "$PKG"; then
  mark_fail "install failed"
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

# ---------------------------------------------------------------- 1. 녹화 시작
adb shell rm -f /sdcard/disclosure.mp4 >/dev/null 2>&1
adb shell screenrecord --time-limit 150 --bit-rate 6000000 --size 720x1600 /sdcard/disclosure.mp4 &
REC_PID=$!
sleep 3

# ---------------------------------------------------------------- 2. 앱 열기
adb shell am start -W -n "$ACTIVITY" >/dev/null 2>&1
sleep 5
shot 01-app-home
if has_any "remote switch" "블루투스 리모콘 스위치"; then
  log "app home visible"
else
  mark_fail "app home not recognized"
fi

# ---------------------------------------------------------------- 3. '켜기' → 동의 안내 전체 문구
tap_any "turn on" "켜기" || mark_fail "'Turn On' button not found on home"
sleep 3
shot 02-disclosure
if has_any "agree and open settings" "동의하고 설정 열기"; then
  log "disclosure dialog shown"
else
  mark_fail "disclosure dialog not shown"
fi
# 문구를 읽을 시간을 두고, 긴 문구가 잘려 있으면 안내문 안에서 한 번 내려 봅니다.
sleep 5
adb shell input swipe 540 1500 540 1150 400 >/dev/null 2>&1
sleep 3
shot 03-disclosure-scrolled

# ---------------------------------------------------------------- 4. '거부'
tap_any "decline" "거부" || mark_fail "'Decline' not found"
sleep 1
shot 04-declined
sleep 3

# ---------------------------------------------------------------- 5. 다시 열어 '동의하고 설정 열기'
tap_any "turn on" "켜기" || mark_fail "'Turn On' not found on second visit"
sleep 3
shot 05-disclosure-again
tap_any "agree and open settings" "동의하고 설정 열기" || mark_fail "'Agree and open settings' not found"
sleep 5
shot 06-settings-accessibility

# ---------------------------------------------------------------- 6. 설정에서 이 앱의 접근성 서비스 찾기
FOUND=0
for _ in 1 2 3 4 5 6 7; do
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

# ---------------------------------------------------------------- 7. 스위치 켜기 + 확인 대화상자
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
tap_btn "allow" "허용" "ok" "확인" || log "no confirm dialog button (may auto-enable)"
sleep 2
shot 09-service-enabled

SVC=$(adb shell settings get secure enabled_accessibility_services 2>/dev/null | tr -d '\r')
log "enabled_accessibility_services: $SVC"
if echo "$SVC" | grep -q "riderremote"; then
  log "accessibility service enabled via Settings UI"
  UI_ENABLED=1
else
  UI_ENABLED=0
  log "WARN: UI 로 켜지 못했습니다 — 화면 상태만 남기고 앱 상태 확인을 위해 adb 로 켭니다"
  adb shell settings put secure enabled_accessibility_services \
    "$PKG/$PKG.service.RiderAccessibilityService" >/dev/null 2>&1
  adb shell settings put secure accessibility_enabled 1 >/dev/null 2>&1
  sleep 2
fi

# ---------------------------------------------------------------- 8. 앱으로 복귀 → 활성 상태
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 2
adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1; sleep 3
adb shell am start -n "$ACTIVITY" >/dev/null 2>&1
sleep 4
shot 10-app-active

# ---------------------------------------------------------------- 9. 리모콘 키 입력 시연 (진단 카드)
scroll_down
scroll_down
sleep 1
shot 11-app-diagnostics
adb shell input keyevent 85 >/dev/null 2>&1   # MEDIA_PLAY_PAUSE (실제 리모콘 버튼)
sleep 2
adb shell input keyevent 87 >/dev/null 2>&1   # MEDIA_NEXT
sleep 2
shot 12-key-received

# ---------------------------------------------------------------- 10. 녹화 종료·회수
adb shell 'pidof screenrecord >/dev/null 2>&1 && kill -2 $(pidof screenrecord)' >/dev/null 2>&1 || true
wait $REC_PID 2>/dev/null || true
sleep 3
adb pull /sdcard/disclosure.mp4 "$ART/disclosure.mp4" >/dev/null 2>&1 || true
if [ -s "$ART/disclosure.mp4" ]; then
  log "video: $ART/disclosure.mp4 ($(stat -c%s "$ART/disclosure.mp4") bytes)"
else
  mark_fail "video file missing or empty"
fi

log "ui_enabled_via_settings=$UI_ENABLED"
if [ "$FAILED" = "0" ]; then log "RESULT: OK"; else log "RESULT: FAILED (see lines above)"; fi
exit "$FAILED"
