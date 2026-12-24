# SkyDive for Windows

Windows desktop companion using the same observe-plan-act-verify action loop and JSON action vocabulary as SkyTouch Android.

## Requirements
- Windows 10/11
- Python 3.11+
- A Gemini API key, OpenAI-compatible endpoint, or local Ollama endpoint

## Install
Open PowerShell in this folder:

```powershell
py -3.11 -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install --upgrade pip
pip install -r requirements.txt
Copy-Item config.example.json config.json
```

Open the settings window with `python main.py --settings`, then enter the provider, base URL, and API key. Use **Fetch / Refresh Models** to list Gemini models that advertise `generateContent`, and **Check configuration** to send a real minimal request to the selected model. Save the settings when finished. The API key is stored in local `config.json`, so keep that file private. For Ollama, use an OpenAI-compatible local URL such as `http://localhost:11434/v1`.

## Run
```powershell
python main.py "Open Notepad and type مرحبا بالعالم"
```

Or launch interactive mode:

```powershell
python main.py
```

In interactive mode, press Ctrl+Space to enter a task. Press Esc to abort the current task or stop speech. Windows speech uses Edge neural TTS: Arabic text selects `ar-EG-SalmaNeural`; English text selects `en-US-AriaNeural`. A new task also interrupts current playback. The keyboard hook may require running the terminal with appropriate permissions. SkyDive uses Windows UI Automation and screen capture; it cannot reliably control secure desktop/UAC prompts or elevated Administrator windows unless SkyTouch itself is run elevated. Never run elevated unless the task requires it and you understand the security impact.

External actions such as sending, deleting, paying, purchasing, transferring, or calling require a confirmation dialog. The agent does not handle passwords or authentication secrets.
