#!/usr/bin/env python3
"""AI Coder — 이슈 내용대로 코드를 고쳐 파일로 저장합니다. (Gemini → 보조 AI 폴백)

워크플로(ci.yml)의 '실행 (scripts/ci.sh)' 단계에서 실행됩니다.
입력:
  - /tmp/issue_title.txt, /tmp/issue_body.txt, /tmp/comment_body.txt (워크플로가 작성)
  - GEMINI_API_KEY, GEMINI_MODELS, ISSUE_NUMBER 환경변수
  - 보조 AI(선택): OPENROUTER_API_KEY / GROQ_API_KEY / NVIDIA_API_KEY /
    AI_FALLBACK_BASE_URL+AI_FALLBACK_API_KEY. 있으면 Gemini 가 막혔을 때 자동 전환합니다.
출력:
  - 변경된 파일들 (작업 폴더에 직접 기록)
  - /tmp/ai_summary.txt (PR 본문에 쓸 요약), /tmp/ai_model.txt (사용한 모델 이름)
"""
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.request

PROMPT_BUDGET = 420000  # 프롬프트에 넣을 파일 본문 총량(바이트). 2026-12-11: 앞 20개 제한을 풀어 ui/·res/까지 모두 넣습니다.

GEMINI_API_KEY = os.environ.get("GEMINI_API_KEY", "").strip()


def read(path):
    if not os.path.exists(path):
        return ""
    with open(path, "r", encoding="utf-8") as f:
        return f.read().strip()


def log(message):
    print(message, flush=True)


issue_number = os.environ.get("ISSUE_NUMBER", "")
title = read("/tmp/issue_title.txt")
body = read("/tmp/issue_body.txt")
comment = read("/tmp/comment_body.txt")
spec = read("SPEC.md")
readme = read("README.md")
hint = "\n".join([title, body, comment])

all_files = subprocess.check_output(
    ["git", "ls-files", "app/src", "app/build.gradle.kts"], text=True
).splitlines()
file_list = "\n".join(all_files[:250])


def collect_sources(budget=PROMPT_BUDGET):
    """프롬프트에 넣을 파일 본문을 모읍니다."""
    picked = {}
    for path in all_files:
        if not path.endswith((".kt", ".kts", ".xml")):
            continue
        try:
            size = os.path.getsize(path)
        except OSError:
            continue
        if size > budget:
            continue
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            content = f.read()
        cost = len(content.encode("utf-8"))
        if cost > budget:
            continue
        budget -= cost
        picked[path] = content
    return picked


def trim_sources(sources, budget):
    """보조 AI의 입력 한도에 맞춰 이슈에 나온 파일 위주로 컨텍스트를 줄입니다."""
    total = sum(len(value.encode("utf-8")) for value in sources.values())
    if total <= budget:
        return sources
    named = [path for path in sources if path in hint or os.path.basename(path) in hint]
    rest = sorted((path for path in sources if path not in named), key=lambda p: len(sources[p]))
    picked, used = {}, 0
    for path in named + rest:
        if path in picked:
            continue
        cost = len(sources[path].encode("utf-8"))
        if used + cost > budget:
            continue
        picked[path] = sources[path]
        used += cost
    log("보조 AI 입력 한도(%d bytes)에 맞춰 파일 %d개 → %d개로 줄였습니다." % (budget, len(sources), len(picked)))
    return picked


def build_prompt(sources):
    return f"""You are an Android coding assistant working on repository jdene827/rider-remote.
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
{json.dumps(sources, ensure_ascii=False)}

Return your answer in EXACTLY this plain-text format — no JSON, no markdown code fences:
### summary: <한 줄 한국어 요약>
### file: <repository path, e.g. app/src/main/java/com/jdene/riderremote/ui/HomeScreen.kt>
<그 파일의 전체 새 내용을 그대로>
### file: <repository path>
<그 파일의 전체 새 내용을 그대로>

Rules: include only the files you change, and always the COMPLETE new file content (never diffs or fragments). The raw file text goes after each "### file:" line verbatim, including quotes and backslashes. Keep the code compilable with Kotlin 2.0.21 + Compose Material3 (BOM 2024.12.01)."""


sources = collect_sources()
log(f"프롬프트에 포함한 파일: {len(sources)}개 / 전체 {len(all_files)}개")
prompt = build_prompt(sources)


# --------------------------------------------------------------------------- Gemini


