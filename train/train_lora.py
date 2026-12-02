#!/usr/bin/env python3
"""LoRA-дообучение SD-Turbo на иконках. Рассчитано на CPU (GitHub Actions):
латенты и эмбеддинги считаются один раз, в цикле учится только LoRA на внимании UNet.
Умеет: остановиться по времени, продолжить с прошлого запуска, выгрузить LoRA для stable-diffusion.cpp."""
import argparse, glob, io, json, os, random, re, time, zipfile
import numpy as np, torch, torch.nn.functional as F
from PIL import Image
from safetensors.torch import save_file, load_file

T0 = time.time()
EXT = ('.png', '.jpg', '.jpeg', '.webp')
TURBO_T = [999, 749, 499, 249]          # те же шаги, что использует 4-шаговый инференс SD-Turbo


def log(*a): print(f'[{int(time.time()-T0):>5}s]', *a, flush=True)


def prep(im, res):
    im = im.convert('RGBA'); bg = Image.new('RGBA', im.size, (255, 255, 255, 255)); bg.alpha_composite(im)
    im = bg.convert('RGB'); s = max(im.size); sq = Image.new('RGB', (s, s), (255, 255, 255))
    sq.paste(im, ((s - im.width) // 2, (s - im.height) // 2))
    return sq.resize((res, res), Image.LANCZOS)


def read_dataset(data_dir, res):
    raw = []                                                   # (имя, PIL)
    for p in sorted(glob.glob(os.path.join(data_dir, '**', '*'), recursive=True)):
        low = p.lower()
        if low.endswith(EXT): raw.append((os.path.splitext(os.path.basename(p))[0], Image.open(p)))
        elif low.endswith('.zip'):
            with zipfile.ZipFile(p) as z:
                for n in sorted(z.namelist()):
                    if n.lower().endswith(EXT) and '__MACOSX' not in n and not os.path.basename(n).startswith('.'):
                        raw.append((os.path.splitext(os.path.basename(n))[0], Image.open(io.BytesIO(z.read(n)))))
    meta = {}
    mp = os.path.join(data_dir, 'metadata.jsonl')
    if os.path.exists(mp):
        for line in open(mp, encoding='utf-8'):
            if line.strip():
                r = json.loads(line); meta[os.path.splitext(os.path.basename(r['file_name']))[0]] = r['text']
    imgs = [prep(im, res) for _, im in raw]
    caps, need = [], []
    for i, (name, _) in enumerate(raw):
        if name in meta: caps.append(meta[name]); continue
        words = re.sub(r'[_\-]+', ' ', re.sub(r'\d+', ' ', name)).strip()
        if len(re.sub(r'[^A-Za-zА-Яа-я]', '', words)) >= 3:
            caps.append(f'game item icon, {words.lower()}, black outline, white background')
        else: caps.append(None); need.append(i)
    if need:
        log(f'{len(need)} иконок без названия — подписываю моделью BLIP')
        from transformers import BlipProcessor, BlipForConditionalGeneration
        pr = BlipProcessor.from_pretrained('Salesforce/blip-image-captioning-base')
        bl = BlipForConditionalGeneration.from_pretrained('Salesforce/blip-image-captioning-base').eval()
        for i in need:
            with torch.no_grad():
                out = bl.generate(**pr(imgs[i], return_tensors='pt'), max_new_tokens=25)
            caps[i] = f'game item icon, {pr.decode(out[0], skip_special_tokens=True)}, black outline, white background'
        del bl
    return imgs, caps


def load_components(model_id):
    from diffusers import AutoencoderKL, UNet2DConditionModel
    from transformers import CLIPTextModel, CLIPTokenizer
    kw = dict(variant='fp16', torch_dtype=torch.float32)       # fp16-файлы, считаем в fp32 (CPU)
    return dict(tok=CLIPTokenizer.from_pretrained(model_id, subfolder='tokenizer'),
                te=CLIPTextModel.from_pretrained(model_id, subfolder='text_encoder', **kw),
                vae=AutoencoderKL.from_pretrained(model_id, subfolder='vae', **kw),
                unet=UNet2DConditionModel.from_pretrained(model_id, subfolder='unet', **kw))


def export(unet, out_dir, state_dir, rank, res, steps):
    from peft.utils import get_peft_model_state_dict
    sd = {k.replace('base_model.model.', ''): v.detach().contiguous().cpu() for k, v in get_peft_model_state_dict(unet).items()}
    os.makedirs(out_dir, exist_ok=True); os.makedirs(state_dir, exist_ok=True)
    save_file(sd, os.path.join(state_dir, 'lora_peft.safetensors'))          # для продолжения обучения
    k = {}
    for key, v in sd.items():                                                # формат kohya для sd.cpp
        m = re.match(r'(.+)\.lora_(A|B)\.weight$', key)
        if not m: continue
        name = 'lora_unet_' + m.group(1).replace('.', '_')
        k[f'{name}.lora_{"down" if m.group(2) == "A" else "up"}.weight'] = v
        k[f'{name}.alpha'] = torch.tensor(float(rank))
    save_file(k, os.path.join(out_dir, 'icons.safetensors'))
    json.dump({'res': res, 'rank': rank, 'steps': steps}, open(os.path.join(out_dir, 'icons.json'), 'w'))
    json.dump({'steps': steps, 'res': res, 'rank': rank}, open(os.path.join(state_dir, 'state.json'), 'w'))
    log(f'сохранено: шагов={steps}, тензоров={len(k)//2}')


def main(a):
    torch.set_num_threads(os.cpu_count() or 4)
    from diffusers import DDPMScheduler
    from peft import LoraConfig, set_peft_model_state_dict
    imgs, caps = read_dataset(a.data, a.res)
    if not imgs: raise SystemExit('Нет иконок: положи PNG/JPG или .zip в train/data/')
    log(f'иконок: {len(imgs)}; пример подписи: {caps[0]}')
    C = load_components(a.model); tok, te, vae, unet = C['tok'], C['te'], C['vae'], C['unet']
    sf = getattr(vae.config, 'scaling_factor', 0.18215)
    with torch.no_grad():                                                    # один раз считаем всё лишнее
        mean, std, emb = [], [], []
        for im, c in zip(imgs, caps):
            x = torch.from_numpy(np.asarray(im, dtype=np.float32) / 127.5 - 1).permute(2, 0, 1)[None]
            d = vae.encode(x).latent_dist; mean.append(d.mean); std.append(d.std)
            ids = tok(c, padding='max_length', max_length=tok.model_max_length, truncation=True, return_tensors='pt').input_ids
            emb.append(te(ids)[0])
    mean, std, emb = torch.cat(mean), torch.cat(std), torch.cat(emb)
    del vae, te; log('латенты и эмбеддинги готовы', tuple(mean.shape))
    unet.requires_grad_(False)
    unet.add_adapter(LoraConfig(r=a.rank, lora_alpha=a.rank, init_lora_weights='gaussian',
                                target_modules=['to_k', 'to_q', 'to_v', 'to_out.0']))
    done = 0; sp = os.path.join(a.state, 'lora_peft.safetensors')
    if a.resume and os.path.exists(sp):
        st = json.load(open(os.path.join(a.state, 'state.json')))
        if st.get('res') == a.res and st.get('rank') == a.rank:
            set_peft_model_state_dict(unet, load_file(sp)); done = st['steps']; log(f'продолжаю с шага {done}')
        else: log('другой res/rank — начинаю заново')
    params = [p for p in unet.parameters() if p.requires_grad]
    log(f'обучаемых параметров LoRA: {sum(p.numel() for p in params)/1e6:.1f}M')
    sched = DDPMScheduler(num_train_timesteps=1000, beta_start=0.00085, beta_end=0.012, beta_schedule='scaled_linear')
    opt = torch.optim.AdamW(params, lr=a.lr, weight_decay=1e-2); unet.train()
    end = T0 + a.minutes * 60; step = done; micro = 0; order = []; run = 0.0; target = done + a.steps
    while step < target and time.time() < end:
        if not order: order = list(range(len(imgs))); random.shuffle(order)
        i = order.pop()
        lat = (mean[i:i+1] + std[i:i+1] * torch.randn_like(mean[i:i+1])) * sf
        noise = torch.randn_like(lat); t = torch.tensor([random.choice(TURBO_T)])
        pred = unet(sched.add_noise(lat, noise, t), t, encoder_hidden_states=emb[i:i+1]).sample
        loss = F.mse_loss(pred, noise) / a.accum; loss.backward(); run += loss.item(); micro += 1
        if micro % a.accum == 0:
            for g in opt.param_groups: g['lr'] = a.lr * min(1.0, (step - done + 1) / 20)
            torch.nn.utils.clip_grad_norm_(params, 1.0); opt.step(); opt.zero_grad(); step += 1
            if step % 10 == 0: log(f'шаг {step}/{target} loss={run/10:.4f}'); run = 0.0
            if step % 100 == 0: export(unet, a.out, a.state, a.rank, a.res, step)
    export(unet, a.out, a.state, a.rank, a.res, step)
    if a.preview: preview(unet, a)
    log('готово')


def preview(unet, a):
    from diffusers import StableDiffusionPipeline, EulerDiscreteScheduler
    C = load_components(a.model); unet.eval()
    pipe = StableDiffusionPipeline(vae=C['vae'], text_encoder=C['te'], tokenizer=C['tok'], unet=unet,
        scheduler=EulerDiscreteScheduler.from_pretrained(a.model, subfolder='scheduler'),
        safety_checker=None, feature_extractor=None, requires_safety_checker=False)
    prompts = ['wooden sword', 'red health potion', 'leather boots', 'golden key']
    ims = []
    for p in prompts:
        g = torch.Generator().manual_seed(1)
        ims.append(pipe(f'game item icon, {p}, black outline, white background', num_inference_steps=4,
                        guidance_scale=0.0, height=a.res, width=a.res, generator=g).images[0])
    sheet = Image.new('RGB', (a.res * 4, a.res), 'white')
    for i, im in enumerate(ims): sheet.paste(im, (i * a.res, 0))
    sheet.save(os.path.join(a.state, 'preview.png')); log('preview.png сохранён')


if __name__ == '__main__':
    p = argparse.ArgumentParser()
    p.add_argument('--model', default='stabilityai/sd-turbo'); p.add_argument('--data', default='train/data')
    p.add_argument('--out', default='sprite/lora'); p.add_argument('--state', default='train/state')
    p.add_argument('--res', type=int, default=256); p.add_argument('--rank', type=int, default=16)
    p.add_argument('--lr', type=float, default=1e-4); p.add_argument('--steps', type=int, default=1000)
    p.add_argument('--accum', type=int, default=4); p.add_argument('--minutes', type=float, default=300)
    p.add_argument('--resume', type=lambda s: s != 'false', default=True)
    p.add_argument('--preview', type=lambda s: s != 'false', default=True)
    main(p.parse_args())
