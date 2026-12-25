#!/usr/bin/env bash
# ci.yml 이 부르는 실행 스크립트. 이벤트에 따라 "AI 코드 수정 + PR" 또는 "Debug APK 빌드"를 합니다.
set -euo pipefail

event="${GITHUB_EVENT_NAME:-push}"
payload="${GITHUB_EVENT_PATH:-}"

should_ai=false
issue_number=""

case "$event" in
  issues)
    if jq -e '.issue.labels[]?.name == "ai-code"' "$payload" >/dev/null 2>&1; then
      should_ai=true
      issue_number=$(jq -r '.issue.number' "$payload")
    fi
    ;;
  issue_comment)
    if jq -e '.issue.pull_request == null and (.comment.body | startswith("/ai"))' "$payload" >/dev/null 2>&1; then
      should_ai=true
      issue_number=$(jq -r '.issue.number' "$payload")
    fi
    ;;
  workflow_dispatch)
    if [ -n "${DISPATCH_ISSUE:-}" ] && [ "${DISPATCH_BUILD_ONLY:-true}" != "true" ]; then
      should_ai=true
      issue_number="${DISPATCH_ISSUE}"
    fi
    ;;
esac

build_apk() {
  chmod +x ./gradlew
  # 1.2.11: 순수 판정 로직 단위 테스트를 먼저 돌리고 디버그 APK를 빌드합니다.
  ./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug --stacktrace
}

# 업로드 키스토어 시크릿(KEYSTORE_BASE64·KEYSTORE_PASSWORD)이 준비된 실행에서만
# Play Console 제출용 릴리즈 서명 AAB를 함께 만듭니다. 시크릿이 없으면 조용히 건너뜁니다.
build_release_bundle() {
  if [ -z "${KEYSTORE_BASE64:-}" ]; then
    echo "ℹ️  업로드 키스토어 시크릿(KEYSTORE_BASE64)이 없어 릴리즈 서명 AAB 빌드를 건너뜁니다."
    return 0
  fi

  local keystore_dir
  keystore_dir="$(mktemp -d)"
  # 큰따옴표: 경로를 지금 펼쳐 두어야 함수가 끝난 뒤 EXIT 트랩에서도 살아 있습니다.
  trap "rm -rf '${keystore_dir}'" EXIT
  printf '%s' "${KEYSTORE_BASE64}" | base64 -d > "${keystore_dir}/upload.jks"
  echo "🔑 업로드 키스토어 sha256: $(sha256sum "${keystore_dir}/upload.jks" | cut -d' ' -f1) ($(stat -c%s "${keystore_dir}/upload.jks") bytes)"

  if [ -z "${KEYSTORE_PASSWORD:-}" ]; then
    echo "ℹ️  KEYSTORE_PASSWORD 시크릿이 아직 없어 릴리즈 서명 AAB 빌드는 건너뜁니다."
    return 0
  fi

  echo "🔐 릴리즈 서명 AAB 빌드"
  export KEYSTORE_PATH="${keystore_dir}/upload.jks"
  export KEY_ALIAS="${KEY_ALIAS:-rider-remote}"
  export KEY_PASSWORD="${KEY_PASSWORD:-${KEYSTORE_PASSWORD}}"

  ./gradlew --no-daemon :app:bundleRelease --stacktrace

  local aab
  aab="$(ls app/build/outputs/bundle/release/*.aab)"
  ls -l "${aab}"
  echo "✅ AAB 서명 확인 (업로드 인증서):"
  keytool -printcert -jarfile "${aab}" | grep -E "Owner|SHA256" || true

  # R8 축소·난독화 확인 로그 — mapping.txt 생성 여부와 AAB 안 DEX 용량을 CI 로그에 남깁니다.
  echo "🗺️  R8 매핑·산출물 확인"
  local mapdir="app/build/outputs/mapping/release"
  ls -l "${mapdir}" || true
  local f
  for f in mapping.txt usage.txt seeds.txt configuration.txt; do
    if [ -f "${mapdir}/${f}" ]; then
      echo "  ${f}: $(wc -l < "${mapdir}/${f}") lines, $(stat -c%s "${mapdir}/${f}") bytes"
    else
      echo "  ${f}: 없음"
    fi
  done
  if [ -f "${mapdir}/mapping.txt" ]; then
    echo "  mapping.txt 변환 항목(->): $(grep -c ' -> ' "${mapdir}/mapping.txt" || true)"
    head -5 "${mapdir}/mapping.txt" || true
  fi
  python3 - "${aab}" <<'PY' || true
import sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
dex = sorted((i for i in z.infolist() if i.filename.startswith("base/dex/") and i.filename.endswith(".dex")), key=lambda i: i.filename)
total = sum(i.file_size for i in dex)
for i in dex:
    print(f"  {i.filename}: {i.file_size} bytes ({i.file_size/1048576:.2f} MiB / {i.file_size/1e6:.2f} MB)")
print(f"  DEX {len(dex)}개 합계: {total} bytes ({total/1048576:.2f} MiB / {total/1e6:.2f} MB)")
if dex:
    biggest = max(dex, key=lambda i: i.file_size)
    print(f"  최대 DEX: {biggest.filename} {biggest.file_size} bytes")
meta = sorted(i.filename for i in z.infolist() if i.filename.startswith("BUNDLE-METADATA/"))
print("  BUNDLE-METADATA: " + (", ".join(meta) if meta else "(없음)"))
PY
}

if [ "$should_ai" = true ]; then
  echo "🤖 AI Coder 실행 — 이슈 #${issue_number} (이벤트: ${event})"
  jq -r '.issue.title // ""' "$payload" > /tmp/issue_title.txt
  jq -r '.issue.body // ""' "$payload" > /tmp/issue_body.txt
  jq -r '.comment.body // ""' "$payload" > /tmp/comment_body.txt
  ISSUE_NUMBER="$issue_number" python3 scripts/ai_coder.py
  ISSUE_NUMBER="$issue_number" bash scripts/publish.sh
  echo "✅ AI Coder 완료 — PR에서 빌드가 따로 실행됩니다."
  exit 0
fi

echo "🔨 Android Debug APK 빌드 (이벤트: ${event})"
build_apk
build_release_bundle
