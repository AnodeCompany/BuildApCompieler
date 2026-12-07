"""Мини-сервер Hunyuan3D 2.0 (CPU). Картинка -> .glb, опционально с текстурой (проекция цвета). Фоновые задачи + история."""
import sys, base64, io, json, os, random, threading, time, uuid, traceback
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from PIL import Image

REPO = os.environ.get('H3D_REPO', 'tencent/Hunyuan3D-2')
SUB = os.environ.get('H3D_SUB', 'hunyuan3d-dit-v2-0')
HERE = os.path.dirname(os.path.abspath(__file__))


def load_ui():
    with open(os.path.join(HERE, 'ui.html'), encoding='utf-8') as f:
        return f.read()


JOBS, LOCK, JLOCK = {}, threading.Lock(), threading.Lock()
PIPE = {}


def load():
    import torch
    from hy3dgen.shapegen import Hunyuan3DDiTFlowMatchingPipeline
    from hy3dgen.rembg import BackgroundRemover
    torch.set_num_threads(os.cpu_count() or 4)
    t = time.time(); print('load: start', REPO, SUB, flush=True)
    PIPE['shape'] = Hunyuan3DDiTFlowMatchingPipeline.from_pretrained(
        REPO, subfolder=SUB, device='cpu', dtype=torch.float32)
    PIPE['rembg'] = BackgroundRemover()
    print(f'модель загружена за {time.time()-t:.0f} c: {REPO}/{SUB}', flush=True)


def stage(job, name, done=0, total=0):
    job['progress'] = {'stage': name, 'completed': done, 'total': total}
    if job.get('cancel'): raise RuntimeError('cancelled')


def thumb_of(img):
    t = img.convert('RGBA'); t.thumbnail((160, 160))
    bg = Image.new('RGB', t.size, (34, 34, 40)); bg.paste(t, mask=t.getchannel('A'))
    b = io.BytesIO(); bg.save(b, 'JPEG', quality=80)
    return base64.b64encode(b.getvalue()).decode()


def do_texture(job, mesh, img):
    from texture import apply_texture
    stage(job, 'texture')
    t0 = time.time()
    mesh, iou = apply_texture(mesh, img, progress=lambda s: stage(job, 'texture_' + s))
    print(f'texture: iou={iou:.2f} {time.time()-t0:.1f}s', flush=True)
    return mesh, iou


def finish(job, mesh, seed, textured, extra=None):
    stage(job, 'export'); print('export glb', flush=True)
    b = io.BytesIO(); mesh.export(b, file_type='glb')
    job['glb'] = b.getvalue()
    job['result'] = {'format': 'glb', 'glb_url': f"/jobs/{job['id']}/model.glb", 'size': len(job['glb']),
                     'vertices': int(len(mesh.vertices)), 'faces': int(len(mesh.faces)), 'seed': seed,
                     'textured': textured, **(extra or {})}
    job['finished'] = time.time(); job['status'] = 'completed'; job['progress'] = {}


def run(job, body):
    try:
        import torch
        if job.get('cancel'): raise RuntimeError('cancelled')
        job['status'] = 'running'; job['started'] = time.time()
        texture = bool(body.get('texture'))
        # --- только текстура для уже готового меша
        if body.get('from_job'):
            src = JOBS.get(body['from_job'])
            if not src or src.get('mesh') is None: raise RuntimeError('Исходная модель уже удалена с сервера, сгенерируй заново')
            mesh, iou = do_texture(job, src['mesh'], src['img'])
            job['img'], job['mesh_plain'] = src['img'], src['mesh']; job['mesh'] = src['mesh']
            return finish(job, mesh, src['result'].get('seed'), True, {'match': round(iou, 2)})
        stage(job, 'prepare')
        img = Image.open(io.BytesIO(base64.b64decode(body['image']))).convert('RGBA')
        if body.get('remove_bg', True) and (img.mode != 'RGBA' or img.getchannel('A').getextrema()[0] == 255):
            img = PIPE['rembg'](img.convert('RGB'))
        job['img'] = img
        steps = int(body.get('steps') or 20)
        octree = int(body.get('octree_resolution') or 128)
        seed = body.get('seed'); seed = random.randrange(2**31) if seed is None or seed < 0 else int(seed)
        def cb(i, t, kw=None):
            job['progress'] = {'stage': 'decoding' if i + 1 >= steps else 'sampling', 'completed': i + 1, 'total': steps}
            if job.get('cancel'): raise RuntimeError('cancelled')
        kw = dict(image=img, num_inference_steps=steps, guidance_scale=float(body.get('guidance') or 5.0),
                  octree_resolution=octree, num_chunks=20000, generator=torch.Generator('cpu').manual_seed(seed),
                  output_type='trimesh')
        print(f'generate: steps={steps} octree={octree} texture={texture}', flush=True)
        try: mesh = PIPE['shape'](**kw, callback=cb, callback_steps=1)[0]
        except TypeError: mesh = PIPE['shape'](**kw)[0]
        if mesh is None:
            raise RuntimeError('Поверхность не найдена: слишком мало шагов или слишком грубая сетка. Поставь минимум 10 шагов и сетку 64+')
        job['mesh'] = mesh      # храним, чтобы потом можно было добавить текстуру кнопкой
        extra = {}
        if texture:
            mesh, iou = do_texture(job, mesh, img); extra['match'] = round(iou, 2)
        finish(job, mesh, seed, texture, extra)
    except Exception as e:
        if str(e) != 'cancelled': traceback.print_exc()
        job['finished'] = time.time()
        job['status'] = 'cancelled' if job.get('cancel') or str(e) == 'cancelled' else 'failed'; job['error'] = {'message': str(e)}


