import gzip, json, math, os, re, sys, http.client
from collections import Counter
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

UP = ("127.0.0.1", 8080)
NAMES = {"russian": "Русский язык", "algebra": "Алгебра", "biology": "Биология",
         "chemistry": "Химия", "english": "Английский"}
SYS = ("Ты школьный репетитор для 8 класса (русский, алгебра, биология, химия, английский). "
       "Решай задачи пошагово, с формулами и коротким ответом в конце. "
       "Ниже выдержки из учебников; используй их, если подходят.\n\n")

def tok(s):
    return [w[:5] for w in re.findall(r"\w+", s.lower()) if len(w) > 2]

try:
    DOCS = json.load(gzip.open("rag/index.json.gz", "rt", encoding="utf8"))
except Exception as e:
    print("no index:", e, file=sys.stderr); DOCS = []
TF = [Counter(tok(d["t"])) for d in DOCS]
LEN = [sum(c.values()) or 1 for c in TF]
AVG = sum(LEN) / max(len(LEN), 1)
DF = Counter(w for c in TF for w in c)
N = len(DOCS)

BK = {"алгебр": "algebra", "хим": "chemistry", "биол": "biology", "русск": "russian", "англ": "english"}

def by_page(q):
    m = re.search(r"стр\w*\.?\s*(\d+)|(\d+)\s*стр", q.lower())
    if not m: return []
    pg = int(m.group(1) or m.group(2))
    book = next((v for k, v in BK.items() if k in q.lower()), None)
    if not book: return []
    return [d for d in DOCS if d["b"] == book and d["p"] == pg]

def search(q, k=4):
    pp = by_page(q)
    if pp: return pp[:12]
    qs = set(tok(q))
    sc = []
    for i, c in enumerate(TF):
        s = 0.0
        for w in qs:
            f = c.get(w)
            if f:
                idf = math.log(1 + (N - DF[w] + .5) / (DF[w] + .5))
                s += idf * f * 2.2 / (f + 1.2 * (.25 + .75 * LEN[i] / AVG))
        if s: sc.append((s, i))
    sc.sort(reverse=True)
    return [DOCS[i] for _, i in sc[:k]]

def inject(body):
    try:
        d = json.loads(body)
        msgs = d.get("messages") or []
        q = next((m["content"] for m in reversed(msgs) if m.get("role") == "user" and isinstance(m.get("content"), str)), "")
        hits = search(q) if q and DOCS else []
        ctx = "\n---\n".join(f"[{NAMES.get(h['b'], h['b'])}, стр. {h['p']}] {h['t']}" for h in hits)
        msgs.insert(0, {"role": "system", "content": SYS + ctx})
        d["messages"] = msgs
        return json.dumps(d).encode()
    except Exception:
        return body

class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.0"
    def log_message(self, *a): pass
    def do(self):
        n = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(n) if n else None
        if body and os.environ.get("SCHOOL") == "1" and self.path.endswith("/chat/completions"):
            body = inject(body)
        hdr = {k: v for k, v in self.headers.items() if k.lower() not in ("host", "content-length", "connection")}
        if body is not None: hdr["Content-Length"] = str(len(body))
        c = http.client.HTTPConnection(*UP, timeout=600)
        c.request(self.command, self.path, body, hdr)
        r = c.getresponse()
        self.send_response(r.status)
        for k, v in r.getheaders():
            if k.lower() not in ("transfer-encoding", "connection", "content-length"):
                self.send_header(k, v)
        self.end_headers()
        while True:
            b = r.read1(4096) if hasattr(r, "read1") else r.read(4096)
            if not b: break
            self.wfile.write(b); self.wfile.flush()
    do_GET = do_POST = do_OPTIONS = do

ThreadingHTTPServer(("127.0.0.1", 8081), H).serve_forever()
