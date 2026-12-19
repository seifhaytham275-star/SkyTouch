import asyncio
import json
import tkinter as tk
import webbrowser
from pathlib import Path
from tkinter import messagebox, ttk

from ai.llm_client import DEFAULT_GEMINI_BASE_URL, DEFAULT_GEMINI_MODEL, LlmClient


class SettingsWindow:
    def __init__(self, config_path: str):
        self.path = Path(config_path)
        self.config = json.loads(self.path.read_text(encoding="utf-8")) if self.path.exists() else {
            "provider": "gemini",
            "base_url": DEFAULT_GEMINI_BASE_URL,
            "api_key": "",
            "model": DEFAULT_GEMINI_MODEL,
            "max_steps": 20,
            "voice_enabled": True,
            "voice_rate": "+0%",
            "voice_volume": "+0%",
            "allowlisted_apps": [],
        }
        self.root = tk.Tk()
        self.root.title("SkyTouch Settings")
        self.root.geometry("720x680")
        self.root.minsize(600, 560)
        self.provider = tk.StringVar(value=self.config.get("provider", "gemini"))
        self.base_url = tk.StringVar(value=self.config.get("base_url", DEFAULT_GEMINI_BASE_URL))
        self.api_key = tk.StringVar(value=self.config.get("api_key", ""))
        self.model = tk.StringVar(value=self.config.get("model", DEFAULT_GEMINI_MODEL))
        self.voice_enabled = tk.BooleanVar(value=bool(self.config.get("voice_enabled", True)))
        self.voice_rate = tk.StringVar(value=self.config.get("voice_rate", "+0%"))
        self.status = tk.StringVar(value="Ready")
        self._build()

    def _build(self):
        frame = ttk.Frame(self.root, padding=18)
        frame.pack(fill="both", expand=True)
        frame.columnconfigure(1, weight=1)

        def field(label: str, variable, row: int, show: str | None = None):
            ttk.Label(frame, text=label).grid(row=row, column=0, sticky="w", padx=(0, 12), pady=7)
            entry = ttk.Entry(frame, textvariable=variable, show=show)
            entry.grid(row=row, column=1, sticky="ew", pady=7)
            return entry

        ttk.Label(frame, text="SkyTouch", font=("Segoe UI", 20, "bold")).grid(row=0, column=0, columnspan=2, sticky="w", pady=(0, 12))
        ttk.Label(frame, text="Provider").grid(row=1, column=0, sticky="w", padx=(0, 12), pady=7)
        ttk.Combobox(frame, textvariable=self.provider, values=("gemini", "openai_compatible"), state="readonly").grid(row=1, column=1, sticky="ew", pady=7)
        field("Base URL", self.base_url, 2)
        field("Gemini API key", self.api_key, 3, show="•")
        ttk.Button(frame, text="Get a Gemini API key", command=lambda: webbrowser.open("https://aistudio.google.com/app/apikey")).grid(row=4, column=1, sticky="w", pady=(0, 8))
        ttk.Label(frame, text="Model (refresh to load available choices)").grid(row=5, column=0, sticky="w", padx=(0, 12), pady=7)
        self.model_box = ttk.Combobox(frame, textvariable=self.model, state="readonly")
        self.model_box.grid(row=5, column=1, sticky="ew", pady=7)

        buttons = ttk.Frame(frame)
        buttons.grid(row=6, column=0, columnspan=2, sticky="ew", pady=8)
        ttk.Button(buttons, text="Fetch / Refresh Models", command=self.refresh_models).pack(side="left", padx=(0, 8))
        ttk.Button(buttons, text="Check configuration", command=self.check_configuration).pack(side="left")

        ttk.Separator(frame).grid(row=7, column=0, columnspan=2, sticky="ew", pady=12)
        ttk.Checkbutton(frame, text="Voice output enabled", variable=self.voice_enabled).grid(row=8, column=0, columnspan=2, sticky="w")
        field("Neural voice rate", self.voice_rate, 9)
        ttk.Label(frame, text="Arabic text uses ar-EG-SalmaNeural; English text uses en-US-AriaNeural.").grid(row=10, column=0, columnspan=2, sticky="w", pady=6)
        ttk.Label(frame, text="Free-tier model access and limits depend on your Google account.").grid(row=10, column=0, columnspan=2, sticky="w", pady=(24, 4))
        ttk.Button(frame, text="Save settings", command=self.save).grid(row=11, column=0, columnspan=2, sticky="ew", pady=12)
        ttk.Label(frame, textvariable=self.status, wraplength=560).grid(row=12, column=0, columnspan=2, sticky="w", pady=8)

    def _current_config(self) -> dict:
        config = dict(self.config)
        config.update({
            "provider": self.provider.get().strip(),
            "base_url": self.base_url.get().strip(),
            "api_key": self.api_key.get().strip(),
            "model": self.model.get().strip(),
            "voice_enabled": self.voice_enabled.get(),
            "voice_rate": self.voice_rate.get().strip() or "+0%",
        })
        return config

    def refresh_models(self):
        try:
            client = LlmClient(self._current_config())
            models = asyncio.run(client.list_models())
            if not models:
                self.status.set("The API returned no models supporting generateContent.")
                return
            priority = {"gemini-helium": 0, "gemini-4-hydrogen": 1}
            models = sorted(models, key=lambda name: (priority.get(name, 2), name))
            self.model_box.configure(values=models)
            self.status.set(f"Loaded {len(models)} models supporting generateContent. Free-tier access depends on your Google account and quota.")
            if self.model.get() not in models:
                preferred = next((name for name in models if name == DEFAULT_GEMINI_MODEL), models[0])
                self.model.set(preferred)
        except Exception as error:
            self.status.set(str(error))
            messagebox.showerror("Model refresh failed", str(error), parent=self.root)

    def check_configuration(self):
        try:
            result = asyncio.run(LlmClient(self._current_config()).test_configuration())
            self.status.set(result)
            messagebox.showinfo("Configuration check", result, parent=self.root)
        except Exception as error:
            self.status.set(str(error))
            messagebox.showerror("Configuration check failed", str(error), parent=self.root)

    def save(self):
        self.config = self._current_config()
        self.path.write_text(json.dumps(self.config, ensure_ascii=False, indent=2), encoding="utf-8")
        self.status.set(f"Saved to {self.path.resolve()}")

    def run(self):
        self.root.mainloop()


def open_settings(config_path: str):
    SettingsWindow(config_path).run()
