"""GitHub'da yig'ishdan oldin tekshiruv: ilova oynasi ochilib, yopilishi kerak."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
os.environ["APPDATA"] = os.path.join(os.getcwd(), "_testcfg")

import llm  # noqa: E402
import hamroh_pc  # noqa: E402
from pc import Computer  # noqa: E402

pc = Computer()
print("ekran:", pc.screen_size())
txt = pc.read_screen()
print("ekran o'qildi:", len(txt), "belgi")
print("rasm:", "bor" if pc.screenshot() else "yo'q")

answers = iter(['{"fikr":"test","amal":"tugatish","javob":"OK"}'])
llm.complete = lambda *a, **k: next(answers)
app = hamroh_pc.App()
app.cfg = {"provider": "claude", "keys": {"claude": "test"}, "models": {}}
app.entry.insert("1.0", "salom")
app.root.after(300, app.send)
result = {}


def check():
    result["text"] = app.chat.get("1.0", "end")
    app.root.destroy()


app.root.after(3000, check)
app.run()
assert "OK" in result["text"], result
print("SELFTEST OK")
