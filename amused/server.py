"""Мини-сервер aMUSEd-256 (+LoRA иконок) с тем же API, что у sd-server (/sdcpp/v1/*), чтобы работало приложение."""
import base64, io, json, os, random, threading, time, uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from PIL import Image

PREFIX = os.environ.get('PROMPT_PREFIX', 'game item icon, ')
SUFFIX = os.environ.get('PROMPT_SUFFIX', ', black outline, white background')
JOBS, LOCK = {}, threading.Lock()


def make_pipe():
    import torch
    from diffusers import AmusedPipeline
    torch.set_num_threads(os.cpu_count() or 4)
    pipe = AmusedPipeline.from_pretrained('amused/amused-256', variant='fp16', torch_dtype=torch.float32)
    lora = os.environ.get('LORA_DIR', 'amused/lora')
    if os.path.exists(os.path.join(lora, 'icons.safetensors')):
        pipe.load_lora_weights(lora, weight_name='icons.safetensors'); print('LoRA иконок загружена', flush=True)
    else: print('LoRA не найдена — базовая aMUSEd', flush=True)
    return pipe


def run(job, body, pipe):
    try:
        job['status'] = 'running'
        steps = int((body.get('sample_params') or {}).get('sample_steps') or 12)
        cfg = (((body.get('sample_params') or {}).get('guidance')) or {}).get('txt_cfg')
        cfg = 10.0 if cfg is None or cfg <= 1 else float(cfg)       # у aMUSEd guidance ~10, значение 1 = «без»
        seed = body.get('seed'); seed = random.randrange(2**31) if seed is None or seed < 0 else int(seed)
        n = max(1, min(4, int(body.get('batch_count') or 1)))
        W, H = int(body.get('width') or 256), int(body.get('height') or 256)
        prompt = PREFIX + body['prompt'] + SUFFIX
        import torch
        def cb(i, t, latents): job['progress'] = {'stage': 'sampling', 'completed': min(i + 1, steps), 'total': steps}; \
            (_ for _ in ()).throw(RuntimeError('cancelled')) if job.get('cancel') else None
        kw = dict(prompt=prompt, negative_prompt=body.get('negative_prompt') or None, num_inference_steps=steps,
                  guidance_scale=cfg, num_images_per_prompt=n, generator=torch.Generator().manual_seed(seed))
        try: out = pipe(**kw, callback=cb, callback_steps=1).images
        except TypeError: out = pipe(**kw).images                           # если в версии diffusers нет callback
        imgs = []
        for im in out:
            if im.size != (W, H): im = im.resize((W, H), Image.LANCZOS)
            b = io.BytesIO(); im.save(b, 'PNG'); imgs.append({'b64_json': base64.b64encode(b.getvalue()).decode()})
        job['result'] = {'output_format': 'png', 'images': imgs}; job['status'] = 'completed'
    except Exception as e:
        job['status'] = 'cancelled' if job.get('cancel') else 'failed'; job['error'] = {'message': str(e)}


class H(BaseHTTPRequestHandler):
    pipe = None
    def log_message(self, *a): pass
    def _send(self, code, obj=None):
        data = json.dumps(obj if obj is not None else {}).encode()
        self.send_response(code); self.send_header('Content-Type', 'application/json')
        self.send_header('Access-Control-Allow-Origin', '*'); self.send_header('Access-Control-Allow-Headers', '*')
        self.send_header('Content-Length', str(len(data))); self.end_headers(); self.wfile.write(data)
    def do_OPTIONS(self): self._send(204)
    def do_GET(self):
        if self.path.startswith('/sdcpp/v1/capabilities'):
            return self._send(200, {'defaults_by_mode': {'img_gen': {'width': 256, 'height': 256, 'sample_params': {'sample_steps': 12, 'guidance': {'txt_cfg': 10}}}},
                                    'limits': {'min_width': 64, 'max_width': 512, 'min_height': 64, 'max_height': 512, 'max_batch_count': 4}})
        if self.path.startswith('/sdcpp/v1/jobs/'):
            j = JOBS.get(self.path.split('/')[4].split('?')[0])
            if not j: return self._send(404, {'error': 'no job'})
            return self._send(200, {k: v for k, v in j.items() if k != 'cancel'})
        self._send(200, {'ok': True})                                         # корень = «готов» для приложения
    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers.get('Content-Length') or 0)) or b'{}')
        if self.path.endswith('/img_gen'):
            jid = uuid.uuid4().hex[:12]; job = {'id': jid, 'status': 'queued', 'progress': {}}; JOBS[jid] = job
            def work():
                with LOCK: run(job, body, H.pipe)                             # по одной генерации за раз
            threading.Thread(target=work, daemon=True).start(); return self._send(200, {'id': jid})
        if self.path.endswith('/cancel'):
            j = JOBS.get(self.path.split('/')[4]); 
            if j: j['cancel'] = True
            return self._send(200, {})
        self._send(404, {})


if __name__ == '__main__':
    H.pipe = make_pipe()
    print('сервер на :8080', flush=True)
    ThreadingHTTPServer(('127.0.0.1', int(os.environ.get('PORT', 8080))), H).serve_forever()
