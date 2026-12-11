#!/usr/bin/env python3
"""Gemini AI Coder — 이슈 내용대로 코드를 고쳐 파일로 저장합니다.

워크플로(ci.yml)의 'Gemini 코드 수정' 단계에서 실행됩니다.
입력:
  - /tmp/issue_title.txt, /tmp/issue_body.txt, /tmp/comment_body.txt (워크플로가 작성)
  - GEMINI_API_KEY, GEMINI_MODELS, ISSUE_NUMBER 환경변수
출력:
  - 변경된 파일들 (작업 폴더에 직접 기록)
  - /tmp/ai_summary.txt (PR 본문에 쓸 요약)
"""
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request

api_key = os.environ.get("GEMINI_API_KEY", "").strip()
if not api_key:
    print("GEMINI_API_KEY가 비어 있습니다. 저장소 Settings → Secrets and variables → Actions 에 등록해 주세요.", file=sys.stderr)
    sys.exit(1)


def read(path):
    if not os.path.exists(path):
        return ""
    with open(path, "r", encoding="utf-8") as f:
        return f.read().strip()


issue_number = os.environ.get("ISSUE_NUMBER", "")
title = read("/tmp/issue_title.txt")
body = read("/tmp/issue_body.txt")
comment = read("/tmp/comment_body.txt")
spec = read("SPEC.md")
readme = read("README.md")

files = subprocess.check_output(
    ["git", "ls-files", "app/src", "app/build.gradle.kts"], text=True
).splitlines()
file_list = "\n".join(files[:250])

sample_files = {}
budget = 420000  # 프롬프트에 넣을 파일 본문 총량(바이트). 2026-12-11: 앞 20개 제한을 풀어 ui/·res/까지 모두 넣습니다.
for path in files:
    if path.endswith((".kt", ".kts", ".xml")) and os.path.getsize(path) <= budget:
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            content = f.read()
        budget -= len(content.encode("utf-8"))
        sample_files[path] = content
print(f"프롬프트에 포함한 파일: {len(sample_files)}개 / 전체 {len(files)}개")

prompt = f"""You are an Android coding assistant working on repository jdene827/rider-remote.
The app is a personal delivery-rider Bluetooth remote macro app (Korean UI). Its build must stay green.

Read SPEC.md first and obey its rules:
- Do NOT add any new Android permission, dependency, or library.
- Do NOT touch `.github/`, `gradle.properties`, `gradle/**`, `settings.gradle.kts`, root `build.gradle.kts`, keystore files, `scripts/`.
- Only edit files under `app/`, plus `README.md`, `SPEC.md`, `docs/`.
- Keep the existing file structure and the MacroStore JSON backward compatible.
- All user-facing text in Korean.

=== SPEC.md ===
{spec}

=== README.md ===
{readme}

=== Issue #{issue_number}: {title} ===
{body}

Extra command from a comment:
{comment}

Repository files:
{file_list}

Sample file contents (current versions):
{json.dumps(sample_files, ensure_ascii=False)}

Return your answer in EXACTLY this plain-text format — no JSON, no markdown code fences:
### summary: <한 줄 한국어 요약>
### file: <repository path, e.g. app/src/main/java/com/jdene/riderremote/ui/HomeScreen.kt>
<그 파일의 전체 새 내용을 그대로>
### file: <repository path>
<그 파일의 전체 새 내용을 그대로>

Rules: include only the files you change, and always the COMPLETE new file content (never diffs or fragments). The raw file text goes after each "### file:" line verbatim, including quotes and backslashes. Keep the code compilable with Kotlin 2.0.21 + Compose Material3 (BOM 2024.12.01)."""

models = [m.strip() for m in os.environ.get("GEMINI_MODELS", "").split(",") if m.strip()]


def call(model):
    url = f"https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent"
    payload = json.dumps({
        "contents": [{"parts": [{"text": prompt}]}],
        "generationConfig": {
            "temperature": 0.2,
            "maxOutputTokens": 65536,
        },
    }).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=payload,
        headers={"Content-Type": "application/json", "x-goog-api-key": api_key},
    )
    with urllib.request.urlopen(req, timeout=240) as resp:
        return json.loads(resp.read().decode("utf-8"))


def response_text(data):
    """응답의 모든 part를 이어 붙입니다(긴 응답은 part가 여러 개로 나뉘고, thought part는 제외)."""
    parts = (data.get("candidates") or [{}])[0].get("content", {}).get("parts") or []
    return "".join(p.get("text", "") for p in parts if not p.get("thought")).strip()


