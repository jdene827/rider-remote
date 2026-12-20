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
