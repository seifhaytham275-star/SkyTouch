import base64, io
from PIL import Image
import mss

class ScreenCapture:
    def capture(self, max_width: int = 1280, quality: int = 65) -> tuple[str, str]:
        with mss.mss() as source:
            shot = source.grab(source.monitors[1])
            image = Image.frombytes("RGB", shot.size, shot.rgb)
        if image.width > max_width:
            height = round(image.height * max_width / image.width)
            image = image.resize((max_width, height), Image.Resampling.LANCZOS)
        buffer = io.BytesIO()
        image.save(buffer, format="JPEG", quality=quality, optimize=True)
        data = buffer.getvalue()
        import hashlib
        return base64.b64encode(data).decode("ascii"), hashlib.sha256(data).hexdigest()
