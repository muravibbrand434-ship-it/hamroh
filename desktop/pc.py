"""Kompyuterni boshqarish: ekranni o'qish, rasmga olish, bosish, yozish, ilova ochish (Windows)."""

import base64
import io
import os
import subprocess
import sys
import time

IS_WIN = sys.platform == "win32"

if IS_WIN:
    import ctypes

    try:
        ctypes.windll.shcore.SetProcessDpiAwareness(2)  # aniq koordinatalar uchun
    except Exception:
        try:
            ctypes.windll.user32.SetProcessDPIAware()
        except Exception:
            pass
    import pyautogui
    import uiautomation as auto
    from PIL import ImageGrab

    pyautogui.FAILSAFE = True  # sichqonchani ekran burchagiga olib borsangiz — to'xtaydi
    pyautogui.PAUSE = 0.05

SHOT_WIDTH = 1280  # AI'ga yuboriladigan rasm kengligi


class Computer:
    def __init__(self):
        self.elements = []  # [(markaz_x, markaz_y, nom)]
        self.scale = 1.0     # rasm koordinatasi → ekran koordinatasi

    # ---------- Ko'rish ----------
    def screen_size(self):
        if not IS_WIN:
            return 1920, 1080
        return pyautogui.size()

    def read_screen(self, max_items=250):
        """Oldindagi oynadagi tugmalar, maydonlar va matnlar ro'yxati."""
        self.elements = []
        if not IS_WIN:
            return "(Bu kompyuter Windows emas)"
        lines = []
        try:
            win = auto.GetForegroundControl()
            top = win.GetTopLevelControl() or win
            lines.append(f"Faol oyna: \"{top.Name}\" ({top.ControlTypeName})")
            for ctrl, depth in auto.WalkControl(top, maxDepth=14):
                if len(self.elements) >= max_items:
                    lines.append("…(qisqartirildi)")
                    break
                try:
                    if ctrl.IsOffscreen:
                        continue
                    r = ctrl.BoundingRectangle
                    if r.width() <= 2 or r.height() <= 2:
                        continue
                    name = (ctrl.Name or "").replace("\n", " ").strip()[:80]
                    kind = ctrl.ControlTypeName.replace("Control", "")
                    useful = kind in ("Button", "Edit", "Document", "MenuItem", "ListItem", "TabItem",
                                      "Hyperlink", "CheckBox", "RadioButton", "ComboBox", "TreeItem",
                                      "SplitButton", "DataItem")
                    if not name and not useful:
                        continue
                    if kind in ("Pane", "Group", "Custom") and not name:
                        continue
                    cx, cy = r.xcenter(), r.ycenter()
                    idx = len(self.elements)
                    self.elements.append((cx, cy, name))
                    lines.append(f"[{idx}] {kind} \"{name}\" @({cx},{cy})")
                except Exception:
                    continue
        except Exception as e:
            lines.append(f"(oynani o'qib bo'lmadi: {e})")
        try:
            titles = [w.Name for w in auto.GetRootControl().GetChildren()
                      if w.ControlTypeName == "WindowControl" and w.Name][:15]
            lines.append("Ochiq oynalar: " + " | ".join(titles))
        except Exception:
            pass
        return "\n".join(lines)

    def screenshot(self):
        if not IS_WIN:
            return None
        try:
            img = ImageGrab.grab(all_screens=False)
            w, h = img.size
            self.scale = w / SHOT_WIDTH if w > SHOT_WIDTH else 1.0
            if self.scale != 1.0:
                img = img.resize((SHOT_WIDTH, int(h / self.scale)))
            buf = io.BytesIO()
            img.convert("RGB").save(buf, "JPEG", quality=60)
            return base64.b64encode(buf.getvalue()).decode("ascii")
        except Exception:
            return None

    # ---------- Amallar ----------
    def _point(self, a):
        """Element raqami yoki rasm koordinatasidan ekran nuqtasini topish."""
        if "id" in a and a["id"] is not None:
            i = int(a["id"])
            if 0 <= i < len(self.elements):
                return self.elements[i][0], self.elements[i][1]
            return None
        if "x" in a and "y" in a:
            return int(float(a["x"]) * self.scale), int(float(a["y"]) * self.scale)
        return None

    def click(self, a, button="left", clicks=1):
        p = self._point(a)
        if not p:
            return False
        pyautogui.click(p[0], p[1], clicks=clicks, interval=0.1, button=button)
        return True

    def type_text(self, a):
        p = self._point(a)
        if p:
            pyautogui.click(p[0], p[1])
            time.sleep(0.3)
        text = str(a.get("matn", ""))
        if a.get("tozalash", True) and p:
            pyautogui.hotkey("ctrl", "a")
        # Har qanday til (o'zbek, rus, xitoy) to'g'ri chiqishi uchun clipboard orqali
        auto.SetClipboardText(text)
        time.sleep(0.1)
        pyautogui.hotkey("ctrl", "v")
        if a.get("enter"):
            time.sleep(0.2)
            pyautogui.press("enter")
        return True

    def keys(self, combo):
        parts = [k.strip().lower() for k in str(combo).replace("+", " ").split() if k.strip()]
        if not parts:
            return False
        names = {"win": "winleft", "esc": "escape", "del": "delete", "ctl": "ctrl"}
        parts = [names.get(k, k) for k in parts]
        if len(parts) == 1:
            pyautogui.press(parts[0])
        else:
            pyautogui.hotkey(*parts)
        return True

    def scroll(self, direction, a=None):
        p = self._point(a or {})
        if p:
            pyautogui.moveTo(p[0], p[1])
        amount = 6
        if direction == "up":
            pyautogui.scroll(amount * 120)
        elif direction == "left":
            pyautogui.hscroll(-amount * 120)
        elif direction == "right":
            pyautogui.hscroll(amount * 120)
        else:
            pyautogui.scroll(-amount * 120)
        return True

    def apps(self):
        """O'rnatilgan ilovalar: {nomi: AppID} (bir marta o'qiladi)."""
        if getattr(self, "_apps", None) is None:
            self._apps = {}
            try:
                out = subprocess.run(["powershell", "-NoProfile", "-NonInteractive", "-Command",
                                      "[Console]::OutputEncoding=[Text.Encoding]::UTF8; "
                                      "Get-StartApps | ForEach-Object { $_.Name + [char]9 + $_.AppID }"],
                                     capture_output=True, timeout=20,
                                     creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)).stdout.decode("utf-8", "replace")
                for line in out.splitlines():
                    n, _, i = line.partition("\t")
                    if n.strip() and i.strip():
                        self._apps.setdefault(n.strip(), i.strip())
            except Exception:
                pass
        return self._apps

    def apps_text(self):
        names = [n for n, i in self.apps().items() if "uninstall" not in n.lower() and not i.lower().startswith("http")]
        return f"({len(names)} ta) " + ", ".join(names)[:3000]

    def find_app(self, name):
        key = "".join(ch for ch in name.lower() if ch.isalnum())
        if len(key) < 3:
            return None
        norm = {"".join(ch for ch in n.lower() if ch.isalnum()): i for n, i in self.apps().items()}
        if key in norm:
            return norm[key]
        near = sorted((n for n in norm if n.startswith(key)), key=len)
        return norm[near[0]] if near else None

    def _links(self):
        """Start menyudagi yorliqlar: [(vaqti, nomi, yo'li)], eng yangisi birinchi."""
        out = []
        for base in (os.environ.get("APPDATA", ""), os.environ.get("PROGRAMDATA", "")):
            for d, _, files in os.walk(os.path.join(base, "Microsoft", "Windows", "Start Menu")):
                for f in files:
                    if f.lower().endswith(".lnk"):
                        p = os.path.join(d, f)
                        try:
                            out.append((os.stat(p).st_birthtime, f[:-4], p))
                        except Exception:
                            pass
        return sorted(out, reverse=True)

    def recent_text(self):
        bad = ("uninstall", "kaldır", "деинстал", "help", "manual")
        names = dict.fromkeys(n for _, n, _ in self._links() if not any(b in n.lower() for b in bad))
        return ", ".join(list(names)[:10])

    def shortcuts(self, names, desktop=None):
        """Ilovalarni ish stoliga chiqaradi. 8 tadan ko'p bo'lsa — «Ilovalar» papkasiga. Bor yorliqqa tegmaydi."""
        import shutil
        if desktop is None:
            import winreg
            with winreg.OpenKey(winreg.HKEY_CURRENT_USER,
                                r"Software\Microsoft\Windows\CurrentVersion\Explorer\User Shell Folders") as k:
                desktop = os.path.expandvars(winreg.QueryValueEx(k, "Desktop")[0])
        folder = os.path.join(desktop, "Ilovalar") if len(names) > 8 else desktop
        os.makedirs(folder, exist_ok=True)
        clean = lambda s: "".join(ch for ch in s.lower() if ch.isalnum())
        links = {}
        for _, n, p in self._links():
            links.setdefault(clean(n), p)
        done, was, miss = [], [], []
        for name in names:
            safe = "".join("_" if ch in '<>:"/\\|?*' else ch for ch in name).strip()
            dst = os.path.join(folder, safe + ".lnk")
            app = self.find_app(name)
            src = links.get(clean(name))
            if os.path.exists(dst):
                was.append(name)
                continue
            try:
                if src:
                    shutil.copyfile(src, dst)
                elif app:
                    q = lambda s: s.replace("'", "''")
                    subprocess.run(["powershell", "-NoProfile", "-NonInteractive", "-Command",
                                    f"$l=(New-Object -ComObject WScript.Shell).CreateShortcut('{q(dst)}');"
                                    f"$l.TargetPath='explorer.exe';$l.Arguments='shell:AppsFolder\\{q(app)}';$l.Save()"],
                                   timeout=20, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
            except Exception:
                pass
            (done if os.path.exists(dst) else miss).append(name)
        where = "ish stolidagi «Ilovalar» papkasiga" if folder != desktop else "ish stoliga"
        out = []
        if done:
            out.append(f"{len(done)} ta ilovani {where} chiqardim." if len(done) > 3 else f"{', '.join(done)} — {where} chiqardim.")
        if was:
            out.append(f"Oldindan bor edi: {', '.join(was[:8])}.")
        if miss:
            out.append(f"Topilmadi: {', '.join(miss[:8])}.")
        return " ".join(out)

    def open_app(self, name):
        """Faqat o'rnatilgan ilovani ochadi (sayt emas)."""
        app = self.find_app(str(name))
        if not app:
            return False
        os.startfile("shell:AppsFolder\\" + app)
        return True

    def open(self, target, prefer_app=False):
        """Sayt, papka, fayl yoki ilovani ochish. Topilmasa — Start menyusidan qidiradi."""
        target = str(target).strip()
        if not target:
            return False
        if prefer_app and target.startswith(("http://", "https://")):
            host = target.split("/")[2].lower().removeprefix("www.")
            if self.open_app(host) or self.open_app(host.split(".")[0]):
                return True
        if target.startswith(("http://", "https://")) or os.path.exists(os.path.expandvars(target)):
            os.startfile(os.path.expandvars(target))
            return True
        if self.open_app(target):
            return True
        # Start menyusi orqali: Win, nomini yozish, Enter
        pyautogui.press("winleft")
        time.sleep(0.8)
        auto.SetClipboardText(target)
        pyautogui.hotkey("ctrl", "v")
        time.sleep(1.2)
        pyautogui.press("enter")
        return True


def open_settings_folder(path):
    if IS_WIN:
        os.startfile(path)
    else:
        subprocess.Popen(["xdg-open", path])
