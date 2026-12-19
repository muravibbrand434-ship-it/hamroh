"""Hamroh Server — Pro tarif uchun (sizning kompyuteringizda ishlaydi).

- Foydalanuvchi ilovani ochadi → server unga 3 kunlik bepul sinov beradi.
- Siz to'lov olgach, admin sahifada faollashtirish kodi yaratasiz (masalan 30 kun) va mijozga berasiz.
- Ilovalar AI'ga sizning kalitingiz orqali, server orqali murojaat qiladi. Mijoz hech qanday kalit kiritmaydi.

Ishga tushirish: python server.py   (yoki Hamroh-Server.exe)
Admin sahifa: http://127.0.0.1:8788  (faqat shu kompyuterdan ochiladi)
"""

import html
import json
import os
import re
import secrets
import shutil
import sqlite3
import subprocess
import sys
import threading
import time
import webbrowser
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

BASE = os.path.dirname(os.path.abspath(sys.executable if getattr(sys, "frozen", False) else __file__))
sys.path.insert(0, os.path.join(BASE, "..", "desktop"))
sys.path.insert(0, BASE)
import llm  # noqa: E402

DATA = os.path.join(BASE, "hamroh_data")
os.makedirs(DATA, exist_ok=True)
DB_FILE = os.path.join(DATA, "hamroh.db")
CFG_FILE = os.path.join(DATA, "server_config.json")

PUBLIC_PORT = int(os.environ.get("HAMROH_PORT", "8787"))
ADMIN_PORT = int(os.environ.get("HAMROH_ADMIN_PORT", "8788"))
MAX_BODY = 8_000_000  # ~8 MB (ekran rasmi yoki ovozli xabar bilan)
REF_BONUS_DAYS = 7
KINDS = {"shaxsiy": 1, "oila": 5, "biznes": 10}  # kod nechta qurilmada ishlaydi

DEFAULT_CFG = {
    "provider": "claude",
    "key": "",
    "model": "",
    "trial_days": 3,
    "daily_limit": 300,      # bir foydalanuvchiga kuniga AI so'rovlari
    "price_text": "Oyiga 49 000 so'm",
    "contact": "Telegram: @hamroh_admin",
    # Hamroh ovozi: Microsoft Azure Speech (rasmiy). Kalit bo'lmasa, ilovalar qurilmaning o'z ovozida gapiradi.
    "tts_key": "",
    "tts_region": "westeurope",
    "tts_voice": "uz-UZ-SardorNeural",
}

TTS_VOICES = {"uz-UZ-SardorNeural": "Sardor (erkak)", "uz-UZ-MadinaNeural": "Madina (ayol)"}
TTS_CACHE = {}


