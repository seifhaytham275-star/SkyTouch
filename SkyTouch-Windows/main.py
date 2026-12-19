import argparse, asyncio, json, threading
from pathlib import Path
import keyboard
from core.agent_loop import AgentLoop

def load_config(path: str) -> dict:
    p=Path(path)
    if not p.exists(): raise SystemExit("config.json missing. Copy config.example.json to config.json and set your API key.")
    return json.loads(p.read_text(encoding="utf-8"))

async def run_goal(goal: str, config: dict, abort: asyncio.Event):
    result=await AgentLoop(config,abort).run(goal)
    print(json.dumps(result,ensure_ascii=False,indent=2))

def main():
    parser=argparse.ArgumentParser(description="SkyTouch Windows task agent")
    parser.add_argument("goal",nargs="?",help="Task to perform")
    parser.add_argument("--config",default="config.json")
    args=parser.parse_args(); config=load_config(args.config)
    abort=asyncio.Event()
    keyboard.add_hotkey("esc",lambda: abort.set())
    if args.goal:
        asyncio.run(run_goal(args.goal,config,abort))
        return
    print("SkyTouch-Windows ready. Ctrl+Space to enter a task; Esc aborts.")
    while True:
        keyboard.wait("ctrl+space")
        goal=input("SkyTouch goal> ").strip()
        if goal: asyncio.run(run_goal(goal,config,abort))

if __name__=="__main__": main()
