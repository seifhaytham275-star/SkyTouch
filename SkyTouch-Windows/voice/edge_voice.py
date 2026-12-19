import asyncio
import re
import tempfile
from pathlib import Path

import edge_tts
import pygame


ARABIC_VOICE = "ar-EG-SalmaNeural"
ENGLISH_VOICE = "en-US-AriaNeural"


class NeuralVoice:
    def __init__(self, enabled: bool = True, rate: str = "+0%", volume: str = "+0%"):
        self.enabled = enabled
        self.rate = rate
        self.volume = volume
        self._path: Path | None = None
        self._initialised = False

    @staticmethod
    def _voice_for(text: str) -> str:
        return ARABIC_VOICE if re.search(r"[\u0600-\u06FF]", text) else ENGLISH_VOICE

    def stop(self) -> None:
        if self._initialised:
            try:
                pygame.mixer.music.stop()
            except pygame.error:
                pass
        if self._path:
            try:
                self._path.unlink(missing_ok=True)
            except OSError:
                pass
            self._path = None

    async def speak(self, text: str) -> None:
        if not self.enabled or not text.strip():
            return
        self.stop()
        handle = tempfile.NamedTemporaryFile(prefix="skytouch_voice_", suffix=".mp3", delete=False)
        self._path = Path(handle.name)
        handle.close()
        try:
            communicate = edge_tts.Communicate(
                text=text[:1800],
                voice=self._voice_for(text),
                rate=self.rate,
                volume=self.volume,
            )
            await communicate.save(str(self._path))
            if not self.enabled:
                return
            if not self._initialised:
                pygame.mixer.init()
                self._initialised = True
            pygame.mixer.music.load(str(self._path))
            pygame.mixer.music.play()
            while pygame.mixer.music.get_busy():
                await asyncio.sleep(0.05)
        finally:
            if self._path:
                try:
                    self._path.unlink(missing_ok=True)
                except OSError:
                    pass
                self._path = None

    def shutdown(self) -> None:
        self.stop()
        if self._initialised:
            pygame.mixer.quit()
            self._initialised = False
