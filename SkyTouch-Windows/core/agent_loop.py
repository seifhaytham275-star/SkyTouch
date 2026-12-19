import asyncio
import re

from core.action_schema import AgentAction
from core.command_router import route
from perception.ui_tree_reader import UiTreeReader
from perception.screen_capture import ScreenCapture
from execution.input_executor import InputExecutor
from execution.app_launcher import AppLauncher
from ai.llm_client import LlmClient
from ai.prompt_builder import PromptBuilder
from safety.safety_guard import SafetyGuard
from safety.rate_limiter import RateLimiter


class AgentLoop:
    def __init__(self, config: dict, abort_event: asyncio.Event):
        self.config = config
        self.abort = abort_event
        self.tree = UiTreeReader()
        self.capture = ScreenCapture()
        self.io = InputExecutor()
        self.launcher = AppLauncher(config.get("allowlisted_apps", []))
        self.llm = LlmClient(config)
        self.prompt = PromptBuilder()
        self.guard = SafetyGuard()

    @staticmethod
    def _single_open_goal(goal: str) -> bool:
        command = route(goal)
        return command is not None and command.action == "open_app"

    async def _wait_for_window(self, previous_hash: str, timeout: float = 12.0) -> dict:
        deadline = asyncio.get_running_loop().time() + timeout
        last = self.tree.read()
        stable = 0
        last_hash = None
        while asyncio.get_running_loop().time() < deadline and not self.abort.is_set():
            await asyncio.sleep(0.4)
            current = self.tree.read()
            if current["elements"] and current["hash"] != previous_hash:
                if current["hash"] == last_hash:
                    stable += 1
                else:
                    stable = 0
                last_hash = current["hash"]
                last = current
                if stable >= 2:
                    return current
            elif current["elements"]:
                last = current
        return last

    async def run(self, goal: str):
        history = []
        limiter = RateLimiter(self.config.get("max_steps", 20))
        force_vision = False
        local = route(goal)
        if local:
            if local.action == "stop":
                self.abort.set()
                return {"status": "stopped", "history": history}
            if local.action == "open_app":
                result = await asyncio.to_thread(self.launcher.launch, local.value)
            elif local.action == "scroll":
                result = await asyncio.to_thread(self.io.scroll, local.value)
            else:
                result = await asyncio.to_thread(self.io.hotkey, local.value.split("+"))
            return {"status": result, "history": [{"action": local.action, "result": result}]}

        while limiter.tick():
            if self.abort.is_set():
                return {"status": "aborted", "history": history}

            screen = await asyncio.to_thread(self.tree.read)
            image = None
            if force_vision or len(screen["elements"]) < 3 or limiter.stuck:
                image, _ = await asyncio.to_thread(self.capture.capture)
                force_vision = False

            action_data = await self.llm.complete(
                self.prompt.build(goal, screen, history, image), image
            )
            action = AgentAction.from_dict(action_data)

            if action.action == "need_screenshot":
                image, _ = await asyncio.to_thread(self.capture.capture)
                history.append({"action": "need_screenshot", "result": "screenshot_attached_next_turn"})
                force_vision = True
                continue

            if action.action == "done":
                goal_words = set(re.findall(r"[\\w\\u0600-\\u06FF]+", goal.casefold()))
                compound_goal = bool(goal_words & {"and", "then", "after", "search", "find", "send", "type", "write", "select", "click", "و", "وبعدين", "ثم", "ابحث", "ابعت", "اكتب"}) or any(mark in goal for mark in (";", "،", ","))
                completed_actions = sum(1 for item in history if isinstance(item.get("action"), dict) and item["action"].get("action") not in {"wait", "need_screenshot"})
                if compound_goal and completed_actions < 2:
                    history.append({"action": "done_rejected", "result": "compound_goal_requires_more_verified_steps"})
                    force_vision = True
                    continue
                if any(item.get("action") == "open_app" for item in history) and not self._single_open_goal(goal):
                    history.append({"action": "done_rejected", "result": "compound_goal_still_requires_verification"})
                    force_vision = True
                    continue
                return {"status": action.message or "completed", "history": history}

            if action.action == "ask_user":
                return {"status": action.message or "Needs user input", "history": history}

            target_text = ""
            if action.action == "click" and action.node_id is not None:
                if 0 <= action.node_id < len(screen["elements"]):
                    target_text = screen["elements"][action.node_id].get("text", "")
            elif action.action == "type" and action.submit:
                target_text = "submit"

            if not self.guard.confirm(goal, action.action, target_text or action.text, action.needs_confirmation):
                return {"status": "cancelled by user", "history": history}

            before = screen["hash"]
            result = "unknown"
            if action.action == "open_app":
                result = await asyncio.to_thread(self.launcher.launch, action.app_name)
                if result in ("ok", "start_menu_search"):
                    await self._wait_for_window(before)
                    force_vision = True
            elif action.action == "click":
                if action.node_id is not None and action.node_id < len(screen["elements"]):
                    bounds = screen["elements"][action.node_id]["bounds"]
                    x = (bounds[0] + bounds[2]) // 2
                    y = (bounds[1] + bounds[3]) // 2
                else:
                    x, y = action.x, action.y
                if x is None or y is None:
                    result = "invalid_target"
                else:
                    result = await asyncio.to_thread(self.io.click, x, y)
            elif action.action == "type":
                editable = screen["elements"][action.node_id] if action.node_id is not None and 0 <= action.node_id < len(screen["elements"]) else {}
                if editable.get("bounds"):
                    bounds = editable["bounds"]
                    await asyncio.to_thread(self.io.click, (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
                result = await asyncio.to_thread(
                    self.io.type_text,
                    action.text,
                    action.submit,
                    editable.get("automation_id", ""),
                    editable.get("text", ""),
                )
            elif action.action == "scroll":
                result = await asyncio.to_thread(self.io.scroll, action.direction)
            elif action.action == "hotkey":
                result = await asyncio.to_thread(self.io.hotkey, action.keys or [])
            elif action.action == "wait":
                result = await asyncio.to_thread(self.io.wait)

            if action.action != "open_app":
                await asyncio.sleep(0.65)
            after = await asyncio.to_thread(self.tree.read)
            if before == after["hash"] or not after["elements"] or result not in (
                "ok", "typed_via_paste", "start_menu_search"
            ):
                force_vision = True
            limiter.observe(after["hash"])
            history.append({
                "action": action.to_dict(),
                "target": target_text,
                "result": result,
                "before": before,
                "after": after["hash"],
            })

        return {"status": "step_limit_reached", "history": history}
