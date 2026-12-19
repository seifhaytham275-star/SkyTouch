import json
from typing import Any

import httpx


DEFAULT_GEMINI_MODEL = "gemini-4-hydrogen"
DEFAULT_GEMINI_BASE_URL = "https://generativelanguage.googleapis.com"


def _gemini_root(base_url: str) -> str:
    value = (base_url or DEFAULT_GEMINI_BASE_URL).strip().rstrip("/")
    while value.lower().endswith("/v1beta"):
        value = value[:-7].rstrip("/")
    return value


def _provider_error(response: httpx.Response) -> RuntimeError:
    raw = response.text
    try:
        payload = response.json()
        error = payload.get("error", payload) if isinstance(payload, dict) else {}
        message = str(error.get("message") or "").strip()
        status = str(error.get("status") or "").strip()
        details = error.get("details") or []
        reasons = []
        for item in details:
            if isinstance(item, dict) and item.get("reason"):
                reasons.append(str(item["reason"]))
        parts = [message]
        if status:
            parts.append(f"status={status}")
        if reasons:
            parts.append("reason=" + ", ".join(dict.fromkeys(reasons)))
        parsed = " | ".join(part for part in parts if part)
    except (ValueError, AttributeError, TypeError):
        parsed = ""
    return RuntimeError(
        f"AI request failed (HTTP {response.status_code}): "
        f"{parsed or raw or 'The server returned an empty response body.'}"
    )


class LlmClient:
    def __init__(self, config: dict):
        self.c = config

    def _gemini_url(self, path: str) -> str:
        return f"{_gemini_root(self.c.get('base_url', DEFAULT_GEMINI_BASE_URL))}/v1beta/{path.lstrip('/')}"

    async def list_models(self) -> list[str]:
        key = str(self.c.get("api_key", "")).strip()
        if not key:
            raise RuntimeError("Set api_key in config.json.")
        if self.c.get("provider", "gemini") != "gemini":
            raise RuntimeError("Model discovery is available for the Gemini provider.")
        discovered: set[str] = set()
        page_token: str | None = None
        async with httpx.AsyncClient(timeout=30) as client:
            while True:
                params = {"pageSize": "100"}
                if page_token:
                    params["pageToken"] = page_token
                response = await client.get(
                    self._gemini_url("models"),
                    params=params,
                    headers={"x-goog-api-key": key},
                )
                if not response.is_success:
                    raise _provider_error(response)
                payload = response.json()
                for item in payload.get("models", []):
                    if (
                        "generateContent" in item.get("supportedGenerationMethods", [])
                        and item.get("name")
                    ):
                        discovered.add(str(item["name"]).removeprefix("models/"))
                page_token = payload.get("nextPageToken")
                if not page_token:
                    break
        priority = [
            "gemini-helium",
            "gemini-4-hydrogen",
            "gemini-3.8-flash",
            "gemini-3.6-flash",
            "gemini-3.5-flash-lite",
            "gemini-3.1-flash-lite",
            "gemini-2.5-flash-lite",
        ]
        return sorted(discovered, key=lambda name: (priority.index(name) if name in priority else len(priority), name))

    async def test_configuration(self) -> str:
        provider = self.c.get("provider", "gemini")
        key = str(self.c.get("api_key", "")).strip()
        if not key:
            raise RuntimeError("Set api_key in config.json.")
        model = self.c.get("model", DEFAULT_GEMINI_MODEL)
        async with httpx.AsyncClient(timeout=30) as client:
            if provider == "gemini":
                response = await client.post(
                    self._gemini_url(f"models/{str(model).removeprefix('models/')}:generateContent"),
                    headers={"x-goog-api-key": key},
                    json={"contents": [{"parts": [{"text": "Reply with exactly: OK"}]}],
                          "generationConfig": {"maxOutputTokens": 8}},
                )
            else:
                base = self.c.get("base_url", "http://localhost:11434/v1").rstrip("/")
                response = await client.post(
                    base + "/chat/completions",
                    headers={"Authorization": f"Bearer {key}"},
                    json={"model": model, "messages": [{"role": "user", "content": "Reply with exactly: OK"}],
                          "max_tokens": 8},
                )
        if not response.is_success:
            raise _provider_error(response)
        return f"Connection successful: {model}"

    async def complete(self, prompt: str, image_b64: str | None = None) -> dict[str, Any]:
        provider = self.c.get("provider", "gemini")
        key = str(self.c.get("api_key", "")).strip()
        if not key:
            raise RuntimeError("Set api_key in config.json.")
        model = self.c.get("model", DEFAULT_GEMINI_MODEL)
        async with httpx.AsyncClient(timeout=45) as client:
            if provider == "gemini":
                parts = [{"text": prompt}]
                if image_b64:
                    parts.append({"inline_data": {"mime_type": "image/jpeg", "data": image_b64}})
                response = await client.post(
                    self._gemini_url("models/" + str(model).removeprefix("models/") + ":generateContent"),
                    headers={"x-goog-api-key": key},
                    json={"contents": [{"parts": parts}],
                          "generationConfig": {"responseMimeType": "application/json"}},
                )
                if not response.is_success:
                    raise _provider_error(response)
                text = response.json()["candidates"][0]["content"]["parts"][0]["text"]
            else:
                content = [{"type": "text", "text": prompt}]
                if image_b64:
                    content.append({"type": "image_url", "image_url": {"url": "data:image/jpeg;base64," + image_b64}})
                base = self.c.get("base_url", "http://localhost:11434/v1").rstrip("/")
                response = await client.post(
                    base + "/chat/completions",
                    headers={"Authorization": f"Bearer {key}"},
                    json={"model": model, "messages": [{"role": "user", "content": content}],
                          "response_format": {"type": "json_object"}},
                )
                if not response.is_success:
                    raise _provider_error(response)
                text = response.json()["choices"][0]["message"]["content"]
        try:
            return json.loads(text)
        except json.JSONDecodeError:
            start, end = text.find("{"), text.rfind("}")
            if start < 0 or end <= start:
                raise RuntimeError(f"Model returned invalid JSON: {text[:1200]}")
            return json.loads(text[start:end + 1])
