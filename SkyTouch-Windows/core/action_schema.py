from dataclasses import dataclass, asdict
from typing import Any

ALLOWED_ACTIONS = {"open_app", "click", "type", "scroll", "hotkey", "wait", "need_screenshot", "ask_user", "done"}

@dataclass
class AgentAction:
    action: str
    text: str = ""
    app_name: str = ""
    node_id: int | None = None
    x: int | None = None
    y: int | None = None
    direction: str = "down"
    keys: list[str] | None = None
    submit: bool = False
    message: str = ""
    needs_confirmation: bool = False

    @classmethod
    def from_dict(cls, value: dict[str, Any]) -> "AgentAction":
        action = str(value.get("action", "ask_user"))
        if action not in ALLOWED_ACTIONS:
            raise ValueError(f"Unsupported action: {action}")
        return cls(**{k: v for k, v in value.items() if k in cls.__dataclass_fields__})
    def to_dict(self) -> dict[str, Any]:
        return asdict(self)
