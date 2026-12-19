"""Doimiy xotira (kompyuterda): faktlar, vazifalar, suhbatlar tarixi."""

import json
import os
import random
import re
import threading
import time
from datetime import datetime, timedelta

ACTIVE, WAITING, SCHEDULED, DONE, FAILED = "bajarilmoqda", "sizni kutmoqda", "rejalashtirilgan", "bajarildi", "bajarilmadi"

_lock = threading.RLock()


class Store:
    def __init__(self, folder):
        self.folder = folder
        os.makedirs(folder, exist_ok=True)

    def _path(self, name):
        return os.path.join(self.folder, name + ".json")

    def _load(self, name):
        with _lock:
            try:
                with open(self._path(name), encoding="utf-8") as f:
                    return json.load(f)
            except Exception:
                return []

    def _save(self, name, data):
        with _lock:
            tmp = self._path(name) + ".tmp"
            with open(tmp, "w", encoding="utf-8") as f:
                json.dump(data, f, ensure_ascii=False)
            os.replace(tmp, self._path(name))

    @staticmethod
    def _id():
        return f"{int(time.time() * 1000):x}{random.randint(100, 999)}"

    # ----- faktlar -----
    def facts(self):
        return self._load("facts")

    def add_fact(self, text):
        text = str(text).strip()[:300]
        if not text:
            return
        with _lock:
            facts = self.facts()
            if any(f["text"].lower() == text.lower() for f in facts):
                return
            facts.append({"id": self._id(), "text": text, "time": time.time()})
            self._save("facts", facts[-200:])

    def remove_fact(self, fid):
        with _lock:
            self._save("facts", [f for f in self.facts() if f["id"] != fid])

    def facts_text(self):
        return "\n".join("- " + f["text"] for f in self.facts()[-60:]) or "(hali hech narsa yo'q)"

    # ----- vazifalar -----
    def tasks(self):
        return self._load("tasks")

    def task(self, tid):
        return next((t for t in self.tasks() if t["id"] == tid), None)

    def add_task(self, title, prompt, status, next_at=0, repeat=""):
        t = {"id": self._id(), "title": str(title)[:140], "prompt": str(prompt)[:2000], "status": status,
             "created": time.time(), "next_at": next_at, "repeat": repeat, "result": ""}
        with _lock:
            tasks = self.tasks() + [t]
            done = [x for x in tasks if x["status"] in (DONE, FAILED)]
            drop = {x["id"] for x in done[:-80]}
            self._save("tasks", [x for x in tasks if x["id"] not in drop])
        return t

    def update_task(self, tid, **kw):
        with _lock:
            tasks = self.tasks()
            for t in tasks:
                if t["id"] == tid:
                    t.update({k: v for k, v in kw.items() if v is not None})
            self._save("tasks", tasks)

    def remove_task(self, tid):
        with _lock:
            self._save("tasks", [t for t in self.tasks() if t["id"] != tid])

    def tasks_text(self):
        open_ = [t for t in self.tasks() if t["status"] not in (DONE, FAILED)]
        if not open_:
            return "(ochiq vazifa yo'q)"
        out = []
        for t in open_[-30:]:
            when = ""
            if t.get("next_at"):
                when = " — " + fmt(t["next_at"]) + (" (har kuni)" if t.get("repeat") == "daily" else "")
            out.append(f"- [{t['status']}] {t['title']}{when}")
        return "\n".join(out)

    # ----- suhbat -----
    def chat(self):
        return self._load("chat")

    def add_chat(self, user, text):
        with _lock:
            c = self.chat()
            c.append({"u": bool(user), "t": str(text)[:4000], "time": time.time()})
            self._save("chat", c[-1000:])

    def search_chat(self, query):
        words = [w for w in str(query).lower().split() if len(w) >= 3]
        if not words:
            return "(qidiruv so'zi juda qisqa)"
        lines = self.chat()
        hits = [(i, l) for i, l in enumerate(lines) if any(w in l["t"].lower() for w in words)][-8:]
        if not hits:
            return "(hech narsa topilmadi)"
        out = []
        for i, l in hits:
            s = f"{fmt(l['time'])} {'Foydalanuvchi' if l['u'] else 'Hamroh'}: {l['t'][:300]}"
            if l["u"] and i + 1 < len(lines) and not lines[i + 1]["u"]:
                s += "\n   → Hamroh: " + lines[i + 1]["t"][:200]
            out.append(s)
        return "\n".join(out)


def fmt(ts, pattern="%d.%m %H:%M"):
    return datetime.fromtimestamp(ts).strftime(pattern)


def parse_time(s):
    """'08:30' (bugun/ertaga) yoki '2026-12-20 08:30' → timestamp; noto'g'ri bo'lsa None."""
    s = str(s).strip()
    now = datetime.now()
    try:
        if re.fullmatch(r"\d{1,2}:\d{2}", s):
            h, m = map(int, s.split(":"))
            t = now.replace(hour=h, minute=m, second=0, microsecond=0)
            if t <= now + timedelta(seconds=30):
                t += timedelta(days=1)
            return t.timestamp()
        t = datetime.strptime(s, "%Y-%m-%d %H:%M")
        return t.timestamp() if t > now else None
    except Exception:
        return None
