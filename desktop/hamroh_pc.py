"""Hamroh — kompyuter uchun shaxsiy AI agent (Windows ilovasi)."""

import json
import os
import queue
import sys
import threading
import tkinter as tk
from tkinter import ttk

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import llm  # noqa: E402
from agent import Agent  # noqa: E402
from pc import Computer  # noqa: E402

# Milliy ranglar: lojuvard, firuza, oltin, anor, Samarqand qog'ozi
LAZURI, LAZURI_DARK, FIRUZA, OLTIN, OLTIN_LIGHT = "#12355B", "#0B2440", "#1C9AA6", "#C9A227", "#F3E3B0"
ANOR, QOGOZ, SIYOH, SIYOH_SOFT = "#B23A48", "#FBF7EE", "#1B2430", "#5B6573"
GREEN, LIME, CORAL, BG, INK = LAZURI, OLTIN_LIGHT, FIRUZA, QOGOZ, SIYOH


def star_points(cx, cy, outer, inner):
    import math
    pts = []
    for i in range(16):
        r = outer if i % 2 == 0 else inner
        a = math.pi * i / 8 - math.pi / 2
        pts += [cx + r * math.cos(a), cy + r * math.sin(a)]
    return pts
FONT = ("Segoe UI", 11)

CFG_DIR = os.path.join(os.environ.get("APPDATA", os.path.expanduser("~")), "Hamroh")
CFG_FILE = os.path.join(CFG_DIR, "config.json")


def load_cfg():
    try:
        with open(CFG_FILE, encoding="utf-8") as f:
            return json.load(f)
    except Exception:
        return {"provider": "claude", "keys": {}, "models": {}}


def save_cfg(cfg):
    os.makedirs(CFG_DIR, exist_ok=True)
    with open(CFG_FILE, "w", encoding="utf-8") as f:
        json.dump(cfg, f, ensure_ascii=False, indent=2)


