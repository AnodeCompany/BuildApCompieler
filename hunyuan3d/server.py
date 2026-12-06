"""Мини-сервер Hunyuan3D 2.0 (только геометрия, CPU). Картинка -> .glb. Асинхронные задачи + опрос."""
import sys, base64, io, json, os, random, threading, time, uuid, traceback
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from PIL import Image

REPO = os.environ.get('H3D_REPO', 'tencent/Hunyuan3D-2')
SUB = os.environ.get('H3D_SUB', 'hunyuan3d-dit-v2-0')
JOBS, LOCK = {}, threading.Lock()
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


def run(job, body):
    try:
        import torch
        job['status'] = 'running'
        img = Image.open(io.BytesIO(base64.b64decode(body['image']))).convert('RGBA')
        if body.get('remove_bg', True) and (img.mode != 'RGBA' or img.getchannel('A').getextrema()[0] == 255):
            img = PIPE['rembg'](img.convert('RGB'))
        steps = int(body.get('steps') or 20)
        octree = int(body.get('octree_resolution') or 256)
        seed = body.get('seed'); seed = random.randrange(2**31) if seed is None or seed < 0 else int(seed)
        def cb(i, t, kw=None):
            job['progress'] = {'stage': 'sampling', 'completed': i + 1, 'total': steps}
            if job.get('cancel'): raise RuntimeError('cancelled')
        kw = dict(image=img, num_inference_steps=steps, guidance_scale=float(body.get('guidance') or 5.0),
                  octree_resolution=octree, num_chunks=8000, generator=torch.Generator('cpu').manual_seed(seed),
                  output_type='trimesh')
        try: mesh = PIPE['shape'](**kw, callback=cb, callback_steps=1)[0]
        except TypeError: mesh = PIPE['shape'](**kw)[0]
        job['progress'] = {'stage': 'export', 'completed': steps, 'total': steps}
        b = io.BytesIO(); mesh.export(b, file_type='glb')
        job['result'] = {'format': 'glb', 'glb_b64': base64.b64encode(b.getvalue()).decode(),
                         'vertices': int(len(mesh.vertices)), 'faces': int(len(mesh.faces)), 'seed': seed}
        job['status'] = 'completed'
    except Exception as e:
        traceback.print_exc()
        job['status'] = 'cancelled' if job.get('cancel') else 'failed'; job['error'] = {'message': str(e)}


class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def _send(self, code, obj=None):
        data = json.dumps(obj if obj is not None else {}).encode()
        self.send_response(code); self.send_header('Content-Type', 'application/json')
        self.send_header('Access-Control-Allow-Origin', '*'); self.send_header('Access-Control-Allow-Headers', '*')
        self.send_header('Content-Length', str(len(data))); self.end_headers(); self.wfile.write(data)
    def do_OPTIONS(self): self._send(204)
    def do_GET(self):
        if self.path.startswith('/jobs/'):
            j = JOBS.get(self.path.split('/')[2].split('?')[0])
            return self._send(200, {k: v for k, v in j.items() if k != 'cancel'}) if j else self._send(404, {'error': 'no job'})
        if self.path.startswith('/capabilities'):
            return self._send(200, {'model': f'{REPO}/{SUB}', 'texture': False, 'defaults': {'steps': 20, 'octree_resolution': 256}})
        self._send(200 if 'shape' in PIPE else 503, {'ok': 'shape' in PIPE})   # корень = «готов»
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers.get('Content-Length') or 0)) or b'{}')
        if self.path.rstrip('/').endswith('/generate'):
            jid = uuid.uuid4().hex[:12]; job = {'id': jid, 'status': 'queued', 'progress': {}}; JOBS[jid] = job
            def work():
                with LOCK: run(job, body)
            threading.Thread(target=work, daemon=True).start(); return self._send(200, {'id': jid})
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