def call_gemini(model):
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
        headers={"Content-Type": "application/json", "x-goog-api-key": GEMINI_API_KEY},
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
    start, end = txt.find("{"), txt.rfind("}")
    looks_like_json = txt.lstrip().startswith("{") or "### file:" not in txt
    if looks_like_json:
        for candidate in ([txt, txt[start:end + 1]] if start >= 0 and end > start else [txt]):
            try:
                obj = json.loads(candidate, strict=False)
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


def ask_gemini(models):
    """Gemini 를 순서대로 호출합니다. 모두 실패하면 None 을 돌려 보조 AI로 넘깁니다."""
    last_err = "알 수 없는 오류"
    for round_no in range(2):
        if round_no > 0:
            log("모두 실패했습니다. 20초 뒤 한 번 더 시도합니다.")
            time.sleep(20)
        for model in models:
            for attempt in range(1, 4):
                try:
                    data = call_gemini(model)
                except urllib.error.HTTPError as e:
                    detail = e.read().decode("utf-8", "replace")
                    log(f"[{model}] 시도 {attempt} 실패 — HTTP {e.code}: {detail[:400]}")
                    last_err = f"{model} → HTTP {e.code}: {detail[:300]}"
                    if e.code in (400, 401, 403, 404):
                        break
                    time.sleep(5 * attempt)
                    continue
                except Exception as e:  # noqa: BLE001 — 네트워크·타임아웃 모두 같은 방식으로 재시도
                    log(f"[{model}] 시도 {attempt} 실패 — {type(e).__name__}: {e}")
                    last_err = f"{model} → {type(e).__name__}: {e}"
                    time.sleep(5 * attempt)
                    continue

                raw = response_text(data)
                obj = parse_reply(raw)
                if obj is not None:
                    return obj, model

                # 응답이 maxOutputTokens에서 잘리면 JSON이 깨집니다. 같은 모델을 다시 부르지 않고 다음 모델로 넘어갑니다.
                finish = (data.get("candidates") or [{}])[0].get("finishReason", "")
                nparts = len(((data.get("candidates") or [{}])[0].get("content", {}) or {}).get("parts") or [])
                log(f"[{model}] 응답 JSON이 잘렸거나 형식이 다릅니다(finishReason: {finish}, {len(raw)}자, part {nparts}개) — 다음 모델로 넘어갑니다.")
                log("---- 응답 앞부분 ----\n" + raw[:500] + "\n---- 응답 끝부분 ----\n" + raw[-500:])
                last_err = f"{model} → JSON 잘림/형식 오류 (finishReason: {finish})"
                break
    log(f"Gemini 사용 불가 — 마지막 오류: {last_err}")
    return None, last_err


# --------------------------------------------------------------------------- 보조 AI (폴백)
#
# 2026-07-30 GitHub Models 추론 API가 완전히 종료되었습니다(models.github.ai 는 지금
# 200 + 본문 "OK" 만 돌려줍니다). 그래서 GITHUB_TOKEN 만으로 부르는 무료 보조 AI는 쓸 수
# 없고, OpenAI 호환 chat/completions 를 주는 무료 티어를 순서대로 씁니다. 키가 등록된
# 제공자만 호출하므로, 아무 것도 넣지 않으면 지금과 똑같이 Gemini 만 씁니다.

AI_FALLBACK_HELP = (
    "보조 AI를 쓰려면 저장소 Settings → Secrets and variables → Actions 에 아래 중 하나를 등록하세요"
    "(모두 카드 없이 무료 키 발급).\n"
    "  - OPENROUTER_API_KEY  https://openrouter.ai/keys  — ':free' 모델을 자동으로 골라 쓴다(권장)\n"
    "  - GROQ_API_KEY        https://console.groq.com/keys\n"
    "  - NVIDIA_API_KEY      https://build.nvidia.com\n"
    "  - AI_FALLBACK_BASE_URL + AI_FALLBACK_API_KEY (+ AI_FALLBACK_MODELS)\n"
)

# (이름, 시작 주소, 키 환경변수, 모델 환경변수, 기본 모델, 프롬프트 입력 한도 bytes)
FALLBACK_PRESETS = (
    ("openrouter", "https://openrouter.ai/api/v1", "OPENROUTER_API_KEY", "OPENROUTER_MODELS", "", 600_000),
    ("nvidia", "https://integrate.api.nvidia.com/v1", "NVIDIA_API_KEY", "NVIDIA_MODELS", "", 200_000),
    ("groq", "https://api.groq.com/openai/v1", "GROQ_API_KEY", "GROQ_MODELS",
     "openai/gpt-oss-120b,openai/gpt-oss-20b,qwen/qwen3.8-27b", 24_000),
)

