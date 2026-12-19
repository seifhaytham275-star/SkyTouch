import tkinter as tk
from tkinter import messagebox


class SafetyGuard:
    RISK = (
        "send", "submit", "delete", "remove", "pay", "purchase", "buy", "call",
        "transfer", "publish", "post", "confirm",
        "ابعت", "ارسل", "إرسال", "احذف", "حذف", "ادفع", "شراء", "اتصل",
        "تحويل", "انشر", "نشر", "تأكيد",
    )

    def confirm(self, goal: str, action: str, text: str = "", needs_confirmation: bool = False) -> bool:
        normalized_action = action.casefold().strip()
        target = (text or "").casefold()
        irreversible_action = normalized_action in {
            "send", "submit", "delete", "pay", "purchase", "call", "transfer", "publish"
        }
        target_is_irreversible = any(term in target for term in self.RISK)
        if not needs_confirmation and not irreversible_action and not target_is_irreversible:
            return True
        root = tk.Tk()
        root.withdraw()
        root.attributes("-topmost", True)
        try:
            return messagebox.askyesno(
                "SkyTouch confirmation",
                f"Allow this irreversible action now?\n\nAction: {action}\nTarget: {text[:300]}",
                parent=root,
            )
        finally:
            root.destroy()
