import json, httpx

class LlmClient:
    def __init__(self, config: dict):
        self.c = config
    async def complete(self, prompt: str, image_b64: str | None = None) -> dict:
        provider = self.c.get("provider", "gemini")
        key = self.c.get("api_key", "")
        if not key: raise RuntimeError("Set api_key in config.json.")
        async with httpx.AsyncClient(timeout=45) as client:
            if provider == "gemini":
                parts = [{"text": prompt}]
                if image_b64:
                    parts.append({"inline_data": {"mime_type": "image/jpeg", "data": image_b64}})
                url = f"{self.c.get('base_url','https://generativelanguage.googleapis.com').rstrip('/')}/v1beta/models/{self.c.get('model','gemini-2.0-flash')}:generateContent"
                response = await client.post(url, params={"key": key}, json={"contents":[{"parts":parts}], "generationConfig":{"responseMimeType":"application/json"}})
                response.raise_for_status()
                text = response.json()["candidates"][0]["content"]["parts"][0]["text"]
            else:
                content = [{"type":"text","text":prompt}]
                if image_b64: content.append({"type":"image_url","image_url":{"url":"data:image/jpeg;base64,"+image_b64}})
                url = self.c.get("base_url","http://localhost:11434/v1").rstrip("/")+"/chat/completions"
                response = await client.post(url, headers={"Authorization":f"Bearer {key}"}, json={"model":self.c.get("model","llama3.2-vision"),"messages":[{"role":"user","content":content}],"response_format":{"type":"json_object"}})
                response.raise_for_status()
                text = response.json()["choices"][0]["message"]["content"]
        try: return json.loads(text)
        except json.JSONDecodeError:
            start, end = text.find("{"), text.rfind("}")
            if start < 0 or end <= start: raise RuntimeError("Model returned invalid JSON.")
            return json.loads(text[start:end+1])
