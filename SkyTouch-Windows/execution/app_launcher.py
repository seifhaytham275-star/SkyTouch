import os, subprocess
from pathlib import Path

class AppLauncher:
    def __init__(self, allowlist: list[str]):
        self.allowlist = {x.lower() for x in allowlist}
    def launch(self, name: str) -> str:
        key = name.strip().lower()
        if not key: return "app_not_found"
        if key in self.allowlist:
            try:
                subprocess.Popen([key], shell=False)
                return "ok"
            except OSError:
                pass
        # Safe fallback: Windows Start-menu search, never interpolated into a shell command.
        try:
            import pyautogui, time
            pyautogui.press("win")
            time.sleep(0.25)
            pyautogui.write(name, interval=0.03)
            time.sleep(0.25)
            pyautogui.press("enter")
            return "start_menu_search"
        except Exception:
            return "app_not_found"
