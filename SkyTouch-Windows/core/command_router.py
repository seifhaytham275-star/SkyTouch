import re
from dataclasses import dataclass


@dataclass
class LocalCommand:
    action: str
    value: str = ""


_ATOMIC = {
    "back": ("hotkey", "alt+left"),
    "go back": ("hotkey", "alt+left"),
    "home": ("hotkey", "win+d"),
    "show desktop": ("hotkey", "win+d"),
    "recents": ("hotkey", "win+tab"),
    "recent apps": ("hotkey", "win+tab"),
    "stop": ("stop", ""),
    "رجوع": ("hotkey", "alt+left"),
    "ارجع": ("hotkey", "alt+left"),
    "الرئيسية": ("hotkey", "win+d"),
    "الشاشة الرئيسية": ("hotkey", "win+d"),
    "التطبيقات الأخيرة": ("hotkey", "win+tab"),
    "انزل تحت": ("scroll", "down"),
    "اطلع فوق": ("scroll", "up"),
    "scroll down": ("scroll", "down"),
    "scroll up": ("scroll", "up"),
}

_COMPOUND_WORDS = {
    "and", "then", "after", "search", "find", "look", "send", "type", "write",
    "reply", "buy", "play", "call", "click", "tap", "enter", "select", "open",
    "و", "وبعدين", "ثم", "ابحث", "دور", "ابعت", "ارسل", "أرسل", "اكتب", "رد",
    "شغل", "اتصل", "اضغط", "اختار", "حدد", "اكتب",
}
_WORD_RE = re.compile(r"[\w\u0600-\u06FF]+", re.UNICODE)


def _has_compound_intent(value: str) -> bool:
    words = {word.casefold() for word in _WORD_RE.findall(value)}
    return bool(words & _COMPOUND_WORDS) or any(mark in value for mark in (";", "،", ","))


def route(raw: str) -> LocalCommand | None:
    value = " ".join(raw.strip().split())
    normalized = value.casefold()
    if not normalized or _has_compound_intent(normalized):
        return None
    if normalized in _ATOMIC:
        action, argument = _ATOMIC[normalized]
        return LocalCommand(action, argument)
    match = re.fullmatch(r"(?:open|افتح)\s+(.+)", value, flags=re.IGNORECASE)
    if match:
        app_name = match.group(1).strip()
        if app_name and len(app_name) <= 80:
            return LocalCommand("open_app", app_name)
    return None
