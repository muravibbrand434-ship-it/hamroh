"""Mikrofondan gapni yozib olish: gap boshlanishi va tugashini o'zi sezadi."""

import array
import io
import math
import queue
import time
import wave
from collections import deque

RATE, BLOCK = 16000, 800  # 50 ms


def level(b):
    a = array.array("h", b)
    return math.sqrt(sum(x * x for x in a) / len(a)) if a else 0.0


def to_wav(pcm):
    b = io.BytesIO()
    with wave.open(b, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(pcm)
    return b.getvalue()


class Detector:
    """Bloklarni qabul qiladi. feed() gap tugaganda True qaytaradi."""

    def __init__(self, silence_s=1.4, max_s=60):
        self.need = int(silence_s * RATE / BLOCK)
        self.max = int(max_s * RATE / BLOCK)
        self.levels = deque(maxlen=60)
        self.pre = deque(maxlen=12)
        self.frames, self.loud, self.quiet = [], 0, 0
        self.started = False

    def feed(self, b):
        lv = level(b)
        self.levels.append(lv)
        noise = min(500.0, sorted(self.levels)[len(self.levels) // 10])
        speech = lv > max(120.0, noise * 3)
        if not self.started:
            self.pre.append(b)
            self.loud = self.loud + 1 if speech else 0
            if self.loud >= 3:
                self.started, self.frames = True, list(self.pre)
            return False
        self.frames.append(b)
        self.quiet = 0 if speech else self.quiet + 1
        return self.quiet >= self.need or len(self.frames) >= self.max

    def wav(self):
        return to_wav(b"".join(self.frames)) if self.started else None


def record(stop, on_start=None, wait_s=8):
    """Gapni WAV qilib qaytaradi; hech kim gapirmasa — None. stop — Event (qo'lda tugatish)."""
    import sounddevice as sd
    q, d, t0, told = queue.Queue(), Detector(), time.time(), False
    with sd.RawInputStream(samplerate=RATE, blocksize=BLOCK, channels=1, dtype="int16",
                           callback=lambda data, n, t, s: q.put(bytes(data))):
        while not stop.is_set():
            try:
                b = q.get(timeout=0.3)
            except queue.Empty:
                b = None
            if b and d.feed(b):
                break
            if d.started and not told:
                told = True
                if on_start:
                    on_start()
            if not d.started and time.time() - t0 > wait_s:
                return None
    return d.wav()
