import hashlib
from pywinauto import Desktop

class UiTreeReader:
    def read(self, limit: int = 180) -> dict:
        items = []
        try:
            windows = Desktop(backend="uia").windows()
            for window in windows:
                if not window.is_visible(): continue
                try:
                    for control in window.descendants():
                        if len(items) >= limit: break
                        try:
                            rect = control.rectangle()
                            if rect.width() <= 0 or rect.height() <= 0: continue
                            name = control.window_text() or ""
                            info = control.element_info
                            enabled = bool(control.is_enabled())
                            control_type = getattr(info, "control_type", "")
                            if name or control_type in {"Edit", "Button", "ComboBox", "ListItem", "TabItem"}:
                                items.append({
                                    "id": len(items), "text": name[:160],
                                    "control_type": control_type,
                                    "automation_id": getattr(info, "automation_id", ""),
                                    "class_name": getattr(info, "class_name", ""),
                                    "bounds": [rect.left, rect.top, rect.right, rect.bottom],
                                    "enabled": enabled,
                                    "visible": True
                                })
                        except Exception:
                            continue
                    if len(items) >= limit: break
                except Exception:
                    continue
        except Exception:
            pass
        digest = hashlib.sha256(repr(items).encode("utf-8")).hexdigest()
        return {"elements": items, "hash": digest}
