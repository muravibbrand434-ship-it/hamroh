"""GitHub'da yig'ishdan oldin tekshiruv: ilova, tanishuv va server."""
import json
import os
import sys
import threading
import time
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
os.environ["APPDATA"] = os.path.join(os.getcwd(), "_testcfg")
os.makedirs(os.path.join(os.environ["APPDATA"], "Hamroh"), exist_ok=True)
with open(os.path.join(os.environ["APPDATA"], "Hamroh", "config.json"), "w", encoding="utf-8") as f:
    json.dump({"provider": "claude", "keys": {"claude": "test"}, "models": {}, "onboarded": True, "name": "Test"}, f)

import llm  # noqa: E402

llm.complete = lambda prov, key, model, system, msgs, img=None: '{"fikr":"test","amal":"tugatish","javob":"OK ' + prov + '"}'

import hamroh_pc  # noqa: E402
from pc import Computer  # noqa: E402

pc = Computer()
print("ekran:", pc.screen_size())
print("ekran o'qildi:", len(pc.read_screen()), "belgi")
print("rasm:", "bor" if pc.screenshot() else "yo'q")

# --- Server (Pro) ---
sys.argv = ["server.py", "--no-tunnel", "--no-browser"]
sys.path.insert(0, os.path.join(HERE, "..", "server"))
import server  # noqa: E402

server.cfg = lambda: {**server.DEFAULT_CFG, "key": "k", "provider": "gemini"}
threading.Thread(target=server.main, daemon=True).start()
time.sleep(2)
base = f"http://127.0.0.1:{server.PUBLIC_PORT}"
print("server:", urllib.request.urlopen(base + "/v1/ping").read().decode())

# --- Ilova: Pro rejimida suhbat ---
app = hamroh_pc.App()
app.cfg.update({"provider": "hamroh", "server": base})
import cloud  # noqa: E402

cloud.register(app.cfg)
print("token olindi:", bool(app.cfg.get("token")))
app.entry.insert("1.0", "salom")
app.root.after(300, app.send)
result = {}


def check():
    result["text"] = app.chat.get("1.0", "end")
    app.store.add_fact("Test fakt")
    app.store.add_task("Kursni ayt", "Kursni ayt", "rejalashtirilgan", time.time() + 3600, "daily")
    app.store.add_task("Akmal javob kutyapti", "Javob yoz", "sizni kutmoqda")
    for t in ("bugun", "vazifalar", "xotira", "suhbat", "bugun"):
        app.show_tab(t)
        app.root.update()
    result["tabs"] = True
    app.make_brief(auto=False)
    app.root.after(2500, after_brief)


def after_brief():
    result["brief"] = app.cfg.get("last_brief", "")
    app.onboarding()  # tanishuv oynasi chizilishini tekshirish
    app.root.after(800, app.root.destroy)


app.root.after(4000, check)
app.run()
assert "OK gemini" in result["text"], result
assert result.get("tabs"), result
assert "OK gemini" in result.get("brief", ""), result
print("vazifalar:", [(t["title"], t["status"]) for t in app.store.tasks()])
print("SELFTEST OK")
