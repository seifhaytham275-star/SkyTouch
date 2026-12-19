import time
import pyautogui
import pyperclip

class InputExecutor:
    def click(self, x: int, y: int, double: bool = False) -> str:
        pyautogui.click(x, y, clicks=2 if double else 1, interval=0.12)
        return "ok"
    def type_text(self, text: str, submit: bool = False) -> str:
        if len(text) > 5000: return "text_too_long"
        old = None
        try:
            old = pyperclip.paste()
        except Exception:
            pass
        pyperclip.copy(text)
        pyautogui.hotkey("ctrl", "v")
        time.sleep(0.15)
        if submit: pyautogui.press("enter")
        if old is not None:
            time.sleep(0.15)
            try: pyperclip.copy(old)
            except Exception: pass
        return "typed_via_paste"
    def scroll(self, direction: str) -> str:
        pyautogui.scroll(-5 if direction == "down" else 5)
        return "ok"
    def hotkey(self, keys: list[str]) -> str:
        if not keys: return "missing_keys"
        pyautogui.hotkey(*keys)
        return "ok"
    def wait(self, seconds: float = 0.8) -> str:
        time.sleep(max(0.1, min(seconds, 3.0)))
        return "ok"