def edge_tts_audio(voice, text, wav):
    """Azure kaliti bo'lmaganda: bepul Edge ovozi (norasmiy; o'zimiz ishlatish uchun)."""
    import asyncio
    import io
    import wave
    import edge_tts

    async def yig():
        return b"".join([p["data"] async for p in edge_tts.Communicate(text, voice).stream() if p["type"] == "audio"])
    mp3 = asyncio.run(asyncio.wait_for(yig(), 30))
    if not wav or not mp3:
        return mp3
    pcm = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", "pipe:0", "-f", "s16le", "-ac", "1", "-ar", "24000", "pipe:1"],
                         input=mp3, capture_output=True, check=True, timeout=30,
                         creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)).stdout
    b = io.BytesIO()
    with wave.open(b, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(24000)
        w.writeframes(pcm)
    return b.getvalue()


def tts(c, text, wav=False):
    """Matnni Hamroh ovozida (mp3) qaytaradi."""
    import urllib.request, urllib.error
    from xml.sax.saxutils import escape
    voice = c["tts_voice"] if c.get("tts_voice") in TTS_VOICES else "uz-UZ-SardorNeural"
    text = " ".join(text.split())[:700]
    ck = (voice, text, wav)
    if ck in TTS_CACHE:
        return TTS_CACHE[ck]
    region = "".join(ch for ch in str(c.get("tts_region", "")).lower() if ch.isalnum()) or "westeurope"
    ssml = (f"<speak version='1.0' xml:lang='uz-UZ'><voice name='{voice}'>{escape(text)}</voice></speak>").encode("utf-8")
    req = urllib.request.Request(
        f"https://{region}.tts.speech.microsoft.com/cognitiveservices/v1", data=ssml, method="POST",
        headers={"Ocp-Apim-Subscription-Key": c["tts_key"], "Content-Type": "application/ssml+xml",
                 "X-Microsoft-OutputFormat": "riff-24khz-16bit-mono-pcm" if wav else "audio-24khz-48kbitrate-mono-mp3", "User-Agent": "hamroh-server"})
    try:
        if not c.get("tts_key"):
            audio = edge_tts_audio(voice, text, wav)
        else:
            with urllib.request.urlopen(req, timeout=30) as r:
                audio = r.read()
    except urllib.error.HTTPError as e:
        raise llm.LlmError("Ovoz kaliti noto'g'ri yoki hudud mos emas." if e.code in (401, 403) else f"Ovoz xizmati xatosi ({e.code})")
    except Exception:
        raise llm.LlmError("Ovoz xizmatiga ulanib bo'lmadi.")
    if not audio:
        raise llm.LlmError("Ovoz bo'sh keldi.")
    if len(TTS_CACHE) > 200:
        TTS_CACHE.clear()
    TTS_CACHE[ck] = audio
    return audio

state = {"tunnel_url": "", "tunnel_status": "ishga tushirilmagan"}
lock = threading.Lock()


def cfg():
    try:
        with open(CFG_FILE, encoding="utf-8") as f:
            return {**DEFAULT_CFG, **json.load(f)}
    except Exception:
        return dict(DEFAULT_CFG)


def ai_keys(c):
    """Ulangan AI'lar: {provider: kalit}. Eski bitta-kalitli sozlama ham hisobga olinadi."""
    keys = {p: k for p, k in (c.get("keys") or {}).items() if p in llm.PROVIDERS and k}
    if c.get("key") and c.get("provider") in llm.PROVIDERS:
        keys.setdefault(c["provider"], c["key"])
    return keys


def ai_order(c, image=False, audio=False):
    """Ishga qarab AI'lar navbati. Birinchisi javob bermasa, keyingisi o'zi ishga tushadi.
    Foydalanuvchi buni ko'rmaydi — unga faqat «Hamroh» javob beradi."""
    keys = ai_keys(c)
    if audio:
        want = ["gemini"]                                  # ovozni faqat Gemini tushunadi
    elif image:
        want = ["gemini", "claude", "openai", "zhipu"]     # rasm/ekran: tez va arzon ko'ruvchi birinchi
    else:
        want = ["claude", "openai", "gemini", "zhipu"]     # matn, yozish, tarjima
        main = c.get("provider")
        if main in want:
            want.remove(main)
            want.insert(0, main)
    return [(p, keys[p]) for p in want if p in keys]


def ask_ai(prov, key, model, system, msgs, image, audio, waits=(2, 6, 15)):
    """Vaqtinchalik xatoda (429 limit, 500/503 yuklama) kutib, qayta urinadi."""
    for w in (*waits, None):
        try:
            return llm.complete(prov, key, model, system, msgs, image, audio)
        except llm.LlmError as e:
            if w is None or not re.search(r"\((429|500|503)\)", str(e)):
                raise
            print(f"[AI] {prov} band, {w} soniyadan keyin qayta urinaman", flush=True)
            time.sleep(w)


def ai_complete(c, system, msgs, image=None, audio=None):
    order = ai_order(c, bool(image), bool(audio))
    if not order:
        raise llm.LlmError("Ovozli xabar uchun serverga Gemini ulanmagan." if audio else "Server hali sozlanmagan.")
    models = c.get("models") or {}
    last = None
    for prov, key in order:
        model = models.get(prov) or (c.get("model") if prov == c.get("provider") else "") or llm.DEFAULT_MODELS[prov]
        try:
            text = ask_ai(prov, key, model, system, msgs, image, audio)
            if text and text.strip():
                stat_ai(prov, True)
                return text
            last = "bo'sh javob"
        except Exception as e:  # keyingi AI'ga o'tamiz
            last = str(e)
        stat_ai(prov, False)
        print(f"[AI] {prov} javob bermadi: {last}", flush=True)
    raise llm.LlmError("Hamroh hozir javob bera olmadi. Birozdan keyin urinib ko'ring.")


AI_STATS = {}


def stat_ai(prov, ok):
    s = AI_STATS.setdefault(prov, [0, 0])
    s[0 if ok else 1] += 1


def save_cfg(c):
    with open(CFG_FILE, "w", encoding="utf-8") as f:
        json.dump(c, f, ensure_ascii=False, indent=2)


def db():
    con = sqlite3.connect(DB_FILE, timeout=10)
    con.row_factory = sqlite3.Row
    return con


def init_db():
    with db() as con:
        con.executescript("""
        CREATE TABLE IF NOT EXISTS users(
            token TEXT PRIMARY KEY, name TEXT, platform TEXT, created INTEGER,
            expires INTEGER, plan TEXT, used_day TEXT, used_count INTEGER DEFAULT 0, total INTEGER DEFAULT 0,
            last_seen INTEGER);
        CREATE TABLE IF NOT EXISTS codes(
            code TEXT PRIMARY KEY, days INTEGER, created INTEGER, used_by TEXT, used_at INTEGER, note TEXT);
        CREATE TABLE IF NOT EXISTS code_uses(code TEXT, token TEXT, used_at INTEGER, PRIMARY KEY(code, token));
        CREATE TABLE IF NOT EXISTS pairs(code TEXT PRIMARY KEY, token TEXT, created INTEGER);
        CREATE TABLE IF NOT EXISTS relay(
            id INTEGER PRIMARY KEY AUTOINCREMENT, src TEXT, dst TEXT, text TEXT, status TEXT,
            result TEXT, created INTEGER, updated INTEGER);
        """)
        def add_col(table, col, decl):
            cols = [r[1] for r in con.execute(f"PRAGMA table_info({table})")]
            if col not in cols:
                con.execute(f"ALTER TABLE {table} ADD COLUMN {col} {decl}")
        add_col("users", "ref_code", "TEXT")
        add_col("users", "referred_by", "TEXT")
        add_col("users", "paired_with", "TEXT")
        add_col("users", "kind", "TEXT DEFAULT 'shaxsiy'")
        add_col("codes", "max_uses", "INTEGER DEFAULT 1")
        add_col("codes", "uses", "INTEGER DEFAULT 0")
        add_col("codes", "kind", "TEXT DEFAULT 'shaxsiy'")


def today():
    return time.strftime("%Y-%m-%d")


def user_info(row):
    now = int(time.time())
    return {
        "name": row["name"],
        "plan": row["plan"],
        "active": row["expires"] > now,
        "expires": row["expires"],
        "days_left": max(0, (row["expires"] - now + 86399) // 86400),
        "price_text": cfg()["price_text"],
        "contact": cfg()["contact"],
        "ref_code": row["ref_code"] if "ref_code" in row.keys() else "",
        "kind": (row["kind"] if "kind" in row.keys() else None) or "shaxsiy",
        "paired": bool(row["paired_with"]) if "paired_with" in row.keys() else False,
    }


def make_ref(con):
    alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    while True:
        code = "".join(secrets.choice(alphabet) for _ in range(6))
        if not con.execute("SELECT 1 FROM users WHERE ref_code=?", (code,)).fetchone():
            return code


def extend(con, token, days):
    row = con.execute("SELECT expires FROM users WHERE token=?", (token,)).fetchone()
    if row:
        con.execute("UPDATE users SET expires=? WHERE token=?", (max(int(time.time()), row["expires"]) + days * 86400, token))


def new_code(days, note="", kind="shaxsiy"):
    alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    code = "HAMROH-" + "-".join("".join(secrets.choice(alphabet) for _ in range(4)) for _ in range(2))
    kind = kind if kind in KINDS else "shaxsiy"
    with db() as con:
        con.execute("INSERT INTO codes(code, days, created, note, max_uses, uses, kind) VALUES(?,?,?,?,?,0,?)",
                    (code, days, int(time.time()), note, KINDS[kind], kind))
    return code


# ---------------- Ommaviy API (ilovalar uchun) ----------------
class PublicHandler(BaseHTTPRequestHandler):
    server_version = "HamrohServer/0.1"

    def log_message(self, fmt, *args):
        pass

    def _send(self, code, obj):
        body = json.dumps(obj, ensure_ascii=False).encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self._cors()
        self.end_headers()
        self.wfile.write(body)

    def _cors(self):
        # iPhone veb-ilovasi boshqa manzildan (GitHub Pages) so'rov yuboradi
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "Content-Type, X-Hamroh-Token")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")

    def do_OPTIONS(self):
        self.send_response(204)
        self._cors()
        self.send_header("Content-Length", "0")
        self.end_headers()

    def _body(self):
        n = int(self.headers.get("Content-Length") or 0)
        if n <= 0 or n > MAX_BODY:
            return None
        try:
            return json.loads(self.rfile.read(n).decode("utf-8"))
        except Exception:
            return None

    def _user(self, token):
        if not token or not isinstance(token, str):
            return None
        with db() as con:
            return con.execute("SELECT * FROM users WHERE token=?", (token,)).fetchone()

    def do_GET(self):
        if self.path.startswith("/v1/ping"):
            return self._send(200, {"ok": True, "name": "Hamroh"})
        if self.path.startswith("/v1/me"):
            row = self._user(self.headers.get("X-Hamroh-Token"))
            if not row:
                return self._send(401, {"error": "Noma'lum foydalanuvchi"})
            return self._send(200, user_info(row))
        self._send(404, {"error": "Topilmadi"})

    def do_POST(self):
        data = self._body()
        if data is None:
            return self._send(400, {"error": "Noto'g'ri so'rov"})
        path = self.path.split("?")[0]

        if path == "/v1/register":
            name = str(data.get("name", ""))[:60].strip() or "Mehmon"
            platform = str(data.get("platform", ""))[:20]
            token = secrets.token_urlsafe(24)
            now = int(time.time())
            exp = now + int(cfg()["trial_days"]) * 86400
            ref = str(data.get("ref", "")).strip().upper()[:12]
            bonus = False
            with lock, db() as con:
                referrer = con.execute("SELECT token FROM users WHERE ref_code=?", (ref,)).fetchone() if ref else None
                con.execute("INSERT INTO users(token,name,platform,created,expires,plan,used_day,last_seen,ref_code,referred_by)"
                            " VALUES(?,?,?,?,?,?,?,?,?,?)", (token, name, platform, now, exp, "sinov", today(), now,
                                                             make_ref(con), referrer["token"] if referrer else None))
                if referrer:
                    extend(con, token, REF_BONUS_DAYS)
                    extend(con, referrer["token"], REF_BONUS_DAYS)
                    bonus = True
                row = con.execute("SELECT * FROM users WHERE token=?", (token,)).fetchone()
            return self._send(200, {"token": token, "ref_bonus": bonus, **user_info(row)})

        row = self._user(data.get("token"))
        if not row:
            return self._send(401, {"error": "Noma'lum foydalanuvchi. Ilovani qayta sozlang."})

        if path == "/v1/activate":
            code = str(data.get("code", "")).strip().upper()
            with lock, db() as con:
                c = con.execute("SELECT * FROM codes WHERE code=?", (code,)).fetchone()
                if not c:
                    return self._send(404, {"error": "Kod topilmadi. Tekshirib qayta kiriting."})
                if con.execute("SELECT 1 FROM code_uses WHERE code=? AND token=?", (code, row["token"])).fetchone():
                    return self._send(409, {"error": "Bu kodni allaqachon ishlatgansiz."})
                max_uses = c["max_uses"] or 1
                if (c["uses"] or 0) >= max_uses:
                    return self._send(409, {"error": "Bu kod allaqachon ishlatilgan."})
                start = max(int(time.time()), row["expires"])
                exp = start + c["days"] * 86400
                con.execute("UPDATE users SET expires=?, plan='pro', kind=? WHERE token=?",
                            (exp, c["kind"] or "shaxsiy", row["token"]))
                con.execute("INSERT INTO code_uses(code, token, used_at) VALUES(?,?,?)", (code, row["token"], int(time.time())))
                con.execute("UPDATE codes SET uses=COALESCE(uses,0)+1, used_by=COALESCE(used_by, ?), used_at=? WHERE code=?",
                            (row["token"], int(time.time()), code))
                row = con.execute("SELECT * FROM users WHERE token=?", (row["token"],)).fetchone()
            return self._send(200, user_info(row))

        # --- Telefon ↔ kompyuter ---
        if path == "/v1/pair/create":
            code = "".join(secrets.choice("0123456789") for _ in range(6))
            with lock, db() as con:
                con.execute("DELETE FROM pairs WHERE token=? OR created<?", (row["token"], int(time.time()) - 900))
                con.execute("INSERT OR REPLACE INTO pairs(code, token, created) VALUES(?,?,?)", (code, row["token"], int(time.time())))
            return self._send(200, {"code": code, "minutes": 15})
        if path == "/v1/pair/join":
            code = str(data.get("code", "")).strip()
            with lock, db() as con:
                p = con.execute("SELECT * FROM pairs WHERE code=? AND created>?", (code, int(time.time()) - 900)).fetchone()
                if not p or p["token"] == row["token"]:
                    return self._send(404, {"error": "Kod topilmadi yoki eskirgan. Kompyuterda yangi kod oling."})
                con.execute("UPDATE users SET paired_with=? WHERE token=?", (p["token"], row["token"]))
                con.execute("UPDATE users SET paired_with=? WHERE token=?", (row["token"], p["token"]))
                con.execute("DELETE FROM pairs WHERE code=?", (code,))
            return self._send(200, {"ok": True})
        if path == "/v1/relay/send":
            if not row["paired_with"]:
                return self._send(409, {"error": "Kompyuter ulanmagan. Sozlamalarda kompyuterni ulang."})
            text = str(data.get("text", "")).strip()[:2000]
            if not text:
                return self._send(400, {"error": "Buyruq bo'sh"})
            with db() as con:
                cur = con.execute("INSERT INTO relay(src,dst,text,status,result,created,updated) VALUES(?,?,?,?,?,?,?)",
                                  (row["token"], row["paired_with"], text, "new", "", int(time.time()), int(time.time())))
            return self._send(200, {"id": cur.lastrowid})
        if path == "/v1/relay/poll":
            with lock, db() as con:
                r = con.execute("SELECT * FROM relay WHERE dst=? AND status='new' ORDER BY id LIMIT 1", (row["token"],)).fetchone()
                if not r:
                    return self._send(200, {"command": None})
                con.execute("UPDATE relay SET status='taken', updated=? WHERE id=?", (int(time.time()), r["id"]))
            return self._send(200, {"command": {"id": r["id"], "text": r["text"]}})
        if path == "/v1/relay/result":
            with db() as con:
                con.execute("UPDATE relay SET status='done', result=?, updated=? WHERE id=? AND dst=?",
                            (str(data.get("result", ""))[:4000], int(time.time()), int(data.get("id", 0)), row["token"]))
            return self._send(200, {"ok": True})
        if path == "/v1/relay/status":
            with db() as con:
                r = con.execute("SELECT status, result FROM relay WHERE id=? AND src=?",
                                (int(data.get("id", 0)), row["token"])).fetchone()
            if not r:
                return self._send(404, {"error": "Topilmadi"})
            return self._send(200, {"status": r["status"], "result": r["result"]})

        if path == "/v1/tts":
            c = cfg()
            if row["expires"] <= int(time.time()):
                return self._send(402, {"error": "Obuna muddati tugagan."})
            text = str(data.get("text", "")).strip()
            if not text:
                return self._send(400, {"error": "Matn yo'q"})
            try:
                import base64
                wav = data.get("format") == "wav"
                return self._send(200, {"audio": base64.b64encode(tts(c, text, wav)).decode("ascii"),
                                        "mime": "audio/wav" if wav else "audio/mpeg"})
            except llm.LlmError as e:
                return self._send(502, {"error": str(e)})

        if path == "/v1/chat":
            c = cfg()
            now = int(time.time())
            if row["expires"] <= now:
                return self._send(402, {"error": f"Obuna muddati tugagan. {c['price_text']}. "
                                                 f"Kod olish uchun: {c['contact']}"})
            if not ai_keys(c):
                return self._send(503, {"error": "Server hali sozlanmagan (AI kaliti yo'q)."})
            limit = int(c["daily_limit"]) * (3 if (row["kind"] or "") == "biznes" else 1)
            with lock, db() as con:
                r = con.execute("SELECT used_day, used_count FROM users WHERE token=?", (row["token"],)).fetchone()
                count = r["used_count"] if r["used_day"] == today() else 0
                if count >= limit:
                    return self._send(429, {"error": "Bugungi limit tugadi. Ertaga yana davom etamiz."})
                con.execute("UPDATE users SET used_day=?, used_count=?, total=total+1, last_seen=? WHERE token=?",
                            (today(), count + 1, now, row["token"]))
            msgs = data.get("msgs") or []
            if not isinstance(msgs, list) or not msgs:
                return self._send(400, {"error": "Xabar yo'q"})
            msgs = [{"role": "assistant" if m.get("role") == "assistant" else "user",
                     "text": str(m.get("text", ""))[:20000]} for m in msgs[-14:]]
            try:
                audio = data.get("audio") if isinstance(data.get("audio"), dict) else None
                text = ai_complete(c, str(data.get("system", ""))[:12000], msgs, data.get("image") or None, audio)
                return self._send(200, {"text": text})
            except llm.LlmError as e:
                return self._send(502, {"error": str(e)})
            except Exception as e:
                return self._send(500, {"error": f"Server xatosi: {e}"})

        self._send(404, {"error": "Topilmadi"})


# ---------------- Admin sahifa (faqat 127.0.0.1) ----------------
CSS = """
body{margin:0;font:15px/1.5 'Segoe UI',system-ui,sans-serif;background:#FBF7EE;color:#1B2430}
header{background:#12355B;color:#fff;padding:18px 24px;border-bottom:6px solid #C9A227}
header h1{margin:0;font:700 26px Georgia,serif}header p{margin:2px 0 0;color:#F3E3B0}
main{max-width:1100px;margin:0 auto;padding:20px}
section{background:#fff;border:1px solid #F3E3B0;border-radius:14px;padding:18px 20px;margin-bottom:18px}
h2{margin:0 0 12px;font:700 19px Georgia,serif;color:#12355B}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:12px}
.stat{background:#FBF7EE;border-radius:12px;padding:12px}.stat b{display:block;font-size:26px;color:#12355B}
input,select{font:inherit;padding:8px 10px;border:1px solid #d9cfa8;border-radius:8px;min-width:0}
button{font:inherit;background:#1C9AA6;color:#fff;border:0;border-radius:8px;padding:9px 16px;cursor:pointer}
table{width:100%;border-collapse:collapse;font-size:14px}td,th{padding:7px 8px;border-bottom:1px solid #f1e8cc;text-align:left}
.code{font:600 16px Consolas,monospace;background:#F3E3B0;padding:3px 8px;border-radius:6px}
.ok{color:#1C7A3A}.no{color:#B23A48}.url{font:600 16px Consolas,monospace;word-break:break-all}
form.row{display:flex;flex-wrap:wrap;gap:10px;align-items:end}label{display:flex;flex-direction:column;font-size:13px;gap:4px}
"""


def esc(v):
    return html.escape(str(v if v is not None else ""))


def fmt_time(ts):
    return time.strftime("%Y-%m-%d %H:%M", time.localtime(ts)) if ts else "—"


class AdminHandler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def _page(self, body, msg=""):
        out = f"""<!DOCTYPE html><html lang="uz"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Hamroh Server</title><style>{CSS}</style></head>
<body><header><h1>Hamroh Server</h1><p>Pro tarif boshqaruvi</p></header><main>
{f'<section><b>{esc(msg)}</b></section>' if msg else ''}{body}</main></body></html>"""
        data = out.encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def _redirect(self, msg):
        from urllib.parse import quote
        self.send_response(303)
        self.send_header("Location", "/?msg=" + quote(msg))
        self.end_headers()

    def do_GET(self):
        q = parse_qs(urlparse(self.path).query)
        msg = q.get("msg", [""])[0]
        c = cfg()
        now = int(time.time())
        with db() as con:
            users = con.execute("SELECT * FROM users ORDER BY last_seen DESC LIMIT 300").fetchall()
            codes = con.execute("SELECT * FROM codes ORDER BY created DESC LIMIT 50").fetchall()
            total = con.execute("SELECT COUNT(*) FROM users").fetchone()[0]
            active = con.execute("SELECT COUNT(*) FROM users WHERE expires>? AND plan='pro'", (now,)).fetchone()[0]
            trial = con.execute("SELECT COUNT(*) FROM users WHERE expires>? AND plan='sinov'", (now,)).fetchone()[0]
            req = con.execute("SELECT COALESCE(SUM(used_count),0) FROM users WHERE used_day=?", (today(),)).fetchone()[0]
        url = state["tunnel_url"] or "—"
        provs = "".join(f'<option value="{p}" {"selected" if p == c["provider"] else ""}>{esc(llm.NAMES[p])}</option>'
                        for p in llm.PROVIDERS)
        have = ai_keys(c)
        keyrows = "".join(
            f'<label>{esc(llm.NAMES[p])} kaliti <span class={"ok" if p in have else "no"}>{"● ulangan" if p in have else "○ yo&#39;q"}</span>'
            f'<input name=key_{p} type=password placeholder="{"••• saqlangan (o&#39;chirish: -)" if p in have else "kalitni kiriting"}"></label>'
            for p in llm.PROVIDERS)
        voices = "".join(f'<option value="{v}" {"selected" if v == c.get("tts_voice") else ""}>{n}</option>' for v, n in TTS_VOICES.items())
        aistat = " · ".join(f"{esc(llm.NAMES[p])}: {v[0]} ✓ / {v[1]} ✗" for p, v in AI_STATS.items()) or "hali so'rov yo'q"
        urows = "".join(
            f"<tr><td>{esc(u['name'])}</td><td>{esc(u['platform'])}</td><td>{esc(u['plan'])}</td>"
            f"<td class={'ok' if u['expires'] > now else 'no'}>{fmt_time(u['expires'])}</td>"
            f"<td>{u['used_count'] if u['used_day'] == today() else 0}</td><td>{u['total']}</td>"
            f"<td>{fmt_time(u['last_seen'])}</td></tr>" for u in users) or "<tr><td colspan=7>Hali foydalanuvchi yo'q</td></tr>"
        crows = "".join(
            f"<tr><td><span class=code>{esc(k['code'])}</span></td><td>{k['days']} kun · {esc(k['kind'] or 'shaxsiy')}</td>"
            f"<td>{esc(k['note'])}</td><td>{k['uses'] or 0}/{k['max_uses'] or 1} ishlatilgan</td></tr>"
            for k in codes) or "<tr><td colspan=4>Hali kod yo'q</td></tr>"
        body = f"""
<section><h2>Holat</h2><div class=grid>
<div class=stat>Jami foydalanuvchi<b>{total}</b></div><div class=stat>Pro (faol)<b>{active}</b></div>
<div class=stat>Sinovda<b>{trial}</b></div><div class=stat>Bugungi so'rovlar<b>{req}</b></div></div>
<p>Ilovalar uchun server manzili ({esc(state['tunnel_status'])}):<br><span class=url>{esc(url)}</span></p>
<p style="color:#5B6573;font-size:13px">Bu manzil ilovalarning «Server manzili» maydoniga yoziladi. Kompyuter qayta yoqilsa manzil o'zgarishi mumkin.</p></section>

<section><h2>Faollashtirish kodi yaratish</h2>
<form class=row method=post action=/code>
<label>Necha kun<select name=days><option>30</option><option>7</option><option>90</option><option>365</option></select></label>
<label>Tarif<select name=kind><option value=shaxsiy>Shaxsiy (1 qurilma)</option><option value=oila>Oilaviy (5 qurilma)</option><option value=biznes>Biznes (10 qurilma, 3× limit)</option></select></label>
<label>Izoh (mijoz ismi)<input name=note placeholder="Masalan: Akmal, Click orqali"></label>
<label>Nechta<input name=count type=number value=1 min=1 max=50 style="width:80px"></label>
<button>Kod yaratish</button></form>
<table style="margin-top:14px"><tr><th>Kod</th><th>Muddat</th><th>Izoh</th><th>Holat</th></tr>{crows}</table></section>

<section><h2>Sozlamalar</h2>
<form class=row method=post action=/settings>
<label>Asosiy AI (matn uchun birinchi)<select name=provider>{provs}</select></label>
{keyrows}
<label>Hamroh ovozi<select name=tts_voice>{voices}</select></label>
<label>Ovoz kaliti (Azure Speech) <span class={"ok" if c.get("tts_key") else "no"}>{"● ulangan" if c.get("tts_key") else "○ yo&#39;q"}</span><input name=tts_key type=password placeholder="{'••• saqlangan (o&#39;chirish: -)' if c.get('tts_key') else 'kalitni kiriting'}"></label>
<label>Ovoz hududi<input name=tts_region value="{esc(c.get('tts_region', ''))}" style="width:130px"></label>
<label>Sinov (kun)<input name=trial_days type=number value="{c['trial_days']}" style="width:90px"></label>
<label>Kunlik limit<input name=daily_limit type=number value="{c['daily_limit']}" style="width:110px"></label>
<label>Narx matni<input name=price_text value="{esc(c['price_text'])}"></label>
<label>Aloqa<input name=contact value="{esc(c['contact'])}"></label>
<button>Saqlash</button></form>
<p style="color:#5B6573;font-size:13px">Ulangan AI'lar: {('<b class=ok>' + str(len(have)) + ' ta</b>') if have else '<b class=no>yo&#39;q — Pro ishlamaydi</b>'}. Hamroh ishga qarab o'zi tanlaydi (rasm va ovoz → Gemini, matn → asosiy AI); biri javob bermasa, keyingisiga o'tadi. Mijoz faqat «Hamroh»ni ko'radi.<br>Bugungi ish: {aistat}</p></section>

<section><h2>Foydalanuvchilar</h2><div style="overflow-x:auto"><table>
<tr><th>Ism</th><th>Qurilma</th><th>Tarif</th><th>Muddati</th><th>Bugun</th><th>Jami</th><th>Oxirgi faollik</th></tr>{urows}
</table></div></section>"""
        self._page(body, msg)

    def do_POST(self):
        n = int(self.headers.get("Content-Length") or 0)
        form = {k: v[0] for k, v in parse_qs(self.rfile.read(min(n, 100_000)).decode("utf-8")).items()}
        if self.path == "/code":
            days = max(1, min(3650, int(form.get("days", "30") or 30)))
            count = max(1, min(50, int(form.get("count", "1") or 1)))
            made = [new_code(days, form.get("note", "")[:80], form.get("kind", "shaxsiy")) for _ in range(count)]
            return self._redirect(f"Yangi kod: {', '.join(made)}")
        if self.path == "/settings":
            c = cfg()
            if form.get("provider") in llm.PROVIDERS:
                c["provider"] = form["provider"]
            keys = ai_keys(c)
            for p in llm.PROVIDERS:
                v = form.get("key_" + p, "").strip()
                if v == "-":
                    keys.pop(p, None)
                elif v:
                    keys[p] = v
            c["keys"] = keys
            if form.get("tts_voice") in TTS_VOICES:
                c["tts_voice"] = form["tts_voice"]
            tk_ = form.get("tts_key", "").strip()
            if tk_ == "-":
                c["tts_key"] = ""
            elif tk_:
                c["tts_key"] = tk_
            if form.get("tts_region", "").strip():
                c["tts_region"] = form["tts_region"].strip()[:40]
            c["key"] = ""
            for k in ("trial_days", "daily_limit"):
                if re.fullmatch(r"\d{1,6}", form.get(k, "")):
                    c[k] = int(form[k])
            for k in ("price_text", "contact"):
                if k in form:
                    c[k] = form[k][:120]
            save_cfg(c)
            return self._redirect("Saqlandi")
        self._redirect("")


# ---------------- Internetga chiqarish (Cloudflare Tunnel) ----------------
def start_tunnel():
    exe = None
    for cand in (os.path.join(BASE, "cloudflared.exe"), os.path.join(BASE, "cloudflared"), shutil.which("cloudflared")):
        if cand and os.path.exists(cand):
            exe = cand
            break
    if not exe:
        state["tunnel_status"] = "cloudflared topilmadi — faqat mahalliy tarmoqda ishlaydi"
        return
    state["tunnel_status"] = "ulanmoqda…"
    try:
        flags = 0x08000000 if os.name == "nt" else 0  # CREATE_NO_WINDOW
        p = subprocess.Popen([exe, "tunnel", "--no-autoupdate", "--url", f"http://127.0.0.1:{PUBLIC_PORT}"],
                             stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, creationflags=flags)
        for line in p.stdout:
            m = re.search(r"https://[a-z0-9-]+\.trycloudflare\.com", line)
            if m:
                state["tunnel_url"] = m.group(0)
                state["tunnel_status"] = "internetda ishlayapti"
                print("\n  Ilovalar uchun server manzili:", state["tunnel_url"], "\n")
        state["tunnel_status"] = "tunnel to'xtadi"
    except Exception as e:
        state["tunnel_status"] = f"tunnel xatosi: {e}"


def main():
    init_db()
    if not os.path.exists(CFG_FILE):
        save_cfg(dict(DEFAULT_CFG))
    pub = ThreadingHTTPServer(("0.0.0.0", PUBLIC_PORT), PublicHandler)
    adm = ThreadingHTTPServer(("127.0.0.1", ADMIN_PORT), AdminHandler)
    threading.Thread(target=pub.serve_forever, daemon=True).start()
    threading.Thread(target=adm.serve_forever, daemon=True).start()
    print("=" * 56)
    print("  HAMROH SERVER ishlayapti")
    print(f"  Admin sahifa: http://127.0.0.1:{ADMIN_PORT}")
    print("  Bu oynani yopmang. To'xtatish: Ctrl+C")
    print("=" * 56)
    if "--no-tunnel" not in sys.argv:
        threading.Thread(target=start_tunnel, daemon=True).start()
    if "--no-browser" not in sys.argv:
        webbrowser.open(f"http://127.0.0.1:{ADMIN_PORT}")
    try:
        while True:
            time.sleep(3600)
    except KeyboardInterrupt:
        print("To'xtatildi.")


if __name__ == "__main__":
    main()
