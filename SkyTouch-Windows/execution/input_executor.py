import time

import pyautogui
import pyperclip
from pywinauto import Desktop


class InputExecutor:
    def click(self, x: int, y: int, double: bool = False) -> str:
        pyautogui.click(x, y, clicks=2 if double else 1, interval=0.12)
        return "ok"

    @staticmethod
    def _find_edit_control(automation_id: str = "", control_name: str = ""):
        try:
            for window in Desktop(backend="uia").windows():
                if not window.is_visible():
                    continue
                for control in window.descendants():
                    try:
                        info = control.element_info
                        control_type = getattr(info, "control_type", "")
                        if control_type not in {"Edit", "ComboBox", "Document"}:
                            continue
                        if automation_id and getattr(info, "automation_id", "") == automation_id:
                            return control
                        if control_name and (control.window_text() or "").strip() == control_name.strip():
                            return control
                    except Exception:
                        continue
        except Exception:
            return None
        return None

    def type_text(
        self,
        text: str,
        submit: bool = False,
        automation_id: str = "",
        control_name: str = "",
    ) -> str:
        if len(text) > 5000:
            return "text_too_long"

        control = self._find_edit_control(automation_id, control_name)
        if control is not None:
            try:
                control.set_focus()
                control.set_edit_text(text)
                if submit:
                    control.type_keys("{ENTER}", set_foreground=True)
                return "typed_via_uia"
            except Exception:
                try:
                    control.set_focus()
                except Exception:
                    pass

        previous_clipboard = None
        clipboard_read = False
        try:
            previous_clipboard = pyperclip.paste()
            clipboard_read = True
        except Exception:
            pass

        try:
            pyperclip.copy(text)
            pyautogui.hotkey("ctrl", "v")
            time.sleep(0.2)
            if submit:
                pyautogui.press("enter")
            return "typed_via_paste"
        finally:
            if clipboard_read:
                time.sleep(0.12)
                try:
                    pyperclip.copy(previous_clipboard)
                except Exception:
                    pass

    def scroll(self, direction: str) -> str:
        pyautogui.scroll(-5 if direction == "down" else 5)
        return "ok"

    def hotkey(self, keys: list[str]) -> str:
        if not keys:
            return "missing_keys"
        pyautogui.hotkey(*keys)
        return "ok"

    def wait(self, seconds: float = 0.8) -> str:
        time.sleep(max(0.1, min(seconds, 3.0)))
        return "ok"