def new_job(body, thumb=None, name=''):
    jid = uuid.uuid4().hex[:12]
    job = {'id': jid, 'status': 'queued', 'progress': {}, 'created': time.time(), 'name': name, 'thumb': thumb,
           'params': {k: body.get(k) for k in ('steps', 'octree_resolution', 'texture', 'seed')}}
    with JLOCK:
        JOBS[jid] = job
        # держим не больше 12 последних задач, у старых выкидываем тяжёлые данные
        old = sorted(JOBS.values(), key=lambda j: j['created'])
        for j in old[:-12]:
            if j['status'] not in ('queued', 'running'): JOBS.pop(j['id'], None)
    def work():
        with LOCK: run(job, body)
    threading.Thread(target=work, daemon=True).start()
    return job


def public(j, with_b64=False):
    out = {k: v for k, v in j.items() if k not in ('cancel', 'glb', 'img', 'mesh', 'mesh_plain')}
    out['can_texture'] = j.get('mesh') is not None and j['status'] == 'completed' and not (j.get('result') or {}).get('textured')
    if j['status'] == 'queued':
        q = sorted((x for x in JOBS.values() if x['status'] == 'queued'), key=lambda x: x['created'])
        out['queue_pos'] = q.index(j) + 1 if j in q else 0
    if with_b64 and j.get('glb'): out['result'] = dict(out['result'], glb_b64=base64.b64encode(j['glb']).decode())
    return out


class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def _send(self, code, obj=None):
        data = json.dumps(obj if obj is not None else {}).encode()
        self.send_response(code); self.send_header('Content-Type', 'application/json')
        self.send_header('Access-Control-Allow-Origin', '*'); self.send_header('Access-Control-Allow-Headers', '*')
        self.send_header('Content-Length', str(len(data))); self.end_headers(); self.wfile.write(data)
    def do_OPTIONS(self): self._send(204)
    def do_GET(self):
        route = self.path.split('?')[0].rstrip('/')
        if route == '/jobs':
            lst = sorted(JOBS.values(), key=lambda j: j['created'], reverse=True)
            return self._send(200, {'now': time.time(), 'jobs': [public(j) for j in lst]})
        if self.path.startswith('/jobs/'):
            parts = self.path.split('?')[0].split('/')
            j = JOBS.get(parts[2]) if len(parts) > 2 else None
            if not j: return self._send(404, {'error': 'no job'})
            if len(parts) > 3 and parts[3] == 'model.glb':
                if not j.get('glb'): return self._send(404, {'error': 'not ready'})
                d = j['glb']; fn = 'model_textured.glb' if (j.get('result') or {}).get('textured') else 'model.glb'
                self.send_response(200); self.send_header('Content-Type', 'model/gltf-binary')
                self.send_header('Content-Disposition', f'attachment; filename="{fn}"')
                self.send_header('Access-Control-Allow-Origin', '*'); self.send_header('Content-Length', str(len(d)))
                self.end_headers(); return self.wfile.write(d)
            out = public(j, 'b64=1' in self.path); out['now'] = time.time()
            return self._send(200, out)
        ua = self.headers.get('User-Agent') or ''
        is_browser = 'text/html' in (self.headers.get('Accept') or '') or ua.startswith('Mozilla')   # браузеры и WebView; curl/проверки готовности получают JSON
        if self.path.startswith('/ui') or (self.path.split('?')[0] in ('', '/', '/index.html') and is_browser):
            d = load_ui().encode(); self.send_response(200); self.send_header('Content-Type', 'text/html; charset=utf-8')
            self.send_header('Content-Length', str(len(d))); self.end_headers(); return self.wfile.write(d)
        if self.path.startswith('/capabilities'):
            return self._send(200, {'model': f'{REPO}/{SUB}', 'texture': 'projection', 'background_jobs': True, 'defaults': {'steps': 20, 'octree_resolution': 256}})
        self._send(200 if 'shape' in PIPE else 503, {'ok': 'shape' in PIPE})   # корень = «готов»
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers.get('Content-Length') or 0)) or b'{}')
        if self.path.rstrip('/').endswith('/generate'):
            thumb = None
            try: thumb = thumb_of(Image.open(io.BytesIO(base64.b64decode(body['image']))))
            except Exception: pass
            job = new_job(body, thumb, str(body.get('name') or '')[:60]); return self._send(200, {'id': job['id']})
        if self.path.rstrip('/').endswith('/texture'):
            src = JOBS.get(self.path.split('/')[2])
            if not src or src.get('mesh') is None: return self._send(404, {'error': 'Модель недоступна, сгенерируй заново'})
            job = new_job({'from_job': src['id'], 'texture': True}, src.get('thumb'), src.get('name', ''))
            return self._send(200, {'id': job['id']})
        if self.path.endswith('/cancel'):
            j = JOBS.get(self.path.split('/')[2])
            if j: j['cancel'] = True
            return self._send(200, {})
        self._send(404, {})


if __name__ == '__main__':
    def safe_load():
        try: load()
        except BaseException:
            tb = traceback.format_exc()
            try: open('/home/runner/h3d_error.txt', 'w', encoding='utf-8', errors='replace').write(tb)
            except Exception: pass
            try: print(tb.encode('ascii', 'replace').decode(), flush=True)
            except Exception: pass
            os._exit(1)   # упасть сразу, а не висеть
    threading.Thread(target=safe_load, daemon=True).start()
    ThreadingHTTPServer(('127.0.0.1', 8080), H).serve_forever()
