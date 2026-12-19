# SkyTouch-Windows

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

Edit `config.json` and set `api_key`, provider, model, and base URL. For Ollama, use an OpenAI-compatible local URL such as `http://localhost:11434/v1`.

## Run
```powershell
python main.py "Open Notepad and type مرحبا بالعالم"
```

Or launch interactive mode:

```powershell
python main.py
```

In interactive mode, press Ctrl+Space to enter a task. Press Esc to abort. The keyboard hook may require running the terminal with appropriate permissions. SkyTouch uses Windows UI Automation and screen capture; it cannot reliably control secure desktop/UAC prompts or elevated Administrator windows unless SkyTouch itself is run elevated. Never run elevated unless the task requires it and you understand the security impact.

External actions such as sending, deleting, paying, purchasing, transferring, or calling require a confirmation dialog. The agent does not handle passwords or authentication secrets.
