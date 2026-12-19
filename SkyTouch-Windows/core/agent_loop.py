import asyncio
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
        self.config=config; self.abort=abort_event
        self.tree=UiTreeReader(); self.capture=ScreenCapture(); self.io=InputExecutor()
        self.launcher=AppLauncher(config.get("allowlisted_apps", []))
        self.llm=LlmClient(config); self.prompt=PromptBuilder(); self.guard=SafetyGuard()
    async def run(self, goal: str):
        history=[]; limiter=RateLimiter(self.config.get("max_steps",20)); force_vision=False
        local=route(goal)
        if local:
            if local.action=="open_app":
                result=self.launcher.launch(local.value)
            elif local.action=="scroll": result=self.io.scroll(local.value)
            else: result=self.io.hotkey(local.value.split("+"))
            return {"status":result,"history":[{"local":local.action,"result":result}]}
        while limiter.tick():
            if self.abort.is_set(): return {"status":"aborted","history":history}
            screen=self.tree.read()
            image=None
            if force_vision or len(screen["elements"]) < 3 or limiter.stuck:
                image, _ = self.capture.capture()
                force_vision=False
            action=AgentAction.from_dict(await self.llm.complete(self.prompt.build(goal,screen,history,image),image))
            if action.action=="need_screenshot":
                image,_=self.capture.capture(); force_vision=True
                history.append({"action":"need_screenshot","result":"screenshot_attached"})
                continue
            if action.action=="done":
                return {"status":action.message or "completed","history":history}
            if action.action=="ask_user":
                return {"status":action.message or "Needs user input","history":history}
            if not self.guard.confirm(goal,action.action,action.text):
                return {"status":"cancelled by user","history":history}
            before=screen["hash"]
            result="unknown"
            if action.action=="open_app": result=self.launcher.launch(action.app_name)
            elif action.action=="click":
                if action.node_id is not None and action.node_id < len(screen["elements"]):
                    b=screen["elements"][action.node_id]["bounds"]; x=(b[0]+b[2])//2; y=(b[1]+b[3])//2
                else: x,y=action.x,action.y
                if x is None or y is None: result="invalid_target"
                else: result=self.io.click(x,y)
            elif action.action=="type": result=self.io.type_text(action.text,action.submit)
            elif action.action=="scroll": result=self.io.scroll(action.direction)
            elif action.action=="hotkey": result=self.io.hotkey(action.keys or [])
            elif action.action=="wait": result=self.io.wait()
            await asyncio.sleep(0.8)
            after=self.tree.read()
            if before==after["hash"] or result not in ("ok","typed_via_paste","start_menu_search"):
                force_vision=True
            limiter.observe(after["hash"])
            history.append({"action":action.to_dict(),"result":result,"before":before,"after":after["hash"]})
        return {"status":"step_limit_reached","history":history}
