"""Claude, Gemini, ChatGPT va Zhipu bilan aloqa (faqat standart kutubxona)."""

import json
import urllib.error
import urllib.parse
import urllib.request

PROVIDERS = ["claude", "gemini", "openai", "zhipu"]
NAMES = {
    "claude": "Claude (Anthropic)",
    "gemini": "Gemini (Google)",
    "openai": "ChatGPT (OpenAI)",
    "zhipu": "Zhipu GLM (Xitoy)",
}
DEFAULT_MODELS = {
    "claude": "claude-sonnet-5-5",
    "gemini": "gemini-3.5-flash-lite",
    "openai": "gpt-4o",
    "zhipu": "glm-4.5v",
}
KEY_HELP = {
    "claude": "console.anthropic.com → API Keys",
    "gemini": "aistudio.google.com → Get API key",
    "openai": "platform.openai.com → API keys",
    "zhipu": "z.ai → API Keys",
}


class LlmError(Exception):
    pass


def _post(url, headers, body):
    data = json.dumps(body).encode("utf-8")
    req = urllib.request.Request(url, data=data, method="POST")
    req.add_header("Content-Type", "application/json")
    for k, v in headers.items():
        req.add_header(k, v)
    try:
        with urllib.request.urlopen(req, timeout=90) as r:
            return json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        txt = e.read().decode("utf-8", "replace")
        try:
            err = json.loads(txt).get("error")
            msg = err.get("message", txt) if isinstance(err, dict) else txt
        except Exception:
            msg = txt
        raise LlmError(f"AI xatosi ({e.code}): {msg[:300]}")
    except urllib.error.URLError as e:
        raise LlmError(f"Internetga ulanib bo'lmadi: {e.reason}")


def complete(provider, key, model, system, msgs, image_b64=None, audio=None):
    """msgs: [{"role": "user"|"assistant", "text": "..."}]. Rasm oxirgi xabarga qo'shiladi.
    audio: {"data": base64, "mime": "audio/ogg"} — faqat Gemini tushunadi."""
    if audio and provider != "gemini":
        raise LlmError("Ovozli xabarni tushunish uchun Gemini kerak (Sozlamalarda Gemini'ni tanlang).")
    if provider == "claude":
        arr = []
        for i, m in enumerate(msgs):
            content = [{"type": "text", "text": m["text"]}]
            if i == len(msgs) - 1 and image_b64:
                content.append({"type": "image", "source": {
                    "type": "base64", "media_type": "image/jpeg", "data": image_b64}})
            arr.append({"role": m["role"], "content": content})
        r = _post("https://api.anthropic.com/v1/messages",
                  {"x-api-key": key, "anthropic-version": "2023-06-01"},
                  {"model": model, "max_tokens": 1024, "system": system, "messages": arr})
        return "".join(p.get("text", "") for p in r.get("content", []) if p.get("type") == "text")

    if provider == "gemini":
        contents = []
        for i, m in enumerate(msgs):
            parts = [{"text": m["text"]}]
            if i == len(msgs) - 1 and image_b64:
                parts.append({"inline_data": {"mime_type": "image/jpeg", "data": image_b64}})
            if i == len(msgs) - 1 and audio:
                parts.append({"inline_data": {"mime_type": audio.get("mime", "audio/ogg"), "data": audio["data"]}})
            contents.append({"role": "model" if m["role"] == "assistant" else "user", "parts": parts})
        url = ("https://generativelanguage.googleapis.com/v1beta/models/"
               + urllib.parse.quote(model) + ":generateContent")
        r = _post(url, {"x-goog-api-key": key}, {
            "systemInstruction": {"parts": [{"text": system}]},
            "contents": contents,
            **({} if audio else {"generationConfig": {"responseMimeType": "application/json"}}),
        })
        parts = r["candidates"][0]["content"]["parts"]
        return "".join(p.get("text", "") for p in parts)

    url = ("https://api.z.ai/api/paas/v4/chat/completions" if provider == "zhipu"
           else "https://api.openai.com/v1/chat/completions")
    arr = [{"role": "system", "content": system}]
    for i, m in enumerate(msgs):
        if i == len(msgs) - 1 and image_b64:
            arr.append({"role": m["role"], "content": [
                {"type": "text", "text": m["text"]},
                {"type": "image_url", "image_url": {"url": "data:image/jpeg;base64," + image_b64}},
            ]})
        else:
            arr.append({"role": m["role"], "content": m["text"]})
    r = _post(url, {"Authorization": "Bearer " + key},
              {"model": model, "messages": arr, "max_tokens": 1024})
    return r["choices"][0]["message"]["content"] or ""
