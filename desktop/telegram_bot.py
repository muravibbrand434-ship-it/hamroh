"""Shaxsiy Telegram bot: foydalanuvchi @BotFather'dan olgan tokenni qo'yadi — qolgani tayyor.

Bot faqat egasiga javob beradi (egasi /start KOD yuborib ulanadi).
"""

import json
import random
import threading
import time
import urllib.error
import urllib.parse
import urllib.request

API = "https://api.telegram.org"


class TgError(Exception):
    pass


def _req(token, method, params=None, timeout=60):
    url = f"{API}/bot{token}/{method}"
    data = urllib.parse.urlencode(params or {}).encode() if params is not None else None
    try:
        with urllib.request.urlopen(urllib.request.Request(url, data=data), timeout=timeout) as r:
            res = json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        try:
            res = json.loads(e.read().decode("utf-8"))
        except Exception:
            raise TgError(f"Telegram xatosi ({e.code})")
    except urllib.error.URLError as e:
        raise TgError(f"Telegram'ga ulanib bo'lmadi: {e.reason}")
    if not res.get("ok"):
        raise TgError(res.get("description", "Telegram xatosi"))
    return res["result"]


def check_token(token):
    """Token to'g'rimi — bot nomini qaytaradi."""
    me = _req(token.strip(), "getMe", timeout=20)
    return me.get("username", "")


def new_code():
    return f"{random.randint(0, 999999):06d}"


HELP = ("Men Hamroh — sizning shaxsiy yordamchingizman.\n"
        "Istalgan buyruqni yozing yoki ovozli xabar yuboring.\n\n"
        "/xulosa — kun xulosasi\n/ekran — kompyuter ekranini tushuntirish\n/daftar — savdo va qarzlar\n/vazifalar — ochiq vazifalar\n/yordam — shu yordam")


class Bot:
    """app — quyidagilarni beradi: cfg (dict), save_cfg(), run_task(text, reply_fn), brief_text(reply_fn),
    store (ledger_text, tasks_text), transcribe(bytes)->str."""

    def __init__(self, app):
        self.app = app
        self.thread = None
        self.stop_flag = False
        self.status = "o'chiq"

    def start(self):
        if self.thread and self.thread.is_alive():
            return
        self.stop_flag = False
        self.thread = threading.Thread(target=self._loop, daemon=True)
        self.thread.start()

    def stop(self):
        self.stop_flag = True

    def send(self, chat_id, text):
        token = self.app.cfg.get("tg_token", "")
        for i in range(0, max(1, len(text)), 3900):  # Telegram 4096 belgi cheklovi
            try:
                _req(token, "sendMessage", {"chat_id": chat_id, "text": text[i:i + 3900] or "…"}, timeout=30)
            except Exception:
                pass

    def _loop(self):
        offset = 0
        while not self.stop_flag:
            token = self.app.cfg.get("tg_token", "")
            if not token:
                self.status = "token kiritilmagan"
                time.sleep(5)
                continue
            try:
                updates = _req(token, "getUpdates", {"timeout": 50, "offset": offset}, timeout=65)
                self.status = "ishlayapti ✓" if self.app.cfg.get("tg_owner") else "egasini kutyapti (/start KOD)"
                for u in updates:
                    offset = u["update_id"] + 1
                    msg = u.get("message") or {}
                    if msg:
                        try:
                            self._handle(msg)
                        except Exception as e:  # noqa: BLE001
                            self.send(msg["chat"]["id"], f"⚠ Xato: {e}")
            except TgError as e:
                self.status = f"xato: {e}"
                time.sleep(10)
            except Exception as e:  # noqa: BLE001
                self.status = f"xato: {e}"
                time.sleep(10)

    def _handle(self, msg):
        cfg = self.app.cfg
        chat = msg["chat"]["id"]
        text = (msg.get("text") or "").strip()
        owner = cfg.get("tg_owner")

        if not owner or str(chat) != str(owner):
            code = cfg.get("tg_code", "")
            if text.startswith("/start") and code and text.split()[-1] == code:
                cfg["tg_owner"] = chat
                cfg["tg_code"] = ""
                self.app.save_cfg()
                self.send(chat, "✓ Ulandik! Endi bu bot faqat sizga xizmat qiladi.\n\n" + HELP)
            elif not owner:
                self.send(chat, "Bu shaxsiy Hamroh boti. Ulash uchun Hamroh ilovasidagi kodni yuboring: /start 123456")
            return  # begonalarga javob bermaymiz

        if "voice" in msg or "audio" in msg:
            f = msg.get("voice") or msg.get("audio")
            info = _req(cfg["tg_token"], "getFile", {"file_id": f["file_id"]}, timeout=30)
            url = f"{API}/file/bot{cfg['tg_token']}/{info['file_path']}"
            with urllib.request.urlopen(url, timeout=60) as r:
                data = r.read()
            self.send(chat, "🎙 Tinglayapman…")
            self.send(chat, self.app.transcribe(data, f.get("mime_type", "audio/ogg")))
            return

        if not text:
            self.send(chat, "Hozircha matn va ovozli xabarlarni tushunaman.")
            return
        low = text.lower()
        if low in ("/start", "/yordam", "/help"):
            self.send(chat, HELP)
        elif low == "/daftar":
            self.send(chat, self.app.store.ledger_text())
        elif low == "/ekran":
            self.send(chat, "👀 Kompyuter ekraniga qarayapman…")
            try:
                self.send(chat, self.app.explain_screen("Ekranda nima bor va nima qilish kerak?"))
            except Exception as e:  # noqa: BLE001
                self.send(chat, f"⚠ {e}")
        elif low == "/vazifalar":
            self.send(chat, self.app.store.tasks_text())
        elif low == "/xulosa":
            self.send(chat, "☀ Tayyorlayapman…")
            self.app.brief_text(lambda t: self.send(chat, t))
        else:
            self.send(chat, "⏳ Bajaryapman…")
            self.app.run_task(text, lambda ans: self.send(chat, ans))
