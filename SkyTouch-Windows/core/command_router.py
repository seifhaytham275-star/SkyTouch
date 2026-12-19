import re
from dataclasses import dataclass

@dataclass
class LocalCommand:
    action: str
    value: str = ""

_ATOMIC = {
    "back": ("hotkey", "alt+left"), "go back": ("hotkey", "alt+left"),
    "home": ("hotkey", "win+d"), "show desktop": ("hotkey", "win+d"),
    "رجوع": ("hotkey", "alt+left"), "ارجع": ("hotkey", "alt+left"),
    "الرئيسية": ("hotkey", "win+d"), "الشاشة الرئيسية": ("hotkey", "win+d"),
    "scroll down": ("scroll", "down"), "scroll up": ("scroll", "up"),
    "انزل تحت": ("scroll", "down"), "اطلع فوق": ("scroll", "up"),
}
_CONNECTORS = re.compile(r"\b(and|then|after|search|find|send|type|write|reply|buy|play|call|open|click|enter)\b|[،,;]|و|وبعدين|ثم|ابحث|ابعت|ارسل|اكتب|رد|شغل|اتصل", re.I)

def route(raw: str) -> LocalCommand | None:
    s = " ".join(raw.strip().lower().split())
    if not s or _CONNECTORS.search(s):
        return None
    if s in _ATOMIC:
        a, v = _ATOMIC[s]; return LocalCommand(a, v)
    for prefix in ("open ", "افتح "):
        if s.startswith(prefix):
            name = s[len(prefix):].strip()
            if name and len(name.split()) <= 3:
                return LocalCommand("open_app", name)
    return None