def parse_reply(raw):
    """모델 응답을 {"summary", "files"} 로 바꿉니다. 구분자 형식과 (예전) JSON을 모두 받습니다."""
    txt = raw.strip()
    if txt.startswith("```"):
        txt = txt.split("\n", 1)[1] if "\n" in txt else txt
        if txt.rstrip().endswith("```"):
            txt = txt.rstrip()[:-3]
    if txt.lstrip().startswith("{"):
        try:
            obj = json.loads(txt)
            if isinstance(obj, dict) and obj.get("files"):
                return obj
        except json.JSONDecodeError:
            pass

    summary, files, cur_path, buf = "", [], None, []
    for line in txt.splitlines():
        m = re.match(r"^###\s*file:\s*(\S+)\s*$", line)
        if m:
            if cur_path:
                files.append({"path": cur_path, "content": "\n".join(buf).rstrip("\n")})
            cur_path, buf = m.group(1), []
            continue
        m2 = re.match(r"^###\s*summary:\s*(.*)$", line)
        if m2:
            summary = m2.group(1).strip()
            continue
        if cur_path is not None:
            buf.append(line)
    if cur_path:
        files.append({"path": cur_path, "content": "\n".join(buf).rstrip("\n")})
    if files:
        return {"summary": summary or "AI 수정 완료", "files": files}
    return None


def extract(data):
    """응답에서 파일 목록을 꺼냅니다. 형식이 깨졌으면 (None, 원문)을 돌려줍니다."""
    raw = response_text(data)
    obj = parse_reply(raw)
    if obj is None:
        return None, raw
    return obj, raw


result, used, last_err = None, None, "알 수 없는 오류"
for round_no in range(2):
    if round_no > 0:
        print("모두 실패했습니다. 20초 뒤 한 번 더 시도합니다.", flush=True)
        time.sleep(20)
    for model in models:
        for attempt in range(1, 4):
            try:
                data = call(model)
            except urllib.error.HTTPError as e:
                detail = e.read().decode("utf-8", "replace")
                print(f"[{model}] 시도 {attempt} 실패 — HTTP {e.code}: {detail[:400]}", flush=True)
                last_err = f"{model} → HTTP {e.code}: {detail[:300]}"
                if e.code in (400, 401, 403, 404):
                    break
                time.sleep(5 * attempt)
                continue
            except Exception as e:
                print(f"[{model}] 시도 {attempt} 실패 — {type(e).__name__}: {e}", flush=True)
                last_err = f"{model} → {type(e).__name__}: {e}"
                time.sleep(5 * attempt)
                continue

            obj, raw = extract(data)
            if obj is not None:
                result, used = obj, model
                break

            # 응답이 maxOutputTokens에서 잘리면 JSON이 깨집니다. 같은 모델을 다시 부르지 않고 다음 모델로 넘어갑니다.
            finish = (data.get("candidates") or [{}])[0].get("finishReason", "")
            nparts = len(((data.get("candidates") or [{}])[0].get("content", {}) or {}).get("parts") or [])
            print(
                f"[{model}] 응답 JSON이 잘렸거나 형식이 다릅니다(finishReason: {finish}, {len(raw)}자, part {nparts}개) — 다음 모델로 넘어갑니다.",
                flush=True,
            )
            print("---- 응답 앞부분 ----\n" + raw[:500] + "\n---- 응답 끝부분 ----\n" + raw[-500:], file=sys.stderr, flush=True)
            last_err = f"{model} → JSON 잘림/형식 오류 (finishReason: {finish})"
            break
        if result:
            break
    if result:
        break

if not result:
    print(f"Gemini 호출·응답이 모두 실패했습니다. 마지막 오류 — {last_err}", file=sys.stderr)
    sys.exit(1)
print(f"사용 모델: {used}")


def allowed(path):
    if not path or ".." in path:
        return False
    blocked = (".github/", "keystore", "gradle.properties", "local.properties", "gradle/", "scripts/")
    if any(b in path for b in blocked):
        return False
    return path.startswith("app/") or path in ("README.md", "SPEC.md") or path.startswith("docs/")


changed = 0
for item in result.get("files", []):
    path = str(item.get("path", "")).lstrip("/")
    if not allowed(path):
        print(f"건너뜀: {path}")
        continue
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(item.get("content", ""))
    print(f"수정: {path}")
    changed += 1

with open("/tmp/ai_summary.txt", "w", encoding="utf-8") as f:
    f.write(result.get("summary") or "AI 수정 완료")

if changed == 0:
    print("변경된 파일이 없습니다.", file=sys.stderr)
    sys.exit(1)
