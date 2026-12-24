import argparse
import asyncio
import json
import threading
from pathlib import Path

import keyboard

from core.agent_loop import AgentLoop
from settings import open_settings
from voice.edge_voice import NeuralVoice


def load_config(path: str) -> dict:
    config_path = Path(path)
    if not config_path.exists():
        raise SystemExit("config.json missing. Copy config.example.json to config.json and set your API key.")
    return json.loads(config_path.read_text(encoding="utf-8"))


async def run_goal(goal: str, config: dict, abort: asyncio.Event, voice: NeuralVoice):
    voice.stop()
    result = await AgentLoop(config, abort).run(goal)
    print(json.dumps(result, ensure_ascii=False, indent=2))
    if config.get("voice_enabled", True) and not abort.is_set():
        await voice.speak(str(result.get("status", "")))


def main():
    parser = argparse.ArgumentParser(description="SkyDive Windows task agent")
    parser.add_argument("goal", nargs="?", help="Task to perform")
    parser.add_argument("--config", default="config.json")
    parser.add_argument("--settings", action="store_true", help="Open the settings window")
    args = parser.parse_args()
    if args.settings:
        open_settings(args.config)
        return

    config = load_config(args.config)
    voice = NeuralVoice(
        enabled=bool(config.get("voice_enabled", True)),
        rate=str(config.get("voice_rate", "+0%")),
        volume=str(config.get("voice_volume", "+0%")),
    )
    loop = asyncio.new_event_loop()
    abort = asyncio.Event()
    loop_thread = threading.Thread(target=loop.run_forever, daemon=True)
    loop_thread.start()

    def stop_current():
        voice.stop()
        loop.call_soon_threadsafe(abort.set)

    keyboard.add_hotkey("esc", stop_current)

    def execute(goal: str):
        voice.stop()
        loop.call_soon_threadsafe(abort.clear)
        future = asyncio.run_coroutine_threadsafe(run_goal(goal, config, abort, voice), loop)
        try:
            future.result()
        except KeyboardInterrupt:
            stop_current()
        except Exception as error:
            print(f"SkyDive error: {error}")

    try:
        if args.goal:
            execute(args.goal)
            return
        print("SkyDive for Windows ready. Ctrl+Space to enter a task; Esc stops the current task or voice.")
        while True:
            keyboard.wait("ctrl+space")
            voice.stop()
            goal = input("SkyDive goal> ").strip()
            if goal:
                execute(goal)
    except KeyboardInterrupt:
        stop_current()
    finally:
        voice.shutdown()
        loop.call_soon_threadsafe(loop.stop)
        loop_thread.join(timeout=2)
        loop.close()


if __name__ == "__main__":
    main()