# 무료 티어는 출력 한도가 4K~8K인 모델이 많습니다. 너무 크게 요청하면 400으로 거절되므로 8192로 둡니다.
FALLBACK_MAX_OUTPUT = int(os.environ.get("AI_FALLBACK_MAX_OUTPUT_TOKENS", "8192"))


def _provider(name, url, key, models_env, defaults, max_prompt):
    models = [item.strip() for item in (models_env or "").split(",") if item.strip()]
    return {
        "name": name,
        "base_url": url.rstrip("/"),
        "key": key,
        "models": models or [item.strip() for item in defaults.split(",") if item.strip()],
        "max_prompt": max_prompt,
    }


def fallback_providers():
    """키가 등록된 보조 AI만 앞에서부터 모읍니다."""
    providers = []
    custom_url = os.environ.get("AI_FALLBACK_BASE_URL", "").strip()
    custom_key = os.environ.get("AI_FALLBACK_API_KEY", "").strip()
    if custom_url and custom_key:
        providers.append(_provider(
            "custom", custom_url, custom_key, os.environ.get("AI_FALLBACK_MODELS", ""), "",
            int(os.environ.get("AI_FALLBACK_MAX_PROMPT_BYTES", "240000")),
        ))
    for name, url, key_env, models_env, defaults, max_prompt in FALLBACK_PRESETS:
        key = os.environ.get(key_env, "").strip()
        if key:
            providers.append(_provider(name, url, key, os.environ.get(models_env, ""), defaults, max_prompt))
    return providers


def discover_models(provider):
    """모델 이름을 모르면 제공자의 /models 에서 쓸 만한 것을 골라 옵니다."""
    try:
        request = urllib.request.Request(
            provider["base_url"] + "/models",
            headers={"Authorization": "Bearer " + provider["key"], "Accept": "application/json"},
        )
        with urllib.request.urlopen(request, timeout=60) as response:
            payload = json.loads(response.read().decode("utf-8", "replace"))
    except Exception as error:  # noqa: BLE001 — 모델 목록을 못 받아도 다른 제공자를 쓰면 된다
        log("[%s] 모델 목록을 받지 못했습니다 — %s: %s" % (provider["name"], type(error).__name__, error))
        return []
    items = payload.get("data") if isinstance(payload, dict) else payload
    skip = ("embed", "whisper", "tts", "guard", "rerank", "moderation", "image", "audio", "ocr")
    picked = []
    for item in items or []:
        if not isinstance(item, dict):
            continue
        model_id = str(item.get("id") or "")
        if not model_id or any(word in model_id.lower() for word in skip):
            continue
        if provider["name"] == "openrouter" and not model_id.endswith(":free"):
            continue
        picked.append((int(item.get("context_length") or 0), model_id))
    picked.sort(reverse=True)
    return [model_id for _, model_id in picked[:3]]


def call_openai_compatible(provider, model, text):
    """OpenAI 호환 chat/completions 호출. 본문 텍스트만 돌려줍니다."""
    body = {
        "model": model,
        "messages": [{"role": "user", "content": text}],
        "temperature": 0.2,
        "max_tokens": FALLBACK_MAX_OUTPUT,
        "stream": False,
    }
    request = urllib.request.Request(
        provider["base_url"] + "/chat/completions",
        data=json.dumps(body).encode("utf-8"),
        headers={
            "Content-Type": "application/json",
            "Accept": "application/json",
            "Authorization": "Bearer " + provider["key"],
            "HTTP-Referer": "https://github.com/" + os.environ.get("GITHUB_REPOSITORY", "jdene827"),
            "X-Title": "ai-coder",
            # api.groq.com 은 Cloudflare가 기본 Python-urllib UA를 403(1010)으로 막으므로 앱 이름을 밝힙니다.
            "User-Agent": "rider-remote-ai-coder/1.0",
        },
    )
    with urllib.request.urlopen(request, timeout=240) as response:
        raw = response.read().decode("utf-8", "replace")
    if not raw.lstrip().startswith("{"):
        # 종료된 GitHub Models 처럼 200 + "OK" 만 주는 응답을 걸러냅니다.
        raise ValueError("%s 응답이 JSON이 아닙니다: %r" % (model, raw[:200]))
    data = json.loads(raw)
    try:
        content = data["choices"][0]["message"]["content"]
    except (KeyError, IndexError, TypeError):
        raise ValueError("%s 응답에 content가 없습니다: %s" % (model, json.dumps(data, ensure_ascii=False)[:400]))
    if isinstance(content, list):
        content = "".join(part.get("text", "") for part in content if isinstance(part, dict))
    return str(content or "").strip()


