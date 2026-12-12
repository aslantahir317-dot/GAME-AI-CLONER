"""Optional OpenAI-compatible model adapter for specialist agents.

Configure MODEL_BASE_URL, MODEL_NAME and MODEL_API_KEY on the server.
The key is read only from the server environment and is never returned by the API.
"""
from __future__ import annotations

import json
import os
import urllib.error
import urllib.request
from typing import Any


class ModelProvider:
    def __init__(self, base_url: str, model: str, api_key: str, timeout: int = 35):
        self.base_url = base_url.rstrip("/")
        self.model = model
        self.api_key = api_key
        self.timeout = max(5, min(timeout, 60))

    @classmethod
    def from_env(cls) -> "ModelProvider | None":
        base_url = os.getenv("MODEL_BASE_URL", "").strip()
        model = os.getenv("MODEL_NAME", "").strip()
        api_key = os.getenv("MODEL_API_KEY", "").strip()
        if not (base_url and model and api_key):
            return None
        return cls(base_url, model, api_key)

    def generate(self, system_prompt: str, user_prompt: str) -> str:
        url = self.base_url + "/chat/completions"
        body = json.dumps({
            "model": self.model,
            "temperature": 0.2,
            "max_tokens": 700,
            "messages": [
                {"role": "system", "content": system_prompt[:3000]},
                {"role": "user", "content": user_prompt[:6000]},
            ],
        }).encode("utf-8")
        request = urllib.request.Request(
            url, data=body, method="POST",
            headers={
                "Authorization": "Bearer " + self.api_key,
                "Content-Type": "application/json",
            },
        )
        try:
            with urllib.request.urlopen(request, timeout=self.timeout) as response:
                payload: dict[str, Any] = json.loads(response.read(1_000_000))
            content = payload["choices"][0]["message"]["content"]
            if not isinstance(content, str) or not content.strip():
                raise ValueError("Model returned empty content")
            return content.strip()[:5000]
        except (urllib.error.URLError, TimeoutError, KeyError, IndexError, TypeError, json.JSONDecodeError) as exc:
            raise RuntimeError("Model provider request failed") from exc
