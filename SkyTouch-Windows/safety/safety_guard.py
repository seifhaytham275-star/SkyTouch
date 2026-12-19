import tkinter as tk
from tkinter import messagebox

class SafetyGuard:
    RISK = ("send", "submit", "delete", "remove", "pay", "purchase", "buy", "call", "transfer",
            "ابعت", "ارسل", "إرسال", "احذف", "حذف", "ادفع", "شراء", "اتصل", "تحويل")
    def confirm(self, goal: str, action: str, text: str = "") -> bool:
        material = f"{goal} {action} {text}".casefold()
        if not any(term in material for term in self.RISK):
            return True
        root = tk.Tk(); root.withdraw(); root.attributes("-topmost", True)
        try:
            return messagebox.askyesno("SkyTouch confirmation", f"Allow this external action?\n\n{action}: {text[:300]}\n\nGoal: {goal}", parent=root)
        finally: root.destroy()