def ask_fallback():
    """보조 AI를 순서대로 호출합니다. 성공하면 (결과, 모델이름), 모두 실패하면 (None, 오류)."""
    providers = fallback_providers()
    if not providers:
        return None, "보조 AI 키가 없습니다."
    last_err = "알 수 없는 오류"
    for provider in providers:
        models = provider["models"] or discover_models(provider)
        if not models:
            log("[%s] 쓸 모델이 없어 건너뜁니다." % provider["name"])
            continue
        small_prompt = build_prompt(trim_sources(sources, provider["max_prompt"]))
        log("[%s] 보조 AI 시도 — 프롬프트 %d bytes, 후보 %s" % (
            provider["name"], len(small_prompt.encode("utf-8")), ", ".join(models)))
        provider_blocked = False
        for model in models:
            for attempt in (1, 2):
                try:
                    log("[%s/%s] 호출 시도 %d" % (provider["name"], model, attempt))
                    text = call_openai_compatible(provider, model, small_prompt)
                except urllib.error.HTTPError as error:
                    detail = error.read().decode("utf-8", "replace")
                    log("[%s/%s] 시도 %d 실패 — HTTP %s: %s" % (provider["name"], model, attempt, error.code, detail[:300]))
                    last_err = "%s/%s → HTTP %s" % (provider["name"], model, error.code)
                    if error.code in (401, 403):
                        provider_blocked = True
                        break
                    if error.code in (400, 404, 429):
                        break
                    time.sleep(5 * attempt)
                    continue
                except Exception as error:  # noqa: BLE001 — 네트워크·타임아웃 모두 다음 모델로
                    log("[%s/%s] 시도 %d 실패 — %s: %s" % (provider["name"], model, attempt, type(error).__name__, error))
                    last_err = "%s/%s → %s: %s" % (provider["name"], model, type(error).__name__, error)
                    time.sleep(5 * attempt)
                    continue
                obj = parse_reply(text)
                if obj is None:
                    log("[%s/%s] 응답 형식이 맞지 않습니다 — 다음 모델로 넘어갑니다." % (provider["name"], model))
                    log("---- 응답 앞부분 ----\n" + text[:400])
                    last_err = "%s/%s → 응답 형식 오류" % (provider["name"], model)
                    break
                log("[%s/%s] 응답 %d자 — 파일 %d개" % (provider["name"], model, len(text), len(obj.get("files") or [])))
                return obj, "%s/%s" % (provider["name"], model)
            if provider_blocked:
                break
    return None, last_err


# --------------------------------------------------------------------------- 실행

result, used, detail = None, None, "알 수 없는 오류"
if GEMINI_API_KEY:
    models = [m.strip() for m in os.environ.get("GEMINI_MODELS", "").split(",") if m.strip()]
    result, detail = ask_gemini(models)
    if result is not None:
        used = detail
else:
    log("GEMINI_API_KEY가 비어 있습니다 → 보조 AI로 전환합니다.")

if result is None:
    log("보조 AI로 전환합니다. (%s)" % detail)
    result, detail = ask_fallback()
    if result is None:
        print("Gemini 호출·응답이 모두 실패했습니다. 마지막 오류 — %s\n%s" % (detail, AI_FALLBACK_HELP), file=sys.stderr)
        sys.exit(1)
    used = detail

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
    content = item.get("content", "")
    if not isinstance(content, str) or not content.strip():
        print(f"건너뜀(내용 없음): {path}")
        continue
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(content)
    print(f"수정: {path}")
    changed += 1

with open("/tmp/ai_summary.txt", "w", encoding="utf-8") as f:
    f.write(result.get("summary") or "AI 수정 완료")
with open("/tmp/ai_model.txt", "w", encoding="utf-8") as f:
    f.write(str(used))

if changed == 0:
    print("변경된 파일이 없습니다.", file=sys.stderr)
    sys.exit(1)
