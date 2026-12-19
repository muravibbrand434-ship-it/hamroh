"""Hamroh javoblarini kompyuter karnayidan ovoz bilan aytish.

Avval Hamroh ovozi (serverdagi Sardor/Madina) sinab ko'riladi; u bo'lmasa — Windows'ning o'z ovozi.
"""

import base64
import os
import subprocess
import sys
import threading
import time

import cloud

_seq = 0
_cloud_off = 0.0
_proc = None
_lock = threading.Lock()


def _clean(text):
    out = []
    for line in str(text).splitlines():
        line = line.strip()
        if line and not line.startswith(("⚠", "http")):
            out.append(line)
    return " ".join(out).replace("✓", "").replace("⏰", "").strip()[:700]


def stop():
    """Hozir aytilayotgan gapni to'xtatadi."""
    global _seq, _proc
    with _lock:
        _seq += 1
        p, _proc = _proc, None
    if p and p.poll() is None:
        try:
            p.kill()
        except Exception:
            pass
    if sys.platform == "win32":
        try:
            import winsound
            winsound.PlaySound(None, winsound.SND_PURGE)
        except Exception:
            pass


def say(cfg, text):
    """Matnni orqa fonda ovoz chiqarib aytadi (ilova qotib qolmaydi)."""
    text = _clean(text)
    if not text or not cfg.get("speak", True) or os.environ.get("HAMROH_NO_VOICE"):
        return
    stop()
    with _lock:
        my = _seq
    threading.Thread(target=_run, args=(dict(cfg), text, my), daemon=True).start()


def _run(cfg, text, my):
    global _cloud_off
    wav = None
    if cfg.get("token") and cfg.get("lang", "uz") == "uz" and time.time() - _cloud_off > 600:
        try:
            wav = cloud.tts(cfg, text)
        except Exception:
            _cloud_off = time.time()
    if my != _seq:
        return
    if wav and sys.platform == "win32":
        try:
            import winsound
            winsound.PlaySound(wav, winsound.SND_MEMORY | winsound.SND_NODEFAULT)
            return
        except Exception:
            pass
    _local(text, my)


def _local(text, my):
    """Windows'ning o'z ovozi (o'zbekchani yaxshi o'qimaydi, lekin ovoz chiqadi)."""
    global _proc
    if sys.platform != "win32":
        return
    try:
        ps = ("Add-Type -AssemblyName System.Speech; "
              "$s = New-Object System.Speech.Synthesis.SpeechSynthesizer; "
              "[Console]::InputEncoding = [Text.Encoding]::UTF8; "
              "$s.Speak([Console]::In.ReadToEnd())")
        p = subprocess.Popen(["powershell", "-NoProfile", "-NonInteractive", "-Command", ps],
                             stdin=subprocess.PIPE, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                             creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
        with _lock:
            if my != _seq:
                p.kill()
                return
            _proc = p
        p.stdin.write(text.encode("utf-8"))
        p.stdin.close()
    except Exception:
        pass


def decode(b64):
    return base64.b64decode(b64) if b64 else None
