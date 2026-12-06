"""Мини-сервер Hunyuan3D 2.0 (только геометрия, CPU). Картинка -> .glb. Асинхронные задачи + опрос."""
import sys, base64, io, json, os, random, threading, time, uuid, traceback
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from PIL import Image

REPO = os.environ.get('H3D_REPO', 'tencent/Hunyuan3D-2')
SUB = os.environ.get('H3D_SUB', 'hunyuan3d-dit-v2-0')
UI = """<!doctype html><html><head><meta charset=utf-8><meta name=viewport content="width=device-width,initial-scale=1">
<title>Hunyuan3D</title><script type=module src="https://ajax.googleapis.com/ajax/libs/model-viewer/3.5.0/model-viewer.min.js"></script>
<style>label{display:block;margin-top:8px;color:#9ab}body{font-family:sans-serif;margin:0;padding:16px;background:#111;color:#eee}button,select,input{font-size:16px;padding:10px;margin:6px 0;width:100%;box-sizing:border-box}
button{background:#4a7cff;color:#fff;border:0;border-radius:8px}#st{margin:10px 0;white-space:pre-wrap}img.p{max-width:100%;max-height:180px;border-radius:8px}
model-viewer{width:100%;height:60vh;background:#222;border-radius:8px;display:none}a.d{display:none;color:#8cf;padding:10px 0}</style></head><body>
<h3>Hunyuan3D: картинка → 3D (.glb)</h3>
<input type=file id=f accept="image/*"><img id=pv class=p style="display:none">
<label>Шаги диффузии</label><select id=steps><option value=1>1 шаг (мгновенно, мусор)</option><option value=5 selected>5 шагов (быстрый тест)</option><option value=10>10 шагов</option><option value=20>20 шагов</option><option value=40>40 шагов (лучшее качество)</option></select>
<label>Детализация сетки</label><select id=oct><option value=32>32 (грубо, секунды)</option><option value=48>48</option><option value=64 selected>64 (быстрый тест)</option><option value=96>96</option><option value=128>128 (хорошо)</option><option value=192>192 (долго)</option><option value=256>256 (очень долго)</option></select>
<button id=go>Сгенерировать</button><button id=cx style="background:#a33;display:none">Отмена</button>
<div id=st></div><model-viewer id=mv camera-controls auto-rotate shadow-intensity=1></model-viewer><a class=d id=dl download=model.glb target=_blank>⬇ Скачать .glb</a><div id=lk style="word-break:break-all;color:#999;font-size:13px;margin-top:8px"></div>
<script>
const $=i=>document.getElementById(i);let jid=null;
$('f').onchange=e=>{const f=e.target.files[0];if(f){$('pv').src=URL.createObjectURL(f);$('pv').style.display='block'}};
function b64(f){return new Promise(r=>{const x=new FileReader();x.onload=()=>r(x.result.split(',')[1]);x.readAsDataURL(f)})}
$('cx').onclick=()=>{if(jid)fetch('/jobs/'+jid+'/cancel',{method:'POST',body:'{}'})};
$('go').onclick=async()=>{const f=$('f').files[0];if(!f){$('st').textContent='Выбери картинку';return}
 $('go').disabled=true;$('cx').style.display='block';$('mv').style.display='none';$('dl').style.display='none';$('st').textContent='Отправляю...';
 try{const r=await fetch('/generate',{method:'POST',body:JSON.stringify({image:await b64(f),steps:+$('steps').value,octree_resolution:+$('oct').value})});
 jid=(await r.json()).id;const t0=Date.now();
 while(true){await new Promise(r=>setTimeout(r,3000));const j=await (await fetch('/jobs/'+jid)).json();const p=j.progress||{};
  $('st').textContent=(p.stage=='decoding'?'Строю сетку (это долго, не закрывай страницу)':p.stage=='export'?'Экспорт .glb':j.status+(p.total?` ${p.completed}/${p.total}`:''))+` · ${Math.round((Date.now()-t0)/1000)} c`;
  if(j.status=='completed'){const u=j.result.glb_url;$('mv').src=u;$('mv').style.display='block';$('dl').href=u;$('dl').style.display='inline-block';$('lk').textContent='Если кнопка не качает, открой в обычном браузере: '+location.origin+u;
   $('st').textContent=`Готово: ${j.result.vertices} вершин, ${j.result.faces} граней, ${(j.result.size/1048576).toFixed(1)} МБ · ${Math.round((Date.now()-t0)/1000)} c`;break}
  if(j.status=='failed'||j.status=='cancelled'){$('st').textContent=j.status+': '+((j.error||{}).message||'');break}}
 }catch(e){$('st').textContent='Ошибка: '+e}
 $('go').disabled=false;$('cx').style.display='none'};
</script></body></html>"""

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
        octree = int(body.get('octree_resolution') or 128)
        seed = body.get('seed'); seed = random.randrange(2**31) if seed is None or seed < 0 else int(seed)
        def cb(i, t, kw=None):
            job['progress'] = {'stage': 'decoding' if i + 1 >= steps else 'sampling', 'completed': i + 1, 'total': steps}
            if job.get('cancel'): raise RuntimeError('cancelled')
        kw = dict(image=img, num_inference_steps=steps, guidance_scale=float(body.get('guidance') or 5.0),
                  octree_resolution=octree, num_chunks=20000, generator=torch.Generator('cpu').manual_seed(seed),
                  output_type='trimesh')
        t0 = time.time(); print(f'generate: steps={steps} octree={octree}', flush=True)
        try: mesh = PIPE['shape'](**kw, callback=cb, callback_steps=1)[0]
        except TypeError: mesh = PIPE['shape'](**kw)[0]
        if mesh is None:
            raise RuntimeError('Поверхность не найдена: слишком мало шагов или слишком грубая сетка. Поставь минимум 10 шагов и сетку 64+')
        job['progress'] = {'stage': 'export', 'completed': steps, 'total': steps}; print('export glb', flush=True)
        b = io.BytesIO(); mesh.export(b, file_type='glb')
        job['glb'] = b.getvalue()
        job['result'] = {'format': 'glb', 'glb_url': f"/jobs/{job['id']}/model.glb", 'size': len(job['glb']),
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
            parts = self.path.split('?')[0].split('/')
            j = JOBS.get(parts[2]) if len(parts) > 2 else None
            if not j: return self._send(404, {'error': 'no job'})
            if len(parts) > 3 and parts[3] == 'model.glb':
                if not j.get('glb'): return self._send(404, {'error': 'not ready'})
                d = j['glb']; self.send_response(200); self.send_header('Content-Type', 'model/gltf-binary')
                self.send_header('Content-Disposition', 'attachment; filename="model.glb"')
                self.send_header('Access-Control-Allow-Origin', '*'); self.send_header('Content-Length', str(len(d)))
                self.end_headers(); return self.wfile.write(d)
            out = {k: v for k, v in j.items() if k not in ('cancel', 'glb')}
            if 'b64=1' in self.path and j.get('glb'): out['result'] = dict(out['result'], glb_b64=base64.b64encode(j['glb']).decode())
            return self._send(200, out)
        if self.path.startswith('/ui') or (self.path.split('?')[0] == '/' and 'text/html' in (self.headers.get('Accept') or '')):
            d = UI.encode(); self.send_response(200); self.send_header('Content-Type', 'text/html; charset=utf-8')
            self.send_header('Content-Length', str(len(d))); self.end_headers(); return self.wfile.write(d)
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