class App:
    def __init__(self):
        self.cfg = load_cfg()
        self.root = tk.Tk()
        self.root.title("Hamroh")
        self.root.geometry("460x680")
        self.root.minsize(380, 480)
        self.root.configure(bg=BG)
        self.q = queue.Queue()
        self.agent = Agent(Computer(), self)
        self.status_win = None
        self.status_lbl = None
        self._build()
        self.root.after(80, self._pump)
        self.add_msg(False, "Salom! Men Hamroh — kompyuteringizdagi shaxsiy yordamchingizman. "
                            "Nima qilay? Masalan: «Telegramni ochib Akmalga salom yoz» yoki "
                            "«shu inglizcha xatga o'zbekcha javob tayyorla».")
        if not self._key():
            self.root.after(300, self.open_settings)

    # ---------- Interfeys ----------
    def _build(self):
        self.header = tk.Canvas(self.root, height=78, bg=LAZURI, highlightthickness=0)
        self.header.pack(fill="x")
        self.header.bind("<Configure>", self._draw_header)
        self.title_id = self.header.create_text(18, 30, text="Hamroh", anchor="w", fill="white",
                                                font=("Georgia", 22, "bold"))
        self.who_id = self.header.create_text(20, 58, text="", anchor="w", fill=OLTIN_LIGHT, font=("Segoe UI", 9))
        self.hdr_buttons = []
        for txt, cmd in (("Yangi", self.new_chat), ("Sozlamalar", self.open_settings)):
            b = tk.Button(self.header, text=txt, command=cmd, bg=OLTIN_LIGHT, fg=LAZURI, relief="flat",
                          activebackground=OLTIN, font=("Segoe UI", 10, "bold"), padx=10, pady=3,
                          cursor="hand2", highlightthickness=1, highlightbackground=OLTIN)
            self.hdr_buttons.append(self.header.create_window(0, 39, window=b, anchor="e"))
        self.border = tk.Canvas(self.root, height=14, bg=LAZURI_DARK, highlightthickness=0)
        self.border.pack(fill="x")
        self.border.bind("<Configure>", self._draw_border)
        self._update_who()

        body = tk.Frame(self.root, bg=BG)
        body.pack(fill="both", expand=True)
        self.chat = tk.Text(body, wrap="word", bg=BG, fg=INK, font=FONT, relief="flat",
                            padx=12, pady=12, state="disabled", cursor="arrow")
        sb = ttk.Scrollbar(body, command=self.chat.yview)
        self.chat.configure(yscrollcommand=sb.set)
        sb.pack(side="right", fill="y")
        self.chat.pack(side="left", fill="both", expand=True)
        self.chat.tag_configure("user", foreground="white", background=GREEN, lmargin1=80, lmargin2=80,
                                rmargin=8, spacing1=10, spacing3=4, justify="right")
        self.chat.tag_configure("bot", foreground=INK, background="#FFFFFF", borderwidth=1, relief="solid", lmargin1=8, lmargin2=8,
                                rmargin=60, spacing1=10, spacing3=4)
        self.chat.tag_configure("status", foreground="#5D6F68", font=("Segoe UI", 10, "italic"),
                                lmargin1=8, spacing1=6)

        tk.Frame(self.root, bg=OLTIN_LIGHT, height=1).pack(fill="x")
        bottom = tk.Frame(self.root, bg="white", padx=8, pady=10)
        bottom.pack(fill="x")
        self.entry = tk.Text(bottom, height=2, wrap="word", font=FONT, bg=QOGOZ, relief="flat", padx=10, pady=8, highlightthickness=1, highlightbackground=OLTIN_LIGHT, highlightcolor=OLTIN)
        self.entry.pack(side="left", fill="x", expand=True)
        self.entry.bind("<Return>", self._on_enter)
        self.send_btn = tk.Button(bottom, text="➤", command=self.send, bg=CORAL, fg="white",
                                  relief="flat", font=("Segoe UI", 14, "bold"), width=3, cursor="hand2")
        self.send_btn.pack(side="right", padx=(6, 0), fill="y")
        self.entry.focus_set()

    def _key(self):
        return self.cfg.get("keys", {}).get(self.cfg.get("provider", "claude"), "")

    def _update_who(self):
        p = self.cfg.get("provider", "claude")
        self.header.itemconfigure(self.who_id, text=(llm.NAMES[p] + " ulangan") if self._key() else "AI ulanmagan")

    def _draw_header(self, e=None):
        c = self.header
        c.delete("girih")
        w, h, cell = c.winfo_width(), 78, 44
        row, y = 0, 0
        while y < h + cell:
            x = 0 if row % 2 == 0 else cell / 2
            while x < w + cell:
                c.create_polygon(star_points(x, y, cell * 0.42, cell * 0.24), outline="#3D5A73",
                                 fill="", width=1, tags="girih")
                c.create_oval(x - 2, y - 2, x + 2, y + 2, fill="#2B7F8C", outline="", tags="girih")
                x += cell
            y += cell / 2
            row += 1
        c.tag_lower("girih")
        x = w - 12
        for item in self.hdr_buttons:
            c.coords(item, x, 39)
            x -= c.nametowidget(c.itemcget(item, "window")).winfo_reqwidth() + 8

    def _draw_border(self, e=None):
        c = self.border
        c.delete("all")
        w, h = c.winfo_width(), 14
        step, x, i = h * 1.6, h * 0.8, 0
        while x < w:
            c.create_polygon(star_points(x, h / 2, h * 0.42, h * 0.2), fill=OLTIN if i % 2 == 0 else FIRUZA,
                             outline="")
            x += step
            i += 1

    def add_msg(self, user, text):
        self.chat.configure(state="normal")
        self.chat.insert("end", " " + text + " \n", "user" if user else "bot")
        self.chat.configure(state="disabled")
        self.chat.see("end")

    def _set_status_line(self, text):
        self._clear_status_line()
        self.chat.configure(state="normal")
        self.chat.mark_set("status_start", "end-1c")
        self.chat.mark_gravity("status_start", "left")
        self.chat.insert("end", "⏳ " + text + "\n", "status")
        self.chat.mark_set("status_end", "end-1c")
        self.chat.configure(state="disabled")
        self.chat.see("end")

    def _clear_status_line(self):
        if "status_start" in self.chat.mark_names():
            self.chat.configure(state="normal")
            self.chat.delete("status_start", "status_end")
            self.chat.mark_unset("status_start", "status_end")
            self.chat.configure(state="disabled")

    def _on_enter(self, e):
        if e.state & 0x1:  # Shift+Enter — yangi qator
            return None
        self.send()
        return "break"

    # ---------- Vazifa ----------
    def send(self):
        if self.agent.running:
            self.agent.stop()
            return
        task = self.entry.get("1.0", "end").strip()
        if not task:
            return
        if not self._key():
            self.open_settings()
            return
        self.entry.delete("1.0", "end")
        self.add_msg(True, task)
        self._set_status_line("O'ylayapman…")
        self.send_btn.configure(text="■", bg=ANOR)
        cfg = json.loads(json.dumps(self.cfg))
        threading.Thread(target=self._work, args=(cfg, task), daemon=True).start()

    def _work(self, cfg, task):
        answer = self.agent.run(cfg, task)
        self.q.put(("done", answer))

    def new_chat(self):
        if self.agent.running:
            return
        self.agent.clear()
        self.chat.configure(state="normal")
        self.chat.delete("1.0", "end")
        self.chat.configure(state="disabled")
        self.add_msg(False, "Yangi suhbat. Nima qilay?")

    # ---------- Agent uchun (fon oqimidan chaqiriladi) ----------
    def status(self, text):
        self.q.put(("status", text))

    def hide_main(self):
        self.q.put(("hide", None))

    def show_main(self):
        self.q.put(("show", None))

    def ask(self, question, ok="Ha", no="Yo'q"):
        ev = threading.Event()
        box = {"v": False}
        self.q.put(("ask", (question, ok, no, ev, box)))
        ev.wait(180)
        return box["v"]

    def _pump(self):
        try:
            while True:
                kind, val = self.q.get_nowait()
                if kind == "status":
                    self._set_status_line(val)
                    self._show_status_win(val)
                elif kind == "done":
                    self._clear_status_line()
                    self._hide_status_win()
                    self.add_msg(False, val)
                    self.send_btn.configure(text="➤", bg=FIRUZA)
                elif kind == "hide":
                    self.root.iconify()
                elif kind == "show":
                    self.root.deiconify()
                    self.root.lift()
                    self.root.attributes("-topmost", True)
                    self.root.after(400, lambda: self.root.attributes("-topmost", False))
                elif kind == "ask":
                    self._ask_dialog(*val)
        except queue.Empty:
            pass
        self.root.after(80, self._pump)

    # ---------- Ustki kichik oyna ----------
    def _show_status_win(self, text):
        if self.status_win is None:
            w = tk.Toplevel(self.root)
            w.overrideredirect(True)
            w.attributes("-topmost", True)
            w.configure(bg=LAZURI, highlightthickness=2, highlightbackground=OLTIN)
            sw = self.root.winfo_screenwidth()
            w.geometry(f"420x64+{sw - 440}+20")
            self.status_lbl = tk.Label(w, bg=LAZURI, fg="white", font=("Segoe UI", 10),
                                       wraplength=300, justify="left", anchor="w")
            self.status_lbl.pack(side="left", fill="both", expand=True, padx=12)
            tk.Button(w, text="To'xtat", command=self.agent.stop, bg=ANOR, fg="white", relief="flat",
                      font=("Segoe UI", 10, "bold"), padx=10, cursor="hand2").pack(side="right", padx=8, pady=12)
            self.status_win = w
        self.status_lbl.configure(text="Hamroh: " + text[:140])

    def _hide_status_win(self):
        if self.status_win is not None:
            self.status_win.destroy()
            self.status_win = None

    def _ask_dialog(self, question, ok, no, ev, box):
        d = tk.Toplevel(self.root)
        d.title("Hamroh so'rayapti")
        d.attributes("-topmost", True)
        d.configure(bg="white", padx=20, pady=16, highlightthickness=2, highlightbackground=OLTIN)
        d.resizable(False, False)
        tk.Label(d, text="Hamroh so'rayapti", bg="white", fg=GREEN, font=("Segoe UI", 10, "bold")).pack(anchor="w")
        tk.Label(d, text=question, bg="white", fg=INK, font=("Segoe UI", 12), wraplength=380,
                 justify="left").pack(anchor="w", pady=(6, 14))
        row = tk.Frame(d, bg="white")
        row.pack(anchor="e")

        def finish(v):
            box["v"] = v
            d.destroy()
            ev.set()

        tk.Button(row, text=no, command=lambda: finish(False), relief="flat", bg="#EEF2EE",
                  font=FONT, padx=12).pack(side="left", padx=(0, 8))
        tk.Button(row, text=ok, command=lambda: finish(True), relief="flat", bg=GREEN, fg="white",
                  font=FONT, padx=12).pack(side="left")
        d.protocol("WM_DELETE_WINDOW", lambda: finish(False))
        d.update_idletasks()
        sw, sh = d.winfo_screenwidth(), d.winfo_screenheight()
        d.geometry(f"+{(sw - d.winfo_width()) // 2}+{(sh - d.winfo_height()) // 3}")
        d.lift()
        d.focus_force()

    # ---------- Sozlamalar ----------
    def open_settings(self):
        d = tk.Toplevel(self.root)
        d.title("Sozlamalar")
        d.configure(bg="white", padx=20, pady=16)
        d.transient(self.root)
        d.resizable(False, False)

        def label(t):
            tk.Label(d, text=t, bg="white", fg=INK, font=("Segoe UI", 10, "bold")).pack(anchor="w", pady=(12, 4))

        tk.Label(d, text="Sozlamalar", bg="white", fg=LAZURI, font=("Georgia", 18, "bold")).pack(anchor="w")
        bar = tk.Canvas(d, height=10, bg="white", highlightthickness=0, width=360)
        bar.pack(anchor="w", pady=(4, 0))
        for i in range(14):
            bar.create_polygon(star_points(8 + i * 26, 5, 5, 2.4), fill=OLTIN if i % 2 == 0 else FIRUZA, outline="")
        label("Qaysi AI bilan ishlaymiz")
        names = [llm.NAMES[p] for p in llm.PROVIDERS]
        prov_var = tk.StringVar(value=llm.NAMES[self.cfg.get("provider", "claude")])
        combo = ttk.Combobox(d, values=names, textvariable=prov_var, state="readonly", width=40, font=FONT)
        combo.pack(anchor="w")
        label("API kalit")
        key_var = tk.StringVar()
        tk.Entry(d, textvariable=key_var, show="•", width=44, font=FONT, relief="solid", bd=1).pack(anchor="w")
        help_lbl = tk.Label(d, bg="white", fg="#5D6F68", font=("Segoe UI", 9))
        help_lbl.pack(anchor="w", pady=(4, 0))
        label("Model")
        model_var = tk.StringVar()
        tk.Entry(d, textvariable=model_var, width=44, font=FONT, relief="solid", bd=1).pack(anchor="w")

        def current():
            return llm.PROVIDERS[names.index(prov_var.get())]

        def refresh(*_):
            p = current()
            key_var.set(self.cfg.get("keys", {}).get(p, ""))
            model_var.set(self.cfg.get("models", {}).get(p) or llm.DEFAULT_MODELS[p])
            help_lbl.configure(text="Kalitni olish: " + llm.KEY_HELP[p])

        combo.bind("<<ComboboxSelected>>", refresh)
        refresh()

        def save():
            p = current()
            self.cfg["provider"] = p
            self.cfg.setdefault("keys", {})[p] = key_var.get().strip()
            self.cfg.setdefault("models", {})[p] = model_var.get().strip()
            save_cfg(self.cfg)
            self._update_who()
            d.destroy()

        tk.Button(d, text="Saqlash", command=save, bg=GREEN, fg="white", relief="flat",
                  font=("Segoe UI", 11, "bold"), pady=6, cursor="hand2").pack(fill="x", pady=(18, 6))
        tk.Label(d, text="Kalit faqat shu kompyuterda saqlanadi va faqat siz tanlagan AI'ga yuboriladi.\n"
                         "Hamroh'ni darrov to'xtatish: sichqonchani ekranning chap yuqori burchagiga olib boring.",
                 bg="white", fg="#5D6F68", font=("Segoe UI", 9), justify="left").pack(anchor="w")

    def run(self):
        self.root.mainloop()


if __name__ == "__main__":
    App().run()
